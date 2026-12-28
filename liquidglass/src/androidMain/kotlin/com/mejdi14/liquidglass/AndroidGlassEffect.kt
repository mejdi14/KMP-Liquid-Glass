package com.mejdi14.liquidglass

import android.graphics.RenderEffect as NativeEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

internal actual fun createGlassEffect(): GlassEffect? =
    if (Build.VERSION.SDK_INT >= 33) AndroidGlassEffect() else null

/** A node keeps its compiled program across draw-cache rebuilds, including animated material changes. */
@RequiresApi(33)
internal class AndroidGlassEffect(private val source: String = GlassShader) : GlassEffect {
    override val backend = GlassBackend.Agsl
    private val program by lazy(LazyThreadSafetyMode.NONE) { compileAgsl(source) }
    private var lastSize = Size.Zero
    private var lastMaterial: ResolvedGlassMaterial? = null
    private var cached: RenderEffect? = null
    private var failed = false

    override fun bind(scope: DrawScope, material: ResolvedGlassMaterial): RenderEffect? =
        if (scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated) bind(scope.size, material) else null

    internal fun bind(size: Size, material: ResolvedGlassMaterial): RenderEffect? {
        if (failed) return null
        if (size == lastSize && material == lastMaterial) return cached
        val shader = program ?: return null
        return try {
            // The input already contains the mapped source, including transparent out-of-bounds pixels.
            val lens = shader.snapshot {
                setFloatUniform("extentPx", size.width, size.height)
                setFloatUniform("paddingPx", material.paddingPx.toFloat())
                setFloatUniform("radiusPx", material.cornerRadius)
                setFloatUniform("edgePx", material.edgeWidth)
                setFloatUniform("refractionPx", material.refraction)
                setColorUniform("tint", material.tint.toArgb())
                setFloatUniform("light", material.lightDirection.x, material.lightDirection.y)
                setFloatUniform("highlight", material.highlight)
                setFloatUniform("pressPx", material.pressPosition.x, material.pressPosition.y)
                setFloatUniform("pressProgress", material.pressProgress)
                setFloatUniform("dropPx", material.drop.x, material.drop.y)
            }
            // Blur only the source. Keep three filter radii inside the reserved sampling support.
            val radius = material.blur / 3f
            val effect = if (radius > 0f) {
                val blur = NativeEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
                NativeEffect.createChainEffect(lens, blur)
            } else lens
            lastSize = size
            lastMaterial = material
            effect.asComposeRenderEffect().also { cached = it }
        } catch (failure: RuntimeException) {
            failed = true
            reportAgslFailure("bind", failure)
            null
        }
    }
}
