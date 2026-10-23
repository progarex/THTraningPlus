package dev.trainingplus.feature.workouts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LocalDataActions(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmation by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                busy = true
                scope.launch {
                    message =
                        try {
                            withContext(Dispatchers.IO) {
                                val json = viewModel.exportLocalData()
                                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use {
                                    it.write(json)
                                }
                            }
                            R.string.export_complete
                        } catch (_: Exception) {
                            R.string.data_failed
                        }
                    busy = false
                }
            }
        }
    OpenTrainingOutlinedButton(onClick = { launcher.launch("opentraining-local-data.json") }, enabled = !busy) {
        Text(stringResource(R.string.export_data))
    }
    OpenTrainingOutlinedButton(onClick = { confirmation = true }, enabled = !busy) {
        Text(stringResource(R.string.delete_local))
    }
    message?.let { Text(stringResource(it)) }
    if (confirmation) {
        AlertDialog(
            onDismissRequest = { confirmation = false },
            title = { Text(stringResource(R.string.delete_local)) },
            text = { Text(stringResource(R.string.delete_local_confirm)) },
            confirmButton = {
                OpenTrainingOutlinedButton(onClick = {
                    confirmation = false
                    busy = true
                    scope.launch {
                        message =
                            try {
                                viewModel.deleteLocalData()
                                R.string.delete_complete
                            } catch (_: Exception) {
                                R.string.data_failed
                            }
                        busy = false
                    }
                }) { Text(stringResource(R.string.delete_local)) }
            },
            dismissButton = {
                OpenTrainingOutlinedButton(onClick = { confirmation = false }) { Text(stringResource(R.string.data_cancel)) }
            },
        )
    }
}
