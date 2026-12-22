package dev.gaferneira.notificapp.core.notification.outbound

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.MainActivity
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.Rule
import timber.log.Timber
import javax.inject.Inject

class AndroidForwardingNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : ForwardingIndicatorNotifier,
    OutboundReviewNotifier,
    ForwardingNotificationStatus {
    private val manager = NotificationManagerCompat.from(context)

    override fun availability(): ForwardingNotificationStatus.Availability = when {
        !manager.areNotificationsEnabled() -> ForwardingNotificationStatus.Availability.APP_BLOCKED
        isChannelBlocked(FORWARDING_CHANNEL_ID) -> ForwardingNotificationStatus.Availability.CHANNEL_BLOCKED
        else -> ForwardingNotificationStatus.Availability.ENABLED
    }

    private fun isChannelBlocked(channelId: String): Boolean = manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE

    override fun show(ruleCount: Int, sentToday: Int) {
        val localized = ContextCompat.getContextForLanguage(context)
        val title = localized.getString(R.string.forwarding_indicator_title)
        val rules = localized.resources.getQuantityString(R.plurals.forwarding_indicator_rules, ruleCount, ruleCount)
        val body = localized.resources.getQuantityString(R.plurals.forwarding_indicator_body, sentToday, rules, sentToday)
        val channel = NotificationChannel(FORWARDING_CHANNEL_ID, title, NotificationManager.IMPORTANCE_MIN)
        val notification = builder(channel.id, title, body)
            .setContentIntent(openRules())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        post(channel, FORWARDING_CHANNEL_ID, notification)
    }

    override fun cancel() {
        runCatching { manager.cancel(FORWARDING_CHANNEL_ID, NOTIFICATION_ID) }
            .onFailure { Timber.w(it, "Could not cancel forwarding indicator") }
    }

    override fun post(rule: Rule, destinationLabel: String?): Boolean {
        val localized = ContextCompat.getContextForLanguage(context)
        val title = localized.getString(R.string.outbound_review_title)
        val destination = destinationLabel ?: localized.getString(R.string.outbound_review_unknown_destination)
        val body = localized.getString(R.string.outbound_review_body, rule.name, destination)
        val channel = NotificationChannel(REVIEW_CHANNEL_ID, title, NotificationManager.IMPORTANCE_DEFAULT)
        val notification = builder(channel.id, title, body)
            .setContentIntent(openRules(rule.id))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        return post(channel, "$REVIEW_CHANNEL_ID:${rule.id}", notification)
    }

    override fun cancelReview(ruleId: String) {
        runCatching { manager.cancel("$REVIEW_CHANNEL_ID:$ruleId", NOTIFICATION_ID) }
            .onFailure { Timber.w(it, "Could not cancel outbound review alert") }
    }

    private fun post(channel: NotificationChannel, tag: String, notification: NotificationCompat.Builder): Boolean = runCatching {
        manager.createNotificationChannel(channel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return@runCatching false
        }
        if (!manager.areNotificationsEnabled() ||
            isChannelBlocked(channel.id)
        ) {
            return@runCatching false
        }
        manager.notify(tag, NOTIFICATION_ID, notification.build())
        true
    }.onFailure { Timber.w(it, "Could not post outbound safeguard notification") }
        .getOrDefault(false)

    private fun builder(channelId: String, title: String, body: String) = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notificapp_glyph)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))

    private fun openRules(ruleId: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setAction(ACTION_OPEN_FORWARDING_RULES)
        if (ruleId != null) {
            // Intent identity includes data, so each review alert keeps its own destination.
            intent.data = Uri.Builder().scheme("notificapp").authority("outbound-review").appendPath(ruleId).build()
            intent.putExtra(EXTRA_OUTBOUND_RULE_ID, ruleId)
        }
        return PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val FORWARDING_CHANNEL_ID = "forwarding_indicator"
        private const val REVIEW_CHANNEL_ID = "outbound_review"
        private const val NOTIFICATION_ID = 1
        const val ACTION_OPEN_FORWARDING_RULES = "dev.gaferneira.notificapp.OPEN_FORWARDING_RULES"
        const val EXTRA_OUTBOUND_RULE_ID = "dev.gaferneira.notificapp.OUTBOUND_RULE_ID"
    }
}
