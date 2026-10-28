package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.isHealthConnect

/** Fills the `assets/ai/instructions.md` template that users paste into any AI chat app. */
object AiInstructions {
    const val WORKOUTS = "{{EXISTING_WORKOUTS_LIST}}"
    const val MOVEMENTS = "{{MOVEMENT_KEYS}}"
    const val REQUEST = "{{USER_REQUEST}}"
    const val LANGUAGE = "{{LANGUAGE}}"
    const val MAX_REQUEST_CHARS = 2000
    const val REQUEST_PLACEHOLDER = "<describe what you want>"

    /** Keeps the copied prompt small enough for chat apps that cap message length. */
    const val MAX_LISTED_WORKOUTS = 400

    fun fill(
        template: String,
        workouts: List<LibraryWorkout>,
        movementKeys: Collection<String>,
        includeWorkouts: Boolean,
        request: String = "",
        spanish: Boolean = false,
    ): String {
        val wanted =
            request.replace(Regex("\\s+"), " ").replace("{{", "{ {").trim().take(MAX_REQUEST_CHARS)
                .ifBlank { REQUEST_PLACEHOLDER }
        val available = workouts.filterNot { it.isHealthConnect }
        val list =
            if (includeWorkouts && available.isNotEmpty()) {
                val shown = available.sortedBy { it.name.lowercase() }.take(MAX_LISTED_WORKOUTS)
                shown.joinToString("\n") { "- ${it.id}: ${it.name}" } +
                    if (available.size > shown.size) "\n- … ${available.size - shown.size} more not listed" else ""
            } else {
                "(none listed — create every workout you reference in this file)"
            }
        return template
            .replace(WORKOUTS, list)
            .replace(MOVEMENTS, movementKeys.sorted().joinToString(", "))
            .replace(LANGUAGE, if (spanish) "Spanish" else "English")
            .replace(REQUEST, wanted)
    }

    /** The first ```json block of the template, used by tests to keep the example importable. */
    fun example(template: String): String? =
        Regex("```json\\s*(\\{.*?})\\s*```", RegexOption.DOT_MATCHES_ALL).find(template)?.groupValues?.get(1)
}
