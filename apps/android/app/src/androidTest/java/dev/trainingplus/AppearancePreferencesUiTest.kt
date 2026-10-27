package dev.trainingplus

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.workouts.AppPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File
import kotlin.math.abs

/**
 * Appearance settings end to end: choices persist across recreation, reset clears only appearance keys
 * (unit, locale and unknown keys survive), the app text size scales on top of the system font scale, and
 * palette/background previews render visibly (pixel checks plus PNGs in additionalTestOutputDir).
 */
class AppearancePreferencesUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule(order = 0)
    val fixture =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"$ATHLETE"}"""))
                    db.settings().write(
                        AppSettingsRow(payload = """{"unit":"lb","locale":"es","theme":"dark","qaUnknown":"keep"}"""),
                    )
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    // One long-lived reader like the other UI tests: reopening Room (and its PRAGMA quick_check) on every
    // poll competes with the app's settings transaction and could starve it.
    private lateinit var db: JournalDatabase

    @Before
    fun openDatabase() {
        db = JournalDatabase.open(context)
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    private fun storedPayload(): String = db.settings().read() ?: "{}"

    private fun stored(): AppPreferences = AppPreferences.decode(storedPayload())

    private fun awaitStored(
        description: String,
        predicate: (AppPreferences) -> Boolean,
    ) {
        try {
            compose.waitUntil(10_000) { predicate(stored()) }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("$description; stored settings: ${storedPayload()}", timeout)
        }
    }

    private fun openSettings() {
        compose.waitUntil(20_000) { compose.onAllNodes(hasTestTag("nav-settings")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("nav-settings").performClick()
        compose.waitUntil(20_000) { compose.onAllNodes(hasTestTag("appearance-settings")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun choose(
        key: String,
        option: String,
    ) {
        val tag = "appearance-$key-$option"
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        // The tile only becomes selected after the view model committed the settings transaction.
        try {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasTestTag(tag) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            val node = compose.onNodeWithTag(tag).printToString()
            throw AssertionError("$tag was not applied: $node; stored settings: ${storedPayload()}", timeout)
        }
        awaitStored("$key=$option was not persisted") { it.values[key]?.toString()?.trim('"') == option }
        compose.waitForIdle()
    }

    private fun athleteHeight(): Int {
        compose.waitForIdle()
        return compose.onNodeWithText(ATHLETE).fetchSemanticsNode().size.height
    }

    @Test
    fun settingsUsesTheSameHeaderAsHome() {
        compose.waitUntil(20_000) { compose.onAllNodesWithText("En el dispositivo").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        val homeStatusSize = compose.onNodeWithTag("app-header-status").fetchSemanticsNode().size
        openSettings()
        compose.onNodeWithTag("app-header").assertIsDisplayed()
        compose.onNodeWithTag("app-header-status").assertIsDisplayed()
        compose.onNodeWithText("En el dispositivo").assertIsDisplayed()
        assertEquals(homeStatusSize, compose.onNodeWithTag("app-header-status").fetchSemanticsNode().size)
    }

    @Test
    fun choicesPersistAcrossRecreationAndResetKeepsUnitLocaleAndUnknownKeys() {
        openSettings()
        choose("theme", "light")
        choose("palette", "cyan")
        choose("textSize", "large")
        choose("background", "velocity")

        compose.activityRule.scenario.recreate()
        openSettings()
        for (tag in listOf("theme-light", "palette-cyan", "textSize-large", "background-velocity")) {
            compose.onNodeWithTag("appearance-$tag").performScrollTo().assertIsSelected()
        }
        compose.onNodeWithTag("appearance-theme-dark").assertIsNotSelected()
        with(stored()) {
            assertEquals("light", theme)
            assertEquals("cyan", palette)
            assertEquals("large", textSize)
            assertEquals("velocity", background)
            assertEquals("lb", unit)
            assertEquals("es", locale)
        }
        // Spanish UI was preserved through the appearance changes.
        compose.onNodeWithText("Restablecer apariencia").performScrollTo()

        compose.onNodeWithTag("appearance-reset").performScrollTo().performClick()
        awaitStored("reset did not clear appearance keys") { prefs -> AppPreferences.APPEARANCE_KEYS.none { it in prefs.values } }
        with(stored()) {
            assertEquals("lb", unit)
            assertEquals("es", locale)
            assertEquals("\"keep\"", values["qaUnknown"].toString())
            assertEquals("dark", theme)
            assertEquals("signal", palette)
            assertEquals("standard", textSize)
            assertEquals("none", background)
        }
        compose.onNodeWithTag("appearance-theme-dark").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("appearance-palette-signal").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("appearance-textSize-standard").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("appearance-background-none").performScrollTo().assertIsSelected()

        compose.activityRule.scenario.recreate()
        openSettings()
        compose.onNodeWithTag("appearance-theme-dark").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Restablecer apariencia").performScrollTo()
    }

    @Test
    fun largeAppTextScalesAboveCompactAndStacksOnTheSystemFontScale() {
        val original = shell("settings get system font_scale").trim().toFloatOrNull()?.takeIf { it > 0f } ?: 1f
        try {
            setSystemFontScale(1f)
            openSettings()
            choose("textSize", "compact")
            val compact = athleteHeight()
            choose("textSize", "large")
            val large = athleteHeight()
            assertTrue("large=$large compact=$compact", large >= compact * 1.12f)

            // Android's own font scale must still apply on top of the app's Large size (accessibility).
            setSystemFontScale(1.3f)
            openSettings()
            compose.onNodeWithTag("appearance-textSize-large").performScrollTo().assertIsSelected()
            val accessible = athleteHeight()
            assertTrue("system-scaled=$accessible large=$large", accessible >= large * 1.08f)
        } finally {
            setSystemFontScale(original)
        }
    }

    @Test
    fun palettePreviewAndBackdropRenderVisibly() {
        openSettings()
        choose("theme", "light")
        choose("palette", "cyan")
        choose("background", "velocity")
        val folder = outputFolder()

        val palette = capture("appearance-palette-cyan", folder)
        // Selected tile outline and preview action use the light-mode Electric Cyan accent (CyanDeep).
        assertTrue("Electric Cyan accent not drawn", palette.hasColorNear(0xFF0E8FA8.toInt()))

        val velocity = capture("appearance-background-velocity", folder)
        val plain = capture("appearance-background-none", folder)
        assertTrue(
            "procedural backdrop should add visible line detail",
            velocity.distinctColors() > plain.distinctColors() + 8,
        )
        assertFalse(velocity.sameAs(plain))

        val root = compose.onRoot().captureToImage().asAndroidBitmap()
        save(root, File(folder, "appearance-settings-light-cyan-velocity.png"))
    }

    private fun capture(
        tag: String,
        folder: File,
    ): Bitmap {
        val node = compose.onNodeWithTag(tag).performScrollTo()
        compose.waitForIdle()
        return node.captureToImage().asAndroidBitmap().also { save(it, File(folder, "$tag.png")) }
    }

    private fun outputFolder(): File {
        val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val folder = File(output?.let(::File) ?: requireNotNull(context.getExternalFilesDir(null)), "qa-screenshots")
        check(folder.isDirectory || folder.mkdirs()) { "Cannot create screenshot output: $folder" }
        return folder
    }

    private fun save(
        bitmap: Bitmap,
        file: File,
    ) {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun Bitmap.pixels(): IntArray = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun Bitmap.distinctColors(): Int = pixels().toSet().size

    private fun Bitmap.hasColorNear(target: Int): Boolean =
        pixels().any { pixel ->
            listOf(16, 8, 0).all { shift -> abs(((pixel shr shift) and 0xFF) - ((target shr shift) and 0xFF)) <= 12 }
        }

    private fun shell(command: String): String =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader()
            .use { it.readText() }

    private fun setSystemFontScale(scale: Float) {
        shell("settings put system font_scale $scale")
        compose.waitUntil(15_000) {
            // The activity is recreated by the configuration change; tolerate the brief gap.
            runCatching { abs(compose.activity.resources.configuration.fontScale - scale) < 0.01f }.getOrDefault(false)
        }
        compose.waitForIdle()
    }

    private companion object {
        const val ATHLETE = "Appearance athlete"
    }
}
