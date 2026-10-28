package dev.trainingplus.feature.health

import android.content.Context
import android.content.pm.PackageManager
import androidx.health.connect.client.records.ExerciseSessionRecord
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.database.HealthJournalActivity
import dev.trainingplus.core.database.HealthWorkoutKind
import dev.trainingplus.core.domain.LibraryRules
import java.util.Locale

internal object HealthJournalMapping {
    fun activities(
        context: Context,
        rows: List<HealthActivityRow>,
    ): List<HealthJournalActivity> {
        val sources = rows.map { it.origin }.distinct().associateWith { sourceName(context, it) }
        return HealthImportPolicy.preferredActivities(rows).map { row ->
            HealthJournalActivity(
                row,
                kind(row),
                row.title?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
                    ?: defaultName(context, row.exerciseType),
                sources.getValue(row.origin),
            )
        }
    }

    fun kind(row: HealthActivityRow): HealthWorkoutKind =
        when (row.exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL ->
                HealthWorkoutKind.RUNNING
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> HealthWorkoutKind.WALKING
            ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT -> {
                val title = " " + LibraryRules.searchable(row.title.orEmpty()).replace(Regex("[^a-z0-9]+"), " ").trim() + " "
                if (listOf("trail run", "trail running", "carrera de montana", "cursa de muntanya", "corsa in montagna")
                        .any { " $it " in title }
                ) {
                    HealthWorkoutKind.RUNNING
                } else {
                    HealthWorkoutKind.OTHER
                }
            }
            else -> HealthWorkoutKind.OTHER
        }

    fun defaultName(
        context: Context,
        type: Int,
    ): String = typeNames[type] ?: context.getString(exerciseNameResource(type))

    private val typeNames =
        mapOf(
            ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON to "Badminton",
            ExerciseSessionRecord.EXERCISE_TYPE_BASEBALL to "Baseball",
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL to "Basketball",
            ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP to "Boot camp",
            ExerciseSessionRecord.EXERCISE_TYPE_BOXING to "Boxing",
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS to "Calisthenics",
            ExerciseSessionRecord.EXERCISE_TYPE_CRICKET to "Cricket",
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING to "Dancing",
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL to "Elliptical",
            ExerciseSessionRecord.EXERCISE_TYPE_EXERCISE_CLASS to "Exercise class",
            ExerciseSessionRecord.EXERCISE_TYPE_FENCING to "Fencing",
            ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AMERICAN to "American football",
            ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AUSTRALIAN to "Australian football",
            ExerciseSessionRecord.EXERCISE_TYPE_FRISBEE_DISC to "Frisbee",
            ExerciseSessionRecord.EXERCISE_TYPE_GOLF to "Golf",
            ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING to "Guided breathing",
            ExerciseSessionRecord.EXERCISE_TYPE_GYMNASTICS to "Gymnastics",
            ExerciseSessionRecord.EXERCISE_TYPE_HANDBALL to "Handball",
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to "HIIT",
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING to "Hiking",
            ExerciseSessionRecord.EXERCISE_TYPE_ICE_HOCKEY to "Ice hockey",
            ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING to "Ice skating",
            ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS to "Martial arts",
            ExerciseSessionRecord.EXERCISE_TYPE_PADDLING to "Paddling",
            ExerciseSessionRecord.EXERCISE_TYPE_PARAGLIDING to "Paragliding",
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES to "Pilates",
            ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL to "Racquetball",
            ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING to "Rock climbing",
            ExerciseSessionRecord.EXERCISE_TYPE_ROLLER_HOCKEY to "Roller hockey",
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING to "Rowing",
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to "Rowing machine",
            ExerciseSessionRecord.EXERCISE_TYPE_RUGBY to "Rugby",
            ExerciseSessionRecord.EXERCISE_TYPE_SAILING to "Sailing",
            ExerciseSessionRecord.EXERCISE_TYPE_SCUBA_DIVING to "Scuba diving",
            ExerciseSessionRecord.EXERCISE_TYPE_SKATING to "Skating",
            ExerciseSessionRecord.EXERCISE_TYPE_SKIING to "Skiing",
            ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING to "Snowboarding",
            ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING to "Snowshoeing",
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER to "Soccer",
            ExerciseSessionRecord.EXERCISE_TYPE_SOFTBALL to "Softball",
            ExerciseSessionRecord.EXERCISE_TYPE_SQUASH to "Squash",
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING to "Stair climbing",
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE to "Stair climbing machine",
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING to "Stretching",
            ExerciseSessionRecord.EXERCISE_TYPE_SURFING to "Surfing",
            ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS to "Table tennis",
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS to "Tennis",
            ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL to "Volleyball",
            ExerciseSessionRecord.EXERCISE_TYPE_WATER_POLO to "Water polo",
            ExerciseSessionRecord.EXERCISE_TYPE_WHEELCHAIR to "Wheelchair",
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA to "Yoga",
        )

    fun sourceName(
        context: Context,
        origin: String,
    ): String {
        if (origin.startsWith("com.garmin.")) return "Garmin"
        return try {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(origin, 0))
                .toString().trim().take(80).ifBlank { "Health Connect" }
        } catch (_: PackageManager.NameNotFoundException) {
            "Health Connect"
        }
    }

    fun canonicalActivities(
        context: Context,
        rows: List<HealthActivityRow>,
    ): List<HealthJournalActivity> {
        val configuration = android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        return activities(context.createConfigurationContext(configuration), rows)
    }
}

internal fun exerciseNameResource(type: Int): Int =
    when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> R.string.health_running
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> R.string.health_walking
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> R.string.health_cycling
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        -> R.string.health_swimming
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
        -> R.string.health_strength
        else -> R.string.health_activity
    }
