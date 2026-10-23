package dev.trainingplus.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun OpenTrainingTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) OpenTrainingDarkColors else OpenTrainingLightColors,
        typography = OpenTrainingTypography,
        content = content,
    )
}
