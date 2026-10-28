package dev.trainingplus.feature.share

import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Graphics & Media Engineer: immutable rendering contract; no persistence or synthetic scores. */
data class ShareCardData(
    val title: String,
    val date: String,
    val score: String,
    val supporting: String = "",
    val rows: List<CardRow> = emptyList(),
    val splits: List<CardSplit> = emptyList(),
    val stats: List<CardStat> = emptyList(),
    val route: List<List<RoutePoint>> = emptyList(),
    val gps: Boolean = false,
    val personalRecord: Boolean = false,
    val notes: String = "",
    val clubProvenance: dev.trainingplus.core.model.ClubProvenance? = null,
    /** Frozen OpenStreetMap tiles (local files only); null when the opt-in basemap is off or uncaptured. */
    val basemap: FrozenBasemap? = null,
    val healthSource: String? = null,
)

data class CardRow(val label: String, val value: String, val detail: String = "")

data class CardSplit(val label: String, val seconds: Double)

data class CardStat(val label: String, val value: String)

enum class ShareLayout(val label: Int) {
    SCORE_HERO(R.string.studio_hero),
    BREAKDOWN(R.string.studio_breakdown),
    SPLITS(R.string.studio_splits),
    ROUTE(R.string.studio_route),
    OVERLAY_MINIMAL(R.string.studio_minimal),
    OVERLAY_STATS(R.string.studio_stats),
    ;

    val overlay: Boolean get() = this == OVERLAY_MINIMAL || this == OVERLAY_STATS
}

enum class AspectRatio(val width: Int, val height: Int, val label: String) {
    STORY(1080, 1920, "9:16"),
    PORTRAIT(1080, 1350, "4:5"),
    SQUARE(1080, 1080, "1:1"),
    LANDSCAPE(1920, 1080, "16:9"),
    ;

    fun dimensions(
        preview: Boolean = false,
        lowerResolution: Boolean = false,
    ): Pair<Int, Int> {
        if (preview) {
            var a = width
            var b = height
            while (b != 0) {
                val remainder = a % b
                a = b
                b = remainder
            }
            val x = width / a
            val y = height / a
            val multiple = (360 / max(x, y) / 2 * 2).coerceAtLeast(2)
            return x * multiple to y * multiple
        }
        val scale = if (lowerResolution) 720.0 / min(width, height) else 1.0
        return ((width * scale).toInt() / 2 * 2).coerceAtLeast(2) to
            ((height * scale).toInt() / 2 * 2).coerceAtLeast(2)
    }
}

enum class BackgroundKind(
    val label: Int,
    /** Shared procedural preset drawn (expressive share variant) over the Ink base, or `null`. */
    val backdrop: BackdropPreset? = null,
) {
    /**
     * Compatibility only: plain Ink is no longer offered and stored `INK` selections migrate to
     * [CONTOUR_MESH]. Kept so renderer callers/tests can still request an undecorated base.
     */
    INK(R.string.studio_ink),
    CONTOUR_MESH(R.string.studio_contour_mesh, BackdropPreset.CONTOUR_MESH),
    VELOCITY_LINES(R.string.studio_velocity_lines, BackdropPreset.VELOCITY_LINES),
    TOPOGRAPHIC_PULSE(R.string.studio_topographic_pulse, BackdropPreset.TOPOGRAPHIC_PULSE),
    PRISM_GRID(R.string.studio_prism_grid, BackdropPreset.PRISM_GRID),
    TRANSPARENT(R.string.studio_transparent),
    PHOTO(R.string.studio_photo),
    VIDEO(R.string.studio_video),
    ;

    companion object {
        /** Default for new and unknown selections. */
        val Default = CONTOUR_MESH

        /** Non-media backgrounds offered by the "Designed" selector, in display order. */
        val designed = listOf(CONTOUR_MESH, VELOCITY_LINES, TOPOGRAPHIC_PULSE, PRISM_GRID)

        /**
         * Retired decorative presets mapped explicitly to their closest replacement. Old exports are
         * files and are untouched; only stored studio selections are migrated.
         */
        val retired =
            mapOf(
                "INK" to CONTOUR_MESH,
                "CHALK" to CONTOUR_MESH,
                "SIGNAL" to VELOCITY_LINES,
                "INK_GRADIENT" to CONTOUR_MESH,
                "SIGNAL_GRADIENT" to VELOCITY_LINES,
            )

        /** Decodes a stored enum name, migrating retired presets; unknown or missing values become [Default]. */
        fun fromStored(name: String?): BackgroundKind = retired[name] ?: entries.find { it.name == name } ?: Default
    }
}

data class Background(
    val kind: BackgroundKind = BackgroundKind.Default,
    val inkText: Boolean = false,
    val scrim: Boolean = true,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    /** App palette driving card accents and backdrop accent lines. Text sizes never follow app settings. */
    val palette: OpenTrainingPalette = OpenTrainingPalette.Default,
)

data class StudioChoices(
    val layout: ShareLayout = ShareLayout.SCORE_HERO,
    val ratio: AspectRatio = AspectRatio.STORY,
    val background: BackgroundKind = BackgroundKind.Default,
)

fun applicableLayouts(data: ShareCardData): List<ShareLayout> =
    ShareLayout.entries.filter {
        when (it) {
            ShareLayout.BREAKDOWN -> data.rows.isNotEmpty()
            ShareLayout.SPLITS -> data.splits.any { split -> split.seconds.isFinite() && split.seconds > 0 }
            ShareLayout.ROUTE -> data.gps
            else -> true
        }
    }

fun defaultLayout(data: ShareCardData): ShareLayout = if (data.gps) ShareLayout.ROUTE else ShareLayout.SCORE_HERO

fun shouldRetryVideoAt720p(
    errorCode: Int,
    attempt: Int,
): Boolean = attempt == 0 && errorCode in 3000..4999

/** Shrink, collapse repeated movement labels, then reserve a row for the omitted count. */
data class BreakdownPlan(val rows: List<CardRow>, val textSize: Float, val omitted: Int, val summarized: Boolean)

fun planBreakdown(
    rows: List<CardRow>,
    height: Float,
    preferredSize: Float = 32f,
): BreakdownPlan {
    val size = min(preferredSize, height / max(1, rows.size) / 2.4f).coerceAtLeast(14f)
    val capacity = (height / (size * 2.4f)).toInt().coerceAtLeast(1)
    if (rows.size <= capacity) return BreakdownPlan(rows, size, 0, false)
    val grouped =
        rows.groupBy { it.label }.map { (label, entries) ->
            CardRow(
                label,
                entries.map {
                    it.value
                }.distinct().joinToString(" · "),
                entries.map { it.detail }.filter { it.isNotBlank() }.distinct().joinToString(" · "),
            )
        }
    val shown = if (grouped.size > capacity) (capacity - 1).coerceAtLeast(0) else grouped.size
    return BreakdownPlan(grouped.take(shown), size, grouped.size - shown, true)
}

data class ClipTrim(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs

    fun valid(sourceDurationMs: Long): Boolean =
        sourceDurationMs in 3_000..60_000 && startMs >= 0 && endMs <= sourceDurationMs && durationMs in 3_000..15_000

    companion object {
        fun initial(durationMs: Long): ClipTrim {
            require(durationMs in 3_000..60_000)
            return ClipTrim(0, min(10_000, durationMs))
        }
    }
}

/** WCAG sRGB luminance; colors use packed RGB/ARGB without Android dependencies. */
object CardContrast {
    const val INK: Int = -16051680 // #0B1220
    const val WHITE: Int = -1

    fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 255) / 255.0
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun ratio(
        a: Int,
        b: Int,
    ): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    fun composite(
        background: Int,
        scrim: Int,
        alpha: Double,
    ): Int {
        fun channel(shift: Int) =
            (
                (
                    ((background shr shift) and 255) * (1 - alpha) +
                        ((scrim shr shift) and 255) * alpha
                ).toInt()
            ).coerceIn(0, 255)
        return (255 shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    fun suggestedInk(samples: List<Int>): Boolean {
        if (samples.isEmpty()) return false
        return samples.minOf { ratio(INK, it) } > samples.minOf { ratio(WHITE, it) }
    }

    /** Worst-case samples can be [WHITE, black] for every frame of an unknown video. */
    fun scrimAlpha(
        samples: List<Int>,
        ink: Boolean,
        minimum: Double = 4.5,
    ): Double {
        val text = if (ink) INK else WHITE
        val scrim = if (ink) WHITE else -16777216
        if (samples.isEmpty()) return 0.0
        var low = 0.0
        var high = 1.0
        repeat(16) {
            val middle = (low + high) / 2
            if (samples.all { ratio(text, composite(it, scrim, middle)) >= minimum }) high = middle else low = middle
        }
        return (high + 0.005).coerceAtMost(1.0)
    }
}
