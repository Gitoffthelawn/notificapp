package dev.gaferneira.notificapp.core.data.local

import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.repository.AlarmSoundRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Removes orphaned alarm sounds once at process startup. */
@Singleton
class UnusedAlarmSoundCleaner @Inject constructor(
    private val alarmSoundRepository: AlarmSoundRepository,
    @Dispatcher(DispatcherType.IO) ioDispatcher: CoroutineDispatcher,
) {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    fun clean() {
        // Acquire the repository lock before an editor can import a sound; disk work still runs on IO.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            alarmSoundRepository.deleteUnusedSounds()
                .onSuccess { Timber.d("Removed %d unused alarm sound files", it) }
                .onFailure { Timber.w(it, "Alarm sound cleanup failed") }
        }
    }
}
