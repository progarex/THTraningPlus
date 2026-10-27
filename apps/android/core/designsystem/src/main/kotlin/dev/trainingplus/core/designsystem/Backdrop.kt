package dev.trainingplus.core.designsystem

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Static procedural line backdrops shared by app screens and share cards. Keys are persisted. */
enum class BackdropPreset(val key: String) {
    CONTOUR_MESH("contour"),
    VELOCITY_LINES("velocity"),
    TOPOGRAPHIC_PULSE("topographic"),
    PRISM_GRID("prism"),
    ;

    companion object {
        /** Persisted value meaning "plain background". */
        const val NONE_KEY = "none"
        val Default = CONTOUR_MESH

        /** Returns `null` for [NONE_KEY]; unknown values fall back to [Default]. */
        fun fromKey(key: String?): BackdropPreset? = if (key == NONE_KEY) null else entries.firstOrNull { it.key == key } ?: Default
    }
}

/** Restrained app-screen treatment versus expressive share-card treatment. */
enum class BackdropVariant(
    internal val density: Float,
    internal val strokeScale: Float,
    /** Upper bound for line layer opacity before contrast protection lowers it further. */
    val maxAlpha: Float,
) {
    SCREEN(0.55f, 1f, 0.18f),
    SHARE(1f, 1.7f, 0.62f),
}

enum class BackdropTone { ACCENT, SECONDARY, NEUTRAL }

/** One polyline in logical pixels; [points] holds x,y pairs. */
class BackdropStroke(
    val tone: BackdropTone,
    val width: Float,
    val closed: Boolean,
    val points: FloatArray,
)

/** Deterministic geometry: identical inputs always produce identical strokes, with no runtime animation. */
object BackdropGeometry {
    fun strokes(
        preset: BackdropPreset,
        variant: BackdropVariant,
        width: Float,
        height: Float,
    ): List<BackdropStroke> {
        if (width <= 0f || height <= 0f) return emptyList()
        val random = SeededRandom(preset.ordinal * 7919L + variant.ordinal * 104729L + 17L)
        val frame = Frame(width, height, min(width, height), variant, random)
        return when (preset) {
            BackdropPreset.CONTOUR_MESH -> frame.contourMesh()
            BackdropPreset.VELOCITY_LINES -> frame.velocityLines()
            BackdropPreset.TOPOGRAPHIC_PULSE -> frame.topographicPulse()
            BackdropPreset.PRISM_GRID -> frame.prismGrid()
        }
    }

    internal fun count(
        base: Int,
        variant: BackdropVariant,
    ): Int = max(3, (base * variant.density).roundToInt())

    private class Frame(
        val w: Float,
        val h: Float,
        val m: Float,
        val variant: BackdropVariant,
        val random: SeededRandom,
    ) {
        val share = variant == BackdropVariant.SHARE
        val thin = max(1f, m * 0.0022f * variant.strokeScale)
        val bold = max(1.5f, m * 0.0040f * variant.strokeScale)

        fun tone(
            index: Int,
            accentEvery: Int,
            secondaryAt: Int,
        ) = when {
            index == secondaryAt -> BackdropTone.SECONDARY
            index % accentEvery == accentEvery / 2 -> BackdropTone.ACCENT
            else -> BackdropTone.NEUTRAL
        }

        fun stroke(
            tone: BackdropTone,
            closed: Boolean,
            points: FloatArray,
        ) = BackdropStroke(tone, if (tone == BackdropTone.NEUTRAL) thin else bold, closed, points)

        fun contourMesh(): List<BackdropStroke> {
            val rings = count(13, variant)
            val cx = w * if (share) 0.68f else 0.86f
            val cy = h * if (share) 0.32f else 0.12f
            val samples = 72
            val p1 = random.next() * 2f * PI.toFloat()
            val p2 = random.next() * 2f * PI.toFloat()

            fun radius(
                ring: Int,
                angle: Float,
            ): Float {
                val r = m * (0.10f + ring * if (share) 0.07f else 0.075f)
                return r * (1f + 0.09f * sin(3f * angle + p1) + 0.05f * sin(5f * angle + p2 + ring * 0.35f))
            }
            val result = ArrayList<BackdropStroke>()
            for (ring in 0 until rings) {
                val points = FloatArray(samples * 2)
                for (s in 0 until samples) {
                    val a = (s * 2.0 * PI / samples).toFloat()
                    val r = radius(ring, a)
                    points[s * 2] = cx + r * cos(a)
                    points[s * 2 + 1] = cy + r * sin(a)
                }
                result += stroke(tone(ring, 4, rings - 3), true, points)
            }
            val spokes = count(18, variant)
            for (k in 0 until spokes) {
                val a = (k * 2.0 * PI / spokes).toFloat() + random.range(-0.08f, 0.08f)
                val points = FloatArray(rings * 2)
                for (ring in 0 until rings) {
                    val r = radius(ring, a)
                    points[ring * 2] = cx + r * cos(a)
                    points[ring * 2 + 1] = cy + r * sin(a)
                }
                result += stroke(BackdropTone.NEUTRAL, false, points)
            }
            return result
        }

        fun velocityLines(): List<BackdropStroke> {
            val lines = count(26, variant)
            val angle = (-18.0 * PI / 180.0).toFloat()
            val dx = cos(angle)
            val dy = sin(angle)
            val top = if (share) 0.08f else 0.58f
            return List(lines) { i ->
                val length = m * random.range(0.25f, if (share) 0.95f else 0.7f)
                val sx = w * random.range(-0.25f, 0.85f)
                val sy = h * random.range(top, 1.08f)
                val bow = m * random.range(-0.03f, 0.03f)
                val samples = 10
                val points = FloatArray(samples * 2)
                for (s in 0 until samples) {
                    val t = s / (samples - 1f)
                    val curve = bow * sin(t * PI.toFloat())
                    points[s * 2] = sx + dx * length * t - dy * curve
                    points[s * 2 + 1] = sy + dy * length * t + dx * curve
                }
                stroke(tone(i, 5, lines / 2 + 1), false, points)
            }
        }

        fun topographicPulse(): List<BackdropStroke> {
            val lines = count(16, variant)
            val top = h * if (share) 0.18f else 0.64f
            val bottom = h * if (share) 0.96f else 1.02f
            val cx = w * if (share) 0.55f else 0.7f
            val sigma = w * 0.14f
            val middle = lines / 2
            val samples = 64
            val phase = random.next() * 2f * PI.toFloat()
            return List(lines) { i ->
                val y0 = top + (bottom - top) * i / max(1, lines - 1)
                val strength = 1f - kotlin.math.abs(i - middle) / (middle + 1f)
                val amplitude = m * (if (share) 0.16f else 0.08f) * strength
                val points = FloatArray(samples * 2)
                for (s in 0 until samples) {
                    val x = -0.05f * w + 1.1f * w * s / (samples - 1f)
                    val d = (x - cx) / sigma
                    val pulse = exp(-d * d) * cos(d * 2.2f)
                    points[s * 2] = x
                    points[s * 2 + 1] = y0 - amplitude * pulse + m * 0.006f * sin(x / w * 9f + phase + i)
                }
                val tone =
                    when (i) {
                        middle -> BackdropTone.ACCENT
                        middle + 2 -> BackdropTone.SECONDARY
                        else -> BackdropTone.NEUTRAL
                    }
                stroke(tone, false, points)
            }
        }

        fun prismGrid(): List<BackdropStroke> {
            val horizon = h * if (share) 0.58f else 0.74f
            val vx = w * 0.5f
            val result = ArrayList<BackdropStroke>()
            val rays = count(17, variant)
            for (k in 0 until rays) {
                val bx = -1.5f * w + 4f * w * k / max(1, rays - 1)
                result += stroke(BackdropTone.NEUTRAL, false, floatArrayOf(vx, horizon, bx, h))
            }
            val rows = count(12, variant)
            for (k in 1..rows) {
                val t = k / rows.toFloat()
                val y = horizon + (h - horizon) * t * t
                result += stroke(if (k == rows / 2) BackdropTone.ACCENT else BackdropTone.NEUTRAL, false, floatArrayOf(0f, y, w, y))
            }
            val prisms = if (share) 3 else 1
            for (p in 0 until prisms) {
                val size = m * random.range(0.12f, 0.22f) * if (share) 1.4f else 1f
                val px = w * if (share) random.range(0.2f, 0.8f) else 0.84f
                val py = horizon - size * random.range(0.9f, 1.6f) - p * size * 0.4f
                val tone = if (p == 1) BackdropTone.SECONDARY else BackdropTone.ACCENT
                val triangle = floatArrayOf(px, py - size, px + size * 0.87f, py + size * 0.5f, px - size * 0.87f, py + size * 0.5f)
                result += stroke(tone, true, triangle)
            }
            return result
        }
    }
}

/** Small deterministic PRNG so geometry never depends on platform random implementations. */
internal class SeededRandom(seed: Long) {
    private var state = seed xor 0x5DEECE66DL

    fun next(): Float {
        state = state * 6364136223846793005L + 1442695040888963407L
        return (state ushr 40).toFloat() / (1L shl 24).toFloat()
    }

    fun range(
        from: Float,
        to: Float,
    ): Float = from + (to - from) * next()
}

/** Colours for a backdrop as ARGB ints. [texts] are colours that will be drawn directly over the backdrop. */
data class BackdropColors(
    val baseTop: Int,
    val baseBottom: Int,
    val accent: Int,
    val secondary: Int,
    val neutral: Int,
    val texts: List<Int>,
    val minContrast: Double = 4.5,
    /** Graphic marks drawn over the backdrop (e.g. share rings/badges) kept at [markContrast] against the neutral mesh. */
    val marks: List<Int> = emptyList(),
    val markContrast: Double = 3.0,
) {
    fun tone(tone: BackdropTone): Int =
        when (tone) {
            BackdropTone.ACCENT -> accent
            BackdropTone.SECONDARY -> secondary
            BackdropTone.NEUTRAL -> neutral
        }

    companion object {
        private const val INK = 0xFF0B1220.toInt()
        private const val INK2 = 0xFF16213A.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()

        /**
         * Expressive share-card colours for [palette]. The card base is always dark Ink (independent of the
         * app light/dark mode) so white card text stays readable; only the accent lines follow the palette's
         * dark-mode accent and highlight. Text sizes are never derived from app appearance settings.
         */
        fun share(palette: OpenTrainingPalette = OpenTrainingPalette.Default) =
            BackdropColors(
                baseTop = INK,
                baseBottom = INK2,
                accent = palette.shareAccent,
                secondary = palette.shareHighlight,
                neutral = BackdropContrast.mix(INK, WHITE, 0.45f),
                texts = listOf(WHITE),
                marks = listOf(palette.shareAccent, palette.shareHighlight),
            )

        /** Signal Orange share colours (the default palette). */
        val Share = share()

        /** Restrained screen colours from theme roles; neutral lines are pre-mixed toward the background. */
        fun screen(
            background: Int,
            accent: Int,
            secondary: Int,
            onBackground: Int,
            onBackgroundMuted: Int,
        ) = BackdropColors(
            baseTop = background,
            baseBottom = background,
            accent = accent,
            secondary = secondary,
            neutral = BackdropContrast.mix(background, onBackground, 0.5f),
            texts = listOf(onBackground, onBackgroundMuted),
        )
    }
}

/** WCAG contrast helpers and the layer-alpha solver used to protect text drawn over backdrops. */
object BackdropContrast {
    fun relativeLuminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun contrast(
        a: Int,
        b: Int,
    ): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** Source-over of opaque [over] at opacity [t] onto opaque [base], in sRGB like Android canvas blending. */
    fun mix(
        base: Int,
        over: Int,
        t: Float,
    ): Int {
        fun channel(shift: Int): Int {
            val b = (base shr shift) and 0xFF
            val o = (over shr shift) and 0xFF
            return (b + (o - b) * t).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * Largest layer alpha (0..255) not above [maxAlpha] where every text colour keeps [BackdropColors.minContrast]
     * against every reachable pixel: each base sample composited with each tone (or a 50/50 blend of two
     * tones at overlapping anti-aliased edges) at every coverage up to the chosen alpha. [BackdropColors.marks]
     * additionally keep [BackdropColors.markContrast] over the base and dominant neutral mesh.
     */
    fun safeLayerAlpha(
        colors: BackdropColors,
        maxAlpha: Float,
    ): Int {
        val tones = listOf(colors.accent, colors.secondary, colors.neutral)
        val blends = tones + tones.flatMapIndexed { i, a -> tones.drop(i + 1).map { b -> mix(a, b, 0.5f) } }
        val bases = (0..4).map { mix(colors.baseTop, colors.baseBottom, it / 4f) }.distinct()
        val limit = (maxAlpha.coerceIn(0f, 1f) * 255f).toInt()
        var safe = -1
        for (step in 0..limit) {
            val t = step / 255f
            val ok =
                bases.all { base ->
                    blends.all { tone ->
                        val pixel = mix(base, tone, t)
                        colors.texts.all { text -> contrast(text, pixel) >= colors.minContrast }
                    } &&
                        mix(base, colors.neutral, t).let { pixel ->
                            colors.marks.all { mark -> contrast(mark, pixel) >= colors.markContrast }
                        }
                }
            if (!ok) break
            safe = step
        }
        return max(0, safe)
    }
}
