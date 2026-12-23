package dev.gaferneira.notificapp.features.ruletemplates.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplateItem
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesUiState
import kotlinx.collections.immutable.toImmutableList

@Composable
private fun ContentPreview(query: String = "", goal: TemplateGoal? = null, topic: String? = null, isEmpty: Boolean = false) {
    val inGoal = RuleTemplates.all.filter { goal == null || it.goal == goal }
    NotificappTheme {
        RuleTemplatesContent(
            uiState = RuleTemplatesUiState(
                query = query,
                selectedGoal = goal,
                topics = inGoal.map { it.category }.distinct().toImmutableList(),
                selectedTopic = topic,
                templates = inGoal
                    .filter { !isEmpty && (topic == null || it.category == topic) }
                    .mapIndexed { index, info -> RuleTemplateItem(info = info, matchCount = if (index == 0) 12 else null, isAdded = index == 1) }
                    .toImmutableList(),
            ),
            onEvent = {},
            navigateBack = {},
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun RuleTemplatesPreview() = ContentPreview()

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RuleTemplatesFilteredPreview() = ContentPreview(goal = TemplateGoal.TRACK, topic = "Finance")

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RuleTemplatesNoResultsPreview() = ContentPreview(query = "zzz", isEmpty = true)
