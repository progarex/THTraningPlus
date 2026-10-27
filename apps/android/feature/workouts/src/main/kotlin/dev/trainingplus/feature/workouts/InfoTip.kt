package dev.trainingplus.feature.workouts

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag

/** Small info icon that keeps longer explanations out of crowded forms. */
@Composable
internal fun InfoTip(
    explanation: String,
    description: String = "Information",
) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.Info, contentDescription = description)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text("OK") } },
            text = { Text(explanation) },
        )
    }
}

/** Marks scanned quick-log workouts (never ranked) or hybrid events (ranked only in Personal bests). */
@Composable
internal fun FreeformBadge(
    spanish: Boolean,
    hybrid: Boolean = false,
) {
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            if (hybrid) {
                wording(spanish, "Hybrid event · Personal bests", "Evento híbrido · Mejores marcas")
            } else {
                wording(spanish, "Quick log · not ranked", "Registro rápido · sin récords")
            },
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            modifier = androidx.compose.ui.Modifier.testTag(if (hybrid) "hybrid-badge" else "freeform-badge"),
        )
        InfoTip(
            if (hybrid) {
                wording(
                    spanish,
                    "Log your race or full-simulation finish time. Your fastest time appears under Results › Personal bests › Hybrid.",
                    "Registra tu tiempo de carrera o simulación completa. " +
                        "Tu mejor tiempo aparece en Resultados › Mejores marcas › Híbrido.",
                )
            } else {
                wording(
                    spanish,
                    "Scanned from a photo. Only the overall result is tracked; movement names vary, so it never counts as a PR.",
                    "Escaneado de una foto. Solo se registra el resultado global; los nombres varían, así que nunca cuenta como récord.",
                )
            },
        )
    }
}
