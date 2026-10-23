package dev.trainingplus.feature.share

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PrivacyZoneEditor(
    zones: List<PrivacyZone>,
    spanish: Boolean,
) {
    val context = LocalContext.current
    val resources = remember(context, spanish) { shareResources(context, spanish) }
    val scope = rememberCoroutineScope()
    var latitude by rememberSaveable { mutableStateOf("") }
    var longitude by rememberSaveable { mutableStateOf("") }
    var radius by rememberSaveable { mutableStateOf("200") }
    var invalid by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    fun save(
        zone: PrivacyZone,
        remove: Boolean,
    ) {
        saving = true
        saveError = false
        saved = false
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ShareStore(context).use {
                        if (remove) it.removePrivacyZone(zone) else it.addPrivacyZone(zone)
                    }
                }
                withContext(Dispatchers.Main.immediate) { saved = true }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                Log.e("ShareResult", "Could not save route privacy zones", exception)
                withContext(Dispatchers.Main.immediate) { saveError = true }
            } finally {
                saving = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(resources.getString(R.string.share_privacy_title), style = MaterialTheme.typography.titleMedium)
        Text(resources.getString(R.string.share_privacy_explanation))
        zones.forEachIndexed { index, zone ->
            Text(
                resources.getString(
                    R.string.share_privacy_zone,
                    index + 1,
                    zone.latitude.toString(),
                    zone.longitude.toString(),
                    zone.radiusM.toString(),
                ),
            )
            TextButton(
                enabled = !saving,
                onClick = { save(zone, remove = true) },
                modifier = Modifier.sizeIn(minHeight = 48.dp),
            ) {
                Text(resources.getString(R.string.share_privacy_remove, index + 1))
            }
        }
        OutlinedTextField(
            value = latitude,
            onValueChange = {
                latitude = it
                invalid = false
                saved = false
            },
            label = { Text(resources.getString(R.string.share_privacy_latitude)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !saving,
        )
        OutlinedTextField(
            value = longitude,
            onValueChange = {
                longitude = it
                invalid = false
                saved = false
            },
            label = { Text(resources.getString(R.string.share_privacy_longitude)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !saving,
        )
        OutlinedTextField(
            value = radius,
            onValueChange = {
                radius = it
                invalid = false
                saved = false
            },
            label = { Text(resources.getString(R.string.share_privacy_radius)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !saving,
        )
        if (invalid) Text(resources.getString(R.string.share_privacy_invalid), color = MaterialTheme.colorScheme.error)
        if (saveError) Text(resources.getString(R.string.share_privacy_save_error), color = MaterialTheme.colorScheme.error)
        if (saved) Text(resources.getString(R.string.share_privacy_saved))
        Button(
            enabled = !saving,
            modifier = Modifier.sizeIn(minHeight = 48.dp),
            onClick = {
                val zone =
                    try {
                        PrivacyZone(
                            latitude.trim().replace(',', '.').toDouble(),
                            longitude.trim().replace(',', '.').toDouble(),
                            radius.trim().replace(',', '.').toDouble(),
                        )
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                invalid = zone == null
                if (zone != null) save(zone, remove = false)
            },
        ) {
            Text(resources.getString(if (saving) R.string.share_privacy_saving else R.string.share_privacy_add))
        }
    }
}
