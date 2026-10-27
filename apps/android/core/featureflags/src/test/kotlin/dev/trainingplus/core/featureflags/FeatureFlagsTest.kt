package dev.trainingplus.core.featureflags

import org.junit.Assert.assertFalse
import org.junit.Assume.assumeFalse
import org.junit.Test

class FeatureFlagsTest {
    @Test
    fun defaultBuildIsOffline() {
        // Only meaningful for the default build; an explicit online build is allowed to differ.
        assumeFalse(System.getProperty("trainingplus.online") == "true")
        assertFalse(FeatureFlags.ONLINE_ENABLED)
    }

    @Test
    fun agentToolsAreOffByDefault() {
        assumeFalse(System.getProperty("trainingplus.appFunctions") == "true")
        assertFalse(FeatureFlags.APP_FUNCTIONS_ENABLED)
    }
}
