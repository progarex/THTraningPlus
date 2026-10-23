package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalizedBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration) {
            content()
        }
    }
}
