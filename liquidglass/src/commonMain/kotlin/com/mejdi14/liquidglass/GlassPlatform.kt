package com.mejdi14.liquidglass

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Preferred backend for [preferences] on this platform. The default allows transparency and motion.
 * A particular [GlassSurface] can fall back to Compose if it lacks input or hardware acceleration
 * or if the shader fails. Use its backend callback to observe the actual draw path.
 */
public fun glassBackend(preferences: GlassPreferences = GlassPreferences()): GlassBackend =
    when (eligibleShader(platformShaderCandidate(), preferences)) {
        GlassShaderCandidate.Agsl -> GlassBackend.Agsl
        GlassShaderCandidate.Skia -> GlassBackend.SkSL
        null -> GlassBackend.Compose
    }

/** Lens-local state. A null effect requests unfiltered Compose replay and lighting. */
internal interface GlassEffect {
    val backend: GlassBackend
    fun bind(scope: DrawScope, material: ResolvedGlassMaterial): RenderEffect?
    fun release() {}
}

internal expect fun createGlassEffect(): GlassEffect?

internal enum class GlassShaderCandidate { Agsl, Skia }

internal expect fun platformShaderCandidate(): GlassShaderCandidate?

internal fun androidShaderCandidate(sdkInt: Int): GlassShaderCandidate? =
    if (sdkInt >= 33) GlassShaderCandidate.Agsl else null

internal fun eligibleShader(
    candidate: GlassShaderCandidate?,
    preferences: GlassPreferences,
): GlassShaderCandidate? =
    if (preferences.forceFallback || preferences.reducedTransparency) null else candidate
