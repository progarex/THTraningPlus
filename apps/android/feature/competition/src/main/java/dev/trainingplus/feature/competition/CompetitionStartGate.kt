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
        validCompetitionLabels(workoutTitle, athlete, category)

internal fun validCompetitionLabels(
    workoutTitle: String,
    athlete: String,
    category: String,
): Boolean = workoutTitle.trim().length in 1..160 && athlete.trim().length in 1..80 && category.trim().length <= 80
