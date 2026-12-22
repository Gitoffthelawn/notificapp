package dev.gaferneira.notificapp.e2e

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository

/** Gives instrumentation access to the repositories owned by the debug app's Hilt component. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface E2eRepositories {
    fun ruleRepository(): RuleRepository
    fun notificationRepository(): NotificationRepository
}
