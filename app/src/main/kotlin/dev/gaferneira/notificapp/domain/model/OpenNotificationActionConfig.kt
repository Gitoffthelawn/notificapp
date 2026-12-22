package dev.gaferneira.notificapp.domain.model

internal const val LOCKED_BEHAVIOR_KEY = "locked_behavior"

enum class LockedBehavior(val configValue: String) {
    ASK("ask"),
    SKIP("skip"),
}

fun RuleAction.getLockedBehavior(): LockedBehavior = LockedBehavior.entries.firstOrNull { it.configValue == config[LOCKED_BEHAVIOR_KEY] } ?: LockedBehavior.ASK
