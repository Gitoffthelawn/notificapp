package dev.gaferneira.notificapp.domain.model

internal const val OPEN_APP_PACKAGE_KEY = "open_app_package"
internal const val OPEN_APP_LABEL_KEY = "open_app_label"

/** Package of the app an [ActionType.OPEN_APP] action opens; null when missing, which makes the action invalid. */
fun RuleAction.getOpenAppPackage(): String? = config[OPEN_APP_PACKAGE_KEY]?.takeIf { it.isNotBlank() }

/** The chosen app's name as stored with the rule, so an app that isn't installed can still be named. */
fun RuleAction.getOpenAppName(): String? = config[OPEN_APP_LABEL_KEY]?.takeIf { it.isNotBlank() } ?: getOpenAppPackage()
