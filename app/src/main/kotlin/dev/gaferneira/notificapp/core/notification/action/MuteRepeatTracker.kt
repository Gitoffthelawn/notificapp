package dev.gaferneira.notificapp.core.notification.action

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
data class ConversationKey(val packageName: String, val id: String? = null, val title: String? = null)

fun Notification.conversationKey(): ConversationKey {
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

/**
 * The open windows of "only repeats" mutes: a window is opened by the notification that alerted and has a
 * fixed length, so muted repeats do not extend it. In memory only: after a process restart the next message
 * may alert once more.
 */
@Singleton
class MuteRepeatTracker @Inject constructor(private val timeProvider: CurrentTimeProvider) {
    private data class Key(val scope: MuteScope, val conversation: ConversationKey)

    private data class Window(val openedAt: Long, val length: Long) {
        /** A clock set back counts as expired, so it can't keep a conversation silent. */
        fun isOpen(now: Long): Boolean = now - openedAt in 0 until length
    }

    private val windows = mutableMapOf<Key, Window>()
    private val mutex = Mutex()

    /**
     * Atomically opens a window for every scope in [lengths] (milliseconds) that has none of that length open
     * for [conversation]. Returns the scopes it opened; the others are repeats.
     */
    suspend fun claim(conversation: ConversationKey, lengths: Map<MuteScope, Long>): Set<MuteScope> = mutex.withLock {
        val now = timeProvider.nowEpochMillis()
        windows.values.removeAll { !it.isOpen(now) }
        lengths.filter { (scope, length) ->
            val key = Key(scope, conversation)
            val isFirst = windows[key]?.length != length
            if (isFirst) windows[key] = Window(now, length)
            isFirst
        }.keys
    }

    /** Closes the windows [claim] just opened, for a notification that was muted and so never heard. */
    suspend fun release(conversation: ConversationKey, scopes: Set<MuteScope>) {
        mutex.withLock { scopes.forEach { windows.remove(Key(it, conversation)) } }
    }
}
