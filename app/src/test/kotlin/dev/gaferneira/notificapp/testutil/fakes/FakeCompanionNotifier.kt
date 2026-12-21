package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotification
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.PostResult

class FakeCompanionNotifier(
    var result: PostResult = PostResult.POSTED,
) : CompanionNotifier {
    val postAttempts = mutableListOf<CompanionNotification>()
    val cancelledKeys = mutableListOf<String>()

    override fun post(companion: CompanionNotification): PostResult {
        postAttempts += companion
        return result
    }

    override fun cancel(originalKey: String) {
        cancelledKeys += originalKey
    }
}
