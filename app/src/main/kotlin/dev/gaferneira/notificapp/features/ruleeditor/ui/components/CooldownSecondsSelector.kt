package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.ChipOption
import dev.gaferneira.notificapp.core.designsystem.component.ChipSelector
import dev.gaferneira.notificapp.core.designsystem.component.CustomChip
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.util.formatDurationSeconds

/**
 * Cooldown presets: 30s / 1m / 5m / 15m - a chatty source app re-matching a rule within this
 * window has its disruptive action (Alarm/Flash Alert) suppressed instead of re-firing.
 */
private val COOLDOWN_SECONDS_PRESETS = listOf(30, 60, 300, 900)

/**
 * The slider's practical upper bound for usability. The domain-level clamp
 * (`MAX_ALARM_COOLDOWN_SECONDS`/`MAX_FLASH_COOLDOWN_SECONDS`, 24h) is a defense-in-depth ceiling
 * against a malformed or imported config, not a UI target - a cooldown longer than an hour is a
 * rare enough case that it doesn't need dedicated slider real estate.
 */
private const val MAX_SLIDER_COOLDOWN_SECONDS = 1800

/**
 * Composable for enabling and selecting a per-action cooldown window, modeled on
 * [ThrottleWindowSelector]. Unlike the throttle window (always active, minute-scoped), cooldown
 * defaults to disabled (`0` = off) so most Alarm/Flash Alert actions are unaffected, and is
 * seconds-scoped to fit tighter safety windows.
 *
 * @param selectedSeconds Currently selected cooldown in seconds; `0` means disabled
 * @param onSecondsChange Callback when the cooldown changes (0 to disable)
 * @param modifier Modifier for the component
 */
@Composable
fun CooldownSecondsSelector(
    selectedSeconds: Int,
    onSecondsChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = selectedSeconds > 0
    var isCustomSelected by remember(enabled) {
        mutableStateOf(enabled && selectedSeconds !in COOLDOWN_SECONDS_PRESETS)
    }
    val options = COOLDOWN_SECONDS_PRESETS.map { ChipOption(it, formatDurationSeconds(it).asString()) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md),
    ) {
        CooldownHeader(
            enabled = enabled,
            onEnabledChange = { checked ->
                onSecondsChange(if (checked) COOLDOWN_SECONDS_PRESETS.first() else 0)
            },
        )

        if (enabled) {
            ChipSelector(
                label = stringResource(R.string.cooldown_window_label),
                options = options,
                selected = selectedSeconds,
                onSelect = {
                    isCustomSelected = false
                    onSecondsChange(it)
                },
                custom = CustomChip(
                    label = stringResource(R.string.rule_editor_custom),
                    selected = isCustomSelected,
                    onClick = { isCustomSelected = true },
                ),
            )

            if (isCustomSelected) {
                CustomValueSlider(
                    hint = stringResource(R.string.cooldown_drag_custom),
                    valueLabel = formatDurationSeconds(selectedSeconds).asString(),
                    value = selectedSeconds,
                    range = COOLDOWN_SECONDS_PRESETS.first()..MAX_SLIDER_COOLDOWN_SECONDS,
                    minLabel = formatDurationSeconds(COOLDOWN_SECONDS_PRESETS.first()).asString(),
                    maxLabel = formatDurationSeconds(MAX_SLIDER_COOLDOWN_SECONDS).asString(),
                    onValueChange = onSecondsChange,
                )
            }
        }
    }
}

@Composable
private fun CooldownHeader(enabled: Boolean, onEnabledChange: (Boolean) -> Unit) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onEnabledChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.cooldown_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.cooldown_description),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun CooldownSecondsSelectorPreviewContent(selectedSeconds: Int) {
    NotificappTheme {
        CooldownSecondsSelector(
            selectedSeconds = selectedSeconds,
            onSecondsChange = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true, name = "Disabled")
@Preview(showBackground = true, name = "Disabled - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CooldownSecondsSelectorDisabledPreview() = CooldownSecondsSelectorPreviewContent(selectedSeconds = 0)

@Preview(showBackground = true, name = "Preset selected")
@Composable
private fun CooldownSecondsSelectorPresetPreview() = CooldownSecondsSelectorPreviewContent(selectedSeconds = 60)

@Preview(showBackground = true, name = "Custom value Light")
@Preview(showBackground = true, name = "Custom value Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CooldownSecondsSelectorCustomPreview() = CooldownSecondsSelectorPreviewContent(selectedSeconds = 450)
