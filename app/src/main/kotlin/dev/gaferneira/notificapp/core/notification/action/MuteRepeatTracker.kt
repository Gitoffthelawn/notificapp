package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.domain.model.Notification
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What counts as one conversation: the app's own conversation id, else the title, else the whole app. The
 * `sbnKey` is not used because some apps reuse one notification id for every conversation.
 */
data class ConversationKey(val packageName: String, val id: String? = null, val title: String? = null) {
    /** False when only the app is known, so two equal keys may still be different conversations. */
    val isKnown: Boolean get() = id != null || title != null
}

fun Notification.conversationKey(): ConversationKey = conversationKey(packageName, conversationId, title)

/** [Notification.conversationKey] for what is not a captured notification, such as one still in the shade. */
fun conversationKey(packageName: String, conversationId: ConversationId?, title: String?): ConversationKey {
    conversationId?.let { return ConversationKey(packageName, id = it.value) }
    return ConversationKey(packageName, title = title?.let(::conversationTitle)?.takeIf { it.isNotEmpty() })
}

/** A message counter some apps append, as in "Mia (2 messages)". */
private val messageCounter = Regex("""\(\s*\d+(\s+\p{L}+)?\s*\)""")
private val whitespace = Regex("""\s+""")

/**
 * [title] without the differences between two notifications of one conversation. Other digits are kept, unlike
 * in [dev.gaferneira.notificapp.core.notification.NotificationTitleNormalizer], so phone numbers stay apart.
 */
private fun conversationTitle(title: String): String = Normalizer.normalize(title, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT)
    .replace(messageCounter, " ")
    .replace(whitespace, " ")
    .trim()

/** The "only repeats" mute a window belongs to. Action ids alone are not unique across rules. */
data class MuteScope(val ruleId: String, val actionId: String)

/** A mute's window: its [length] in milliseconds, and whether the user seeing the conversation ends it. */
data class MuteWindowSpec(val length: Long, val endsOnRead: Boolean)

/** How long after an app removes a notification a new post still counts as a refresh of it. */
private const val REFRESH_GRACE_MILLIS = 1_000L

/**
 * The open windows of "only repeats" mutes: a window is opened by the notification that alerted and has a
 * fixed length, so muted repeats do not extend it. A window that ends on read also closes once the
 * conversation's notification is gone, see [onRemoved]. In memory only: after a process restart the next
 * message may alert once more.
 */
@Singleton
class MuteRepeatTracker @Inject constructor(private val timeProvider: CurrentTimeProvider) {
    private data class Key(val scope: MuteScope, val conversation: ConversationKey)

    private data class Window(
        val openedAt: Long,
        val length: Long,
        val endsOnRead: Boolean,
        /** Every `sbnKey` the conversation posted with while the window is open. */
        val sbnKeys: Set<String>,
        /** When the app removed the notification, until a post shows it was only a refresh. */
        val appRemovedAt: Long? = null,
    ) {
        /** A clock set back counts as expired, so it can't keep a conversation silent. */
        fun isOpen(now: Long): Boolean = now - openedAt in 0 until length &&
            (appRemovedAt == null || now - appRemovedAt in 0..REFRESH_GRACE_MILLIS)
    }

    private val windows = mutableMapOf<Key, Window>()
    private val mutex = Mutex()

    /**
     * Atomically opens a window for every scope in [specs] that has none of that length open for
     * [conversation]. Returns the scopes it opened; the others are repeats.
     */
    suspend fun claim(
        conversation: ConversationKey,
        specs: Map<MuteScope, MuteWindowSpec>,
        sbnKey: String?,
    ): Set<MuteScope> = mutex.withLock {
        val now = timeProvider.nowEpochMillis()
        recordPost(now, conversation, sbnKey)
        specs.filter { (scope, spec) ->
            val key = Key(scope, conversation)
            val open = windows[key]?.takeIf { it.length == spec.length }
            windows[key] = open?.copy(endsOnRead = spec.endsOnRead)
                ?: Window(now, spec.length, spec.endsOnRead, setOfNotNull(sbnKey))
            open == null
        }.keys
    }

    /** Records that [conversation] posted, whether or not the post is then claimed (a duplicate is not). */
    suspend fun onPosted(conversation: ConversationKey, sbnKey: String?) {
        mutex.withLock { recordPost(timeProvider.nowEpochMillis(), conversation, sbnKey) }
    }

    /** The notification [sbnKey] is gone: closes, or marks for closing, the windows that end on read. */
    suspend fun onRemoved(sbnKey: String, signal: MuteRemovalSignal) {
        mutex.withLock {
            val now = timeProvider.nowEpochMillis()
            prune(now)
            val affected = windows.filterValues { it.endsOnRead && sbnKey in it.sbnKeys }
            when (signal) {
                MuteRemovalSignal.READ_BY_USER -> affected.keys.forEach(windows::remove)
                MuteRemovalSignal.REMOVED_BY_APP -> affected.forEach { (key, window) ->
                    windows[key] = window.copy(appRemovedAt = window.appRemovedAt ?: now)
                }
            }
        }
    }

    /** Closes the windows [claim] just opened, for a notification that was muted and so never heard. */
    suspend fun release(conversation: ConversationKey, scopes: Set<MuteScope>) {
        mutex.withLock { scopes.forEach { windows.remove(Key(it, conversation)) } }
    }

    private fun prune(now: Long) {
        windows.values.removeAll { !it.isOpen(now) }
    }

    private fun recordPost(now: Long, conversation: ConversationKey, sbnKey: String?) {
        prune(now)
        windows.filterKeys { it.conversation == conversation }.forEach { (key, window) ->
            windows[key] = window.copy(appRemovedAt = null, sbnKeys = window.sbnKeys + listOfNotNull(sbnKey))
        }
    }
}
