package dev.trainingplus.feature.competition

/** Only these simple timers are interpreted. Map all other workout formats to UNKNOWN. */
enum class CompetitionTimerKind { COUNT_UP, COUNT_DOWN, UNKNOWN }

data class CompetitionWorkoutSnapshot(
    val id: String,
    val title: String,
    val description: String,
    val timerKind: CompetitionTimerKind = CompetitionTimerKind.UNKNOWN,
    val durationMillis: Long? = null,
    val payload: String? = null,
    val intervalMillis: Long? = null,
    val restMillis: Long? = null,
    val rounds: Int? = null,
)

enum class AttemptState { PREPARING, RECORDING, FINALIZING, SAVED, INTERRUPTED, ERROR }

enum class CompetitionTimerPosition { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

enum class CompetitionVideoOrientation { PORTRAIT, LANDSCAPE }

enum class CompetitionOverlaySize(val scale: Float) { SMALL(.75f), MEDIUM(1f), LARGE(1.25f) }

data class CompetitionOverlayOptions(
    val timerSize: CompetitionOverlaySize = CompetitionOverlaySize.MEDIUM,
    val timerBackground: Boolean = true,
    val identityPosition: CompetitionTimerPosition = CompetitionTimerPosition.TOP_LEFT,
    val identitySize: CompetitionOverlaySize = CompetitionOverlaySize.MEDIUM,
    val identityBackground: Boolean = true,
)

data class CompetitionAttempt(
    val id: String,
    val athlete: String,
    val category: String,
    val workout: CompetitionWorkoutSnapshot,
    val timerKind: CompetitionTimerKind,
    val timerDurationMillis: Long?,
    val quality: String,
    val audio: Boolean,
    val createdAtMillis: Long,
    val state: AttemptState,
    val videoUri: String? = null,
    val published: Boolean = false,
    val elapsedMillis: Long = 0,
    val workoutStarted: Boolean = false,
    val workoutFinished: Boolean = false,
    val detail: String? = null,
    val resultId: String? = null,
    val resultSummary: String? = null,
    val recordingDurationMillis: Long = 0,
    val countdownMillis: Long = 0,
    val workoutStartOffsetMillis: Long? = null,
    val timerPosition: CompetitionTimerPosition = CompetitionTimerPosition.TOP_LEFT,
    val pauseCount: Int = 0,
    /** Main-timer setup used for this take ("MODE|work|rest|rounds|prepare" seconds); null for legacy simple timers. */
    val clockSetup: String? = null,
    val videoOrientation: CompetitionVideoOrientation = CompetitionVideoOrientation.PORTRAIT,
    val overlayOptions: CompetitionOverlayOptions = CompetitionOverlayOptions(),
    val discardRequested: Boolean = false,
)

internal const val MAX_RECORDING_MILLIS = 60L * 60 * 1000
internal const val MAX_COUNTDOWN_MILLIS = 120_000L
internal const val MIN_FREE_BYTES = 512L * 1024 * 1024

/** Includes capture preparation and finalization, not merely the CameraX Start/Stop interval. */
fun isCompetitionRecordingActive(): Boolean = RecorderLease.hasActive()

/** Prevent recovery/re-entry from deleting a recorder's in-flight MediaStore row. */
internal object RecorderLease {
    private var id: String? = null

    @Synchronized
    fun acquire(attemptId: String) {
        check(id == null) { "Another competition recording is still finalizing" }
        id = attemptId
    }

    @Synchronized
    fun release(attemptId: String?) {
        if (id == attemptId) id = null
    }

    @Synchronized
    fun isActive(attemptId: String): Boolean = id == attemptId

    @Synchronized
    fun hasActive(): Boolean = id != null

    @Synchronized
    fun <T> withLock(action: () -> T): T = action()

    @Synchronized
    fun <T> whenIdle(action: () -> T): T {
        check(id == null) { "Stop competition recording and wait for finalization before deleting local data" }
        return action()
    }
}

internal object AttemptTransitions {
    fun canMove(
        from: AttemptState,
        to: AttemptState,
    ): Boolean =
        when (from) {
            AttemptState.PREPARING ->
                to in setOf(AttemptState.RECORDING, AttemptState.FINALIZING, AttemptState.ERROR, AttemptState.INTERRUPTED)
            AttemptState.RECORDING -> to in setOf(AttemptState.FINALIZING, AttemptState.ERROR, AttemptState.INTERRUPTED)
            AttemptState.FINALIZING -> to in setOf(AttemptState.SAVED, AttemptState.ERROR, AttemptState.INTERRUPTED)
            else -> false
        }
}
