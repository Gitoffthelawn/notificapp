package dev.gaferneira.notificapp.domain.repository

/** Stores private copies of custom sounds selected for alarm actions. */
interface AlarmSoundRepository {

    /** Copies [sourceUri] while read access is available and returns the private file URI. */
    suspend fun importSound(sourceUri: String): Result<String>

    /** At startup, removes copies unreferenced by stored alarm actions and returns the number deleted. */
    suspend fun deleteUnusedSounds(): Result<Int>
}
