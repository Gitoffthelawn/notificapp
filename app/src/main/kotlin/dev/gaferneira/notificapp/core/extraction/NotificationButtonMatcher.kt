package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.NotificationButton
import dev.gaferneira.notificapp.domain.model.TapActionTarget

object NotificationButtonMatcher {

    /**
     * Returns the zero-based index of the first matching button, or null.
     * [buttons] must already exclude text-input and contextual buttons.
     */
    fun match(buttons: List<NotificationButton>, target: TapActionTarget): Int? = when (target) {
        is TapActionTarget.Label -> matchLabel(buttons, target)
        is TapActionTarget.Type -> buttons.indexOfFirst { it.semanticType == target.type }
            .takeIf { it >= 0 }
            ?: target.fallback?.let { matchLabel(buttons, it) }
        is TapActionTarget.Position ->
            target.index
                .takeIf { it in TapActionTarget.Position.MIN..TapActionTarget.Position.MAX && it <= buttons.size }
                ?.minus(1)
    }

    private fun matchLabel(buttons: List<NotificationButton>, target: TapActionTarget.Label): Int? = buttons.indexOfFirst { button ->
        target.values.any { TextMatcher.matches(button.label, it, target.operator, target.ignoreCase) == true }
    }.takeIf { it >= 0 }
}
