package dev.gaferneira.notificapp.features.ruleeditor.ui

/**
 * Test tags of the rule editor, for Compose UI tests that cannot target a stable visible string
 * (repeated labels, icon-only controls). Visible strings stay the primary selector for the E2E
 * robot; tags only complement them.
 */
object RuleEditorTestTags {
    const val SCREEN = "ruleEditor.screen"
    const val TOP_BAR = "ruleEditor.topBar"
    const val BOTTOM_BAR = "ruleEditor.bottomBar"
    const val STEP_INDICATOR = "ruleEditor.stepIndicator"
    const val NAME_FIELD = "ruleEditor.nameField"
    const val WHEN_SECTION = "ruleEditor.whenSection"
    const val DO_SECTION = "ruleEditor.doSection"
    const val ADVANCED_SECTION = "ruleEditor.advancedSection"
    const val ADD_CONDITION = "ruleEditor.addCondition"
    const val ADD_ACTION = "ruleEditor.addAction"
    const val PRIMARY_ACTION = "ruleEditor.primaryAction"
    const val SECONDARY_ACTION = "ruleEditor.secondaryAction"
    const val QUICK_ACTIONS_ADD_BUTTON = "ruleEditor.quickActions.addButton"
    const val QUICK_ACTIONS_SAVE = "ruleEditor.quickActions.save"
    const val QUICK_ACTIONS_ALSO_DISMISS = "ruleEditor.quickActions.alsoDismiss"

    fun quickActionKind(
        index: Int,
        kindKey: String,
    ): String = "ruleEditor.quickActions.button.$index.kind.$kindKey"
}
