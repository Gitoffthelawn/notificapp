package dev.gaferneira.notificapp.core.notification.action.alarm

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Call [start] and [invalidate] on the scope's dispatcher. Keep the scope active so every
 * preparation can finish and hand off its result for delivery or release.
 */
internal class LatestOnlyPreparer<T : Any>(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private var generation = 0L

    fun start(prepare: () -> T?, release: (T) -> Unit, onReady: (T?) -> Unit) {
        val request = ++generation
        scope.launch {
            val result = withContext(ioDispatcher) { runCatching(prepare).getOrNull() }
            if (request == generation) {
                onReady(result)
            } else if (result != null) {
                withContext(ioDispatcher) { release(result) }
            }
        }
    }

    fun invalidate() {
        generation++
    }
}
