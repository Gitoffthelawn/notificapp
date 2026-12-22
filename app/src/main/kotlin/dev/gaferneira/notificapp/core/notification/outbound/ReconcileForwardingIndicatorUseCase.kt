package dev.gaferneira.notificapp.core.notification.outbound

import dev.gaferneira.notificapp.domain.model.isArmedOutbound
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReconcileForwardingIndicatorUseCase @Inject constructor(
    private val rules: RuleRepository,
    private val counter: OutboundSendCounter,
    private val notifier: ForwardingIndicatorNotifier,
) {
    private val updateLock = Mutex()

    // Both triggers read inside the lock so an older snapshot cannot overwrite a newer update.
    suspend operator fun invoke() = updateLock.withLock {
        val current = rules.getAllRules().getOrElse {
            if (it is CancellationException) throw it
            Timber.e(it, "Could not read rules for the forwarding indicator")
            return@withLock
        }
        val count = current.count { it.isArmedOutbound }
        if (count == 0) {
            notifier.cancel()
        } else {
            val sentToday = counter.count(LocalDate.now()).getOrElse {
                if (it is CancellationException) throw it
                Timber.e(it, "Could not read today’s forwarding count")
                0
            }
            notifier.show(count, sentToday)
        }
    }

    internal suspend fun observeRules() {
        rules.observeAllRules()
            .map { rules -> rules.count { it.isArmedOutbound } }
            .distinctUntilChanged()
            .collect { invoke() }
    }
}
