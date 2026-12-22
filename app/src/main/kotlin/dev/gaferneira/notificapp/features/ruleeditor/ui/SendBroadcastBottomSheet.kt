package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.HOME_ASSISTANT_PACKAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.NTFY_PACKAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.SingleAppSelectionPicker
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.SendBroadcastViewModel
import kotlinx.collections.immutable.ImmutableList

/** Preset-based action editor shared by new actions and saved or imported actions. */
@Composable
internal fun SendBroadcastBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    ruleFields: ImmutableList<RuleField>,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: SendBroadcastViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val onEvent = viewModel::onEvent
    LaunchedEffect(initial) { onEvent(UiEvent.Initialize(initial)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onEvent(UiEvent.RefreshApps) }
    BroadcastEffects(viewModel = viewModel, onSave = onSave)

    ActionConfigSheet(
        modifier = modifier.testTag(RuleEditorTestTags.BROADCAST_SHEET),
        title = stringResource(R.string.action_type_broadcast_label),
        confirmLabel = confirmLabelFor(isEdit = initial != null, addLabel = R.string.broadcast_add, editLabel = R.string.broadcast_save),
        confirmModifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_CONFIRM),
        onConfirm = if (state.canAttemptSave) ({ onEvent(UiEvent.Confirm) }) else null,
        onDismiss = {
            onEvent(UiEvent.Dismiss)
            onDismiss()
        },
        footer = { BroadcastPrivacy(state = state) },
    ) {
        BroadcastContent(state = state, ruleFields = ruleFields, onEvent = onEvent)
    }
    BroadcastValueDialog(state = state, ruleFields = ruleFields, onEvent = onEvent)
    state.pendingPresetSwitch?.let { ReplaceBroadcastPreset(preset = it, onEvent = onEvent) }
    if (state.pickerOpen) {
        SingleAppSelectionPicker(
            selectedPackage = state.targetPackage,
            availableApps = state.availableApps,
            isLoading = state.appsLoading,
            onPick = { onEvent(UiEvent.PickApp(it)) },
            onDismiss = { onEvent(UiEvent.CloseAppPicker) },
        )
    }
}

@Composable
@Suppress("DEPRECATION") // Match the app's other plain-text copy actions.
private fun BroadcastEffects(
    viewModel: SendBroadcastViewModel,
    onSave: (RuleAction) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
            is UiEffect.Copy -> {
                clipboard.setText(AnnotatedString(effect.text))
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) context.toast(R.string.broadcast_copied)
            }
            is UiEffect.OpenListing -> context.openBroadcastListing(effect.packageName)
        }
    }
}

private fun Context.openBroadcastListing(packageName: String) {
    val market = "market://details?id=$packageName"
    val web = if (packageName == NTFY_PACKAGE) {
        "https://f-droid.org/packages/$packageName/"
    } else {
        "https://play.google.com/store/apps/details?id=$packageName"
    }
    if (!openListingUri(market) && !openListingUri(web)) toast(R.string.broadcast_listing_unavailable)
}

private fun Context.openListingUri(uri: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, uri.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun Context.toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

@Composable
internal fun BroadcastContent(
    modifier: Modifier = Modifier,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sectionGap)) {
        BroadcastPresetList(state = state, onEvent = onEvent)
        if (state.preset == BroadcastPreset.CUSTOM) BroadcastDestination(state = state, onEvent = onEvent)
        BroadcastSetup(state = state, onEvent = onEvent)
        BroadcastPayload(state = state, ruleFields = ruleFields, onEvent = onEvent)
    }
}

@Composable
internal fun BroadcastHeading(modifier: Modifier = Modifier, title: String) {
    Text(title, modifier = modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun BroadcastPrivacy(modifier: Modifier = Modifier, state: UiState) {
    val target = state.targetLabel ?: when (state.targetPackage) {
        NTFY_PACKAGE -> stringResource(R.string.broadcast_ntfy)
        HOME_ASSISTANT_PACKAGE, "$HOME_ASSISTANT_PACKAGE.minimal" -> stringResource(R.string.broadcast_home_assistant)
        else -> state.targetPackage
    }
    val tokens = NotificappTheme.tokens
    val isImplicit = target == null
    Surface(
        modifier = modifier.fillMaxWidth().testTag(RuleEditorTestTags.BROADCAST_PRIVACY),
        shape = RoundedCornerShape(tokens.radius.card),
        color = if (isImplicit) tokens.colors.warningContainer else tokens.colorScheme.primaryContainer,
        contentColor = if (isImplicit) tokens.colors.onWarningContainer else tokens.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isImplicit) Icons.Outlined.Warning else Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
            Text(
                text = if (target == null) {
                    stringResource(R.string.broadcast_privacy_any)
                } else {
                    stringResource(R.string.broadcast_privacy_only, target)
                },
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (LocalDensity.current.fontScale <= 1f) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
