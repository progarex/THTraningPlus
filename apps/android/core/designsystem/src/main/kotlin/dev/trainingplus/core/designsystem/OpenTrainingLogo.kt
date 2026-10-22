package dev.trainingplus.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun OpenTrainingLogo(modifier: Modifier = Modifier) {
    val darkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Image(
        painter = painterResource(if (darkSurface) R.drawable.logo_horizontal_on_dark else R.drawable.logo_horizontal),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier.widthIn(max = 194.dp).height(32.dp),
    )
}
