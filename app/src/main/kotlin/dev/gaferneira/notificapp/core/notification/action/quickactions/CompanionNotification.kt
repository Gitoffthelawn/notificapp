package dev.gaferneira.notificapp.core.notification.action.quickactions

import dev.gaferneira.notificapp.domain.model.QuickActionKind

data class CompanionNotification(
    val originalKey: String,
    val notificationId: String?,
    val title: String,
    val text: String,
    val bodyTap: CompanionBodyTap,
    val buttons: List<CompanionButton>,
)

data class CompanionButton(
    val label: String?,
    val kind: QuickActionKind,
    val target: QuickActionTarget,
)

sealed interface CompanionBodyTap {
    data class Original(
        val contentIntent: OriginalContentIntent?,
    ) : CompanionBodyTap {
        val hasContentIntent: Boolean get() = contentIntent != null
    }

    data object Details : CompanionBodyTap
}

/** Opaque handle to the original notification's tap target, interpreted by the platform notifier. */
interface OriginalContentIntent
