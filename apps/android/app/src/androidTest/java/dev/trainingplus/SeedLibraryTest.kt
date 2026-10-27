package dev.trainingplus

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.domain.ExpansionLibrary
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.feature.workouts.LibraryState
import dev.trainingplus.feature.workouts.find
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.system.measureNanoTime

@RunWith(AndroidJUnit4::class)
class SeedLibraryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "seed-${UUID.randomUUID()}.db"
    private val database = JournalDatabase.open(context, name)

    @After
    fun cleanUp() {
        database.close()
        context.deleteDatabase(name)
    }

    private fun source(): String =
        context.assets.open("opentraining_workout_library.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test
    fun firstLaunchImportsAssetExactlyOnceWithoutChangingSettings() {
        val original = """{"locale":"es","unit":"lb","theme":"light"}"""
        database.settings().write(AppSettingsRow(payload = original))
        assertTrue(BundledLibrary.importOnce(database, ::source))
        assertFalse(BundledLibrary.importOnce(database) { error("Seed must not be reread after import") })
        assertEquals(LibraryRules.decode(source()).workouts.size, database.library().workouts().size)
        assertEquals(LibraryRules.decode(source()).movements.size, database.library().movements().size)
        assertEquals(original, database.settings().read())
        assertEquals(1, database.library().seedVersion())
    }

    @Test
    fun expansionAddsThreeHundredSessionsOnceAndKeepsTheSeed() {
        assertFalse("Expansion waits for the canonical seed", BundledLibrary.importExpansion(database))
        BundledLibrary.importOnce(database, ::source)
        val seed = LibraryRules.decode(source())
        assertTrue(BundledLibrary.importExpansion(database))
        assertFalse(BundledLibrary.importExpansion(database))
        assertEquals(seed.workouts.size + ExpansionLibrary.workouts.size, database.library().workouts().size)
        assertEquals(seed.movements.size + ExpansionLibrary.movements.size, database.library().movements().size)
        assertEquals(1, database.library().seedVersion())
        val library = BundledLibrary.read(database)
        assertTrue(library.workouts.any { it.id == "xp-bb-001" && it.blocks.first().label == "Warm-up" })
        assertEquals(
            seed.workouts.map { it.id }.sorted(),
            library.workouts.map { it.id }.filter { id -> seed.workouts.any { it.id == id } }.sorted(),
        )
    }

    @Test
    fun invalidLibraryNeverCommitsPartialRowsOrImportMarker() {
        var rejected = false
        try {
            BundledLibrary.importOnce(database) {
                source().replace("\"movement\": \"thruster\"", "\"movement\": \"unknown\"")
            }
        } catch (error: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Unknown movement must be rejected", rejected)
        assertTrue(database.library().workouts().isEmpty())
        assertTrue(database.library().movements().isEmpty())
        assertEquals(null, database.library().seedVersion())
        assertTrue(BundledLibrary.importOnce(database, ::source))
    }

    @Test
    fun bilingualAccentInsensitiveSearchAndCombinedFiltersFinishUnder500Milliseconds() {
        BundledLibrary.importOnce(database, ::source)
        val library = BundledLibrary.read(database)
        val state =
            LibraryState(
                loading = false,
                workouts = library.workouts,
                movements = library.movements.associateBy { it.key },
                search = database.library().workouts().associate { it.id to it.searchText },
            )
        val movement = library.movements.first { it.key == "air_squat" }
        for (query in listOf("amber", movement.nameEn, movement.nameEs, "SENTADILLA")) {
            val duration =
                measureNanoTime {
                    val results = state.find(query, null, null, null)
                    assertTrue("No results for $query", results.isNotEmpty())
                    if (query == "amber") assertTrue(results.any { it.id == "amber-circuit" })
                }
            assertTrue("Search '$query' took ${duration / 1_000_000} ms", duration < 500_000_000)
        }
        val filtered = state.find("amber", "CLASSIC", "TIME", "short")
        assertTrue(filtered.any { it.id == "amber-circuit" })
        assertTrue(state.find("amber", "ENGINE", null, null).isEmpty())
        assertEquals("sentadilla", LibraryRules.searchable("SENTADILLA"))
    }
}
