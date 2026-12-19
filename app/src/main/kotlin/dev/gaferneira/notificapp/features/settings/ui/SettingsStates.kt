package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.ErrorStateCard
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.ShimmerState
import dev.gaferneira.notificapp.core.designsystem.component.SkeletonBlock
import dev.gaferneira.notificapp.core.designsystem.component.SkeletonCircle
import dev.gaferneira.notificapp.core.designsystem.component.SkeletonTextLine
import dev.gaferneira.notificapp.core.designsystem.component.rememberShimmerState
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import kotlinx.coroutines.delay

/** Fast loads finish before this, so the skeleton never flashes for a frame or two. */
private const val SKELETON_DELAY_MS = 150L
private const val GENERAL_ROWS = 3
private const val ACTIONS_ROWS = 2
private const val MORE_ROWS = 2

// Placeholder line widths, as fractions of the available width.
private const val HEADER_LINE_WIDTH = 0.25f
private const val PILL_LINE_WIDTH = 0.4f
private const val STATUS_LINE_WIDTH = 0.55f
private const val ROW_TITLE_LINE_WIDTH = 0.5f

/** A pill-shaped switch is a little wider than a touch target. */
private const val SWITCH_WIDTH_UNITS = 3

/**
 * Layout-matched skeleton of the hub: the status card, then the General and More grouped cards,
 * all lit by one shimmer sweep. The loading description is announced at once; the blocks appear
 * only after [SKELETON_DELAY_MS] so fast loads don't flash.
 */
@Composable
internal fun SettingsLoadingState(modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val description = stringResource(R.string.settings_loading_description)
    var showBlocks by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKELETON_DELAY_MS)
        showBlocks = true
    }
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap),
    ) {
        if (showBlocks) {
            val shimmer = rememberShimmerState()
            StatusCardSkeleton(shimmer)
            listOf(GENERAL_ROWS, ACTIONS_ROWS, MORE_ROWS).forEach { rows ->
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
                    SkeletonTextLine(MaterialTheme.typography.labelMedium, HEADER_LINE_WIDTH, shimmer)
                    GroupedListCard(items = List(rows) { it }) { RowSkeleton(shimmer) }
                }
            }
        }
    }
}

@Composable
private fun StatusCardSkeleton(shimmer: ShimmerState) {
    val tokens = NotificappTheme.tokens
    NotificappCard {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            SkeletonTextLine(MaterialTheme.typography.labelSmall, PILL_LINE_WIDTH, shimmer)
            SkeletonTextLine(MaterialTheme.typography.bodyMedium, STATUS_LINE_WIDTH, shimmer)
            RowSkeleton(shimmer, withBadge = false)
        }
    }
}

@Composable
private fun RowSkeleton(shimmer: ShimmerState, withBadge: Boolean = true) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (withBadge) tokens.spacing.cardPadding else tokens.spacing.none, vertical = tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        if (withBadge) SkeletonCircle(tokens.sizes.iconBadgeSmall, shimmer)
        Column(modifier = Modifier.weight(1f)) {
            SkeletonTextLine(MaterialTheme.typography.titleSmall, ROW_TITLE_LINE_WIDTH, shimmer)
        }
        if (!withBadge) {
            SkeletonBlock(
                modifier = Modifier.width(tokens.spacing.xxl * SWITCH_WIDTH_UNITS / 2).height(tokens.sizes.iconBadgeSmall),
                shimmer = shimmer,
                cornerRadius = tokens.sizes.iconBadgeSmall / 2,
            )
        }
    }
}

/** The shared error card where the hub would start. */
@Composable
internal fun SettingsErrorState(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    ErrorStateCard(
        title = stringResource(R.string.settings_load_error_title),
        message = stringResource(R.string.settings_load_error_message),
        retryLabel = stringResource(R.string.settings_retry),
        onRetry = onRetry,
        isRetrying = false,
        modifier = modifier.padding(top = NotificappTheme.tokens.spacing.sm),
    )
}
