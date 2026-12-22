package dev.gaferneira.notificapp.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme

@Composable
fun HowItWorksSection(
    modifier: Modifier = Modifier,
    paragraphs: List<String>,
    initiallyExpanded: Boolean = false,
) {
    val tokens = NotificappTheme.tokens
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(modifier = modifier) {
        ExpandableHeader(
            title = stringResource(R.string.how_it_works_title),
            expanded = expanded,
            actionLabel = stringResource(
                if (expanded) R.string.how_it_works_collapse_cd else R.string.how_it_works_expand_cd,
            ),
            onClick = { expanded = !expanded },
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
            ) {
                paragraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Preview(name = "Collapsed", showBackground = true)
@Composable
private fun HowItWorksCollapsedPreview() = HowItWorksPreviewContent(initiallyExpanded = false)

@Preview(name = "Expanded", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HowItWorksExpandedPreview() = HowItWorksPreviewContent(initiallyExpanded = true)

@Composable
private fun HowItWorksPreviewContent(initiallyExpanded: Boolean) {
    NotificappTheme {
        HowItWorksSection(
            paragraphs = listOf(
                "Notificapp checks incoming notifications against your rule.",
                "When a notification matches, Notificapp runs the actions you choose.",
            ),
            initiallyExpanded = initiallyExpanded,
        )
    }
}
