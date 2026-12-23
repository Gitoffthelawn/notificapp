package dev.gaferneira.notificapp.features.notification

import android.app.Notification
import android.app.Notification.Action
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.StatusBarNotification
import dev.gaferneira.notificapp.core.notification.RawNotificationData
import dev.gaferneira.notificapp.core.notification.action.LiveNotification
import dev.gaferneira.notificapp.core.notification.action.conversationKey
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.domain.model.NotificationButton
import timber.log.Timber

/**
 * Reads the fields [dev.gaferneira.notificapp.core.notification.NotificationNormalizer] needs out
 * of a system [StatusBarNotification]. Filters platform actions before passing their metadata
 * to the pure normalizer.
 */
fun StatusBarNotification.toRawData(): RawNotificationData {
    val extras = notification.extras

    val title = extras.getString(Notification.EXTRA_TITLE_BIG)
        ?: extras.getString(Notification.EXTRA_TITLE)
        ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
        ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    return RawNotificationData(
        packageName = packageName,
        notificationId = id,
        postTime = postTime,
        key = key,
        title = title,
        text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
        textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString() }
            ?: emptyList(),
        subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
        tickerText = notification.tickerText?.toString(),
        isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        actionButtons = notification.tappableButtons().map { it.second },
        conversationId = notification.shortcutId?.takeIf { it.isNotBlank() }?.let(::ConversationId),
        category = notification.category,
    )
}

/** What a keep-latest action needs to know about a notification in the shade, read as capture reads it. */
fun StatusBarNotification.toLiveNotification(): LiveNotification = toRawData().let { raw ->
    LiveNotification(
        sbnKey = key,
        conversation = conversationKey(packageName, raw.conversationId, raw.title),
        postTime = postTime,
        isClearable = isClearable,
        isGroupSummary = raw.isGroupSummary,
    )
}

/**
 * Pairs eligible actions with their button metadata in platform order.
 * Capture and live action lookup share this order.
 */
internal fun Notification.tappableButtons(): List<Pair<Action, NotificationButton>> = actions.orEmpty().mapNotNull { action ->
    val label = action.title?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
    val needsInput = !action.remoteInputs.isNullOrEmpty() || !action.dataOnlyRemoteInputs.isNullOrEmpty()
    val contextual = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && action.isContextual
    val opensActivity = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && action.actionIntent?.isActivity == true
    if (needsInput || contextual || opensActivity) null else action to NotificationButton(label, action.buttonSemanticType())
}

private fun Action.buttonSemanticType(): ButtonSemanticType? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    return when (semanticAction) {
        Action.SEMANTIC_ACTION_MARK_AS_READ -> ButtonSemanticType.MARK_AS_READ
        Action.SEMANTIC_ACTION_MARK_AS_UNREAD -> ButtonSemanticType.MARK_AS_UNREAD
        Action.SEMANTIC_ACTION_DELETE -> ButtonSemanticType.DELETE
        Action.SEMANTIC_ACTION_ARCHIVE -> ButtonSemanticType.ARCHIVE
        Action.SEMANTIC_ACTION_MUTE -> ButtonSemanticType.MUTE
        Action.SEMANTIC_ACTION_UNMUTE -> ButtonSemanticType.UNMUTE
        Action.SEMANTIC_ACTION_THUMBS_UP -> ButtonSemanticType.THUMBS_UP
        Action.SEMANTIC_ACTION_THUMBS_DOWN -> ButtonSemanticType.THUMBS_DOWN
        Action.SEMANTIC_ACTION_CALL -> ButtonSemanticType.CALL
        else -> null
    }
}

/**
 * Resolves a human-readable app name for [packageName], falling back to the package name itself
 * if the app can't be looked up.
 */
fun PackageManager.resolveAppName(packageName: String): String = try {
    val appInfo = getApplicationInfo(packageName, 0)
    getApplicationLabel(appInfo).toString()
} catch (e: PackageManager.NameNotFoundException) {
    Timber.w(e, "App info not found for package: $packageName")
    packageName
}
