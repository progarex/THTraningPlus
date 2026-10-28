package dev.trainingplus.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "baseline-${UUID.randomUUID()}.db"

    private inline fun <T> JournalDatabase.use(block: (JournalDatabase) -> T): T =
        try {
            block(this)
        } finally {
            close()
        }

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun freshInstallPersistsSettingsAndLibraryAcrossReopen() {
        JournalDatabase.open(context, name).use { db ->
            assertNull(db.settings().read())
            assertNull(db.training().profile())
            assertTrue(db.training().results().isEmpty())
            db.settings().write(AppSettingsRow(payload = """{"locale":"es"}"""))
            db.library().insertMovements(listOf(LibraryMovementRow("push_up", "movement")))
            db.library().insertWorkouts(listOf(LibraryWorkoutRow("original-circuit", "workout", "original circuit")))
            db.library().markImported(LibraryMetadataRow("bundled", 1))
        }
        JournalDatabase.open(context, name).use { db ->
            assertEquals(12, db.openHelper.readableDatabase.version)
            assertEquals("""{"locale":"es"}""", db.settings().read())
            assertEquals("movement", db.library().movements().single().payload)
            assertEquals("workout", db.library().workouts().single().payload)
            assertEquals(1, db.library().seedVersion())
        }
    }

    @Test
    fun unsupportedUpgradePreservesOriginalJournal() {
        assertUnsupportedVersionPreserved(9)
    }

    @Test
    fun unsupportedDowngradePreservesOriginalJournal() {
        assertUnsupportedVersionPreserved(99)
    }

    private fun assertUnsupportedVersionPreserved(version: Int) {
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("CREATE TABLE app_settings (id INTEGER NOT NULL PRIMARY KEY, payload TEXT NOT NULL)")
            db.execSQL("INSERT INTO app_settings VALUES (1, '{\"locale\":\"es\"}')")
            db.execSQL("CREATE TABLE library_metadata (id TEXT NOT NULL PRIMARY KEY, version INTEGER NOT NULL)")
            db.execSQL("INSERT INTO library_metadata VALUES ('bundled', 1)")
            db.execSQL("CREATE TABLE obsolete_user_data (payload TEXT)")
            db.execSQL("INSERT INTO obsolete_user_data VALUES ('disposable')")
            db.version = version
        }
        var failed = false
        JournalDatabase.open(context, name).use { db ->
            try {
                db.settings().read()
            } catch (_: IllegalStateException) {
                failed = true
            }
        }
        assertTrue("Unsupported versions must not silently erase the journal", failed)
        context.openOrCreateDatabase(name, 0, null).use { db ->
            assertEquals(version, db.version)
            db.rawQuery("SELECT payload FROM app_settings WHERE id=1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("{\"locale\":\"es\"}", it.getString(0))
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
}
