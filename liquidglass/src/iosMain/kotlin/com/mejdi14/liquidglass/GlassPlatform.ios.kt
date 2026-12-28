package com.mejdi14.liquidglass

internal actual fun platformShaderCandidate(): GlassShaderCandidate? = GlassShaderCandidate.Skia

internal actual fun createGlassEffect(): GlassEffect? = SkiaGlassEffect()

@OptIn(kotlin.experimental.ExperimentalNativeApi::class)
internal actual fun skiaDiagnosticsEnabled(): Boolean = kotlin.native.Platform.isDebugBinary

internal actual val exposeInputErrorCaption: Boolean = false
