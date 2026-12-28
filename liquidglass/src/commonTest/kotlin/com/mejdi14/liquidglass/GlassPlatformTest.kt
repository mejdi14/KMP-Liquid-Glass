package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class GlassPlatformTest {
    @Test
    fun androidRequiresApi33ForAgsl() {
        for (api in 24..32) {
            assertNull(androidShaderCandidate(api), "Android API $api")
        }
        assertEquals(GlassShaderCandidate.Agsl, androidShaderCandidate(33))
        assertEquals(GlassShaderCandidate.Agsl, androidShaderCandidate(34))
    }

    @Test
    fun transparencyAndFallbackOverrideShaderEligibilityIndependentlyOfMotion() {
        for (candidate in GlassShaderCandidate.entries) {
            for (reducedMotion in listOf(false, true)) {
                val preferences = GlassPreferences(reducedMotion = reducedMotion)
                assertEquals(candidate, eligibleShader(candidate, preferences))
                assertNull(eligibleShader(candidate, preferences.copy(forceFallback = true)))
                assertNull(eligibleShader(candidate, preferences.copy(reducedTransparency = true)))
            }
        }
        assertNull(eligibleShader(null, GlassPreferences()))
    }

    @Test
    fun reportsOnlyImplementedAdaptersAndRespectsOverrides() {
        val preferred = when (platformShaderCandidate()) {
            GlassShaderCandidate.Agsl -> GlassBackend.Agsl
            GlassShaderCandidate.Skia -> GlassBackend.SkSL
            null -> GlassBackend.Compose
        }
        assertEquals(preferred, glassBackend())
        assertEquals(GlassBackend.Compose, glassBackend(GlassPreferences(forceFallback = true)))
        assertEquals(GlassBackend.Compose, glassBackend(GlassPreferences(reducedTransparency = true)))
    }
}
