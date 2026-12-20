package dev.gaferneira.notificapp.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.features.inbox.ui.InboxEmptyPreview
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract
import dev.gaferneira.notificapp.features.ruledetails.ui.RuleDetailsScreenContent
import dev.gaferneira.notificapp.features.settings.ui.SettingsHubPreview
import kotlinx.collections.immutable.persistentListOf

// A few light-theme, whole-screen smoke shots, each also rendered in Spanish to catch truncated translations; components get the detailed coverage (see component/).
// Every shot must be independent of the date and time zone it is rendered in: fixtures use fixed
// timestamps and absolute times are rendered in UTC. Screens that show a relative time ("3 hours
// ago", e.g. notification detail) are left to their Compose UI tests and component shots.

private const val PIXEL_7 = "spec:width=411dp,height=914dp"
private const val FIXED_TIME = 1_767_225_600_000L // 2026-01-01T00:00:00Z

/** The Settings hub must show everything (About row included) on a Pixel 7 without scrolling. */
@PreviewTest
@Preview(name = "Pixel 7", showBackground = true, device = PIXEL_7)
@Preview(name = "Pixel 7 Spanish", locale = "es", showBackground = true, device = PIXEL_7)
@Composable
fun ShotSettingsHubFitsPixel7() = SettingsHubPreview()

@PreviewTest
@Preview(name = "Light", showBackground = true)
@Preview(name = "Spanish", locale = "es", showBackground = true)
@Composable
fun ShotRuleDetails() {
    val rule = Rule(
        id = "short",
        name = "Dismiss promotions",
        description = null,
        targetApps = persistentListOf(AppInfo("com.shop", "Shop")),
        conditions = persistentListOf(
            RuleCondition.ContentMatchCondition(
                id = "c1",
                condition = MatchingCondition.TEXT_CONTENT,
                operator = MatchingOperator.CONTAINS,
                values = listOf("sale"),
            ),
        ),
        actions = persistentListOf(RuleAction.createFlashAlert(id = "a1")),
        createdAt = FIXED_TIME,
        updatedAt = FIXED_TIME,
    )
    pinUtc()
    NotificappTheme {
        RuleDetailsScreenContent(uiState = RuleDetailsContract.UiState(rule = rule, isLoading = false), onEvent = {})
    }
}

@PreviewTest
@Preview(name = "Light", showBackground = true)
@Preview(name = "Spanish", locale = "es", showBackground = true)
@Composable
fun ShotInboxEmpty() = InboxEmptyPreview()

/** Renders absolute times in UTC so the reference image is the same in every time zone. */
private fun pinUtc() {
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
}
