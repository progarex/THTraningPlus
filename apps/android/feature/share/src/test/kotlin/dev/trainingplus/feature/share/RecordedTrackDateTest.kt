package dev.trainingplus.feature.share

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

/** Graphics & Media Engineer: historical dates never follow later device timezone changes. */
class RecordedTrackDateTest {
    @Test
    fun savedTimezoneAndLegacyUtcAreIndependentOfDeviceTimezone() {
        val original = TimeZone.getDefault()
        try {
            listOf("Pacific/Auckland", "America/New_York").forEach { deviceZone ->
                TimeZone.setDefault(TimeZone.getTimeZone(deviceZone))
                assertEquals("1969-12-31", recordedTrackDate(0L, "America/Los_Angeles"))
                assertEquals("1970-01-01", recordedTrackDate(0L, "Pacific/Auckland"))
                assertEquals("1970-01-01", recordedTrackDate(0L, null))
            }
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
