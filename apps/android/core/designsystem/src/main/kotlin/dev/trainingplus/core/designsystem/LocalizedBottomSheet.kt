package dev.trainingplus.core.designsystem

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

/** Localized sheet entry point shared by independent feature modules. */
@Composable
fun LocalizedBottomSheet(
    title: String,
    onDismissRequest: () -> Unit,
    closeLabel: String,
    tag: String = "options-sheet",
    closeTag: String = "$tag-close",
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenTrainingSheet(
        title = title,
        onClose = onDismissRequest,
        closeLabel = closeLabel,
        tag = tag,
        closeTag = closeTag,
        scrollable = scrollable,
        content = content,
    )
}
