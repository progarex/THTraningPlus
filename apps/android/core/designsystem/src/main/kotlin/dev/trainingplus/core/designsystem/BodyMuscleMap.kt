package dev.trainingplus.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Muscle groups drawn by the BODY_MAP.md design pack; ids match assets/body_map/body_map.json. */
enum class BodyMapMuscle(val id: String, private val english: String, private val spanish: String) {
    TRAPS("traps", "Traps", "Trapecios"),
    SHOULDERS("shoulders", "Shoulders", "Hombros"),
    CHEST("chest", "Chest", "Pectorales"),
    LATS("lats", "Lats", "Dorsales"),
    BICEPS("biceps", "Biceps", "B\u00edceps"),
    TRICEPS("triceps", "Triceps", "Tr\u00edceps"),
    FOREARMS("forearms", "Forearms", "Antebrazos"),
    ABS("abs", "Abs", "Abdominales"),
    OBLIQUES("obliques", "Obliques", "Oblicuos"),
    LOWER_BACK("lower_back", "Lower back", "Zona lumbar"),
    GLUTES("glutes", "Glutes", "Gl\u00fateos"),
    QUADS("quads", "Quads", "Cu\u00e1driceps"),
    HAMSTRINGS("hamstrings", "Hamstrings", "Isquiotibiales"),
    ADDUCTORS("adductors", "Adductors", "Aductores"),
    CALVES("calves", "Calves", "Pantorrillas"),
    ;

    fun label(spanish: Boolean): String = if (spanish) this.spanish else english

    companion object {
        fun fromId(id: String): BodyMapMuscle? = entries.firstOrNull { it.id == id }
    }
}

enum class MuscleIntensity { PRIMARY, SECONDARY }

enum class BodySide { FRONT, BACK }

/** Colours from BODY_MAP.md; the highlight follows the active palette's primary colour. */
data class BodyMapColors(val primary: Color, val secondary: Color, val idle: Color, val neutral: Color)

@Composable
fun bodyMapColors(): BodyMapColors {
    val dark = LocalOpenTrainingAppearance.current.darkTheme
    val scheme = MaterialTheme.colorScheme
    return BodyMapColors(
        primary = scheme.primary,
        secondary = lerp(scheme.primary, scheme.surface, if (dark) 0.5f else 0.55f),
        idle = if (dark) Color(0xFF30353C) else Color(0xFFDCD8D0),
        neutral = if (dark) Color(0xFF22262C) else Color(0xFFECEAE5),
    )
}

private class ParsedView(val neutral: List<Path>, val muscles: Map<BodyMapMuscle, List<Path>>)

private val parsedViews = mutableMapOf<String, ParsedView>()

private fun parsedView(
    female: Boolean,
    side: BodySide,
): ParsedView {
    val key = (if (female) "female_" else "male_") + if (side == BodySide.FRONT) "front" else "back"
    return synchronized(parsedViews) {
        parsedViews.getOrPut(key) {
            val data = requireNotNull(BodyMapPaths.views[key])
            ParsedView(
                neutral = data.neutral.map(::toPath),
                muscles =
                    data.muscles.mapNotNull { (id, paths) ->
                        BodyMapMuscle.fromId(id)?.let { it to paths.map(::toPath) }
                    }.toMap(),
            )
        }
    }
}

private fun toPath(data: String): Path = PathParser().parsePathString(data).toPath()

/** Muscles that exist on a given view, used for the per-view accessibility description. */
fun bodyMapMusclesOn(side: BodySide): Set<BodyMapMuscle> = parsedView(false, side).muscles.keys

@Composable
fun BodyMap(
    female: Boolean,
    side: BodySide,
    worked: Map<BodyMapMuscle, MuscleIntensity>,
    description: String,
    modifier: Modifier = Modifier,
    colors: BodyMapColors = bodyMapColors(),
) {
    val view = remember(female, side) { parsedView(female, side) }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val fills =
        view.muscles.keys.associateWith { muscle ->
            val target =
                when (worked[muscle].takeIf { revealed }) {
                    MuscleIntensity.PRIMARY -> colors.primary
                    MuscleIntensity.SECONDARY -> colors.secondary
                    null -> colors.idle
                }
            animateColorAsState(target, tween(450), label = "muscle-${muscle.id}").value
        }
    Canvas(
        modifier
            .aspectRatio(BodyMapPaths.VIEWPORT_WIDTH / BodyMapPaths.VIEWPORT_HEIGHT)
            .testTag(if (side == BodySide.FRONT) "body-map-front" else "body-map-back")
            .semantics { contentDescription = description },
    ) {
        val factor = minOf(size.width / BodyMapPaths.VIEWPORT_WIDTH, size.height / BodyMapPaths.VIEWPORT_HEIGHT)
        val dx = (size.width - BodyMapPaths.VIEWPORT_WIDTH * factor) / 2f
        val dy = (size.height - BodyMapPaths.VIEWPORT_HEIGHT * factor) / 2f
        translate(dx, dy) {
            scale(factor, factor, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                view.neutral.forEach { drawPath(it, colors.neutral) }
                view.muscles.forEach { (muscle, paths) ->
                    val fill = fills.getValue(muscle)
                    paths.forEach { drawPath(it, fill) }
                }
            }
        }
    }
}

@Composable
fun BodyMapPair(
    female: Boolean,
    worked: Map<BodyMapMuscle, MuscleIntensity>,
    spanish: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = bodyMapColors()
    Row(modifier.fillMaxWidth().heightIn(max = 280.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BodySide.entries.forEach { side ->
            val caption =
                when (side) {
                    BodySide.FRONT -> if (spanish) "Vista frontal" else "Front view"
                    BodySide.BACK -> if (spanish) "Vista posterior" else "Back view"
                }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                BodyMap(
                    female = female,
                    side = side,
                    worked = worked,
                    description = viewDescription(caption, side, worked, spanish),
                    modifier = Modifier.weight(1f, fill = false),
                    colors = colors,
                )
                Text(
                    caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

private fun viewDescription(
    caption: String,
    side: BodySide,
    worked: Map<BodyMapMuscle, MuscleIntensity>,
    spanish: Boolean,
): String {
    val visible = bodyMapMusclesOn(side)

    fun names(intensity: MuscleIntensity) =
        BodyMapMuscle.entries.filter { it in visible && worked[it] == intensity }.joinToString(", ") { it.label(spanish) }
    val primary = names(MuscleIntensity.PRIMARY)
    val secondary = names(MuscleIntensity.SECONDARY)
    return buildString {
        append(caption).append('.')
        if (primary.isNotEmpty()) append(if (spanish) " Principales: " else " Primary: ").append(primary).append('.')
        if (secondary.isNotEmpty()) append(if (spanish) " Secundarios: " else " Secondary: ").append(secondary).append('.')
        if (primary.isEmpty() && secondary.isEmpty()) append(if (spanish) " Sin m\u00fasculos destacados." else " No highlighted muscles.")
    }
}

@Composable
fun BodyMapLegend(
    spanish: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = bodyMapColors()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(colors.primary, if (spanish) "Principal" else "Primary")
        LegendDot(colors.secondary, if (spanish) "Secundario" else "Secondary")
        LegendDot(colors.idle, if (spanish) "Sin trabajo" else "Not worked")
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * "Muscles worked" card from BODY_MAP.md. Primary wins over secondary; the Male/Female toggle only changes the
 * drawing and starts from the profile sex. Labels are supplied by the caller so domain names stay in one place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusclesWorkedCard(
    primary: Set<BodyMapMuscle>,
    secondary: Set<BodyMapMuscle>,
    primaryLabels: List<String>,
    secondaryLabels: List<String>,
    initialFemale: Boolean,
    spanish: Boolean,
    modifier: Modifier = Modifier,
) {
    if (primaryLabels.isEmpty() && secondaryLabels.isEmpty()) return
    var female by rememberSaveable(initialFemale) { mutableStateOf(initialFemale) }
    val worked =
        remember(primary, secondary) {
            secondary.associateWith { MuscleIntensity.SECONDARY } + primary.associateWith { MuscleIntensity.PRIMARY }
        }
    val summary =
        buildString {
            append(if (spanish) "Principales: " else "Primary: ").append(primaryLabels.joinToString(", "))
            if (secondaryLabels.isNotEmpty()) {
                append(if (spanish) ". Secundarios: " else ". Secondary: ").append(secondaryLabels.joinToString(", "))
            }
        }
    OpenTrainingCard(modifier.fillMaxWidth().testTag("body-muscle-map").semantics { contentDescription = summary }) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (spanish) "M\u00fasculos trabajados" else "Muscles worked",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                SexToggle(female, spanish) { female = it }
            }
            BodyMapPair(female, worked, spanish)
            BodyMapLegend(spanish)
            HorizontalDivider(color = homeDesignColors.line)
            if (primaryLabels.isNotEmpty()) {
                ChipSection(if (spanish) "Principales" else "Primary", primaryLabels, primaryChip = true)
            }
            if (secondaryLabels.isNotEmpty()) {
                ChipSection(if (spanish) "Secundarios" else "Secondary", secondaryLabels, primaryChip = false)
            }
        }
    }
}

@Composable
private fun SexToggle(
    female: Boolean,
    spanish: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(9.dp)).background(scheme.surfaceVariant).padding(3.dp),
    ) {
        listOf(false to (if (spanish) "Hombre" else "Male"), true to (if (spanish) "Mujer" else "Female")).forEach { (value, label) ->
            val selected = female == value
            Box(
                Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (selected) scheme.surface else Color.Transparent)
                    .clickable { onChange(value) }
                    .semantics {
                        role = Role.Tab
                        this.selected = selected
                    }
                    .testTag(if (value) "body-map-female" else "body-map-male")
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipSection(
    title: String,
    labels: List<String>,
    primaryChip: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { label ->
                Box(
                    Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (primaryChip) scheme.primary else scheme.primaryContainer)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (primaryChip) scheme.onPrimary else scheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}
