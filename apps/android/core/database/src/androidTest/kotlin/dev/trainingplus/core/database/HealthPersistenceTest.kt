package dev.trainingplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
class HealthPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "health-${UUID.randomUUID()}.db"

    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            JournalDatabase::class.java.canonicalName!!,
            FrameworkSQLiteOpenHelperFactory(),
        )

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun migrationFromElevenPreservesJournalAndPrograms() {
        helper.createDatabase(name, 11).apply {
            execSQL("INSERT INTO app_settings VALUES (1, 'settings')")
            execSQL("INSERT INTO local_profile VALUES (1, 'profile')")
            execSQL("INSERT INTO log_drafts VALUES ('draft', 'draft payload')")
            execSQL(
                "INSERT INTO training_results(id,savedAt,payload,localDate,zoneId,startedAt,endedAt," +
                    "durationSec,distanceM,prCount,workoutId,metadataDerived) " +
                    "VALUES('manual',1,'unchanged score','2026-10-28','UTC',1000,2000,1,100,2,'workout',0)",
            )
            execSQL("INSERT INTO programs VALUES ('p','program','description','running','beginner',1,1,'local',1,0,1,1)")
            execSQL("INSERT INTO enrollments VALUES ('e','p','2026-10-28','active',1,1)")
            execSQL("INSERT INTO session_completions VALUES ('c','e','session','manual',1,0)")
            close()
        }
        helper.runMigrationsAndValidate(name, 12, true, MIGRATION_11_12).close()
        val db = JournalDatabase.open(context, name)
        try {
            assertEquals("settings", db.settings().read())
            assertEquals("profile", db.training().profile())
            assertEquals("draft payload", db.training().drafts().single().payload)
            val manual = db.training().results().single()
            assertEquals("unchanged score", manual.payload)
            assertEquals(2, manual.prCount)
            val row = activity()
            db.health().applySync(listOf(row), emptySet(), false, HealthSyncRow(enabled = true, token = "token"))
            db.health().link(row.id, manual.id)
            assertEquals(manual, db.training().results().single())
            assertEquals(manual.id, db.health().activities().single().manualResultId)
            db.health().disconnect(true)
            assertEquals(manual, db.training().results().single())
            db.openHelper.readableDatabase.query("SELECT count(*) FROM session_completions").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun migrationFromTwelvePreservesHealthCacheAndJournal() {
        helper.createDatabase(name, 12).apply {
            execSQL("INSERT INTO app_settings VALUES (1, 'settings')")
            execSQL(
                "INSERT INTO health_activities VALUES " +
                    "('health','garmin',NULL,'Yoga',83,1000,2000,12.5,120,160,30,100,NULL)",
            )
            execSQL("INSERT INTO health_sync VALUES (1,1,'checkpoint','permissions',2000,1000)")
            close()
        }
        helper.runMigrationsAndValidate(name, 13, true, MIGRATION_12_13).close()
        val db = JournalDatabase.open(context, name)
        try {
            assertEquals("settings", db.settings().read())
            val row = db.health().activities().single()
            assertEquals("Yoga", row.title)
            assertEquals(120L, row.averageHeartRate)
            assertEquals(160L, row.maximumHeartRate)
            assertEquals(100L, row.steps)
            assertEquals(30.0, row.activeKilocalories)
            assertEquals(12.5, row.distanceMeters)
            assertNull(row.runningEffortsPayload)
            assertNull(db.health().sync()!!.token)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrationFromFourteenPreservesAllMeasurementsAndRestartsThePermissionScopedStream() {
        val imported =
            """{"healthConnect":{"recordId":"health","origin":"source","averageHeartRate":142,"maximumHeartRate":170,"steps":4200,""" +
                """"activeKilocalories":360.0,"runningEfforts":[]},"notes":"keep","blocks":[{"score":"unchanged"}]}"""
        val manual = """{ "healthConnect": null, "notes": "manual unchanged" }"""
        helper.createDatabase(name, 14).apply {
            execSQL(
                "INSERT INTO health_activities VALUES " +
                    "('health','source',NULL,'Run',56,1000,2000,5000,142,170,360,4200,'manual','[]')",
            )
            execSQL("INSERT INTO health_sync VALUES (1,1,'legacy-token','legacy-permissions',2000,1000)")
            execSQL("INSERT INTO training_results(id,savedAt,payload) VALUES('imported',2000,?)", arrayOf(imported))
            execSQL("INSERT INTO training_results(id,savedAt,payload) VALUES('manual',2000,?)", arrayOf(manual))
            close()
        }
        helper.runMigrationsAndValidate(name, 15, true, MIGRATION_14_15).use { db ->
            db.query(
                "SELECT averageHeartRate,maximumHeartRate,steps,distanceMeters,activeKilocalories,manualResultId FROM health_activities",
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(142L, it.getLong(0))
                assertEquals(170L, it.getLong(1))
                assertEquals(4200L, it.getLong(2))
                assertEquals(5000.0, it.getDouble(3), 0.0)
                assertEquals(360.0, it.getDouble(4), 0.0)
                assertEquals("manual", it.getString(5))
            }
            db.query("SELECT payload FROM training_results WHERE id = 'imported'").use {
                assertTrue(it.moveToFirst())
                assertEquals(imported, it.getString(0))
            }
            db.query("SELECT payload FROM training_results WHERE id = 'manual'").use {
                assertTrue(it.moveToFirst())
                assertEquals(manual, it.getString(0))
            }
            db.query("SELECT enabled,token,permissions,readFromMillis FROM health_sync").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
                assertTrue(it.isNull(1))
                assertEquals("", it.getString(2))
                assertEquals(1000L, it.getLong(3))
            }
        }
    }

    @Test
    fun suppressionSurvivesReconciliationAndDisconnectUntilExplicitRemoval() {
        val db = JournalDatabase.open(context, name)
        try {
            val dao = db.health()
            val row = activity()
            val state = HealthSyncRow(enabled = true, token = "one")
            dao.applySync(listOf(row), emptySet(), true, state)
            assertNull(dao.activities().single().steps)
            val mirror = row.copy(id = "mirror", origin = "other.source")
            dao.applySync(listOf(mirror), emptySet(), false, state)
            dao.remove(row.id)
            dao.applySync(listOf(row, mirror), emptySet(), true, state.copy(token = "two"))
            assertTrue(dao.activities().isEmpty())
            assertTrue(dao.suppressed(row.id))
            assertTrue(dao.suppressed(mirror.id))
            dao.disconnect(false)
            assertFalse(dao.sync()!!.enabled)
            assertTrue(dao.suppressed(row.id))
            dao.disconnect(true)
            assertFalse(dao.suppressed(row.id))
        } finally {
            db.close()
        }
    }

    @Test
    fun failedBatchRollsBackRowsAndChangeToken() {
        val db = JournalDatabase.open(context, name)
        try {
            val dao = db.health()
            val state = HealthSyncRow(enabled = true, token = "one")
            dao.applySync(listOf(activity()), emptySet(), true, state)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_health BEFORE INSERT ON health_activities BEGIN SELECT RAISE(ABORT, 'test'); END",
            )
            try {
                dao.applySync(listOf(activity().copy(id = "new")), setOf("health"), false, state.copy(token = "two"))
            } catch (_: android.database.sqlite.SQLiteException) {
                // Assert transaction rollback below.
            }
            assertEquals("one", dao.sync()!!.token)
            assertEquals("health", dao.activities().single().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun partialRevocationRemovesOnlyDeniedMeasurements() {
        val db = JournalDatabase.open(context, name)
        try {
            val dao = db.health()
            val row =
                activity().copy(
                    averageHeartRate = 120,
                    maximumHeartRate = 160,
                    activeKilocalories = 100.0,
                    steps = 1000,
                    distanceMeters = 2000.0,
                    runningEffortsPayload = """[{"targetId":"1k","seconds":300}]""",
                )
            dao.applySync(listOf(row), emptySet(), true, HealthSyncRow(enabled = true))
            dao.clearRevokedMetrics(heartRate = false, energy = false, steps = true, distance = true)
            val cached = dao.activities().single()
            assertNull(cached.averageHeartRate)
            assertNull(cached.maximumHeartRate)
            assertNull(cached.activeKilocalories)
            assertEquals(1000L, cached.steps)
            assertEquals(2000.0, cached.distanceMeters)
            assertEquals(row.runningEffortsPayload, cached.runningEffortsPayload)
            dao.clearRevokedMetrics(heartRate = true, energy = true, steps = true, distance = false)
            assertNull(dao.activities().single().runningEffortsPayload)
            assertNull(dao.activities().single().distanceMeters)
        } finally {
            db.close()
        }
    }

    @Test
    fun removingAnImportDoesNotSuppressDifferentSportsOrNestedActivities() {
        val db = JournalDatabase.open(context, name)
        try {
            val dao = db.health()
            val run = activity().copy(endMillis = 3_601_000, exerciseType = 1)
            val warmup = run.copy(id = "warmup", origin = "other", endMillis = 601_000)
            val cycle = run.copy(id = "cycle", origin = "phone", exerciseType = 2)
            dao.applySync(listOf(run, warmup, cycle), emptySet(), true, HealthSyncRow(enabled = true))
            dao.remove(run.id)
            assertEquals(setOf("warmup", "cycle"), dao.activities().map { it.id }.toSet())
            assertFalse(dao.suppressed("warmup"))
            assertFalse(dao.suppressed("cycle"))
        } finally {
            db.close()
        }
    }

    @Test
    fun repeatedImportsUpdatesAndSourceDeletionAreIdempotent() {
        val db = JournalDatabase.open(context, name)
        try {
            val dao = db.health()
            val state = HealthSyncRow(enabled = true, token = "one")
            dao.applySync(listOf(activity()), emptySet(), true, state)
            dao.applySync(listOf(activity()), emptySet(), false, state)
            assertEquals(1, dao.activities().size)
            val updated = activity().copy(averageHeartRate = 125, steps = 42)
            dao.applySync(listOf(updated), emptySet(), false, state.copy(token = "two"))
            assertEquals(updated, dao.activities().single())
            dao.applySync(emptyList(), setOf(updated.id), false, state.copy(token = "three"))
            assertTrue(dao.activities().isEmpty())
            assertEquals("three", dao.sync()!!.token)
        } finally {
            db.close()
        }
    }

    private fun activity() =
        HealthActivityRow(
            "health", "source.package", null, null, 0, 1000, 2000, null, null, null, null, null,
        )
}
