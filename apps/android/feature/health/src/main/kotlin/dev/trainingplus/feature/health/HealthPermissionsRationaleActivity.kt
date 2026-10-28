package dev.trainingplus.feature.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale

class HealthPermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Text(stringResource(R.string.health_title), style = MaterialTheme.typography.headlineSmall)
                    HealthRationale(Locale.getDefault().toLanguageTag())
                    TextButton(onClick = { finish() }) { Text(stringResource(R.string.health_close)) }
                }
            }
        }
    }
}
