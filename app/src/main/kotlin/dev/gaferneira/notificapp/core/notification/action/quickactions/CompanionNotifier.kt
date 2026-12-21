package dev.gaferneira.notificapp.core.notification.action.quickactions

/** Posts and cancels companion notifications using the original system notification key. */
interface CompanionNotifier {
    fun post(companion: CompanionNotification): PostResult

    fun cancel(originalKey: String)
}

enum class PostResult {
    POSTED,
    BLOCKED,
}
