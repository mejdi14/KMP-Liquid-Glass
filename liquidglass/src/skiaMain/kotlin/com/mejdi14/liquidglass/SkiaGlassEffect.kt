package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaImageFilter
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect

// RuntimeEffect holds compiled SkSL, independent of any window, canvas or GPU context.
private val glassProgram by lazy { compileSkiaProgram(GlassShader) }

internal fun compileSkiaProgram(source: String): RuntimeEffect? = try {
    RuntimeEffect.makeForShader(source)
} catch (failure: Throwable) {
    // Skiko reports compiler errors as Error on Kotlin/Native.
    if (skiaDiagnosticsEnabled()) println("LiquidGlass SkSL compile failed: ${failure.message}")
    null
}

internal expect fun skiaDiagnosticsEnabled(): Boolean

/** One immutable snapshot per attached lens. The source layer is supplied anew at draw time. */
internal class SkiaGlassEffect : GlassEffect {
    override val backend = GlassBackend.SkSL
    private var lastSize = Size.Zero
    private var lastMaterial: ResolvedGlassMaterial? = null
    private var cached: RenderEffect? = null
    private var failed = false

    override fun bind(scope: DrawScope, material: ResolvedGlassMaterial): RenderEffect? =
        bind(scope.size, material)

    internal fun bind(size: Size, material: ResolvedGlassMaterial): RenderEffect? {
        if (failed) return null
        if (size == lastSize && material == lastMaterial) return cached
        val program = glassProgram ?: return null
        release()
        return try {
            val filter = program.lensFilter(size, material)
            lastSize = size
            lastMaterial = material
            filter.asComposeRenderEffect().also { cached = it }
        } catch (failure: RuntimeException) {
            failed = true
            if (skiaDiagnosticsEnabled()) println("LiquidGlass SkSL bind failed: ${failure.message}")
            null
        }
    }

    override fun release() {
        cached?.skiaImageFilter?.close()
        cached = null
        lastMaterial = null
    }
}

private fun RuntimeEffect.lensFilter(size: Size, material: ResolvedGlassMaterial): ImageFilter {
    val tint = material.tint.convert(ColorSpaces.Srgb)
    val sigma = material.blur / 3f
    val blur = if (sigma > 0f) ImageFilter.makeBlur(sigma, sigma, FilterTileMode.DECAL) else null
    return try {
        backdropFilter(blur) {
            uniform("extentPx", size.width, size.height)
            uniform("paddingPx", material.paddingPx.toFloat())
            uniform("radiusPx", material.cornerRadius)
            uniform("edgePx", material.edgeWidth)
            uniform("refractionPx", material.refraction)
            uniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
            uniform("light", material.lightDirection.x, material.lightDirection.y)
            uniform("highlight", material.highlight)
            uniform("pressPx", material.pressPosition.x, material.pressPosition.y)
            uniform("pressProgress", material.pressProgress)
            uniform("dropPx", material.drop.x, material.drop.y)
        }
    } finally {
        blur?.close()
    }
}
