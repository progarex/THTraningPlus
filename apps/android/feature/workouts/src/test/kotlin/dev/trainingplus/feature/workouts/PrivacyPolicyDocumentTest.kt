package dev.trainingplus.feature.workouts

import dev.trainingplus.core.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyPolicyDocumentTest {
    private val site: File by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "apps/site").isDirectory }
        File(root, "apps/site")
    }

    private fun page(path: String) = File(site, path).readText()

    private fun escaped(text: String) = text.replace("&", "&amp;")

    @Test
    fun publicPolicyMatchesTheInAppPolicyInEveryAppLanguage() {
        AppLanguage.entries.forEach { language ->
            val path = "${language.tag}/privacy.html"
            val html = page(path)
            privacyPolicy(language).forEach { section ->
                assertTrue("$path missing title: ${section.title}", html.contains("<h2>${escaped(section.title)}</h2>"))
                section.paragraphs.forEach { assertTrue("$path missing paragraph: $it", html.contains("<p>${escaped(it)}</p>")) }
            }
        }
    }

    @Test
    fun everyLanguageHasALandingPageAndAPolicyWithTheSupportContact() {
        LANGUAGES.forEach { lang ->
            listOf("$lang/index.html", "$lang/privacy.html").forEach { path ->
                val html = page(path)
                assertTrue("$path lang", html.contains("<html lang=\"$lang\">"))
                assertTrue("$path contact", html.contains("mailto:${PrivacyPolicy.CONTACT_EMAIL}"))
                LANGUAGES.forEach { other -> assertTrue("$path links $other", html.contains("hreflang=\"$other\"")) }
            }
            val policy = page("$lang/privacy.html")
            assertEquals("$lang policy sections", privacyPolicy(false).size + 1, Regex("<h2>").findAll(policy).count())
            assertTrue("$lang landing links policy", page("$lang/index.html").contains("href=\"/$lang/privacy.html\""))
        }
    }

    @Test
    fun siteNamesOnlyTheSupportContactAndLoadsNothingFromThirdParties() {
        site.walkTopDown().filter { it.isFile && it.extension in setOf("html", "css", "js") }.forEach { file ->
            val text = file.readText()
            assertFalse("${file.name} personal name", text.contains("liberona", ignoreCase = true))
            assertFalse("${file.name} external script", Regex("<script[^>]+src=\"https?:").containsMatchIn(text))
            assertFalse("${file.name} external stylesheet", Regex("<link[^>]+stylesheet[^>]+href=\"https?:").containsMatchIn(text))
        }
        assertEquals(
            listOf("summary", "device", "health", "location", "camera", "maps", "sharing", "tips", "children", "rights"),
            privacyPolicy(false).map { it.id },
        )
        assertEquals(privacyPolicy(false).map { it.id }, privacyPolicy(true).map { it.id })
    }

    @Test
    fun healthPrivacyIsPresentInEveryLanguageAndKeepsTheSameStructure() {
        AppLanguage.entries.forEach { language ->
            val sections = privacyPolicy(language)
            assertEquals(privacyPolicy(false).map { it.id }, sections.map { it.id })
            val health = sections.single { it.id == "health" }
            assertEquals(4, health.paragraphs.size)
            assertTrue(health.paragraphs.any { "Health Connect" in it })
            assertTrue(health.paragraphs.any { "Garmin" in it })
        }
    }

    private companion object {
        val LANGUAGES = listOf("en", "es", "ca", "it", "fr")
    }
}
