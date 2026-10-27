package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpContentTest {
    @Test
    fun bothLanguagesDescribeTheSameTopicsInTheSameOrder() {
        val english = helpContent(false)
        val spanish = helpContent(true)
        assertEquals(english.features.map { it.id }, spanish.features.map { it.id })
        assertEquals(english.questions.map { it.id }, spanish.questions.map { it.id })
        assertEquals(english.features.map { it.points.size }, spanish.features.map { it.points.size })
        assertEquals(english.questions.map { it.points.size }, spanish.questions.map { it.points.size })
        val all = english.features + english.questions
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.title.isNotBlank() && it.summary.isNotBlank() })
        assertTrue(spanish.features.zip(english.features).all { (es, en) -> es.title != en.title })
    }

    @Test
    fun everyOfflineFeatureIsCoveredAndOnlineFeaturesAreNot() {
        val ids = helpContent(false).features.map { it.id }
        listOf(
            "home", "library", "builder", "logging", "scan", "gps", "timer",
            "competition", "results", "records", "share", "appearance", "account", "programs", "data", "ai",
        ).forEach { assertTrue("missing $it", it in ids) }
        val text = (helpContent(false).features + helpContent(false).questions).joinToString(" ") { it.title + it.summary + it.points }
        assertFalse(text.contains("Online account"))
        assertFalse(text.contains("club", ignoreCase = true))
    }

    @Test
    fun searchMatchesAllWordsAcrossTitleSummaryAndPoints() {
        val content = helpContent(false)
        val timer = content.features.single { it.id == "timer" }
        assertTrue(timer.matches(""))
        assertTrue(timer.matches("tabata  COUNTDOWN"))
        assertFalse(timer.matches("tabata hyrox"))
        assertEquals(listOf("faq-hybrid"), content.questions.filter { it.matches("deka") }.map { it.id })
        assertTrue(helpContent(true).features.single { it.id == "gps" }.matches("desnivel"))
    }
}
