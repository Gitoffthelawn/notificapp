package dev.gaferneira.notificapp.core.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.migration.APP_DATABASE_MIGRATIONS
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards database evolution (ADR 015). Runs against the schemas exported to `app/schemas` (wired as
 * androidTest assets in `app/build.gradle.kts`) and through SQLCipher, exactly like production.
 *
 * Adding a migration N -> N+1:
 *  1. Bump `AppDatabase.CURRENT_VERSION`, add the `@AutoMigration` or a `Migration` to
 *     `APP_DATABASE_MIGRATIONS`, and build once so `app/schemas/.../N+1.json` is exported (commit it).
 *  2. Use the migration-specific test below as a template.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val passphrase = "migration-test-passphrase".toByteArray()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        SupportOpenHelperFactory(passphrase),
    )

    @Before
    fun loadSqlCipher() {
        System.loadLibrary("sqlcipher")
    }

    @Test
    fun exportedBaselineSchema_migratesToCurrentVersion() {
        helper.createDatabase(TEST_DB, 1).close()

        helper.runMigrationsAndValidate(TEST_DB, AppDatabase.CURRENT_VERSION, true, *APP_DATABASE_MIGRATIONS).close()
    }

    @Test
    fun currentDatabase_opensThroughRoomWithAllMigrations_atLatestVersion() {
        helper.createDatabase(TEST_DB, AppDatabase.CURRENT_VERSION).close()

        withRoomDatabase { db ->
            db.openHelper.writableDatabase.version shouldBe AppDatabase.CURRENT_VERSION
        }
    }

    @Test
    fun migrate1To2_keepsNotificationsAndDefaultsActionButtons() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO notifications (id, package_name, app_name, title, raw_content, timestamp, is_processed)
                VALUES ('n1', 'com.example', 'Example', 'Title', 'Title', 1000, 0)
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 2, true, *APP_DATABASE_MIGRATIONS).use { db ->
            db.query("SELECT title, action_buttons FROM notifications WHERE id = 'n1'").use { cursor ->
                cursor.moveToFirst() shouldBe true
                cursor.getString(0) shouldBe "Title"
                cursor.getString(1) shouldBe "[]"
            }
        }
    }

    @Test
    fun migrate2To3_keepsNotificationsWithAnUnknownCategory() {
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                """
                INSERT INTO notifications (id, package_name, app_name, title, raw_content, timestamp, is_processed)
                VALUES ('n1', 'com.example', 'Example', 'Title', 'Title', 1000, 0)
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 3, true, *APP_DATABASE_MIGRATIONS).use { db ->
            db.query("SELECT title, category FROM notifications WHERE id = 'n1'").use { cursor ->
                cursor.moveToFirst() shouldBe true
                cursor.getString(0) shouldBe "Title"
                cursor.isNull(1) shouldBe true
            }
        }
    }

    @Test
    fun redactContent_clearsStoredActionButtons() = runBlocking<Unit> {
        helper.createDatabase(TEST_DB, AppDatabase.CURRENT_VERSION).close()
        withRoomDatabase { db ->
            val dao = db.notificationDao()
            val notification = NotificationEntity(
                id = "n1",
                packageName = "com.example",
                appName = "Example",
                title = "Title",
                content = "Content",
                rawContent = "Title and content",
                timestamp = 1000,
                actionButtons = """[{"label":"Private label","type":"archive"}]""",
            )

            dao.upsert(notification)
            dao.redactContent(notification.id)

            dao.getById(notification.id) shouldBe notification.copy(
                title = null,
                content = null,
                rawContent = "",
                actionButtons = "[]",
            )
        }
    }

    /** [AppDatabase] is not `AutoCloseable` in this Room version, so close it explicitly. */
    private inline fun <T> withRoomDatabase(block: (AppDatabase) -> T): T {
        val db = openRoomDatabase()
        return try {
            block(db)
        } finally {
            db.close()
        }
    }

    private fun openRoomDatabase(): AppDatabase = Room
        .databaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java, TEST_DB)
        .openHelperFactory(SupportOpenHelperFactory(passphrase))
        .addMigrations(*APP_DATABASE_MIGRATIONS)
        .build()

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
