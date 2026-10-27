package dev.trainingplus.feature.competition

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Speaker cues only: original microphone audio is never replaced or synthetically mixed. */
internal class WorkoutCountdownAudio(private val onUnavailable: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var generator: ToneGenerator? = null
    private var tracker = CountdownCueTracker()
    private var clock: FrameClock? = null
    private var phases: ((Long) -> String)? = null
    private var lastPhase: String? = null
    private val releaseTone = Runnable { cancel() }
    private val tick =
        object : Runnable {
            override fun run() {
                val reading = clock?.current(SystemClock.elapsedRealtimeNanos()) ?: return
                try {
                    when (tracker.sample(reading)) {
                        CountdownCue.TICK -> play(ToneGenerator.TONE_PROP_BEEP, 100)
                        CountdownCue.START -> play(ToneGenerator.TONE_PROP_ACK, 400)
                        null -> Unit
                    }
                } catch (_: RuntimeException) {
                    onUnavailable()
                    cancel()
                    return
                }
                val boundaries = phases
                if (boundaries != null && reading.phase in setOf(ClockPhase.RUNNING, ClockPhase.FINISHED)) {
                    val key = boundaries(reading.elapsedMillis)
                    try {
                        if (lastPhase != null && key != lastPhase) play(ToneGenerator.TONE_PROP_ACK, 400)
                    } catch (_: RuntimeException) {
                        onUnavailable()
                        cancel()
                        return
                    }
                    lastPhase = key
                }
                if (reading.phase == ClockPhase.COUNTDOWN) {
                    handler.postDelayed(this, 20)
                } else if (boundaries != null && reading.phase == ClockPhase.RUNNING) {
                    // Interval setups beep at every work/rest/round change, like the main timer.
                    handler.postDelayed(this, 50)
                } else {
                    // Let the distinct start tone finish, then relinquish the audio resource.
                    handler.postDelayed(releaseTone, 450)
                }
            }
        }

    fun start(
        clock: FrameClock,
        phases: ((Long) -> String)? = null,
    ) {
        cancel()
        try {
            generator = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tracker = CountdownCueTracker()
            this.phases = phases
            lastPhase =
                clock.current(SystemClock.elapsedRealtimeNanos()).takeIf { it.phase == ClockPhase.RUNNING }
                    ?.let { phases?.invoke(it.elapsedMillis) }
            this.clock = clock
            tick.run()
        } catch (_: RuntimeException) {
            onUnavailable()
            cancel()
        }
    }

    private fun play(
        type: Int,
        durationMillis: Int,
    ) {
        check(generator?.startTone(type, durationMillis) == true) { "Countdown tone playback failed" }
    }

    fun cancel() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(releaseTone)
        clock = null
        phases = null
        lastPhase = null
        val previous = generator
        generator = null
        try {
            previous?.stopTone()
        } catch (_: RuntimeException) {
            onUnavailable()
        } finally {
            try {
                previous?.release()
            } catch (_: RuntimeException) {
                onUnavailable()
            }
        }
    }
}
