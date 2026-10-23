package dev.trainingplus.feature.gps

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.location.Location
import android.os.Looper
import android.os.SystemClock
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Tasks
import dev.trainingplus.core.domain.GpsFilter
import dev.trainingplus.core.domain.GpsFix
import dev.trainingplus.core.domain.GpsSportPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// Role: Location Engineer. Requires a Google Play emulator/device; not outdoor GNSS evidence.
class FusedReplayTest {
    @get:Rule
    val visibleActivity = ActivityScenarioRule(FusedReplayActivity::class.java)

    @SuppressLint("MissingPermission")
    @Test
    fun highAccuracyFusedMockCallbacksReplayWithoutBridgingProviderGaps() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(
            context.packageManager.getLaunchIntentForPackage("com.google.android.gms") != null ||
                runCatching { context.packageManager.getPackageInfo("com.google.android.gms", 0) }.isSuccess,
        )

        fun shell(command: String) {
            instrumentation.uiAutomation.executeShellCommand(command).use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { input -> input.readBytes() }
            }
        }
        shell("pm grant ${context.packageName} ${Manifest.permission.ACCESS_COARSE_LOCATION}")
        shell("pm grant ${context.packageName} ${Manifest.permission.ACCESS_FINE_LOCATION}")
        shell("appops set ${context.packageName} android:mock_location allow")
        val client = LocationServices.getFusedLocationProviderClient(context)
        val fixes = LinkedBlockingQueue<Location>()
        val callback =
            object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.locations.forEach { fixes.offer(it) }
                }
            }
        try {
            Tasks.await(client.setMockMode(true), 10, TimeUnit.SECONDS)
            Tasks.await(
                client.requestLocationUpdates(
                    LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
                        .setMinUpdateIntervalMillis(0).setMinUpdateDistanceMeters(0f).build(),
                    callback,
                    Looper.getMainLooper(),
                ),
                10,
                TimeUnit.SECONDS,
            )
            val policy = GpsSportPolicy.forSport("free-run")
            var previous: GpsFix? = null
            var distance = 0.0
            var segments = 0
            var previousSecond = 0L
            // The final jump is 20 seconds later and must become an anchor, not a kilometre.
            listOf(0L to 0.0, 2L to 0.00005, 22L to 0.01).forEach { (seconds, longitude) ->
                SystemClock.sleep((seconds - previousSecond) * 1000)
                previousSecond = seconds
                val location =
                    Location("fused").apply {
                        latitude = 0.0
                        this.longitude = longitude
                        accuracy = 5f
                        speed = 3f
                        time = System.currentTimeMillis()
                        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    }
                Tasks.await(client.setMockLocation(location), 10, TimeUnit.SECONDS)
                val delivered = requireNotNull(fixes.poll(10, TimeUnit.SECONDS)) { "Fused mock callback missing at replay second $seconds" }
                val fix =
                    GpsFix(
                        delivered.latitude,
                        delivered.longitude,
                        delivered.accuracy,
                        delivered.elapsedRealtimeNanos,
                        delivered.time,
                        delivered.speed.toDouble(),
                    )
                // Real replay timestamps avoid future-dated fixes rejected by newer Fused providers.
                val step = requireNotNull(GpsFilter.accept(fix, previous, fix.elapsedNanos, policy))
                distance += step.distanceM
                if (step.startsSegment) segments++
                previous = fix
            }
            assertEquals(5.56, distance, 0.1)
            assertEquals(2, segments)
            assertTrue(distance < 10.0)
        } finally {
            Tasks.await(client.removeLocationUpdates(callback), 10, TimeUnit.SECONDS)
            Tasks.await(client.setMockMode(false), 10, TimeUnit.SECONDS)
            shell("appops set ${context.packageName} android:mock_location default")
        }
    }
}

class FusedReplayActivity : Activity()
