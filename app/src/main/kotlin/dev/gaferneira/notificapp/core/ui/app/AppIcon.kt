package dev.gaferneira.notificapp.core.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.coil.AppIconData

/**
 * Shows the real launcher icon of [packageName]. When the package is not installed (or its icon
 * cannot be loaded) it falls back to a circular letter avatar built from [appName], or a bell icon
 * when [appName] is blank. The icon is decoded off the main thread; its space stays empty until then.
 *
 * Decorative: the app name is expected to be rendered next to it, so it is hidden from semantics.
 */
@Composable
fun AppIcon(packageName: String, appName: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val painter = rememberAsyncImagePainter(model = remember(packageName) { AppIconData(packageName) })

    // Previews have no installed apps to load an icon from.
    if (painter.state !is AsyncImagePainter.State.Error && !LocalInspectionMode.current) {
        Image(
            painter = painter,
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clearAndSetSemantics {},
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (appName.isBlank()) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Text(
                    text = appName.firstCodePointString().uppercase(Locale.current.platformLocale),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** First user-perceived char by code point, so emoji/surrogate pairs are not split. */
private fun String.firstCodePointString(): String = if (isEmpty()) "" else substring(0, offsetByCodePoints(0, 1))

@Preview(showBackground = true)
@Composable
private fun AppIconPreview() {
    NotificappTheme {
        Box {
            AppIcon(packageName = "com.example.missing", appName = "Bank")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AppIconBlankPreview() {
    NotificappTheme(darkTheme = true) {
        Box {
            AppIcon(packageName = "com.example.missing", appName = "")
        }
    }
}
