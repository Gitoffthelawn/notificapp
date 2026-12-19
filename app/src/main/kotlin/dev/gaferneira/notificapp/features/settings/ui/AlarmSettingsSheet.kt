package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.StatusToggleRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/**
 * Global settings of the Alarm action. Changes apply immediately; the sheet stays open so the user
 * sees the new state, and future alarm defaults have a home here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlarmSettingsSheet(
    volumeButtonsEnabled: Boolean,
    onVolumeButtonsChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(SettingsTestTags.ALARMS_SHEET),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.colors.card,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = tokens.spacing.lg)
                .padding(bottom = tokens.spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.settings_alarms_title),
                style = MaterialTheme.typography.titleLarge,
                color = tokens.colors.textPrimary,
                modifier = Modifier
                    .padding(vertical = tokens.spacing.sm)
                    .semantics { heading() },
            )
            StatusToggleRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = stringResource(R.string.settings_alarm_volume_buttons_title),
                subtitle = stringResource(R.string.settings_alarm_volume_buttons_description),
                checked = volumeButtonsEnabled,
                onCheckedChange = onVolumeButtonsChanged,
                modifier = Modifier.testTag(SettingsTestTags.ALARM_VOLUME_SWITCH),
            )
        }
    }
}
