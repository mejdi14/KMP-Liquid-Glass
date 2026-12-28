package com.mejdi14.liquidglass

import kotlinx.browser.window

internal actual fun platformShaderCandidate(): GlassShaderCandidate? = GlassShaderCandidate.Skia

internal actual fun createGlassEffect(): GlassEffect? = SkiaGlassEffect()

internal actual fun skiaDiagnosticsEnabled(): Boolean =
    window.location.hostname in setOf("localhost", "127.0.0.1", "[::1]")

internal actual val exposeInputErrorCaption: Boolean = true
