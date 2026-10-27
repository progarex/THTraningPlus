package dev.trainingplus.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Shared by workout results and GPS summaries, which live in separate feature modules. */
@Composable
fun ResultDescriptionButton(
    title: String,
    description: String?,
    spanish: Boolean,
) {
    if (description.isNullOrBlank()) return
    var expanded by rememberSaveable(title, description) { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("result-description-button")) {
        Icon(Icons.Default.Info, if (spanish) "Descripción del entrenamiento" else "Workout description")
    }
    if (expanded) {
        LocalizedBottomSheet(
            title = title,
            onDismissRequest = { expanded = false },
            closeLabel = if (spanish) "Cerrar" else "Close",
            tag = "result-description-sheet",
        ) {
            Text(description)
        }
    }
}
