package dev.gaferneira.notificapp.features.opennotification.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

@Composable
internal fun OpenNotificationUnlockScreen(
    modifier: Modifier = Modifier,
    appName: String,
    onUnlock: () -> Unit,
    onDecline: () -> Unit,
) {
    val spacing = NotificappTheme.tokens.spacing
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        ) {
            Text(
                text = stringResource(R.string.open_notification_unlock_title, appName),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onUnlock) {
                Text(stringResource(R.string.open_notification_unlock))
            }
            TextButton(onClick = onDecline) {
                Text(stringResource(R.string.open_notification_not_now))
            }
        }
    }
}

@Preview
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OpenNotificationUnlockPreview() {
    NotificappTheme {
        OpenNotificationUnlockScreen(appName = "Authenticator", onUnlock = {}, onDecline = {})
    }
}
