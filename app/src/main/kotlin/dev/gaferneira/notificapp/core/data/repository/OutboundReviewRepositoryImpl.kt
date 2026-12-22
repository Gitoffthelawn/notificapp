package dev.gaferneira.notificapp.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.gaferneira.notificapp.core.data.preferences.datastore.OutboundReviewStore
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Uses the dedicated outbound_review file. BackupRepositoryImpl serializes only
 * UserPreferencesLocalDataSource for settings, and Android backup rules exclude app files.
 */
@Singleton
internal class OutboundReviewRepositoryImpl @Inject constructor(
    @OutboundReviewStore private val dataStore: DataStore<Preferences>,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : OutboundReviewRepository,
    OutboundSendCounter {
    override fun observePendingRuleIds(): Flow<Set<String>> = observe(emptySet()) { it[PENDING].orEmpty() }

    override suspend fun markPending(ruleIds: Collection<String>): Result<Set<String>> = withContext(ioDispatcher) {
        repositoryCatching("Failed to mark outbound rules for review") {
            var newlyPending = emptySet<String>()
            dataStore.edit { prefs ->
                val pending = prefs[PENDING].orEmpty()
                newlyPending = ruleIds.toSet() - pending
                prefs[PENDING] = pending + ruleIds
                prefs[ALERT_POSTED] = prefs[ALERT_POSTED].orEmpty() - ruleIds.toSet()
            }
            newlyPending
        }
    }

    override suspend fun clearAll(ruleIds: Collection<String>): Result<Unit> = edit { prefs ->
        val ids = ruleIds.toSet()
        prefs[PENDING] = prefs[PENDING].orEmpty() - ids
        prefs[ALERT_POSTED] = prefs[ALERT_POSTED].orEmpty() - ids
    }

    override suspend fun postFirstSendAlert(ruleId: String, post: () -> Boolean): Result<Unit> = edit { prefs ->
        val posted = prefs[ALERT_POSTED].orEmpty()
        if (ruleId in prefs[PENDING].orEmpty() && ruleId !in posted && post()) {
            prefs[ALERT_POSTED] = posted + ruleId
        }
    }

    override fun observeExplainerShown(): Flow<Boolean> = observe(false) { it[EXPLAINER_SHOWN] == true }

    override suspend fun markExplainerShown(): Result<Unit> = edit { it[EXPLAINER_SHOWN] = true }

    override suspend fun count(date: LocalDate): Result<Int> = withContext(ioDispatcher) {
        repositoryCatching("Failed to read outbound send count") {
            dataStore.data.first()[sendCountKey(date)] ?: 0
        }
    }

    override suspend fun increment(date: LocalDate): Result<Unit> = edit { prefs ->
        val epochDay = date.toEpochDay()
        prefs.asMap().keys.filter { key ->
            key.name.startsWith(SEND_COUNT_PREFIX) &&
                key.name.removePrefix(SEND_COUNT_PREFIX).toLongOrNull()?.let { it < epochDay } == true
        }.forEach { prefs.remove(it) }
        val key = sendCountKey(date)
        prefs[key] = (prefs[key] ?: 0) + 1
    }

    private fun sendCountKey(date: LocalDate) = intPreferencesKey("$SEND_COUNT_PREFIX${date.toEpochDay()}")

    private suspend fun edit(transform: (MutablePreferences) -> Unit): Result<Unit> = withContext(ioDispatcher) {
        repositoryCatching("Failed to update outbound safeguards") {
            dataStore.edit { transform(it) }
        }.map { Unit }
    }

    private fun <T> observe(default: T, read: (Preferences) -> T): Flow<T> = dataStore.data
        .map(read)
        .catch {
            Timber.e(it, "Failed to read outbound safeguards")
            emit(default)
        }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)

    private companion object {
        const val SEND_COUNT_PREFIX = "send_count_"
        val PENDING = stringSetPreferencesKey("pending_rule_ids")
        val ALERT_POSTED = stringSetPreferencesKey("alert_posted_rule_ids")
        val EXPLAINER_SHOWN = booleanPreferencesKey("explainer_shown")
    }
}
