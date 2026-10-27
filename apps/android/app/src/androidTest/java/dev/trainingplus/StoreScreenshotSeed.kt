package dev.trainingplus

import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.database.freezeEnergyEstimate
import dev.trainingplus.core.domain.ClassicBenchmarks
import dev.trainingplus.core.domain.EnergyEstimates
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.MetabolicSex
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.RxSex
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingIntensity
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Seeds a realistic journal for Play Store / website screenshots. It is not a regular test: it only runs with
 * `-e storeSeed true` (optionally `-e storeLang es`) through `am instrument`, so the seeded data survives.
 */
class StoreScreenshotSeed {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val args = InstrumentationRegistry.getArguments()

    private data class Entry(
        val daysAgo: Long,
        val workout: LibraryWorkout,
        val seconds: Long = 0,
        val rounds: Int = 0,
        val extra: Int = 0,
        val kg: Double = 0.0,
        val rpe: Int? = null,
        val notes: String = "",
    )

    @Test
    fun seed() {
        assumeTrue(args.getString("storeSeed") == "true")
        val spanish = args.getString("storeLang") == "es"
        context.deleteDatabase("journal.db")
        val db = JournalDatabase.open(context)
        try {
            val profile =
                LocalProfile(
                    name = "Alex",
                    rxSex = RxSex.MALE,
                    bodyweightKg = 76.0,
                    metabolicSex = MetabolicSex.MALE,
                    ageYears = 34,
                    ageAsOf = LocalDate.now().toString(),
                    heightCm = 179.0,
                    trainingIntensity = TrainingIntensity.VIGOROUS,
                )
            db.training().saveProfile(LocalProfileRow(payload = LibraryJson.encodeToString(profile)))
            db.settings().write(AppSettingsRow(payload = """{"locale":"${if (spanish) "es" else "en"}"}"""))
            BundledLibrary.importOnce(db) { context.assets.open("opentraining_workout_library.json").bufferedReader().use { it.readText() } }
            val library = BundledLibrary.read(db).workouts
            fun lib(id: String) = library.first { it.id == id }
            fun classic(name: String) = ClassicBenchmarks.all.first { it.name.equals(name, ignoreCase = true) }
            fun note(
                en: String,
                es: String,
            ) = if (spanish) es else en

            val entries =
                listOf(
                    Entry(1, classic("Fran"), seconds = 238, rpe = 9, notes = note("Unbroken thrusters on the 21s. New PR!", "Thrusters sin parar en los 21. ¡Nuevo PR!")),
                    Entry(4, lib("granite-foundation"), kg = 140.0, rpe = 8, notes = note("Felt strong, solid depth.", "Muy fuerte, buena profundidad.")),
                    Entry(6, classic("Grace"), seconds = 161, rpe = 9),
                    Entry(8, classic("HYROX Full Simulation"), seconds = 4_895, rpe = 9, notes = note("Race pace on the runs, wall balls hurt.", "Ritmo de carrera en los tramos, los wall balls dolieron.")),
                    Entry(10, classic("Helen"), seconds = 585, rpe = 8),
                    Entry(13, classic("Murph"), seconds = 2_650, rpe = 10, notes = note("Partitioned 5-10-15 with the vest.", "Particionado 5-10-15 con chaleco.")),
                    Entry(15, classic("Fran"), seconds = 261, rpe = 9),
                    Entry(17, classic("DEKA FIT Simulation"), seconds = 3_500, rpe = 9),
                    Entry(20, lib("amber-circuit"), seconds = 840, rounds = 5, extra = 12, rpe = 7),
                    Entry(23, classic("Helen"), seconds = 612, rpe = 8),
                    Entry(27, classic("Grace"), seconds = 185, rpe = 8),
                    Entry(30, lib("pine-minutes"), seconds = 1_200, rounds = 8, extra = 6, rpe = 7),
                )
            val zone = ZoneId.systemDefault()
            db.runInTransaction {
                entries.forEachIndexed { index, entry ->
                    val date = LocalDate.now().minusDays(entry.daysAgo)
                    val savedAt = date.atTime(7, 30 + index).atZone(zone).toInstant().toEpochMilli()
                    val duration = entry.seconds.takeIf { it > 0 } ?: 2_700
                    val result =
                        TrainingResult(
                            id = "store-$index",
                            workout = entry.workout,
                            profile = profile,
                            blocks = entry.workout.blocks.map { BlockResult(score(it, entry), Division.RX) },
                            date = date.toString(),
                            savedAt = savedAt,
                            rpe = entry.rpe,
                            notes = entry.notes,
                            startedAt = savedAt - duration * 1000,
                            endedAt = savedAt,
                            zoneId = zone.id,
                            performedDurationSec = duration,
                        )
                    ScoreRules.validate(result, checkFutureDate = false)
                    val frozen = result.copy(energyEstimate = EnergyEstimates.forResult(result))
                    db.training().insertResult(TrainingResultRow(frozen.id, savedAt, LibraryJson.encodeToString(frozen)))
                }
                seedRun(db, profile, zone, LocalDate.now().minusDays(3), spanish)
            }
            SessionIndex.rebuild(db)
        } finally {
            db.close()
        }
    }

    private fun score(
        block: dev.trainingplus.core.model.WorkoutBlock,
        entry: Entry,
    ): PerformedScore {
        val rows = ScoreRules.rowCount(block) ?: 3
        return when (block.effectiveScoreType) {
            ScoreType.TIME -> PerformedScore.Time(entry.seconds)
            ScoreType.TIME_OR_REPS -> PerformedScore.Capped(true, seconds = minOf(entry.seconds, (block.timeCapSec ?: Int.MAX_VALUE).toLong()))
            ScoreType.ROUNDS_REPS -> PerformedScore.RoundsReps(entry.rounds.coerceAtLeast(1), entry.extra)
            ScoreType.ROUNDS -> PerformedScore.Count(entry.rounds.coerceAtLeast(1))
            ScoreType.REPS -> PerformedScore.Count(entry.rounds * 10 + entry.extra + 40)
            ScoreType.LOAD -> PerformedScore.Load(entry.kg.takeIf { it > 0 } ?: 80.0)
            ScoreType.LOAD_SETS -> PerformedScore.LoadSets(List(rows) { (entry.kg.takeIf { it > 0 } ?: 80.0) - (rows - 1 - it) * 5.0 })
            ScoreType.DISTANCE -> PerformedScore.Distance(2_000.0)
            ScoreType.DISTANCE_TIME -> PerformedScore.DistanceTime(2_000.0, entry.seconds.coerceAtLeast(480))
            ScoreType.CALORIES -> PerformedScore.Count(42)
            ScoreType.EACH_ROUND_REPS -> PerformedScore.RoundReps(List(rows) { 14 - it % 3 })
            ScoreType.EACH_ROUND_TIME -> PerformedScore.RoundTimes(List(rows) { 75L + it * 3 })
            ScoreType.COMPLETION -> PerformedScore.Completion(true)
        }
    }

    /** A ~6.5 km loop with rolling elevation and a slightly negative-split pace profile. */
    private fun seedRun(
        db: JournalDatabase,
        profile: LocalProfile,
        zone: ZoneId,
        date: LocalDate,
        spanish: Boolean,
    ) {
        val centerLat = 41.3880
        val centerLon = 2.1880
        val samples = 3_000
        val curve =
            List(samples + 1) { i ->
                val t = 2 * PI * i / samples
                val r = 1_000.0 * (1 + 0.16 * sin(3 * t) + 0.06 * cos(5 * t + 0.7))
                val north = r * sin(t) * 0.72
                val east = r * cos(t)
                Triple(centerLat + north / 111_320.0, centerLon + east / (111_320.0 * cos(centerLat * PI / 180)), t)
            }
        val cumulative = DoubleArray(curve.size)
        for (i in 1 until curve.size) cumulative[i] = cumulative[i - 1] + metres(curve[i - 1], curve[i])
        val total = cumulative.last()
        val start = date.atTime(18, 40).atZone(zone).toInstant().toEpochMilli()
        val id = "store-run"
        val resultId = "store-run-result"
        var t = 0L
        var distance = 0.0
        var cursor = 0
        val points = mutableListOf<TrackPointRow>()
        while (distance < total) {
            while (cursor < cumulative.size - 2 && cumulative[cursor + 1] < distance) cursor++
            val (lat, lon, angle) = curve[cursor]
            val km = distance / 1_000
            val paceSecPerKm = 318 - km * 4.5 + 9 * sin(angle * 2)
            points +=
                TrackPointRow(
                    id, points.size, lat, lon, 4f, t * 1_000_000_000,
                    altitudeM = 24 + 21 * sin(angle).let { it * it } + 6 * sin(4 * angle),
                    timestampMs = start + t * 1_000, distanceM = distance, movingMs = t * 1_000,
                )
            t += 5
            distance += 5 * 1_000 / paceSecPerKm
        }
        val elapsedMs = t * 1_000
        val workout = TrackingRules.activities.first()
        val title = if (spanish) "Rodaje por el parque" else "Evening park loop"
        val notes = if (spanish) "Buenas piernas, últimos km más rápidos." else "Legs felt good, faster last kilometres."
        val track =
            LiveTrackRow(
                id, LibraryJson.encodeToString(workout), start, elapsedMs, total, "FINISHED",
                resultId = resultId, zoneId = zone.id, endedAt = start + elapsedMs, movingMs = elapsedMs,
                sport = "free-run", title = title, notes = notes,
                profileSnapshotPayload = LibraryJson.encodeToString(profile),
            ).freezeEnergyEstimate()
        db.tracking().write(track)
        points.forEach { db.tracking().insertPoint(it) }
        val result =
            TrainingResult(
                id = resultId, workout = workout, profile = profile,
                blocks = listOf(BlockResult(PerformedScore.DistanceTime(total, elapsedMs / 1_000), Division.RX)),
                date = date.toString(), savedAt = start + elapsedMs, rpe = 6, notes = notes, trackId = id,
                startedAt = start, endedAt = start + elapsedMs, zoneId = zone.id, performedDurationSec = elapsedMs / 1_000,
            )
        ScoreRules.validate(result, checkFutureDate = false)
        val frozen = result.copy(energyEstimate = EnergyEstimates.forResult(result))
        db.training().insertResult(TrainingResultRow(resultId, frozen.savedAt, LibraryJson.encodeToString(frozen)))
    }

    private fun metres(
        a: Triple<Double, Double, Double>,
        b: Triple<Double, Double, Double>,
    ): Double {
        val r = 6_371_000.0
        val dLat = (b.first - a.first) * PI / 180
        val dLon = (b.second - a.second) * PI / 180
        val h = sin(dLat / 2).let { it * it } + cos(a.first * PI / 180) * cos(b.first * PI / 180) * sin(dLon / 2).let { it * it }
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }
}
