package dev.gaferneira.notificapp.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/**
 * Body of a modal bottom sheet: a [title] (heading semantics) with an optional [subtitle], a
 * scrollable [content] slot and sticky [secondaryAction] / [primaryAction] buttons that stay
 * reachable while the content scrolls or the keyboard is open. Place it inside a `ModalBottomSheet`;
 * it lifts itself above the navigation bar and the keyboard, so the scroll viewport shrinks with
 * the keyboard and a focused field scrolls into view.
 */
@Composable
fun SheetScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    primaryAction: SheetAction? = null,
    secondaryAction: SheetAction? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = tokens.spacing.xl, end = tokens.spacing.xl, top = tokens.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(tokens.spacing.lg),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textSecondary,
                    )
                }
            }
            content()
        }
        if (footer != null) {
            Column(modifier = Modifier.padding(horizontal = tokens.spacing.xl).padding(top = tokens.spacing.sm)) {
                footer()
            }
        }
        if (primaryAction != null || secondaryAction != null) {
            SheetActionRow(primaryAction = primaryAction, secondaryAction = secondaryAction)
        }
    }
}

@Composable
private fun SheetActionRow(primaryAction: SheetAction?, secondaryAction: SheetAction?) {
    val tokens = NotificappTheme.tokens
    val shape = RoundedCornerShape(tokens.radius.tile)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.spacing.xl, vertical = tokens.spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        if (secondaryAction != null) {
            OutlinedButton(
                onClick = secondaryAction.onClick,
                enabled = secondaryAction.enabled,
                shape = shape,
                modifier = secondaryAction.modifier
                    .weight(1f)
                    .heightIn(min = tokens.sizes.minTouchTarget),
            ) {
                Text(secondaryAction.label)
            }
        }
        if (primaryAction != null) {
            Button(
                onClick = primaryAction.onClick,
                enabled = primaryAction.enabled,
                shape = shape,
                modifier = primaryAction.modifier
                    .weight(1f)
                    .heightIn(min = tokens.sizes.minTouchTarget),
            ) {
                Text(primaryAction.label)
            }
        }
    }
}

@Composable
private fun SheetScaffoldPreviewContent() {
    NotificappTheme {
        SheetScaffold(
            title = "Flash alert",
            subtitle = "Blink the camera light when the rule matches.",
            primaryAction = SheetAction(label = "Add", onClick = {}),
            secondaryAction = SheetAction(label = "Cancel", onClick = {}),
        ) {
            Text("Sheet content", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SheetScaffoldPreview() = SheetScaffoldPreviewContent()

@Preview(showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SheetScaffoldPreviewDark() = SheetScaffoldPreviewContent()
