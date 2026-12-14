package dev.trainingplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalDayPersistenceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "journal-days-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, JournalDatabase::class.java)

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun migratingFifteenToSixteenPreservesJournalAndAddsEmptyDayCanvases() {
        val movement = """{"key":"user-wall-ball","nameEn":"Wall ball","nameEs":"Wall ball","measure":"REPS","category":"USER"}"""
        helper.createDatabase(name, 15).use { db ->
            db.execSQL("INSERT INTO app_settings VALUES (1, 'settings')")
            db.execSQL("INSERT INTO local_profile VALUES (1, 'profile')")
            db.execSQL("INSERT INTO library_movements VALUES ('user-wall-ball', ?)", arrayOf(movement))
            db.execSQL(
                "INSERT INTO training_results(id,savedAt,payload,localDate,zoneId,startedAt,endedAt," +
                    "durationSec,distanceM,prCount,workoutId,metadataDerived) " +
                    "VALUES('journal-2026-12-14',1,'unchanged score','2026-12-14','UTC',1000,2000,1,0,1,'workout',0)",
            )
        }
        helper.runMigrationsAndValidate(name, 16, true, MIGRATION_15_16).use { db ->
            db.query("SELECT count(*) FROM journal_days").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
            db.query("SELECT payload FROM library_movements WHERE id = 'user-wall-ball'").use {
                assertTrue(it.moveToFirst())
                assertEquals(movement, it.getString(0))
            }
            db.query("SELECT payload, prCount FROM training_results WHERE id = 'journal-2026-12-14'").use {
                assertTrue(it.moveToFirst())
                assertEquals("unchanged score", it.getString(0))
                assertEquals(1, it.getInt(1))
            }
            db.execSQL("INSERT INTO journal_days VALUES ('2026-12-14', 'canvas', 5, 'journal-2026-12-14')")
        }
        val database = JournalDatabase.open(context, name)
        try {
            assertEquals("settings", database.settings().read())
            assertEquals("profile", database.training().profile())
            val day = requireNotNull(database.journal().day("2026-12-14"))
            assertEquals("canvas", day.payload)
            assertEquals("journal-2026-12-14", day.resultId)
        } finally {
            database.close()
        }
    }

    @Test
    fun dayCanvasesUpsertObserveAndFollowTheirResult() {
        val database = JournalDatabase.open(context, name)
        try {
            val dao = database.journal()
            assertNull(dao.day("2026-12-13"))
            dao.upsert(JournalDayRow("2026-12-13", "draft", 1))
            dao.upsert(JournalDayRow("2026-12-13", "saved", 2, "journal-2026-12-13"))
            dao.upsert(JournalDayRow("2026-12-14", "today", 3))
            assertEquals(JournalDayRow("2026-12-13", "saved", 2, "journal-2026-12-13"), runBlocking { dao.observe("2026-12-13").first() })

            dao.deleteForResult("journal-2026-12-13")
            assertNull(dao.day("2026-12-13"))
            assertEquals("today", dao.day("2026-12-14")?.payload)

            dao.delete("2026-12-14")
            assertNull(runBlocking { dao.observe("2026-12-14").first() })

            dao.upsert(JournalDayRow("2026-12-12", "local", 4))
            database.clearAllTables()
            assertNull(dao.day("2026-12-12"))
        } finally {
            database.close()
        }
    }
}
