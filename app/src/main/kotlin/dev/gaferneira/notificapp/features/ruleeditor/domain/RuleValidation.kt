package dev.gaferneira.notificapp.features.ruleeditor.domain

import androidx.annotation.StringRes
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.extractedValueConditions

/**
 * Reasons a draft cannot be saved. Each issue knows the guided [step] it belongs to (so the flow can
 * gate Next and jump to it), its full [message] (inline notice and "Needs attention" card) and, for
 * issues that gate a Next button, a short [nextBlockedMessage] explaining why Next is disabled.
 */
enum class EditorIssue(
    val step: EditorStep,
    @StringRes val message: Int,
    @StringRes val nextBlockedMessage: Int? = null,
) {
    NAME_REQUIRED(EditorStep.REVIEW, R.string.rule_editor_attention_name),
    RULE_TOO_BROAD(EditorStep.WHEN, R.string.rule_editor_issue_too_broad, R.string.rule_editor_next_blocked_too_broad),
    APPS_REQUIRED(EditorStep.WHEN, R.string.rule_editor_issue_apps_required),
    CONDITION_FIELD_MISSING(
        EditorStep.WHEN,
        R.string.rule_editor_issue_condition_field_missing,
        R.string.rule_editor_next_blocked_condition_field_missing,
    ),
    ACTION_REQUIRED(EditorStep.DO, R.string.rule_editor_issue_action_required, R.string.rule_editor_next_blocked_action_required),
}

/** Non-blocking heads-ups about a draft; the rule can still be saved. */
enum class EditorWarning(val step: EditorStep, @StringRes val message: Int) {
    MATCHES_EVERY_NOTIFICATION_OF_APPS(EditorStep.WHEN, R.string.rule_editor_warning_matches_all_of_apps),
}

/** Outcome of [RuleValidation.evaluate], ordered the way the single-page editor lays its sections out. */
data class ValidationResult(
    val blocking: List<EditorIssue>,
    val warnings: List<EditorWarning>,
)

/** Pure validation of a draft rule; the single source of truth for gating, messages and warnings. */
object RuleValidation {

    /** @param requiresAppChoice the draft comes from a template that must not apply to every app. */
    fun evaluate(rule: RuleUiModel, requiresAppChoice: Boolean = false): ValidationResult {
        val blocking = buildList {
            if (rule.name.isBlank()) add(EditorIssue.NAME_REQUIRED)
            if (requiresAppChoice && !rule.hasIncludedApps()) {
                add(EditorIssue.APPS_REQUIRED)
            } else if (rule.isTooBroad()) {
                add(EditorIssue.RULE_TOO_BROAD)
            }
            if (rule.referencesMissingField()) add(EditorIssue.CONDITION_FIELD_MISSING)
            if (!rule.hasEnabledAction()) add(EditorIssue.ACTION_REQUIRED)
        }
        val warnings = buildList {
            if (rule.triggers.isEmpty() && rule.targetApps.isNotEmpty() && rule.isIncludeMode) {
                add(EditorWarning.MATCHES_EVERY_NOTIFICATION_OF_APPS)
            }
        }
        return ValidationResult(blocking, warnings)
    }

    /** A condition on an extracted value whose field is gone (removed, or its Extract data action removed). */
    private fun RuleUiModel.referencesMissingField(): Boolean {
        val fieldIds = fields.map { it.id }.toSet()
        return triggers.flatMap { it.extractedValueConditions() }.any { it.fieldId !in fieldIds }
    }

    /** No conditions and an app scope of "all apps" or "all except ...": matches (almost) everything. */
    private fun RuleUiModel.isTooBroad(): Boolean = triggers.isEmpty() && !hasIncludedApps()

    private fun RuleUiModel.hasIncludedApps(): Boolean = targetApps.isNotEmpty() && isIncludeMode

    /**
     * Draft fields without any Extract-data action get an enabled one on save (see
     * [RuleUiModel.toEntity]), so they count as an enabled action here too.
     */
    private fun RuleUiModel.hasEnabledAction(): Boolean = actions.any { it.isEnabled } ||
        (fields.isNotEmpty() && actions.none { it.type == ActionType.SAVE_DATA })
}
