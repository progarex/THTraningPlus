package dev.trainingplus.feature.share

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.model.ClubLogoSnapshot
import dev.trainingplus.core.model.ClubProvenance

@Composable
fun ClubBranding(
    provenance: ClubProvenance?,
    spanish: Boolean,
) {
    if (provenance == null) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ClubIdentity(provenance.clubName, provenance.logoSnapshot, spanish)
        Text(
            (if (spanish) "WOD del club · " else "Club WOD · ") + provenance.date,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
fun ClubIdentity(
    name: String,
    logo: ClubLogoSnapshot?,
    spanish: Boolean,
) {
    val decoded = remember(logo) { logo?.let { runCatching { ClubLogoImages.decode(it) } } }
    val bitmap = decoded?.getOrNull()
    DisposableEffect(bitmap) { onDispose { bitmap?.recycle() } }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), name, Modifier.size(48.dp))
        } else if (logo == null) {
            Text(clubInitials(name), style = MaterialTheme.typography.headlineSmall)
        }
        Column {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (decoded?.isFailure == true) {
                Text(
                    if (spanish) "No se puede leer el logo guardado." else "Saved club logo cannot be read.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

fun clubInitials(name: String): String =
    name.trim().split(Regex("\\s+")).filter(String::isNotBlank).take(2).joinToString("") { it.take(1) }.uppercase()
