package dev.trainingplus.feature.competition

import android.content.Context
import org.json.JSONObject

/**
 * The athlete's last competition-recording setup, restored as the default the next time the screen opens.
 * The workout name is per-workout and is never stored; [timing] / [durationMinutes] / [clockSetup] apply only when
 * the opened workout does not define its own timer (see [CompetitionScreen]).
 */
data class CompetitionSettings(
    val athlete: String? = null,
    val category: String = "",
    val timing: CompetitionTimerKind? = null,
    val durationMinutes: String = "",
    /** Applied custom main timer ([CompetitionClock.encode]); null for a simple count up / count down. */
    val clockSetup: String? = null,
    val clockSound: Boolean = true,
    /** Last values typed in the "Configure timer" sheet, applied or not. */
    val clockForm: String? = null,
    val countdown: Boolean = true,
    val silent: Boolean = false,
    val quality: String? = null,
    val timerPosition: CompetitionTimerPosition = CompetitionTimerPosition.TOP_LEFT,
    val overlay: CompetitionOverlayOptions = CompetitionOverlayOptions(),
)

class CompetitionSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("competition-settings", Context.MODE_PRIVATE)

    fun load(): CompetitionSettings = decodeSettings(preferences.getString(KEY, null))

    fun save(settings: CompetitionSettings) {
        preferences.edit().putString(KEY, encodeSettings(settings)).apply()
    }

    /** Part of "delete local data": the saved athlete name and category are personal data. */
    fun clear() {
        check(preferences.edit().clear().commit()) { "Could not delete competition recording settings." }
    }

    private companion object {
        const val KEY = "settings-v1"
    }
}

internal fun encodeSettings(settings: CompetitionSettings): String =
    JSONObject()
        .put("athlete", settings.athlete ?: JSONObject.NULL)
        .put("category", settings.category)
        .put("timing", settings.timing?.name ?: JSONObject.NULL)
        .put("durationMinutes", settings.durationMinutes)
        .put("clockSetup", settings.clockSetup ?: JSONObject.NULL)
        .put("clockSound", settings.clockSound)
        .put("clockForm", settings.clockForm ?: JSONObject.NULL)
        .put("countdown", settings.countdown)
        .put("silent", settings.silent)
        .put("quality", settings.quality ?: JSONObject.NULL)
        .put("timerPosition", settings.timerPosition.name)
        .put("identityPosition", settings.overlay.identityPosition.name)
        .put("timerSize", settings.overlay.timerSize.name)
        .put("timerBackground", settings.overlay.timerBackground)
        .put("identitySize", settings.overlay.identitySize.name)
        .put("identityBackground", settings.overlay.identityBackground)
        .toString()

/** Missing, unknown or corrupt values fall back to the defaults one by one; never throws. */
internal fun decodeSettings(payload: String?): CompetitionSettings {
    val defaults = CompetitionSettings()
    val j = payload?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return defaults

    fun text(key: String): String? = if (j.has(key) && !j.isNull(key)) j.optString(key) else null

    fun flag(
        key: String,
        fallback: Boolean,
    ): Boolean = if (j.has(key) && !j.isNull(key)) j.optBoolean(key, fallback) else fallback

    fun position(
        key: String,
        fallback: CompetitionTimerPosition,
    ) = text(key)?.let { name -> CompetitionTimerPosition.entries.firstOrNull { it.name == name } } ?: fallback

    fun size(
        key: String,
        fallback: CompetitionOverlaySize,
    ) = text(key)?.let { name -> CompetitionOverlaySize.entries.firstOrNull { it.name == name } } ?: fallback
    return CompetitionSettings(
        athlete = text("athlete")?.take(80),
        category = text("category")?.take(80).orEmpty(),
        timing =
            text("timing")?.let { name ->
                CompetitionTimerKind.entries.firstOrNull { it.name == name && it != CompetitionTimerKind.UNKNOWN }
            },
        durationMinutes = text("durationMinutes")?.filter(Char::isDigit)?.take(2).orEmpty(),
        clockSetup = text("clockSetup")?.takeIf { CompetitionClock.decode(it) != null },
        clockSound = flag("clockSound", defaults.clockSound),
        clockForm = text("clockForm")?.takeIf { CompetitionClock.decode(it) != null },
        countdown = flag("countdown", defaults.countdown),
        silent = flag("silent", defaults.silent),
        quality = text("quality"),
        timerPosition = position("timerPosition", defaults.timerPosition),
        overlay =
            CompetitionOverlayOptions(
                timerSize = size("timerSize", defaults.overlay.timerSize),
                timerBackground = flag("timerBackground", defaults.overlay.timerBackground),
                identityPosition = position("identityPosition", defaults.overlay.identityPosition),
                identitySize = size("identitySize", defaults.overlay.identitySize),
                identityBackground = flag("identityBackground", defaults.overlay.identityBackground),
            ),
    )
}
