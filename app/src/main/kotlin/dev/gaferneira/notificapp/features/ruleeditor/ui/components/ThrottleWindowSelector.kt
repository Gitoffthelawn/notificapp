package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.ChipOption
import dev.gaferneira.notificapp.core.designsystem.component.ChipSelector
import dev.gaferneira.notificapp.core.designsystem.component.CustomChip
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.MAX_SNOOZE_THROTTLE_WINDOW_MINUTES
import dev.gaferneira.notificapp.domain.model.MIN_SNOOZE_THROTTLE_WINDOW_MINUTES
import dev.gaferneira.notificapp.util.formatDurationMinutes

/**
 * Window presets for quick throttle selection: 5m / 10m / 30m / 1h.
 */
private val THROTTLE_WINDOW_PRESETS = listOf(5, 10, 30, 60)

/**
 * Composable for selecting the throttle rate-limit window with preset chips and a slider,
 * modeled on [SnoozeDurationSelector].
 *
 * @param selectedMinutes Currently selected window in minutes
 * @param onWindowChange Callback when the window changes
 * @param modifier Modifier for the component
 * @param titleRes Heading; the "only repeats" mute uses the same presets and range under its own
 */
@Composable
fun ThrottleWindowSelector(
    selectedMinutes: Int,
    onWindowChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    @StringRes titleRes: Int = R.string.snooze_throttle_window_title,
) {
    var isCustomSelected by remember { mutableStateOf(selectedMinutes !in THROTTLE_WINDOW_PRESETS) }
    val options = THROTTLE_WINDOW_PRESETS.map { ChipOption(it, formatDurationMinutes(it).asString()) }

    NotificappCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
            ChipSelector(
                label = stringResource(titleRes),
                options = options,
                selected = selectedMinutes,
                onSelect = {
                    isCustomSelected = false
                    onWindowChange(it)
                },
                custom = CustomChip(
                    label = stringResource(R.string.rule_editor_custom),
                    selected = isCustomSelected,
                    onClick = { isCustomSelected = true },
                ),
            )

            if (isCustomSelected) {
                CustomValueSlider(
                    hint = stringResource(R.string.snooze_drag_custom_window),
                    valueLabel = formatDurationMinutes(selectedMinutes).asString(),
                    value = selectedMinutes,
                    range = MIN_SNOOZE_THROTTLE_WINDOW_MINUTES..MAX_SNOOZE_THROTTLE_WINDOW_MINUTES,
                    minLabel = formatDurationMinutes(MIN_SNOOZE_THROTTLE_WINDOW_MINUTES).asString(),
                    maxLabel = formatDurationMinutes(MAX_SNOOZE_THROTTLE_WINDOW_MINUTES).asString(),
                    onValueChange = onWindowChange,
                )
            }
        }
    }
}

@Composable
private fun ThrottleWindowSelectorPreviewContent(selectedMinutes: Int) {
    NotificappTheme {
        ThrottleWindowSelector(
            selectedMinutes = selectedMinutes,
            onWindowChange = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true, name = "Preset")
@Preview(showBackground = true, name = "Preset - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ThrottleWindowSelectorPresetPreview() = ThrottleWindowSelectorPreviewContent(selectedMinutes = 10)

@Preview(showBackground = true, name = "Custom")
@Preview(showBackground = true, name = "Custom - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ThrottleWindowSelectorCustomPreview() = ThrottleWindowSelectorPreviewContent(selectedMinutes = 45)
