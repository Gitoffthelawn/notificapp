package dev.gaferneira.notificapp.core.data.repository

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.mapper.RuleActionMapper
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.model.ALARM_SOUND_URI_KEY
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AlarmSoundLabel
import dev.gaferneira.notificapp.domain.model.alarmSoundDisplayName
import dev.gaferneira.notificapp.domain.model.alarmSoundImportName
import dev.gaferneira.notificapp.domain.model.alarmSoundStoredFileName
import dev.gaferneira.notificapp.domain.repository.AlarmSoundRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
internal class AlarmSoundRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ruleDao: Provider<RuleDao>,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : AlarmSoundRepository {

    private val storageLock = Mutex()
    private val soundDirectory: File get() = File(context.filesDir, "alarm_sounds")

    override suspend fun importSound(sourceUri: String): Result<String> = storageLock.withLock {
        withContext(ioDispatcher) {
            repositoryCatching("Failed to copy alarm sound") {
                val uri = Uri.parse(sourceUri)
                val importName = alarmSoundImportName(queryTitle(uri), queryDisplayName(uri))
                val directory = soundDirectory
                check(directory.isDirectory || directory.mkdirs()) { "Could not create alarm sound directory" }

                val id = UUID.randomUUID().toString().replace("-", "").take(12)
                val stored = File(directory, alarmSoundStoredFileName(id, importName))
                val temp = File.createTempFile(TEMP_PREFIX, ".tmp", directory)
                try {
                    copySound(uri, temp)
                    ensureActive()
                    check(!stored.exists() && temp.renameTo(stored)) { "Could not save alarm sound" }
                    Uri.fromFile(stored).toString()
                } finally {
                    if (temp.exists() && !temp.delete()) Timber.w("Could not remove temporary alarm sound")
                }
            }
        }
    }

    override suspend fun soundLabel(soundUri: String?): Result<AlarmSoundLabel> = withContext(ioDispatcher) {
        repositoryCatching("Failed to resolve alarm sound label") { resolveSoundLabel(soundUri) }
    }

    private fun resolveSoundLabel(soundUri: String?): AlarmSoundLabel {
        val uri = soundUri?.let(Uri::parse)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
        return when {
            uri == null -> AlarmSoundLabel.Default
            soundUri != null && !isSoundReadable(uri) -> AlarmSoundLabel.Unavailable
            uri.scheme.equals("file", ignoreCase = true) ->
                uri.lastPathSegment?.let { AlarmSoundLabel.Named(alarmSoundDisplayName(it)) } ?: AlarmSoundLabel.Unavailable
            else -> runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
                ?.let { AlarmSoundLabel.Named(it) } ?: AlarmSoundLabel.Default
        }
    }

    private fun isSoundReadable(uri: Uri): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r").use { it != null }
    }.getOrDefault(false)

    private fun queryTitle(uri: Uri): String? = repositoryCatching("Failed to read alarm sound title") {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.TITLE), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(MediaStore.MediaColumns.TITLE)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
    }.getOrNull()

    private fun queryDisplayName(uri: Uri): String? = repositoryCatching("Failed to read alarm sound name") {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
    }.getOrNull()

    private suspend fun copySound(uri: Uri, temp: File) {
        val input = checkNotNull(context.contentResolver.openInputStream(uri)) { "Could not open alarm sound" }
        input.use { source -> temp.outputStream().use { output -> source.copyCappedTo(output) } }
    }

    /** Copies at most [MAX_SOUND_BYTES], failing (and leaving cleanup to the caller) beyond that. */
    private suspend fun InputStream.copyCappedTo(output: OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            coroutineContext.ensureActive()
            val bytesRead = read(buffer)
            if (bytesRead == -1) break
            total += bytesRead
            check(total <= MAX_SOUND_BYTES) { "Sound file too large" }
            output.write(buffer, 0, bytesRead)
        }
    }

    override suspend fun deleteUnusedSounds(): Result<Int> = storageLock.withLock {
        // The startup coroutine takes the lock undispatched. Yield to its dispatcher before disk access.
        yield()
        withContext(ioDispatcher) {
            repositoryCatching("Failed to clean up alarm sounds") {
                val directory = soundDirectory
                if (!directory.exists()) return@repositoryCatching 0
                val files = checkNotNull(directory.listFiles()) { "Could not list alarm sounds" }
                val referencedUris = ruleDao.get().getActionConfigsByType(ActionType.CREATE_ALARM.name)
                    .mapNotNullTo(mutableSetOf()) { RuleActionMapper.decodeConfig(it)[ALARM_SOUND_URI_KEY] }
                files.count { file ->
                    ensureActive()
                    val unused = file.name.startsWith(TEMP_PREFIX) || Uri.fromFile(file).toString() !in referencedUris
                    file.isFile && unused && deleteSound(file)
                }
            }
        }
    }

    private fun deleteSound(file: File): Boolean = file.delete().also { deleted ->
        if (!deleted) Timber.w("Could not remove unused alarm sound")
    }

    private companion object {
        const val TEMP_PREFIX = ".alarm-"
        const val MAX_SOUND_BYTES = 20 * 1024 * 1024
    }
}
