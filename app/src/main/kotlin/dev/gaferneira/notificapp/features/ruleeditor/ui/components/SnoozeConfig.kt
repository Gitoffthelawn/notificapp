package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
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
import dev.gaferneira.notificapp.util.formatDurationMinutes

/**
 * Duration presets for quick snooze selection.
 */
private val SNOOZE_PRESETS = listOf(5, 10, 15, 30, 60)

/**
 * Minimum and maximum snooze duration in minutes.
 */
private const val MIN_SNOOZE_MINUTES = 1
private const val MAX_SNOOZE_MINUTES = 120

/**
 * Composable for selecting snooze duration with preset chips and a slider.
 * Provides the best UX for minute selection on mobile.
 *
 * @param selectedMinutes Currently selected duration in minutes
 * @param onDurationChange Callback when duration changes
 * @param modifier Modifier for the component
 */
@Composable
fun SnoozeDurationSelector(
    selectedMinutes: Int,
    onDurationChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isCustomSelected by remember { mutableStateOf(selectedMinutes !in SNOOZE_PRESETS) }
    val options = SNOOZE_PRESETS.map { ChipOption(it, formatDurationMinutes(it).asString()) }

    NotificappCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
            ChipSelector(
                label = stringResource(R.string.snooze_duration_title),
                options = options,
                selected = selectedMinutes,
                onSelect = {
                    isCustomSelected = false
                    onDurationChange(it)
                },
                custom = CustomChip(
                    label = stringResource(R.string.rule_editor_custom),
                    selected = isCustomSelected,
                    onClick = { isCustomSelected = true },
                ),
            )

            if (isCustomSelected) {
                CustomValueSlider(
                    hint = stringResource(R.string.snooze_drag_custom_time),
                    valueLabel = formatDurationMinutes(selectedMinutes).asString(),
                    value = selectedMinutes,
                    range = MIN_SNOOZE_MINUTES..MAX_SNOOZE_MINUTES,
                    minLabel = formatDurationMinutes(MIN_SNOOZE_MINUTES).asString(),
                    maxLabel = formatDurationMinutes(MAX_SNOOZE_MINUTES).asString(),
                    onValueChange = onDurationChange,
                )
            }
        }
    }
}

@Composable
private fun SnoozeDurationSelectorPreviewContent(selectedMinutes: Int) {
    NotificappTheme {
        SnoozeDurationSelector(
            selectedMinutes = selectedMinutes,
            onDurationChange = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true, name = "Preset")
@Preview(showBackground = true, name = "Preset - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SnoozeDurationSelectorPresetPreview() = SnoozeDurationSelectorPreviewContent(selectedMinutes = 15)

@Preview(showBackground = true, name = "Custom")
@Preview(showBackground = true, name = "Custom - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SnoozeDurationSelectorCustomPreview() = SnoozeDurationSelectorPreviewContent(selectedMinutes = 42)
