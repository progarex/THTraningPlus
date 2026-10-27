package dev.trainingplus.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenTrainingTypographyTest {
    private fun sizes(scale: OpenTrainingTextScale) =
        with(openTrainingTypography(scale)) {
            listOf(
                displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
                titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall,
            ).map { it.fontSize.value to it.lineHeight.value }
        }

    @Test
    fun scalesAreOrderedAndKeysAreStable() {
        assertEquals(listOf("compact", "standard", "large"), OpenTrainingTextScale.entries.map { it.key })
        assertEquals(OpenTrainingTextScale.STANDARD, OpenTrainingTextScale.fromKey("huge"))
        val compact = sizes(OpenTrainingTextScale.COMPACT)
        val standard = sizes(OpenTrainingTextScale.STANDARD)
        val large = sizes(OpenTrainingTextScale.LARGE)
        for (i in standard.indices) {
            assertTrue(compact[i].first <= standard[i].first)
            assertTrue(large[i].first > standard[i].first)
            assertTrue("line height must fit text", large[i].second >= large[i].first)
            assertTrue("line height must fit text", compact[i].second >= compact[i].first)
        }
    }

    @Test
    fun compactNeverShrinksReadableTextBelowTwelveSp() {
        assertEquals(12f, scaledTextSize(12f, 0.92f))
        assertEquals(11f, scaledTextSize(11f, 0.92f))
        assertEquals(13f, scaledTextSize(14f, 0.92f))
        for ((size, _) in sizes(OpenTrainingTextScale.COMPACT).drop(9)) assertTrue(size >= 11f)
        assertEquals(sizes(OpenTrainingTextScale.STANDARD).map { it.first }.drop(9), listOf(16f, 14f, 12f, 14f, 12f, 11f))
    }

    @Test
    fun standardRampIsCompactAndPurposeful() {
        val standard = sizes(OpenTrainingTextScale.STANDARD).map { it.first }
        assertEquals(listOf(48f, 40f, 32f, 28f, 24f, 20f, 20f, 16f, 14f), standard.take(9))
        assertEquals(Archivo, OpenTrainingTypography.headlineMedium.fontFamily)
        assertEquals(Inter, OpenTrainingTypography.bodyMedium.fontFamily)
    }
}
