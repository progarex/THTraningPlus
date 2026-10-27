package dev.trainingplus.feature.competition

internal fun canStartCompetitionRecording(
    cameraReady: Boolean,
    cameraGranted: Boolean,
    microphoneGranted: Boolean,
    silent: Boolean,
    timerValid: Boolean,
    workoutTitle: String,
    athlete: String,
    category: String,
): Boolean =
    cameraReady && cameraGranted && (microphoneGranted || silent) && timerValid &&
        workoutTitle.isNotBlank() && athlete.isNotBlank() && category.isNotBlank()
