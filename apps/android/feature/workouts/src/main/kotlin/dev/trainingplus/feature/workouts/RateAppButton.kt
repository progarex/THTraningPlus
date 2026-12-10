package dev.trainingplus.feature.workouts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton

internal const val PLAY_STORE_LISTING = "https://play.google.com/store/apps/details?id=dev.trainingplus.journal"

internal fun openPlayStoreListing(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_LISTING)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent(intent).setPackage("com.android.vending"))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(intent)
    }
}

@Composable
fun RateAppButton() {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    Column {
        OpenTrainingOutlinedButton(
            onClick = {
                failed = false
                try {
                    openPlayStoreListing(context)
                } catch (_: ActivityNotFoundException) {
                    failed = true
                } catch (_: SecurityException) {
                    failed = true
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("settings-rate"),
        ) { Text(stringResource(R.string.rate_us)) }
        if (failed) {
            Text(
                stringResource(R.string.rate_us_error, PLAY_STORE_LISTING),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("settings-rate-error"),
            )
        }
    }
}
