package com.mejdi14.liquidglass

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.test.filters.SdkSuppress
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class AgslDeviceTest {
    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun invalidProgramsFallBackToCompose() {
        if (Build.VERSION.SDK_INT >= 33) HardwareProbe.checkFailure()
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun isolatedLensesAndUpdatedSnapshots() {
        if (Build.VERSION.SDK_INT >= 33) HardwareProbe.checkOptics()
    }

    @Test
    fun loadsOnOldDevicesAndSamplesRenderNodeOnApi33() {
        if (Build.VERSION.SDK_INT < 33) {
            assertNull(createGlassEffect())
            assertNull(compileAgsl(ShiftShader))
            assertEquals(GlassBackend.Compose, glassBackend())
        } else {
            HardwareProbe.checkShift()
        }
    }
}

@RequiresApi(33)
private object HardwareProbe {
    private const val Width = 96
    private const val Height = 64
    private const val Cell = 16

    fun checkShift() {
        val program = assertNotNull(compileAgsl(ShiftShader))
        for (shift in listOf(0, Cell)) {
            val effect = program.snapshot { setFloatUniform("shiftPx", shift.toFloat()) }
            render(effect) { pixels ->
                for (x in Cell / 2 until Width - shift step Cell) {
                    assertEquals(column((x + shift) / Cell), pixels.getPixel(x, Height / 2))
                }
            }
        }
    }

    fun checkFailure() {
        val size = Size(80f, 48f)
        val lens = GlassMaterial.Clear.resolve(size, 1f)
        for (invalid in listOf("invalid AGSL", ShiftShader)) {
            // The shift program compiles but does not have the lens uniforms.
            val effect = AndroidGlassEffect(invalid)
            assertNull(effect.bind(size, lens))
            assertNull(effect.bind(size, lens.copy(highlight = 0f)))
        }
    }

    fun checkOptics() {
        val size = Size(80f, 48f)
        val lens = GlassMaterial(
            cornerRadius = 16.dp, edgeWidth = 16.dp, refraction = 8.dp,
            tint = ComposeColor.Transparent, highlight = 0f,
        ).resolve(size, 1f)
        val one = AndroidGlassEffect()
        val two = AndroidGlassEffect()
        val bent = assertNotNull(one.bind(size, lens))
        assertSame(bent, one.bind(size, lens.copy()))
        val straight = assertNotNull(two.bind(size, lens.copy(edgeWidth = 0f)))
        val tinted = assertNotNull(one.bind(size, lens.copy(tint = ComposeColor.Green)))
        assertNotSame(bent, tinted)
        // Render after updating both programs. The original effect must retain the old values.
        render(bent.asAndroidRenderEffect()) { pixels ->
            assertEquals(0, Color.alpha(pixels.getPixel(8, 8)))
            assertEquals(Color.RED, pixels.getPixel(47, 32))
            assertEquals(Color.BLUE, pixels.getPixel(48, 32))
            assertEquals(Color.RED, pixels.getPixel(17, 32)) // sample moves left across x=16
        }
        render(straight.asAndroidRenderEffect()) { pixels ->
            assertEquals(Color.BLUE, pixels.getPixel(17, 32))
        }
        render(tinted.asAndroidRenderEffect()) { pixels ->
            assertEquals(Color.GREEN, pixels.getPixel(48, 32))
        }
        val frosted = assertNotNull(two.bind(size, lens.copy(refraction = 0f, blur = 8f)))
        render(frosted.asAndroidRenderEffect()) { pixels ->
            val edge = pixels.getPixel(48, 32)
            assertTrue(Color.red(edge) in 1..254 && Color.blue(edge) in 1..254)
            assertEquals(0, Color.alpha(pixels.getPixel(8, 8)))
        }
    }

    private fun column(index: Int) = if (index % 2 == 0) Color.RED else Color.BLUE

    // Real RenderNode child, offscreen GPU surface. Readback is confined to instrumentation.
    private fun render(effect: RenderEffect, inspect: (Bitmap) -> Unit) {
        val input = RenderNode("grid").apply {
            setPosition(0, 0, Width, Height)
            val canvas = beginRecording()
            val paint = Paint()
            for (x in 0 until Width step Cell) {
                paint.color = column(x / Cell)
                canvas.drawRect(x.toFloat(), 0f, (x + Cell).toFloat(), Height.toFloat(), paint)
            }
            endRecording()
            setRenderEffect(effect)
        }
        val root = RenderNode("root").apply {
            setPosition(0, 0, Width, Height)
            beginRecording().drawRenderNode(input)
            endRecording()
        }
        ImageReader.newInstance(
            Width, Height, PixelFormat.RGBA_8888, 2,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        ).use { reader ->
            val renderer = HardwareRenderer()
            try {
                renderer.isOpaque = false
                renderer.setSurface(reader.surface)
                renderer.setContentRoot(root)
                renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                checkNotNull(reader.acquireNextImage()).use { image ->
                    checkNotNull(image.hardwareBuffer).use { buffer ->
                        val hardware = checkNotNull(Bitmap.wrapHardwareBuffer(buffer, null))
                        val pixels = checkNotNull(hardware.copy(Bitmap.Config.ARGB_8888, false))
                        try {
                            inspect(pixels)
                        } finally {
                            pixels.recycle()
                            hardware.recycle()
                        }
                    }
                }
            } finally {
                renderer.destroy()
            }
        }
    }
}
