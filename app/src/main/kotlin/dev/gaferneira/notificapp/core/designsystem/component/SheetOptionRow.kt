package dev.gaferneira.notificapp.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

/**
 * A tappable option in a sheet: icon badge, title and optional supporting text.
 *
 * By default it is an action row (button, trailing chevron). Pass [selected] to make it one option
 * of a single-choice picker instead: it is announced as a radio button, shows a primary-tinted check
 * when selected and no chevron (the check's space is kept so titles stay aligned).
 */
@Composable
fun SheetOptionRow(
    icon: ImageVector,
    title: String,
    supportingText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    trailing: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
) {
    SheetOptionRow(
        leading = { IconBadge(icon = icon) },
        title = title,
        supportingText = supportingText,
        onClick = onClick,
        modifier = modifier,
        selected = selected,
        trailing = trailing,
        supportingContent = supportingContent,
    )
}

/** Same row with a custom [leading] visual (for example an app icon) in place of the icon badge. */
@Composable
fun SheetOptionRow(
    leading: @Composable () -> Unit,
    title: String,
    supportingText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    trailing: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .clip(RoundedCornerShape(tokens.radius.tile))
            .then(
                if (selected == null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                },
            )
            .padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
            ) {
                Text(
                    text = title,
                    modifier = if (trailing != null) Modifier.weight(1f) else Modifier,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                trailing?.invoke()
            }
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            supportingContent?.invoke()
        }
        SheetOptionIndicator(selected = selected)
    }
}

@Composable
private fun SheetOptionIndicator(modifier: Modifier = Modifier, selected: Boolean?) {
    val tokens = NotificappTheme.tokens
    when (selected) {
        null -> Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = modifier,
            tint = tokens.colors.textMuted,
        )
        true -> Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            modifier = modifier,
            tint = MaterialTheme.colorScheme.primary,
        )
        false -> Spacer(modifier = modifier.size(tokens.sizes.icon))
    }
}

@Composable
private fun SheetOptionRowPreviewContent() {
    NotificappTheme {
        SheetOptionRow(
            icon = Icons.Outlined.Edit,
            title = "Start from scratch",
            supportingText = "Pick the apps and conditions yourself",
            onClick = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.sm),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SheetOptionRowPreview() = SheetOptionRowPreviewContent()

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SheetOptionRowPreviewDark() = SheetOptionRowPreviewContent()
