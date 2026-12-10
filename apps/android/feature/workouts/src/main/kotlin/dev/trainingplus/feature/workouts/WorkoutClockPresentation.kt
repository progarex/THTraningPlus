package dev.trainingplus.feature.workouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class WorkoutClockStyle(val label: Int) {
    RING(R.string.clock_style_ring),
    GYM_LED(R.string.clock_style_led),
    MINIMAL(R.string.clock_style_minimal),
}

internal enum class WorkoutClockOrientation(val label: Int) {
    AUTOMATIC(R.string.clock_orientation_auto),
    PORTRAIT(R.string.clock_orientation_portrait),
    LANDSCAPE(R.string.clock_orientation_landscape),
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun WorkoutClockPresentationOptions(
    style: WorkoutClockStyle,
    orientation: WorkoutClockOrientation,
    onStyle: (WorkoutClockStyle) -> Unit,
    onOrientation: (WorkoutClockOrientation) -> Unit,
) {
    Text(stringResource(R.string.clock_display_style), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WorkoutClockStyle.entries.forEach { choice ->
            FilterChip(
                selected = choice == style,
                onClick = { onStyle(choice) },
                label = { Text(stringResource(choice.label)) },
                modifier = Modifier.testTag("clock-style-choice-${choice.name}"),
            )
        }
    }
    Text(stringResource(R.string.clock_display_orientation), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WorkoutClockOrientation.entries.forEach { choice ->
            FilterChip(
                selected = choice == orientation,
                onClick = { onOrientation(choice) },
                label = { Text(stringResource(choice.label)) },
                modifier = Modifier.testTag("clock-orientation-${choice.name}"),
            )
        }
    }
}

@Composable
internal fun WorkoutClockFace(
    style: WorkoutClockStyle,
    phase: String,
    digits: String,
    round: String?,
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.testTag("clock-face-${style.name}"), contentAlignment = Alignment.Center) {
        val ringSize = minOf(maxWidth * .88f, maxHeight * .96f)
        val digitHeight = minOf(maxWidth / (digits.length * .65f), maxHeight * .55f)
        val clockSize =
            (if (style == WorkoutClockStyle.RING) ringSize.value / 4f else digitHeight.value * .85f) / LocalDensity.current.fontScale
        if (style == WorkoutClockStyle.RING) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(ringSize),
                color = accent,
                trackColor = accent.copy(alpha = .1f),
                strokeWidth = 4.dp,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(phase, color = accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("clock-phase"))
            if (style == WorkoutClockStyle.GYM_LED) {
                GymLedDigits(
                    digits,
                    accent,
                    Modifier.widthIn(max = digitHeight * (digits.length * .65f)).fillMaxWidth().height(digitHeight),
                )
            } else {
                Text(
                    digits,
                    color = Color.White,
                    fontSize = clockSize.sp,
                    fontWeight = if (style == WorkoutClockStyle.MINIMAL) FontWeight.Light else FontWeight.Black,
                    fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                    maxLines = 1,
                    modifier = Modifier.testTag("clock-digits"),
                )
            }
            round?.let {
                Text(it, color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("clock-round"))
            }
        }
    }
}

@Composable
private fun GymLedDigits(
    value: String,
    color: Color,
    modifier: Modifier,
) {
    Canvas(modifier.testTag("clock-digits").semantics { text = AnnotatedString(value) }) {
        val cell = size.width / value.length
        val stroke = minOf(cell * .12f, size.height * .065f)
        value.forEachIndexed { index, char ->
            val x = cell * index
            if (char == ':') {
                drawCircle(color, stroke, Offset(x + cell * .5f, size.height * .34f))
                drawCircle(color, stroke, Offset(x + cell * .5f, size.height * .68f))
            } else {
                val segments =
                    when (char) {
                        '0' -> "abcdef"
                        '1' -> "bc"
                        '2' -> "abged"
                        '3' -> "abgcd"
                        '4' -> "fgbc"
                        '5' -> "afgcd"
                        '6' -> "afgecd"
                        '7' -> "abc"
                        '8' -> "abcdefg"
                        '9' -> "abfgcd"
                        else -> ""
                    }
                val left = x + cell * .18f
                val right = x + cell * .82f
                val top = size.height * .08f
                val middle = size.height * .5f
                val bottom = size.height * .92f
                val lines =
                    listOf(
                        'a' to (Offset(left, top) to Offset(right, top)),
                        'b' to (Offset(right, top) to Offset(right, middle)),
                        'c' to (Offset(right, middle) to Offset(right, bottom)),
                        'd' to (Offset(left, bottom) to Offset(right, bottom)),
                        'e' to (Offset(left, middle) to Offset(left, bottom)),
                        'f' to (Offset(left, top) to Offset(left, middle)),
                        'g' to (Offset(left, middle) to Offset(right, middle)),
                    )
                lines.forEach { (segment, ends) ->
                    drawLine(
                        if (segment in segments) color else color.copy(alpha = .08f),
                        ends.first,
                        ends.second,
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
