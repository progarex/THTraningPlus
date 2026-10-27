package dev.trainingplus.feature.workouts

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingChip

@Composable
internal fun HomeCard(
    modifier: Modifier = Modifier,
    gap: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenTrainingCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}

@Composable
internal fun HomeIconBox(
    @DrawableRes icon: Int,
    background: Color,
    tint: Color,
    boxSize: Dp = 40.dp,
    iconSize: Dp = 22.dp,
) {
    Box(Modifier.size(boxSize).background(background, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(iconSize), tint = tint)
    }
}

@Composable
internal fun HomeChip(
    text: String,
    background: Color,
    ink: Color,
    @DrawableRes icon: Int? = null,
    modifier: Modifier = Modifier,
    iconSize: Dp = 16.dp,
) {
    OpenTrainingChip(text, background, ink, icon, modifier, iconSize)
}

@Composable
internal fun HomeSectionHeader(
    title: String,
    action: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        action()
    }
}
