package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoNotDisturb
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/** The user-facing outcome a snooze action produces once a rule matches. */
enum class SnoozeOutcome {
    DELAY_EACH_ONE,
    BATCH_AT_TIME,
    BATCH_INTO_DIGEST,
    THROTTLE,
}

private data class SnoozeOutcomeInfo(
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    @StringRes val example: Int,
)

private fun SnoozeOutcome.info(): SnoozeOutcomeInfo = when (this) {
    SnoozeOutcome.DELAY_EACH_ONE -> SnoozeOutcomeInfo(
        icon = Icons.Default.Timer,
        title = R.string.snooze_outcome_delay_title,
        subtitle = R.string.snooze_outcome_delay_subtitle,
        example = R.string.snooze_outcome_delay_example,
    )
    SnoozeOutcome.BATCH_AT_TIME -> SnoozeOutcomeInfo(
        icon = Icons.Default.NightsStay,
        title = R.string.snooze_outcome_batch_title,
        subtitle = R.string.snooze_outcome_batch_subtitle,
        example = R.string.snooze_outcome_batch_example,
    )
    SnoozeOutcome.BATCH_INTO_DIGEST -> SnoozeOutcomeInfo(
        icon = Icons.Default.Inbox,
        title = R.string.snooze_outcome_digest_title,
        subtitle = R.string.snooze_outcome_digest_subtitle,
        example = R.string.snooze_outcome_digest_example,
    )
    SnoozeOutcome.THROTTLE -> SnoozeOutcomeInfo(
        icon = Icons.Default.DoNotDisturb,
        title = R.string.snooze_outcome_throttle_title,
        subtitle = R.string.snooze_outcome_throttle_subtitle,
        example = R.string.snooze_outcome_throttle_example,
    )
}

/**
 * Vertical list of selectable cards, one per [SnoozeOutcome]. Selecting a card reveals its
 * inline configuration, rendered by [config] for the currently selected outcome.
 *
 * @param selected Currently selected outcome
 * @param onOutcomeSelected Callback when the user picks a different card
 * @param config Inline configuration content for the selected outcome
 * @param modifier Modifier for the component
 * @param outcomes The cards to offer
 */
@Composable
fun SnoozeOutcomeSelector(
    selected: SnoozeOutcome,
    onOutcomeSelected: (SnoozeOutcome) -> Unit,
    modifier: Modifier = Modifier,
    outcomes: List<SnoozeOutcome> = SnoozeOutcome.entries,
    config: @Composable (SnoozeOutcome) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm),
    ) {
        outcomes.forEach { outcome ->
            val isSelected = outcome == selected
            val info = outcome.info()
            SnoozeOutcomeCard(
                icon = info.icon,
                title = stringResource(info.title),
                subtitle = stringResource(info.subtitle),
                example = stringResource(info.example),
                isSelected = isSelected,
                onClick = { onOutcomeSelected(outcome) },
                content = if (isSelected) {
                    { config(outcome) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun SnoozeOutcomeCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    example: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null,
) {
    val tokens = NotificappTheme.tokens
    val shape = RoundedCornerShape(tokens.radius.tile)
    val container = if (isSelected) tokens.colorScheme.primaryContainer else tokens.colors.tile
    val onContainer = if (isSelected) tokens.colorScheme.onPrimaryContainer else tokens.colors.textPrimary
    val onContainerMuted = if (isSelected) tokens.colorScheme.onPrimaryContainer else tokens.colors.textSecondary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(tokens.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainerMuted,
                )
                Text(
                    text = example,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = onContainerMuted,
                )
            }
            RadioButton(selected = isSelected, onClick = null)
        }

        if (content != null) {
            content()
        }
    }
}

@Composable
private fun SnoozeOutcomeSelectorPreviewContent(selected: SnoozeOutcome) {
    NotificappTheme {
        SnoozeOutcomeSelector(
            selected = selected,
            onOutcomeSelected = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        ) { Text("Inline configuration") } // i18n-ignore: preview sample
    }
}

@Preview(showBackground = true, name = "Snooze outcomes")
@Preview(showBackground = true, name = "Snooze outcomes - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SnoozeOutcomeSelectorPreview() = SnoozeOutcomeSelectorPreviewContent(SnoozeOutcome.BATCH_AT_TIME)
