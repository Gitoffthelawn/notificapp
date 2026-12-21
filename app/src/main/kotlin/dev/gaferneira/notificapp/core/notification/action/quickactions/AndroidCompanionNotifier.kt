package dev.gaferneira.notificapp.core.notification.action.quickactions

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.mapping.defaultLabelRes
import timber.log.Timber
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.random.Random

class AndroidCompanionNotifier
@Inject
constructor(
    @ApplicationContext private val context: Context,
) : CompanionNotifier {
    private val manager = NotificationManagerCompat.from(context)

    override fun post(companion: CompanionNotification): PostResult {
        ensureChannel()
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED ->
                PostResult.BLOCKED
            !manager.areNotificationsEnabled() -> PostResult.BLOCKED
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE -> PostResult.BLOCKED
            else -> {
                val incomingTag = tag(companion.originalKey)
                val notification = buildNotification(companion)
                synchronized(postLock) {
                    evictOldCompanions(incomingTag)
                    manager.notify(incomingTag, companion.originalKey.hashCode(), notification)
                }
                PostResult.POSTED
            }
        }
    }

    override fun cancel(originalKey: String) {
        manager.cancel(tag(originalKey), originalKey.hashCode())
    }

    private fun evictOldCompanions(incomingTag: String) {
        val active = runCatching { manager.activeNotifications }
            .onFailure { Timber.w(it, "Could not read active notifications for the Quick actions budget") }
            .getOrElse { return }
            .mapNotNull { notification ->
                notification.tag
                    ?.takeIf { it.startsWith(TAG_PREFIX) }
                    ?.let { ActiveCompanion(it, notification.postTime) }
            }

        for (tag in CompanionBudget.tagsToEvict(active, incomingTag)) {
            manager.cancel(tag, tag.removePrefix(TAG_PREFIX).hashCode())
        }
    }

    private fun ensureChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.quick_actions_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.quick_actions_channel_description)
                setSound(null, null)
            }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(companion: CompanionNotification) = NotificationCompat
        .Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notificapp_glyph)
        .setContentTitle(companion.title)
        .setContentText(companion.text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(companion.text))
        .setContentIntent(bodyIntent(companion))
        .setAutoCancel(true)
        .setTimeoutAfter(TimeUnit.HOURS.toMillis(24))
        .apply {
            // Auto-cancel applies to the body tap. Direct activity buttons leave the companion
            // posted; routing them through a cancellation receiver would be a trampoline.
            companion.buttons.forEachIndexed { index, button ->
                val label = button.label ?: context.getString(button.kind.defaultLabelRes())
                addAction(0, label, buttonIntent(button.target, companion, index))
            }
        }.build()

    private fun bodyIntent(companion: CompanionNotification): PendingIntent {
        val original = (companion.bodyTap as? CompanionBodyTap.Original)?.contentIntent as? AndroidOriginalContentIntent
        return original?.pendingIntent ?: buttonIntent(QuickActionTarget.OpenDetails, companion, BODY_SLOT)
    }

    private fun buttonIntent(
        target: QuickActionTarget,
        companion: CompanionNotification,
        slot: Int,
    ): PendingIntent {
        val mapped = target.toIntent(context)
        val intent =
            when (target) {
                is QuickActionTarget.ShareText -> Intent.createChooser(mapped, null)
                is QuickActionTarget.CopyText -> mapped.putExtra(EXTRA_ORIGINAL_KEY, companion.originalKey)
                QuickActionTarget.OpenDetails -> mapped.putExtra(EXTRA_NOTIFICATION_ID, companion.notificationId)
                else -> mapped
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intent.identifier = "${tag(companion.originalKey)}:$slot"
        }

        val requestCode = nextRequestCode.getAndIncrement()
        return if (target is QuickActionTarget.CopyText) {
            PendingIntent.getBroadcast(context, requestCode, intent, INTENT_FLAGS)
        } else {
            PendingIntent.getActivity(context, requestCode, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), INTENT_FLAGS)
        }
    }

    private fun tag(originalKey: String): String = "$TAG_PREFIX$originalKey" // The full tag disambiguates hash collisions.

    private companion object {
        const val CHANNEL_ID = "quick_actions"
        const val TAG_PREFIX = "quick_actions:"
        const val BODY_SLOT = -1
        const val INTENT_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        // The listener processes source notifications concurrently.
        val postLock = Any()

        // Unique within the process. A random starting point also reduces reuse after a restart
        // on API 26–28, where Intent.identifier is unavailable.
        val nextRequestCode = AtomicInteger(Random.nextInt())
    }
}
