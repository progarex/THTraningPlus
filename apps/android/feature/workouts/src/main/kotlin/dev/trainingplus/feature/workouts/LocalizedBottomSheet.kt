package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.trainingplus.core.designsystem.OpenTrainingSheet

/** Workouts-module shortcut for the shared [OpenTrainingSheet] (slide-up panel with title and "X"). */
@Composable
internal fun LocalizedBottomSheet(
    title: String,
    onDismissRequest: () -> Unit,
    tag: String = "options-sheet",
    closeTag: String = "$tag-close",
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    dev.trainingplus.core.designsystem.LocalizedBottomSheet(
        title = title,
        onDismissRequest = onDismissRequest,
        closeLabel = stringResource(R.string.search_close),
        tag = tag,
        closeTag = closeTag,
        scrollable = scrollable,
        content = content,
    )
}
