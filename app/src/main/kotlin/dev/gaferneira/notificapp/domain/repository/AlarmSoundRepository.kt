package dev.gaferneira.notificapp.domain.repository

import dev.gaferneira.notificapp.domain.model.AlarmSoundLabel

/** Manages custom alarm sound copies and resolves labels for selected sounds. */
interface AlarmSoundRepository {

    /** Copies [sourceUri] while read access is available and returns the private file URI. */
    suspend fun importSound(sourceUri: String): Result<String>

    /** Resolves the label for [soundUri], or for the device's default alarm sound when null. */
    suspend fun soundLabel(soundUri: String?): Result<AlarmSoundLabel>

    /** At startup, removes copies unreferenced by stored alarm actions and returns the number deleted. */
    suspend fun deleteUnusedSounds(): Result<Int>
}
