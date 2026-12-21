package dev.gaferneira.notificapp.features.ruletrace.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.LoadStatus
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiEffect
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiEvent
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiState
import dev.gaferneira.notificapp.features.ruletrace.viewmodel.RuleTraceShareFormatter
import dev.gaferneira.notificapp.features.ruletrace.viewmodel.RuleTraceViewModel

@Composable
fun RuleTraceScreen(
    ruleId: String,
    notificationId: String,
    modifier: Modifier = Modifier,
    viewModel: RuleTraceViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.rule_trace_share_chooser_title)

    LaunchedEffect(ruleId, notificationId) {
        viewModel.setArguments(ruleId, notificationId)
    }

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.ShareText -> {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, effect.text)
                }
                context.startActivity(Intent.createChooser(send, chooserTitle))
            }
        }
    }

    RuleTraceScreenContent(uiState = uiState, onEvent = viewModel::onEvent, modifier = modifier)
}

@Composable
internal fun RuleTraceScreenContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Resolve the resource-backed wording before building the share text.
    val conditionTexts = uiState.conditionTexts()
    val tapActionTexts = uiState.tapActionTexts()
    val shareText = remember(uiState.copy(expanded = emptySet()), conditionTexts, tapActionTexts) {
        RuleTraceShareFormatter.format(uiState, conditionTexts, tapActionTexts)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            RuleTraceTopBar(
                canAct = uiState.isLoaded,
                onBack = { onEvent(UiEvent.OnBackClicked) },
                onEdit = { onEvent(UiEvent.OnEditRuleClicked) },
                onShare = { onEvent(UiEvent.OnShareClicked(shareText)) },
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            when (uiState.loadStatus) {
                LoadStatus.LOADING -> RuleTraceSkeleton(Modifier.fillMaxSize())
                LoadStatus.LOADED -> RuleTraceContent(uiState = uiState, onEvent = onEvent)
                LoadStatus.RULE_NOT_FOUND -> RuleTraceNotFoundState(
                    title = stringResource(R.string.rule_trace_rule_missing_title),
                    message = stringResource(R.string.rule_trace_rule_missing_message),
                    onBack = { onEvent(UiEvent.OnBackClicked) },
                )
                LoadStatus.NOTIFICATION_NOT_FOUND -> RuleTraceNotFoundState(
                    title = stringResource(R.string.rule_trace_notification_missing_title),
                    message = stringResource(R.string.rule_trace_notification_missing_message),
                    onBack = { onEvent(UiEvent.OnBackClicked) },
                )
                LoadStatus.ERROR -> RuleTraceErrorState(onRetry = { onEvent(UiEvent.OnRetryClicked) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleTraceTopBar(canAct: Boolean, onBack: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    TopAppBar(
        title = { Text(stringResource(R.string.rule_trace_title)) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.rule_trace_back))
            }
        },
        actions = {
            if (canAct) {
                IconButton(onClick = onShare, modifier = Modifier.testTag(RuleTraceTestTags.SHARE)) {
                    Icon(imageVector = Icons.Filled.Share, contentDescription = stringResource(R.string.rule_trace_share))
                }
                TextButton(onClick = onEdit, modifier = Modifier.testTag(RuleTraceTestTags.EDIT)) {
                    Text(stringResource(R.string.rule_trace_edit_rule))
                }
            }
        },
    )
}

@Composable
private fun RuleTraceContent(uiState: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(tokens.spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap),
    ) {
        uiState.verdict?.let { verdict ->
            item(key = "verdict") {
                VerdictCard(
                    verdict = verdict,
                    ruleName = uiState.ruleName,
                    appName = uiState.source?.appName,
                    fieldNames = uiState.fieldNames,
                    modifier = Modifier.testTag(RuleTraceTestTags.VERDICT),
                )
            }
        }
        if (uiState.contentRedacted) {
            item(key = "redacted") { TraceNotice(stringResource(R.string.rule_trace_notice_redacted)) }
        }
        if (uiState.ruleChangedSinceNotification) {
            item(key = "changed") { TraceNotice(stringResource(R.string.rule_trace_notice_rule_changed)) }
        }
        item(key = "steps") {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
                SectionHeader(title = stringResource(R.string.rule_trace_section_steps))
                TraceTimeline(
                    steps = uiState.steps,
                    expanded = uiState.expanded,
                    fieldNames = uiState.fieldNames,
                    onToggle = { onEvent(UiEvent.OnStepToggled(it)) },
                )
            }
        }
        uiState.source?.let { source ->
            item(key = "source") { SourceCard(source = source, modifier = Modifier.padding(top = tokens.spacing.sm)) }
        }
    }
}
