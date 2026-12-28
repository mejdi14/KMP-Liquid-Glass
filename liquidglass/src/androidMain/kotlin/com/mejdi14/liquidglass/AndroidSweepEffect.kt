package com.mejdi14.liquidglass

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException

internal actual fun createSweepEffect(): SweepEffect? =
    if (Build.VERSION.SDK_INT >= 33) AndroidSweepEffect() else null

@RequiresApi(33)
private class AndroidSweepEffect : SweepEffect {
    private val program by lazy(LazyThreadSafetyMode.NONE) { compileAgsl(SweepShader) }
    private var failed = false
    override val compiled: Boolean get() = program != null

    override fun supported(scope: DrawScope): Boolean =
        !failed && scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated

    override suspend fun freeze(layer: GraphicsLayer, density: Density, direction: LayoutDirection): Boolean {
        return try {
            // Compose creates a hardware bitmap on this API level. Capture once, before handoff.
            val image = layer.toImageBitmap()
            if (layer.isReleased) return false
            layer.record(density, direction, layer.size) { drawImage(image) }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: RuntimeException) {
            reportAgslFailure("sweep capture", failure)
            false
        }
    }

    override fun bind(frame: SweepFrame): RenderEffect? {
        val shader = program ?: return null
        return try {
            shader.snapshot {
                setFloatUniform("extentPx", frame.size.width, frame.size.height)
                setFloatUniform("axis", frame.axis.x, frame.axis.y)
                setFloatUniform("wave", frame.front, frame.width, frame.strength, frame.travel)
                setColorUniform("deep", frame.colors.deep.toArgb())
                setColorUniform("vivid", frame.colors.vivid.toArgb())
                setColorUniform("light", frame.colors.light.toArgb())
                setColorUniform("pale", frame.colors.pale.toArgb())
            }.asComposeRenderEffect()
        } catch (failure: RuntimeException) {
            failed = true
            reportAgslFailure("sweep", failure)
            null
        }
    }
}
