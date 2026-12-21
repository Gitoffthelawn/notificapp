package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionHandlerResolver
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTarget

class FakeQuickActionHandlerResolver : QuickActionHandlerResolver {
    val unhandledTargets = mutableSetOf<QuickActionTarget>()

    override fun canHandle(target: QuickActionTarget): Boolean = target !in unhandledTargets
}
