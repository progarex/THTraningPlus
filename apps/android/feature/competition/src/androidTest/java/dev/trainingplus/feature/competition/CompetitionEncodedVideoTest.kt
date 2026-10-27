package dev.trainingplus.feature.competition

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import dev.trainingplus.core.designsystem.R as BrandR

class CompetitionEncodedVideoTest {
    @get:Rule
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

    @Test
    fun shortEncodedMp4ContainsIdentityAdvancingTimerAndAudio() {
        exercise(background = false)
    }

    @Test
    fun movingHostToBackgroundStopsAndPublishesExplicitInterruptedAttempt() {
        exercise(background = true)
    }

    @Test
    fun pauseResumesEncodedVideoAndFreezesWorkoutClock() {
        exercise(background = false, pause = true)
    }

    private fun exercise(
        background: Boolean,
        pause: Boolean = false,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val callback = AtomicReference<CompetitionAttempt?>()
        lateinit var recorder: CompetitionRecorder
        var recorderCreated = false
        val store = CompetitionAttemptStore(context)
        ProcessCameraProvider.getInstance(context).get(30, TimeUnit.SECONDS)
        val scenario = ActivityScenario.launch(CompetitionCameraTestActivity::class.java)
        var result: CompetitionAttempt? = null
        lateinit var preview: PreviewView
        try {
            scenario.onActivity { activity ->
                preview =
                    PreviewView(activity).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                    }
                recorder = CompetitionRecorder(activity, activity, activity, store) { callback.set(it) }
                recorderCreated = true
                // Match AndroidView: the provider may already be initialized while its view is detached.
                recorder.attach(preview)
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                assertFalse(recorder.ready)
                assertNull(recorder.error)
                activity.setContentView(preview)
            }
            await("camera ready", 30_000) { recorder.ready }
            scenario.onActivity {
                recorder.start(
                    athlete = "TEST ATHLETE",
                    category = "RX TEST",
                    workout = CompetitionWorkoutSnapshot("encoded-test", "TEST WORKOUT", "Camera pipeline verification"),
                    timerKind = CompetitionTimerKind.COUNT_UP,
                    timerDurationMillis = null,
                    audio = true,
                    timerPosition = if (background) CompetitionTimerPosition.TOP_LEFT else CompetitionTimerPosition.BOTTOM_RIGHT,
                )
            }
            await("CameraX recording start", 20_000) { recorder.recording }
            scenario.onActivity {
                assertTrue(
                    "Placement must be locked throughout continuous recording",
                    runCatching { recorder.selectTimerPosition(CompetitionTimerPosition.TOP_RIGHT) }.isFailure,
                )
                if (background) recorder.startWorkout(0) else recorder.startWorkout()
            }
            SystemClock.sleep(if (background) 5000 else 15500)
            if (pause) {
                scenario.onActivity { recorder.togglePause() }
                await("pause event", 10_000) { recorder.paused }
                val frozen = recorder.reading
                val duration = recorder.videoMillis
                SystemClock.sleep(1500)
                assertEquals(frozen, recorder.reading)
                assertTrue("Paused video must not keep recording", recorder.videoMillis - duration < 300)
                scenario.onActivity { recorder.togglePause() }
                await("resume event", 10_000) { !recorder.paused }
                SystemClock.sleep(1500)
                assertTrue(recorder.reading.elapsedMillis >= frozen.elapsedMillis + 1000)
            }
            if (background) {
                scenario.moveToState(Lifecycle.State.CREATED)
            } else {
                scenario.onActivity {
                    recorder.finishWorkout()
                    recorder.stop()
                }
            }
            await("video finalization: ${recorder.error}", 30_000) { !recorder.busy }
            result = callback.get()
            assertNotNull("Saved callback missing; error=${recorder.error}", result)
            val saved = checkNotNull(result)
            assertTrue(saved.published)
            assertTrue(saved.audio)
            assertEquals(if (pause) 1 else 0, saved.pauseCount)
            assertTrue(saved.recordingDurationMillis >= 3000)
            assertEquals(if (background) AttemptState.INTERRUPTED else AttemptState.SAVED, saved.state)
            assertEquals(if (background) "APP_BACKGROUNDED" else "USER_STOP", saved.detail)
            assertEquals(!background, saved.workoutFinished)
            assertEquals(if (background) 0L else 10_000L, saved.countdownMillis)
            assertEquals(
                if (background) CompetitionTimerPosition.TOP_LEFT else CompetitionTimerPosition.BOTTOM_RIGHT,
                saved.timerPosition,
            )
            verifyEncodedFile(Uri.parse(saved.videoUri), background, saved.quality, saved.timerPosition)
        } finally {
            instrumentation.runOnMainSync { if (recorderCreated) recorder.dispose() }
            scenario.close()
            result?.videoUri?.let { context.contentResolver.delete(Uri.parse(it), null, null) }
            result?.let { kotlinx.coroutines.runBlocking { store.deleteAttemptMetadata(it.id) } }
            store.close()
        }
    }

    private fun verifyEncodedFile(
        uri: Uri,
        background: Boolean,
        quality: String,
        position: CompetitionTimerPosition,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val mimes = (0 until extractor.trackCount).map { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }
            assertTrue("No encoded video track: $mimes", mimes.any { it.startsWith("video/") })
            assertTrue("No encoded original audio track: $mimes", mimes.any { it.startsWith("audio/") })
        } finally {
            extractor.release()
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            assertEquals(if (quality == "1080p") 1920 else 1280, maxOf(width, height))
            assertEquals(if (quality == "1080p") 1080 else 720, minOf(width, height))
            val directory = File(context.getExternalFilesDir(null), "competition-test-evidence").apply { mkdirs() }
            val prefix = if (background) "background" else "normal"
            val early =
                checkNotNull(retriever.getFrameAtTime(if (background) 1_500_000 else 11_500_000, MediaMetadataRetriever.OPTION_CLOSEST))
            val later =
                checkNotNull(retriever.getFrameAtTime(if (background) 3_500_000 else 13_500_000, MediaMetadataRetriever.OPTION_CLOSEST))
            export(early, File(directory, "$prefix-early-encoded.png"))
            export(later, File(directory, "$prefix-later-encoded.png"))
            val first = normalize(early)
            val second = normalize(later)
            for (bitmap in listOf(first, second)) {
                assertMask(bitmap, expected(bitmap.height, "TEST ATHLETE", 48f, 62f, 25f, true), 46, 37, 676, 65)
                assertMask(bitmap, expected(bitmap.height, "RX TEST", 48f, 88f, 18f), 46, 67, 676, 91)
                assertMask(bitmap, expected(bitmap.height, "TEST WORKOUT", 48f, 114f, 19f), 46, 93, 676, 117)
                assertLogo(bitmap)
            }
            val firstTick = matchTimer(first, position)
            val lastTick = matchTimer(second, position)
            assertTrue("Encoded timer did not advance: $firstTick -> $lastTick", lastTick > firstTick + 5)
            if (!background) {
                val countdown = normalize(checkNotNull(retriever.getFrameAtTime(1_500_000, MediaMetadataRetriever.OPTION_CLOSEST)))
                export(countdown, File(directory, "$prefix-countdown-encoded.png"))
                matchTimer(countdown, position, countdown = true)
                countdown.recycle()
            }
            export(expected(first.height, "TEST ATHLETE", 48f, 62f, 25f, true), File(directory, "$prefix-expected-athlete-mask.png"))
            File(directory, "$prefix-verification.txt").writeText(
                "Encoded dimensions: ${width}x$height ($quality)\n" +
                    "Independent glyph-mask matched timer: ${firstTick * 100L}ms -> ${lastTick * 100L}ms\n" +
                    "Identity/category/workout/footer logo masks matched decoded frames; position=$position; " +
                    "countdown=${!background}; original audio track present.\n",
            )
        } finally {
            retriever.release()
        }
    }

    private fun normalize(bitmap: Bitmap): Bitmap = Bitmap.createScaledBitmap(bitmap, 720, bitmap.height * 720 / bitmap.width, true)

    /** Independent glyph oracle: no production overlay renderer invoked. */
    private fun expected(
        height: Int,
        text: String,
        x: Float,
        baseline: Float,
        size: Float,
        hero: Boolean = false,
        target: Bitmap? = null,
    ): Bitmap {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = target ?: Bitmap.createBitmap(720, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = size
                typeface = ResourcesCompat.getFont(context, if (hero) BrandR.font.archivo_extrabold else BrandR.font.inter_regular)
                fontFeatureSettings = "tnum"
            }
        Canvas(bitmap).drawText(text, x, baseline, paint)
        return bitmap
    }

    private fun maskScore(
        actual: Bitmap,
        mask: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Double {
        var expectedCount = 0
        var actualCount = 0
        var matched = 0
        for (y in top..bottom) {
            for (x in left..right) {
                val expectedWhite = Color.alpha(mask.getPixel(x, y)) > 180
                val pixel = actual.getPixel(x, y)
                val actualWhite = Color.red(pixel) > 150 && Color.green(pixel) > 150 && Color.blue(pixel) > 150
                if (actualWhite) actualCount++
                if (expectedWhite) {
                    expectedCount++
                    if (actualWhite) matched++
                }
            }
        }
        return 2.0 * matched / (expectedCount + actualCount).coerceAtLeast(1)
    }

    private fun assertMask(
        actual: Bitmap,
        mask: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        val score = maskScore(actual, mask, left, top, right, bottom)
        mask.recycle()
        assertTrue("Encoded overlay region ($left,$top) missing expected glyphs; match=$score", score > 0.70)
    }

    private fun matchTimer(
        bitmap: Bitmap,
        position: CompetitionTimerPosition,
        countdown: Boolean = false,
    ): Int {
        val left = if (position in listOf(CompetitionTimerPosition.TOP_RIGHT, CompetitionTimerPosition.BOTTOM_RIGHT)) 366 else 28
        val top =
            if (position in listOf(CompetitionTimerPosition.BOTTOM_LEFT, CompetitionTimerPosition.BOTTOM_RIGHT)) {
                bitmap.height - 212
            } else {
                148
            }
        val mask = Bitmap.createBitmap(720, bitmap.height, Bitmap.Config.ARGB_8888)
        val candidates =
            (if (countdown) 1..10 else 0..80).map { tick ->
                val text = if (countdown) tick.toString() else timerText(tick * 100L)
                expected(bitmap.height, text, left + 16f, top + 79f, 42f, true, target = mask)
                val score = maskScore(bitmap, mask, left + 14, top + 37, left + 312, top + 82)
                tick to score
            }
        mask.recycle()
        val best = candidates.maxBy { it.second }
        assertTrue("Encoded timer glyphs missing; best=$best", best.second > 0.70)
        return best.first
    }

    private fun assertLogo(bitmap: Bitmap) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val logo = checkNotNull(ContextCompat.getDrawable(context, BrandR.drawable.logo_horizontal_white))
        val width = minOf(192f, 28f * logo.intrinsicWidth / logo.intrinsicHeight.coerceAtLeast(1))
        val height = width * logo.intrinsicHeight / logo.intrinsicWidth.coerceAtLeast(1)
        val mask = Bitmap.createBitmap(720, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        canvas.translate((720f - width) / 2, bitmap.height - 68f + (40f - height) / 2)
        logo.setBounds(0, 0, width.toInt(), height.toInt())
        logo.draw(canvas)
        assertMask(bitmap, mask, 260, bitmap.height - 66, 460, bitmap.height - 29)
    }

    private fun export(
        bitmap: Bitmap,
        destination: File,
    ) {
        destination.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun await(
        label: String,
        timeoutMillis: Long,
        predicate: () -> Boolean,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (SystemClock.elapsedRealtime() < deadline) {
            var done = false
            instrumentation.runOnMainSync { done = predicate() }
            if (done) return
            SystemClock.sleep(100)
        }
        error("Timed out waiting for $label")
    }
}
