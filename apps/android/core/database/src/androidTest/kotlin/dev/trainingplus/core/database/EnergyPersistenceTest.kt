package dev.trainingplus.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EnergyPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "energy-${UUID.randomUUID()}.db"

    @After fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test fun freshBaselinePersistsEnergyAndProfileSnapshotsWithoutInventingInputs() {
        val db = JournalDatabase.open(context, name)
        try {
            db.training().saveProfile(LocalProfileRow(payload = """{"name":"Today","bodyweightKg":99.0}"""))
            val track = LiveTrackRow("old", "{}", 1, 3600000, 1000.0, "FINISHED")
            db.tracking().write(track)
            assertNull(db.tracking().track("old")?.profileSnapshotPayload)
            assertNull(db.tracking().track("old")?.energyEstimatePayload)
            assertNull(track.energyEstimate().inputs.bodyweightKg)
            assertEquals(70.0, track.energyEstimate().inputs.referenceWeightKg)
            val snapshot = """{"name":"Then","bodyweightKg":60.0}"""
            val updated = track.copy(sport = "running", movingMs = 3600000, profileSnapshotPayload = snapshot).freezeEnergyEstimate()
            db.tracking().write(updated)
            assertNotNull(updated.energyEstimatePayload)
        } finally {
            db.close()
        }
        val reopened = JournalDatabase.open(context, name)
        try {
            val track = requireNotNull(reopened.tracking().track("old"))
            assertEquals(60.0, track.energyEstimate().inputs.bodyweightKg)
            // Running uses the distance-based cost (1 kcal/kg/km): 60 kg over the frozen 1 km.
            assertEquals(60.0, track.energyEstimate().activeKcal!!, 0.001)
        } finally {
            reopened.close()
        }
    }
}
