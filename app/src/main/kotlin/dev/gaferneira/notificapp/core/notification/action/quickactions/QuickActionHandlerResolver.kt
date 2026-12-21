package dev.gaferneira.notificapp.core.notification.action.quickactions

/** Checks for an available target handler. Copy and Details are handled by Notificapp. */
interface QuickActionHandlerResolver {
    fun canHandle(target: QuickActionTarget): Boolean
}
