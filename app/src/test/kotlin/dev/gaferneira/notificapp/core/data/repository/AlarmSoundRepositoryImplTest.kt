package dev.gaferneira.notificapp.core.data.repository

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.mapper.RuleActionMapper
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AlarmSoundLabel
import dev.gaferneira.notificapp.domain.model.RuleAction
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.RandomAccessFile
import javax.inject.Provider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AlarmSoundRepositoryImplTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val soundDir = File(context.filesDir, "alarm_sounds")
    private val ruleDao = mockk<RuleDao>()

    @Test
    fun `import saves a readable private copy even without display metadata`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        val source = File(context.cacheDir, "picker-sound.ogg").apply { writeText("sound content") }

        val uri = repository.importSound(Uri.fromFile(source).toString()).getOrThrow()
        source.delete()

        val stored = soundDir.listFiles().orEmpty().single()
        uri shouldBe Uri.fromFile(stored).toString()
        stored.name.substringAfter('-') shouldBe "alarm_sound"
        stored.readText() shouldBe "sound content"
    }

    @Test
    fun `import names the private copy after the audio title`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        val source = registerSoundProvider(title = "Gentle Breeze")

        val uri = repository.importSound(source.toString()).getOrThrow()

        Uri.parse(uri).lastPathSegment?.substringAfter('-') shouldBe "Gentle Breeze.ogg"
        repository.soundLabel(uri).getOrThrow() shouldBe AlarmSoundLabel.Named("Gentle Breeze")
    }

    @Test
    fun `import keeps the display name when the provider rejects the title column`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        val source = registerSoundProvider(title = null)

        val uri = repository.importSound(source.toString()).getOrThrow()

        Uri.parse(uri).lastPathSegment?.substringAfter('-') shouldBe "sound_picker_track_12.ogg"
        repository.soundLabel(uri).getOrThrow() shouldBe AlarmSoundLabel.Named("sound_picker_track_12")
    }

    @Test
    fun `oversized sounds fail and leave no partial copy`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        val source = File(context.cacheDir, "large-sound.ogg")
        RandomAccessFile(source, "rw").use { it.setLength(20L * 1024 * 1024 + 1) }

        val failure = repository.importSound(Uri.fromFile(source).toString()).exceptionOrNull()

        failure.shouldBeInstanceOf<Failure.ApplicationException>().message shouldBe "Sound file too large"
        soundDir.listFiles().orEmpty().isEmpty() shouldBe true
    }

    @Test
    fun `a readable private copy resolves to its display name`() = runTest {
        // Given
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        soundDir.mkdirs()
        val stored = File(soundDir, "abc123-Bell.ogg").apply { createNewFile() }

        // When
        val label = repository.soundLabel(Uri.fromFile(stored).toString()).getOrThrow()

        // Then
        label shouldBe AlarmSoundLabel.Named("Bell")
    }

    @Test
    fun `a missing private copy resolves to unavailable`() = runTest {
        // Given
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        val missing = File(soundDir, "abc123-Missing.ogg")

        // When
        val label = repository.soundLabel(Uri.fromFile(missing).toString()).getOrThrow()

        // Then
        label shouldBe AlarmSoundLabel.Unavailable
    }

    @Test
    fun `cleanup keeps a disabled action's copy and deletes orphaned files`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        soundDir.mkdirs()
        val referenced = File(soundDir, "abc123-Bell.ogg").apply { createNewFile() }
        File(soundDir, "def456-Unused.ogg").createNewFile()
        File(soundDir, ".alarm-stray.tmp").createNewFile()
        val action = RuleAction.createAlarm(id = "alarm", soundUri = Uri.fromFile(referenced).toString(), isEnabled = false)
        coEvery { ruleDao.getActionConfigsByType(ActionType.CREATE_ALARM.name) } returns
            listOf(RuleActionMapper.toEntity(action, ruleId = "rule").config)

        repository.deleteUnusedSounds().getOrThrow() shouldBe 2

        soundDir.listFiles().orEmpty().toList() shouldBe listOf(referenced)
    }

    @Test
    fun `cleanup deletes nothing when the database read fails`() = runTest {
        val repository = AlarmSoundRepositoryImpl(context, Provider { ruleDao }, StandardTestDispatcher(testScheduler))
        soundDir.mkdirs()
        val stored = File(soundDir, "abc123-Bell.ogg").apply { createNewFile() }
        val temp = File(soundDir, ".alarm-stray.tmp").apply { createNewFile() }
        coEvery { ruleDao.getActionConfigsByType(ActionType.CREATE_ALARM.name) } throws IllegalStateException("DB unavailable")

        repository.deleteUnusedSounds().exceptionOrNull().shouldBeInstanceOf<Failure.ApplicationException>()
        stored.exists() shouldBe true
        temp.exists() shouldBe true
    }

    private fun registerSoundProvider(title: String?): Uri {
        val sound = File(context.cacheDir, "sound_picker_track_12.ogg").apply { writeText("sound content") }
        val authority = "test.alarm.sounds"
        val provider = SoundProvider(sound, title)
        provider.attachInfo(context, ProviderInfo().apply { this.authority = authority })
        ShadowContentResolver.registerProviderInternal(authority, provider)
        return Uri.parse("content://$authority/audio/12")
    }

    private class SoundProvider(private val sound: File, private val title: String?) : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val column = requireNotNull(projection).single()
            val value = when (column) {
                MediaStore.MediaColumns.TITLE -> requireNotNull(title) { "Unsupported title column" }
                OpenableColumns.DISPLAY_NAME -> sound.name
                else -> error("Unexpected column: $column")
            }
            return MatrixCursor(arrayOf(column)).apply { addRow(arrayOf(value)) }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(sound, ParcelFileDescriptor.MODE_READ_ONLY)

        override fun getType(uri: Uri): String = "audio/ogg"

        override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    }
}
