package dev.trainingplus.feature.competition

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.res.Configuration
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import dev.trainingplus.core.designsystem.R as BrandR

@RunWith(AndroidJUnit4::class)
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

    @Test
    fun landscapeMp4ContainsRightAlignedCompactBottomStackWithoutCategory() {
        exercise(background = false, landscape = true)
    }

    @Test
    fun preparingTakeCanBeDiscardedWithoutPublicationAndRecorderStartsFreshAfterwards() {
        exercise(background = false, discardFirst = true)
    }

    private fun exercise(
        background: Boolean,
        pause: Boolean = false,
        landscape: Boolean = false,
        discardFirst: Boolean = false,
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
            scenario.onActivity {
                it.requestedOrientation =
                    if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            await("requested orientation", 10_000) {
                context.resources.configuration.orientation ==
                    if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
            }
            instrumentation.waitForIdleSync()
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
            if (discardFirst) {
                var discardedId = ""
                var discardedUri = ""
                scenario.onActivity {
                    recorder.start(
                        "DISCARD", "", CompetitionWorkoutSnapshot("discard-first", "DISCARD", ""),
                        CompetitionTimerKind.COUNT_UP, null, audio = true,
                    )
                    val pending = store.list().single { it.state == AttemptState.PREPARING }
                    discardedId = pending.id
                    discardedUri = requireNotNull(pending.videoUri)
                    recorder.discard()
                }
                await("discard finalization", 30_000) { !recorder.busy }
                assertTrue(recorder.discarded)
                assertNull(recorder.error)
                assertNull(callback.get())
                assertNull(store.get(discardedId))
                context.contentResolver.query(
                    Uri.parse(discardedUri), arrayOf(android.provider.MediaStore.Video.Media._ID), null, null, null,
                )?.use { assertFalse(it.moveToFirst()) }
                assertEquals(ClockPhase.READY, recorder.reading.phase)
                assertEquals(0L, recorder.reading.elapsedMillis)
                assertEquals(0L, recorder.videoMillis)
            }
            scenario.onActivity {
                recorder.start(
                    athlete = "TEST ATHLETE",
                    category = if (landscape) "" else "RX TEST",
                    workout = CompetitionWorkoutSnapshot("encoded-test", "TEST WORKOUT", "Camera pipeline verification"),
                    timerKind = CompetitionTimerKind.COUNT_UP,
                    timerDurationMillis = null,
                    audio = true,
                    timerPosition =
                        when {
                            landscape -> CompetitionTimerPosition.BOTTOM_RIGHT
                            background -> CompetitionTimerPosition.TOP_LEFT
                            else -> CompetitionTimerPosition.BOTTOM_RIGHT
                        },
                    overlayOptions =
                        if (landscape) {
                            CompetitionOverlayOptions(
                                timerSize = CompetitionOverlaySize.SMALL,
                                identityPosition = CompetitionTimerPosition.BOTTOM_RIGHT,
                                identitySize = CompetitionOverlaySize.LARGE,
                            )
                        } else {
                            CompetitionOverlayOptions()
                        },
                )
            }
            await("CameraX recording start", 20_000) { recorder.recording }
            scenario.onActivity {
                assertTrue(
                    "Placement must be locked throughout continuous recording",
                    runCatching { recorder.selectTimerPosition(CompetitionTimerPosition.TOP_RIGHT) }.isFailure,
                )
                assertTrue(runCatching { recorder.selectVideoOrientation(CompetitionVideoOrientation.PORTRAIT) }.isFailure)
                assertTrue(runCatching { recorder.selectOverlayOptions(CompetitionOverlayOptions()) }.isFailure)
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
                when {
                    landscape -> CompetitionTimerPosition.BOTTOM_RIGHT
                    background -> CompetitionTimerPosition.TOP_LEFT
                    else -> CompetitionTimerPosition.BOTTOM_RIGHT
                },
                saved.timerPosition,
            )
            assertEquals(
                if (landscape) CompetitionVideoOrientation.LANDSCAPE else CompetitionVideoOrientation.PORTRAIT,
                saved.videoOrientation,
            )
            verifyEncodedFile(Uri.parse(saved.videoUri), background, saved.quality, saved.timerPosition, landscape)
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
        landscape: Boolean,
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
            val prefix =
                when {
                    landscape -> "landscape"
                    background -> "background"
                    else -> "normal"
                }
            val early =
                checkNotNull(retriever.getFrameAtTime(if (background) 1_500_000 else 11_500_000, MediaMetadataRetriever.OPTION_CLOSEST))
            val later =
                checkNotNull(retriever.getFrameAtTime(if (background) 3_500_000 else 13_500_000, MediaMetadataRetriever.OPTION_CLOSEST))
            export(early, File(directory, "$prefix-early-encoded.png"))
            export(later, File(directory, "$prefix-later-encoded.png"))
            assertEquals("Decoded display orientation", landscape, early.width > early.height)
            val first = normalize(early)
            val second = normalize(later)
            for (bitmap in listOf(first, second)) {
                if (landscape) {
                    val top = bitmap.height - 254f
                    assertMask(
                        bitmap,
                        expected(bitmap.height, "TEST ATHLETE", 676f, top + 42.5f, 31.25f, true, glyphScale = 1.25f, alignRight = true),
                        150,
                        top.toInt() + 10,
                        678,
                        top.toInt() + 46,
                    )
                    assertMask(
                        bitmap,
                        expected(bitmap.height, "TEST WORKOUT", 676f, top + 75f, 23.75f, glyphScale = 1.25f, alignRight = true),
                        150,
                        top.toInt() + 49,
                        678,
                        top.toInt() + 78,
                    )
                } else {
                    assertMask(bitmap, expected(bitmap.height, "TEST ATHLETE", 44f, 62f, 25f, true), 42, 37, 440, 65)
                    assertMask(bitmap, expected(bitmap.height, "RX TEST", 44f, 88f, 18f), 42, 67, 440, 91)
                    assertMask(bitmap, expected(bitmap.height, "TEST WORKOUT", 44f, 114f, 19f), 42, 93, 440, 117)
                }
                // This landscape camera fixture is white behind the transparent white wordmark.
                // Both aspect ratios' logo pixels/alpha are checked independently by the renderer test.
                if (!landscape) assertLogo(bitmap)
            }
            val firstTick = matchTimer(first, position, landscape = landscape)
            val lastTick = matchTimer(second, position, landscape = landscape)
            assertTrue("Encoded timer did not advance: $firstTick -> $lastTick", lastTick > firstTick + 5)
            if (!background) {
                val countdown = normalize(checkNotNull(retriever.getFrameAtTime(1_500_000, MediaMetadataRetriever.OPTION_CLOSEST)))
                export(countdown, File(directory, "$prefix-countdown-encoded.png"))
                matchTimer(countdown, position, countdown = true, landscape = landscape)
                countdown.recycle()
            }
            export(expected(first.height, "TEST ATHLETE", 44f, 62f, 25f, true), File(directory, "$prefix-expected-athlete-mask.png"))
            val logoVerification =
                if (landscape) "both-aspect renderer pixel/alpha check (white camera background)" else "encoded glyph-mask match"
            File(directory, "$prefix-verification.txt").writeText(
                "Encoded dimensions: ${width}x$height ($quality)\n" +
                    "Independent glyph-mask matched timer: ${firstTick * 100L}ms -> ${lastTick * 100L}ms\n" +
                    "Identity/workout glyph masks matched decoded frames; position=$position; " +
                    "countdown=${!background}; original audio track present.\n" +
                    "Logo: $logoVerification.\n",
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
        glyphScale: Float = 1f,
        alignRight: Boolean = false,
    ): Bitmap {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = target ?: Bitmap.createBitmap(720, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = size / glyphScale
                textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
                typeface = ResourcesCompat.getFont(context, if (hero) BrandR.font.archivo_extrabold else BrandR.font.inter_regular)
                fontFeatureSettings = "tnum"
            }
        // Preserve the base font's glyph advances when validating scaled camera text.
        Canvas(bitmap).apply {
            translate(x, baseline)
            scale(glyphScale, glyphScale)
            drawText(text, 0f, 0f, paint)
        }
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
        if (score <= .70) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = File(context.getExternalFilesDir(null), "competition-test-evidence").apply { mkdirs() }
            export(actual, File(directory, "mismatch-$left-$top-actual.png"))
            export(mask, File(directory, "mismatch-$left-$top-expected.png"))
        }
        mask.recycle()
        assertTrue("Encoded overlay region ($left,$top) missing expected glyphs; match=$score", score > 0.70)
    }

    private fun matchTimer(
        bitmap: Bitmap,
        position: CompetitionTimerPosition,
        countdown: Boolean = false,
        landscape: Boolean = false,
    ): Int {
        val scale = if (landscape) .75f else 1f
        val left =
            if (position in listOf(CompetitionTimerPosition.TOP_RIGHT, CompetitionTimerPosition.BOTTOM_RIGHT)) {
                692f - 326f * scale
            } else {
                28f
            }
        val top =
            if (position in listOf(CompetitionTimerPosition.BOTTOM_LEFT, CompetitionTimerPosition.BOTTOM_RIGHT)) {
                bitmap.height - 54f - 128f * scale
            } else {
                if (landscape) 28f else 136f
            }
        val mask = Bitmap.createBitmap(720, bitmap.height, Bitmap.Config.ARGB_8888)
        val candidates =
            (if (countdown) 1..10 else 0..80).map { tick ->
                val text = if (countdown) tick.toString() else timerText(tick * 100L)
                val rightAligned = position in listOf(CompetitionTimerPosition.TOP_RIGHT, CompetitionTimerPosition.BOTTOM_RIGHT)
                expected(
                    bitmap.height, text, if (rightAligned) 676f else 44f, top + 79f * scale, 42f * scale,
                    true, target = mask, glyphScale = scale, alignRight = rightAligned,
                )
                val score =
                    maskScore(
                        bitmap,
                        mask,
                        (left + 14 * scale).toInt(),
                        (top + 37 * scale).toInt(),
                        (left + 312 * scale).toInt(),
                        (top + 82 * scale).toInt(),
                    )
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
        val width = minOf(132f, 22f * logo.intrinsicWidth / logo.intrinsicHeight.coerceAtLeast(1))
        val height = width * logo.intrinsicHeight / logo.intrinsicWidth.coerceAtLeast(1)
        val mask = Bitmap.createBitmap(720, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        canvas.translate(676f - width, bitmap.height - 28f - height)
        logo.setBounds(0, 0, width.toInt(), height.toInt())
        logo.draw(canvas)
        assertMask(bitmap, mask, 544, bitmap.height - 50, 675, bitmap.height - 29)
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
