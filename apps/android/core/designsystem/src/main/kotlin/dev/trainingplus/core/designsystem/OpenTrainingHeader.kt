package dev.trainingplus.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** App-scoped trailing action, also inherited by standalone offline screens. */
val LocalOpenTrainingHeaderAction = staticCompositionLocalOf<@Composable RowScope.() -> Unit> { {} }

@Composable
fun OpenTrainingHeader(
    statusLabel: String,
    @DrawableRes iconRes: Int? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = homeDesignColors
    Row(
        modifier.fillMaxWidth().testTag("app-header")
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        OpenTrainingLogo(
            modifier = Modifier.weight(1f, fill = false).height(30.dp),
            background = MaterialTheme.colorScheme.background,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            actions()
            LocalOpenTrainingHeaderAction.current(this)
            OpenTrainingChip(
                text = statusLabel,
                background = colors.muted,
                ink = colors.ink2,
                icon = iconRes,
                modifier = Modifier.heightIn(min = 32.dp).testTag("app-header-status"),
            )
        }
    }
}

@Composable
fun OpenTrainingChip(
    text: String,
    background: Color,
    ink: Color,
    @DrawableRes icon: Int? = null,
    modifier: Modifier = Modifier,
    iconSize: Dp = 16.dp,
) {
    Row(
        modifier.background(background, RoundedCornerShape(8.dp)).heightIn(min = 24.dp).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(iconSize), tint = ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelSmall)
    }
}
