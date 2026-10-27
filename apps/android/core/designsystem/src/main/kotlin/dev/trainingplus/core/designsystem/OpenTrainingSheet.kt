package dev.trainingplus.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The single "more options" surface of the app: slides up from the bottom, opens fully expanded, has a titled
 * header with an "X" close button and scrolls its content. Use it for every secondary/advanced options panel so
 * filters, timer setup, export settings, etc. look and behave the same everywhere.
 *
 * The caller's LocalContext/LocalConfiguration are re-provided because the sheet lives in its own window and would
 * otherwise lose the in-app language override.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTrainingSheet(
    title: String?,
    onClose: () -> Unit,
    closeLabel: String,
    modifier: Modifier = Modifier,
    tag: String = "options-sheet",
    closeTag: String = "$tag-close",
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier.testTag(tag),
    ) {
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides configuration) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title.orEmpty(),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onClose, modifier = Modifier.testTag(closeTag)) {
                        Icon(Icons.Default.Close, closeLabel)
                    }
                }
                val body = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
                Column(
                    body.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}
