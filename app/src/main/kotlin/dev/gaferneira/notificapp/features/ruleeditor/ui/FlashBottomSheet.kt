package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.DEFAULT_FLASH_COOLDOWN_SECONDS
import dev.gaferneira.notificapp.domain.model.DEFAULT_FLASH_COUNT
import dev.gaferneira.notificapp.domain.model.DEFAULT_FLASH_DURATION_MS
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getFlashCooldownSeconds
import dev.gaferneira.notificapp.domain.model.getFlashCount
import dev.gaferneira.notificapp.domain.model.getFlashDurationMs
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.FlashOptionsSelector
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import java.util.UUID

/**
 * Type-scoped sheet for the Flash alert action. Owns its own flash-count/duration state; on confirm
 * it builds a `FLASH_ALERT` [RuleAction] and hands it back.
 *
 * @param initial The action being edited, or null when adding a new one
 */
@Composable
fun FlashBottomSheet(
    initial: RuleAction?,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var flashCount by rememberSaveable { mutableIntStateOf(initial?.getFlashCount() ?: DEFAULT_FLASH_COUNT) }
    var flashDurationMs by rememberSaveable {
        mutableLongStateOf(initial?.getFlashDurationMs() ?: DEFAULT_FLASH_DURATION_MS)
    }
    var cooldownSeconds by rememberSaveable {
        mutableIntStateOf(initial?.getFlashCooldownSeconds() ?: DEFAULT_FLASH_COOLDOWN_SECONDS)
    }

    ActionConfigSheet(
        title = stringResource(R.string.action_type_flash_label),
        description = stringResource(ActionType.FLASH_ALERT.ui().descriptionRes),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = {
            onSave(
                RuleAction.createFlashAlert(
                    id = initial?.id ?: UUID.randomUUID().toString(),
                    flashCount = flashCount,
                    flashDurationMs = flashDurationMs,
                    isEnabled = initial?.isEnabled ?: true,
                    cooldownSeconds = cooldownSeconds,
                ),
            )
        },
        onDismiss = onDismiss,
    ) {
        FlashOptionsSelector(
            flashCount = flashCount,
            flashDurationMs = flashDurationMs,
            cooldownSeconds = cooldownSeconds,
            onFlashCountChange = { flashCount = it },
            onFlashDurationChange = { flashDurationMs = it },
            onCooldownSecondsChange = { cooldownSeconds = it },
        )
        HowItWorksSection(
            paragraphs = listOf(
                stringResource(R.string.flash_help_skipped),
                stringResource(R.string.action_help_check_history),
            ),
        )
    }
}
