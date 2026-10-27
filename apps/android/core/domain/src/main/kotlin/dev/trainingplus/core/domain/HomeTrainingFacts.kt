package dev.trainingplus.core.domain

import java.time.LocalDate

object HomeTrainingFacts {
    fun streak(
        activeDates: Set<LocalDate>,
        today: LocalDate,
    ): Int {
        var date = if (today in activeDates) today else today.minusDays(1)
        var days = 0
        while (date in activeDates) {
            days++
            date = date.minusDays(1)
        }
        return days
    }

    fun greeting(
        hour: Int,
        firstName: String,
        spanish: Boolean,
    ): String {
        require(hour in 0..23)
        val greeting =
            when (hour) {
                in 5..11 -> if (spanish) "Buenos días" else "Good morning"
                in 12..17 -> if (spanish) "Buenas tardes" else "Good afternoon"
                else -> if (spanish) "Buenas noches" else "Good evening"
            }
        return greeting + firstName.trim().takeIf { it.isNotEmpty() }?.let { ", ${it.substringBefore(' ')}" }.orEmpty()
    }
}
