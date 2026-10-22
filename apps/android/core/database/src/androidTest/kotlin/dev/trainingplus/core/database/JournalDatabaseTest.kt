package dev.trainingplus.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalDatabaseTest {
    private inline fun <T> JournalDatabase.use(block: (JournalDatabase) -> T): T {
        try {
            return block(this)
        } finally {
            close()
        }
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "migration-${UUID.randomUUID()}.db"
    private val payload =
        """
        {"schemaVersion":2,
         "preferences":{"theme":"light","locale":"es","unit":"lb","variant":"scaled"},
         "workouts":[{"id":"old"}],"movements":[{"id":"old"}],
         "sessions":[{"id":"legacy-id","notes":"Fuerza \u00f1"}],"drafts":[{"elapsed":1234}]}
        """.trimIndent()

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), JournalDatabase::class.java)

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun upgradesOriginalSchemaThenDiscardsOldTrainingDataAndRetainsSettings() {
        createLegacyDatabase(payload)
        helper.runMigrationsAndValidate(name, 2, true, JournalDatabase.MIGRATION_1_2).use { db ->
            db.query("SELECT payload FROM journal_snapshot WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(payload, cursor.getString(0))
                assertFalse(cursor.moveToNext())
            }
        }
        JournalDatabase.open(context, name).use { db ->
            val settings = JSONObject(requireNotNull(db.settings().read()))
            assertEquals("es", settings.getString("locale"))
            assertEquals("lb", settings.getString("unit"))
            assertEquals("light", settings.getString("theme"))
            assertEquals("scaled", settings.getString("variant"))
            assertLegacyTableAbsent(db)
            db.settings().write(AppSettingsRow(payload = """{"theme":"dark","locale":"en","unit":"kg"}"""))
        }
        JournalDatabase.open(context, name).use { db ->
            assertEquals("dark", JSONObject(requireNotNull(db.settings().read())).getString("theme"))
            assertLegacyTableAbsent(db)
        }
    }

    @Test
    fun emptyLegacyDatabaseStaysEmpty() {
        createLegacyDatabase(null)
        helper.runMigrationsAndValidate(name, 2, true, JournalDatabase.MIGRATION_1_2).close()
        JournalDatabase.open(context, name).use { db ->
            assertNull(db.settings().read())
            assertLegacyTableAbsent(db)
        }
    }

    @Test
    fun freshInstallCreatesOnlyNewTablesAndPersistsSettings() {
        JournalDatabase.open(context, name).use { db ->
            assertNull(db.settings().read())
            assertLegacyTableAbsent(db)
            db.settings().write(AppSettingsRow(payload = """{"locale":"es"}"""))
        }
        JournalDatabase.open(context, name).use { db ->
            assertEquals(6, db.openHelper.readableDatabase.version)
            assertEquals("""{"locale":"es"}""", db.settings().read())
        }
    }

    @Test
    fun unsupportedVersionFailsWithoutDeletingJournal() {
        createLegacyDatabase(payload, version = 99)
        var failure: IllegalStateException? = null
        JournalDatabase.open(context, name).use { db ->
            try {
                db.settings().read()
            } catch (error: IllegalStateException) {
                failure = error
            }
        }
        assertTrue("Missing migration must fail visibly", failure != null)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(99, db.version)
            db.rawQuery("SELECT payload FROM journal_snapshot WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(payload, cursor.getString(0))
            }
        }
    }

    @Test
    fun migratesRoomVersionTwoToThreeWithoutTouchingLegacyJournal() {
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO journal_snapshot (id, payload) VALUES (1, ?)", arrayOf(payload))
            close()
        }
        helper.runMigrationsAndValidate(name, 3, true, JournalDatabase.MIGRATION_2_3).use { db ->
            db.query("SELECT payload FROM journal_snapshot WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(payload, cursor.getString(0))
            }
            db.query("SELECT count(*) FROM library_workouts").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun versionThreeResetPreservesImportedLibraryAndRunsOnlyOnce() {
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO journal_snapshot (id, payload) VALUES (1, ?)", arrayOf(payload))
            execSQL(
                "INSERT INTO library_workouts (id, payload, searchText, hidden) VALUES ('fran', 'original', 'fran', 0)",
            )
            execSQL("INSERT INTO library_movements (id, payload) VALUES ('thruster', 'original movement')")
            execSQL("INSERT INTO library_metadata (id, version) VALUES ('bundled', 1)")
            close()
        }
        helper.runMigrationsAndValidate(name, 4, true, JournalDatabase.MIGRATION_3_4).close()
        JournalDatabase.open(context, name).use { db ->
            assertLegacyTableAbsent(db)
            assertEquals("original", db.library().workouts().single().payload)
            assertEquals("original movement", db.library().movements().single().payload)
            assertEquals(1, db.library().seedVersion())
            assertEquals("es", JSONObject(requireNotNull(db.settings().read())).getString("locale"))
            db.settings().write(AppSettingsRow(payload = """{"locale":"en","future":42}"""))
        }
        JournalDatabase.open(context, name).use { db ->
            assertLegacyTableAbsent(db)
            assertEquals("""{"locale":"en","future":42}""", db.settings().read())
            assertEquals("original", db.library().workouts().single().payload)
        }
    }

    @Test
    fun malformedSettingsAbortResetAndKeepTheOriginalDatabaseRecoverable() {
        val malformed = """{"preferences":42,"sessions":[{"id":"old"}]}"""
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO journal_snapshot (id, payload) VALUES (1, ?)", arrayOf(malformed))
            close()
        }
        var rejected = false
        JournalDatabase.open(context, name).use { db ->
            try {
                db.settings().read()
            } catch (error: org.json.JSONException) {
                rejected = true
            }
        }
        assertTrue(rejected)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(3, db.version)
            db.rawQuery("SELECT payload FROM journal_snapshot WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(malformed, cursor.getString(0))
            }
        }
    }

    @Test
    fun corruptFileIsNotDeletedOrReplacedWithAnEmptyJournal() {
        val file = context.getDatabasePath(name)
        file.parentFile!!.mkdirs()
        val original = ByteArray(4096) { 0x42 }
        file.writeBytes(original)
        var failure: RuntimeException? = null
        JournalDatabase.open(context, name).use { db ->
            try {
                db.settings().read()
            } catch (error: RuntimeException) {
                failure = error
            }
        }
        assertTrue("Corruption must fail visibly", failure != null)
        assertTrue("The original file must remain recoverable", file.readBytes().contentEquals(original))
    }

    private fun assertLegacyTableAbsent(db: JournalDatabase) {
        db.openHelper.readableDatabase.query(
            "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'journal_snapshot'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
    }

    private fun createLegacyDatabase(
        data: String?,
        version: Int = 1,
    ) {
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("CREATE TABLE journal_snapshot (id INTEGER PRIMARY KEY CHECK(id = 1), payload TEXT NOT NULL)")
            if (data != null) db.execSQL("INSERT INTO journal_snapshot (id, payload) VALUES (1, ?)", arrayOf(data))
            db.version = version
        }
    }
}
