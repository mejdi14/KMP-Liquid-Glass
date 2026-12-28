package com.mejdi14.liquidglass

internal actual fun platformShaderCandidate(): GlassShaderCandidate? = GlassShaderCandidate.Skia

internal actual fun createGlassEffect(): GlassEffect? = SkiaGlassEffect()

internal actual fun skiaDiagnosticsEnabled(): Boolean = java.lang.Boolean.getBoolean("liquidglass.debug")

internal actual val exposeInputErrorCaption: Boolean = false
