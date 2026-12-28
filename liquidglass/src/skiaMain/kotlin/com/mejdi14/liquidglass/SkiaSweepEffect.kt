package com.mejdi14.liquidglass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.skiaImageFilter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.impl.use

private val sweepProgram by lazy { compileSkiaProgram(SweepShader) }

internal actual fun createSweepEffect(): SweepEffect? = SkiaSweepEffect()

private class SkiaSweepEffect : SweepEffect {
    private var filter: RenderEffect? = null
    private var failed = false
    override val compiled: Boolean get() = sweepProgram != null

    override fun supported(scope: DrawScope): Boolean = !failed

    override suspend fun freeze(layer: GraphicsLayer, density: Density, direction: LayoutDirection): Boolean = try {
        // finishRecordingAsPicture flattens nested drawables into immutable commands, without
        // copying the scene through CPU pixels or retaining a second interactive tree.
        val size = layer.size.toSize()
        PictureRecorder().use { recorder ->
            val canvas = recorder.beginRecording(0f, 0f, size.width, size.height).asComposeCanvas()
            CanvasDrawScope().draw(density, direction, canvas, size) { drawLayer(layer) }
            recorder.finishRecordingAsPicture().use { picture ->
                layer.record(density, direction, layer.size) { drawContext.canvas.skiaCanvas.drawPicture(picture) }
            }
        }
        true
    } catch (failure: RuntimeException) {
        failed = true
        if (skiaDiagnosticsEnabled()) println("GlassSweep SkSL capture failed: ${failure.message}")
        false
    }

    override fun bind(frame: SweepFrame): RenderEffect? {
        val program = sweepProgram ?: return null
        release()
        return try {
            program.backdropFilter {
                uniform("extentPx", frame.size.width, frame.size.height)
                uniform("axis", frame.axis.x, frame.axis.y)
                uniform("wave", frame.front, frame.width, frame.strength, frame.travel)
                color("deep", frame.colors.deep)
                color("vivid", frame.colors.vivid)
                color("light", frame.colors.light)
                color("pale", frame.colors.pale)
            }.asComposeRenderEffect().also { filter = it }
        } catch (failure: RuntimeException) {
            failed = true
            if (skiaDiagnosticsEnabled()) println("GlassSweep SkSL bind failed: ${failure.message}")
            null
        }
    }

    override fun release() {
        filter?.skiaImageFilter?.close()
        filter = null
    }
}

private fun RuntimeShaderBuilder.color(name: String, color: Color) {
    val rgb = color.convert(ColorSpaces.Srgb)
    uniform(name, rgb.red, rgb.green, rgb.blue, rgb.alpha)
}
