package dev.gaferneira.notificapp.features.onboarding.ui

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BrandHeroContainer
import dev.gaferneira.notificapp.core.designsystem.component.ChipOption
import dev.gaferneira.notificapp.core.designsystem.component.ChipSelector
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappStyles
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.features.onboarding.contract.OnboardingContract
import dev.gaferneira.notificapp.features.onboarding.contract.OnboardingContract.UiEvent

/**
 * Permission Explanation screen - Second step of onboarding.
 * Explains why notification access is needed, reassures about privacy, and provides the grant button.
 */
@Composable
internal fun PermissionExplanationContent(
    showPermissionDeniedHint: Boolean,
    retentionPeriod: RetentionPeriod,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    // BoxWithConstraints exposes the viewport height so the scrollable Column below can be given
    // `heightIn(min = viewport height)`: the CTA stays at the bottom when the content fits, and
    // the screen scrolls (instead of clipping) on small screens or at large font scales.
    BoxWithConstraints(modifier = modifier) {
        val minHeight = this.maxHeight
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = minHeight)
                .padding(horizontal = tokens.spacing.gutter, vertical = tokens.spacing.sm),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap)) {
                PermissionExplanationHeader(onBackClicked = { onEvent(UiEvent.OnBackClicked) })
                PermissionHero()
                PermissionStatusCard(onClick = { onEvent(UiEvent.OnGrantAccessClicked) })
                PermissionDetails()
                RetentionChoice(
                    selected = retentionPeriod,
                    onSelect = { onEvent(UiEvent.OnRetentionSelected(it)) },
                )
                PermissionPrivacyNote()
            }

            PermissionExplanationFooter(
                showPermissionDeniedHint = showPermissionDeniedHint,
                onGrantAccessClicked = { onEvent(UiEvent.OnGrantAccessClicked) },
                modifier = Modifier.padding(top = tokens.spacing.sectionGap),
            )
        }
    }
}

/** Optional denied hint, the Grant Access CTA, and the privacy line and link. */
@Composable
private fun PermissionExplanationFooter(
    showPermissionDeniedHint: Boolean,
    onGrantAccessClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        if (showPermissionDeniedHint) {
            PermissionDeniedHint()
        }
        Button(onClick = onGrantAccessClicked, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(R.string.onboarding_permission_grant_access))
        }
        ProcessedLocallyLine()
        PrivacyPolicyLink()
    }
}

/** Back button and screen title over the step's progress dots. */
@Composable
private fun PermissionExplanationHeader(onBackClicked: () -> Unit) {
    val tokens = NotificappTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClicked) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.onboarding_permission_back_cd),
                )
            }
            Text(
                text = stringResource(R.string.onboarding_permission_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                textAlign = TextAlign.Center,
            )
            // Empty space to balance the back button
            Spacer(modifier = Modifier.size(tokens.sizes.minTouchTarget))
        }
        StepProgressIndicator(currentStep = 1, totalSteps = OnboardingContract.TOTAL_SETUP_STEPS)
    }
}

/** The step's headline on the brand hero. */
@Composable
private fun PermissionHero() {
    val tokens = NotificappTheme.tokens
    BrandHeroContainer {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            Text(
                text = stringResource(R.string.onboarding_permission_headline),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.onboarding_permission_toggle_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.onBrandSecondary,
            )
        }
    }
}

/**
 * The notification access status.
 *
 * The actual toggle lives in system settings, not in this app - rendering a fake `Switch`-shaped
 * control here would look interactive but do nothing, which teaches distrust right before the
 * highest-friction step of onboarding. Instead the whole card is a real button that opens those
 * settings (same action as "Grant access", via [onClick]), so the settings-gear status pill is
 * not a dead affordance.
 */
@Composable
private fun PermissionStatusCard(onClick: () -> Unit) {
    val tokens = NotificappTheme.tokens
    NotificappCard(
        modifier = Modifier
            .clip(RoundedCornerShape(tokens.radius.card))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.onboarding_permission_status_click_label),
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            IconBadge(icon = Icons.Default.Notifications)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_permission_toggle_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                )
                StatusPill(
                    icon = Icons.Default.Settings,
                    text = stringResource(R.string.onboarding_permission_toggle_status),
                )
            }
        }
    }
}

/** The three "why we need this" rows on the Permission Explanation step. */
@Composable
private fun PermissionDetails() {
    val tokens = NotificappTheme.tokens
    NotificappCard {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.lg)) {
            PermissionDetailItem(
                icon = Icons.Default.Notifications,
                title = stringResource(R.string.onboarding_permission_detail_1_title),
                description = stringResource(R.string.onboarding_permission_detail_1_description),
            )
            PermissionDetailItem(
                icon = Icons.Default.Settings,
                title = stringResource(R.string.onboarding_permission_detail_2_title),
                description = stringResource(R.string.onboarding_permission_detail_2_description),
            )
            PermissionDetailItem(
                icon = Icons.Default.Lock,
                title = stringResource(R.string.onboarding_permission_detail_3_title),
                description = stringResource(R.string.onboarding_permission_detail_3_description),
            )
        }
    }
}

/** Individual permission detail item. */
@Composable
private fun PermissionDetailItem(
    icon: ImageVector,
    title: String,
    description: String,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        IconBadge(icon = icon, style = NotificappStyles.iconBadgeSubtleStyle)
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

/** How long notifications are kept: preselected to the recommended 90 days, changeable later in Settings. */
@Composable
private fun RetentionChoice(
    selected: RetentionPeriod,
    onSelect: (RetentionPeriod) -> Unit,
) {
    val options = listOf(
        ChipOption(RetentionPeriod.DAYS_30, stringResource(R.string.onboarding_retention_30_days)),
        ChipOption(RetentionPeriod.DAYS_90, stringResource(R.string.onboarding_retention_90_days)),
        ChipOption(RetentionPeriod.DAYS_365, stringResource(R.string.onboarding_retention_1_year)),
        ChipOption(RetentionPeriod.NEVER, stringResource(R.string.onboarding_retention_never)),
    )
    ChipSelector(
        label = stringResource(R.string.onboarding_retention_title),
        options = options,
        selected = selected,
        onSelect = onSelect,
        supportingText = stringResource(R.string.onboarding_retention_description),
    )
}

/** What is stored, and that nothing leaves the device unless the user sets up a webhook. */
@Composable
private fun PermissionPrivacyNote() {
    val tokens = NotificappTheme.tokens
    Text(
        text = stringResource(R.string.onboarding_permission_data_disclosure),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.colors.textMuted,
    )
}

/**
 * Inline warning shown after the user returns from system settings without actually granting
 * notification access, so a failed grant isn't silent.
 */
@Composable
private fun PermissionDeniedHint() {
    val tokens = NotificappTheme.tokens
    NotificappCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = tokens.colors.warning,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
            Text(
                text = stringResource(R.string.onboarding_permission_denied_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PermissionPreviewContent(showPermissionDeniedHint: Boolean) {
    NotificappTheme {
        PermissionExplanationContent(
            showPermissionDeniedHint = showPermissionDeniedHint,
            retentionPeriod = OnboardingContract.DEFAULT_RETENTION,
            onEvent = {},
        )
    }
}

@Preview(showBackground = true, device = "id:pixel_5")
@Composable
private fun PermissionExplanationContentPreview() = PermissionPreviewContent(showPermissionDeniedHint = false)

@Preview(showBackground = true, device = "id:pixel_5", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PermissionExplanationContentPreviewDark() = PermissionPreviewContent(showPermissionDeniedHint = false)

@Preview(showBackground = true, device = "id:pixel_5")
@Composable
private fun PermissionExplanationContentDeniedHintPreview() = PermissionPreviewContent(showPermissionDeniedHint = true)

@Preview(showBackground = true, device = "id:pixel_5", fontScale = 2f)
@Composable
private fun PermissionExplanationContentPreviewLargeFont() = PermissionPreviewContent(showPermissionDeniedHint = true)
