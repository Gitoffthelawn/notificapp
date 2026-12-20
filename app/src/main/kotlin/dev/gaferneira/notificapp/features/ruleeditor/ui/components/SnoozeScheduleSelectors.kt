package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.component.SegmentedTabs
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.features.ruleeditor.domain.fullLabel
import dev.gaferneira.notificapp.features.ruleeditor.domain.shortLabel
import dev.gaferneira.notificapp.util.formatDurationMinutes
import java.time.DayOfWeek

private val INTERVAL_PRESETS = listOf(30, 60, 120)
private const val DEFAULT_INTERVAL_MINUTES = 60
private const val DEFAULT_WINDOW_END_HOUR = 18
private const val DEFAULT_START_HOUR = 9

enum class WeekdayMode {
    EVERYDAY,
    WORKDAYS,
    CUSTOM,
}

val WORKDAYS = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

/** Times a user is editing for batch-at-time snooze: one or more delivery times per day. */
data class BatchAtTimeConfig(
    val times: List<Pair<Int, Int>> = listOf(DEFAULT_START_HOUR to 0),
    val weekdays: Set<DayOfWeek> = emptySet(),
    val weekdayMode: WeekdayMode = WeekdayMode.EVERYDAY,
)

/** Default configuration a new "Batch at time" snooze action starts from. */
fun defaultBatchAtTimeConfig(): BatchAtTimeConfig = BatchAtTimeConfig(
    times = listOf(DEFAULT_START_HOUR to 0),
)

/**
 * Composable for configuring a batch-at-time snooze: one or more specific times per day,
 * repeating on the configured weekdays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchAtTimeSelector(
    config: BatchAtTimeConfig,
    onConfigChange: (BatchAtTimeConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    NotificappCard(modifier = modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.snooze_delivery_times))
        Spacer(modifier = Modifier.height(spacing.sm))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            config.times.forEachIndexed { index, (hour, minute) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimePickerButton(
                        hour = hour,
                        minute = minute,
                        onTimePicked = { newHour, newMinute ->
                            val updatedTimes = config.times.toMutableList()
                            updatedTimes[index] = newHour to newMinute
                            onConfigChange(config.copy(times = updatedTimes))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (config.times.size > 1) {
                        OutlinedButton(
                            onClick = {
                                val updatedTimes = config.times.toMutableList()
                                updatedTimes.removeAt(index)
                                onConfigChange(config.copy(times = updatedTimes))
                            },
                        ) {
                            Text(stringResource(R.string.snooze_remove_time))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.md))
        OutlinedButton(
            onClick = {
                val newTime = DEFAULT_START_HOUR to 0
                onConfigChange(config.copy(times = config.times + newTime))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.snooze_add_time))
        }

        Spacer(modifier = Modifier.height(spacing.lg))

        WeekdaySelector(
            weekdayMode = config.weekdayMode,
            selectedDays = config.weekdays,
            onSelectionChange = { mode, weekdays -> onConfigChange(config.copy(weekdayMode = mode, weekdays = weekdays)) },
        )
    }
}

/** The recurring-digest configuration a user is editing: a start time, cadence, window end, and optional weekday filter. */
data class DigestScheduleConfig(
    val startHour: Int,
    val startMinute: Int,
    val intervalMinutes: Int,
    val windowEndHour: Int,
    val windowEndMinute: Int,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val weekdayMode: WeekdayMode = WeekdayMode.EVERYDAY,
)

/** Default configuration a new "Batch into a digest" snooze action starts from. */
fun defaultDigestScheduleConfig(): DigestScheduleConfig = DigestScheduleConfig(
    startHour = DEFAULT_START_HOUR,
    startMinute = 0,
    intervalMinutes = DEFAULT_INTERVAL_MINUTES,
    windowEndHour = DEFAULT_WINDOW_END_HOUR,
    windowEndMinute = 0,
)

/** Whether the configured window end is strictly after the start time. */
fun isDigestScheduleConfigValid(config: DigestScheduleConfig): Boolean {
    val startMinutes = config.startHour * 60 + config.startMinute
    val endMinutes = config.windowEndHour * 60 + config.windowEndMinute
    return endMinutes > startMinutes
}

/**
 * Composable for configuring a repeating scheduled snooze: a start time, a repeat interval, and
 * a window end time bounding the last delivery.
 *
 * @param config Current schedule configuration
 * @param onConfigChange Callback when any part of the configuration changes
 * @param modifier Modifier for the component
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigestScheduleSelector(
    config: DigestScheduleConfig,
    onConfigChange: (DigestScheduleConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    NotificappCard(modifier = modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.snooze_start_delivering))
        Spacer(modifier = Modifier.height(spacing.sm))
        TimePickerButton(
            hour = config.startHour,
            minute = config.startMinute,
            onTimePicked = { hour, minute -> onConfigChange(config.copy(startHour = hour, startMinute = minute)) },
        )

        Spacer(modifier = Modifier.height(spacing.lg))

        Text(
            text = stringResource(R.string.snooze_every),
            style = MaterialTheme.typography.bodySmall,
            color = NotificappTheme.tokens.colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            INTERVAL_PRESETS.forEach { preset ->
                QuickFilterChip(
                    label = formatDurationMinutes(preset).asString(),
                    selected = config.intervalMinutes == preset,
                    onClick = { onConfigChange(config.copy(intervalMinutes = preset)) },
                    role = Role.RadioButton,
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.lg))

        SectionLabel(stringResource(R.string.snooze_until))
        Spacer(modifier = Modifier.height(spacing.sm))
        TimePickerButton(
            hour = config.windowEndHour,
            minute = config.windowEndMinute,
            onTimePicked = { hour, minute ->
                onConfigChange(config.copy(windowEndHour = hour, windowEndMinute = minute))
            },
        )

        if (!isDigestScheduleConfigValid(config)) {
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = stringResource(R.string.snooze_end_before_start_error),
                style = MaterialTheme.typography.bodySmall,
                color = NotificappTheme.tokens.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(spacing.lg))

        WeekdaySelector(
            weekdayMode = config.weekdayMode,
            selectedDays = config.weekdays,
            onSelectionChange = { mode, weekdays -> onConfigChange(config.copy(weekdayMode = mode, weekdays = weekdays)) },
        )
    }
}

/**
 * Composable for selecting which days of the week a digest schedule applies to.
 * Shows presets (Everyday, Workdays) and a Custom option with individual day selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekdaySelector(
    weekdayMode: WeekdayMode,
    selectedDays: Set<DayOfWeek>,
    onSelectionChange: (mode: WeekdayMode, days: Set<DayOfWeek>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    Column(modifier = modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.snooze_days))
        Spacer(modifier = Modifier.height(spacing.sm))

        SegmentedTabs(
            labels = listOf(
                stringResource(R.string.snooze_days_everyday),
                stringResource(R.string.snooze_days_workdays),
                stringResource(R.string.rule_editor_custom),
            ),
            selectedIndex = weekdayMode.ordinal,
            onSelect = { index ->
                when (WeekdayMode.entries[index]) {
                    WeekdayMode.EVERYDAY -> onSelectionChange(WeekdayMode.EVERYDAY, emptySet())
                    WeekdayMode.WORKDAYS -> onSelectionChange(WeekdayMode.WORKDAYS, WORKDAYS)
                    WeekdayMode.CUSTOM -> onSelectionChange(WeekdayMode.CUSTOM, WORKDAYS)
                }
            },
        )

        if (weekdayMode == WeekdayMode.CUSTOM) {
            Spacer(modifier = Modifier.height(spacing.md))
            Text(
                text = stringResource(R.string.snooze_select_days),
                style = MaterialTheme.typography.labelSmall,
                color = NotificappTheme.tokens.colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                val locale = LocalConfiguration.current.locales[0]
                DayOfWeek.entries.forEach { day ->
                    val fullName = day.fullLabel(locale)
                    QuickFilterChip(
                        label = day.shortLabel(locale),
                        selected = day in selectedDays,
                        onClick = {
                            val updated = selectedDays.toMutableSet()
                            if (day in updated) {
                                updated.remove(day)
                            } else {
                                updated.add(day)
                            }
                            onSelectionChange(WeekdayMode.CUSTOM, updated)
                        },
                        modifier = Modifier.semantics { contentDescription = fullName },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = NotificappTheme.tokens.colors.textPrimary,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerButton(
    hour: Int,
    minute: Int,
    onTimePicked: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { showDialog = true },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NotificappTheme.tokens.radius.tile),
    ) {
        Text("%02d:%02d".format(hour, minute))
    }

    if (showDialog) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimePicked(state.hour, state.minute)
                        showDialog = false
                    },
                ) { Text(stringResource(R.string.rule_editor_action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.rule_editor_action_cancel)) }
            },
            text = { Box(modifier = Modifier.verticalScroll(rememberScrollState())) { TimePicker(state = state) } },
        )
    }
}
