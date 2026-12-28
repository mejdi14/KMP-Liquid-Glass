package com.mejdi14.liquidglass

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ShiftRasterTest {
    @Test
    fun samplesTheSameColumnOrExactlyOneCellToItsRight() {
        withRasterGrid(ShiftShader) { grid, effect ->
            assertNotEquals(grid.getColor(8, 8), grid.getColor(8 + CellPx, 8))
            for (shift in listOf(0, CellPx)) {
                effect.bindGrid(grid) { uniform("shiftPx", shift.toFloat()) }.use { shader ->
                    shader.renderGrid("shift-$shift") { pixels ->
                        for (y in 0 until grid.height) for (x in 0 until grid.width - shift) {
                            assertEquals(grid.getColor(x + shift, y), pixels.getColor(x, y), "($x,$y) + $shift")
                        }
                    }
                }
            }
        }
    }
}

internal const val CellPx = 16
private const val Width = 15 * CellPx
private const val Height = 9 * CellPx

// Each cell encodes its column and row. A periodic grid alone would hide whole-cell shifts.
internal fun withRasterGrid(source: String, test: (Bitmap, RuntimeEffect) -> Unit) = withGrid { grid ->
    RuntimeEffect.makeForShader(source).use { test(grid, it) }
}

internal fun withGrid(test: (Bitmap) -> Unit) {
    Bitmap().use { grid ->
        check(grid.allocN32Pixels(Width, Height))
        grid.erase(Color.BLACK)
        for (y in 0 until Height step CellPx) for (x in 0 until Width step CellPx) {
            val color = Color.makeRGB(24 + x, 96 + y, 216 - x / 2)
            grid.erase(color, IRect.makeXYWH(x + 1, y + 1, CellPx - 1, CellPx - 1))
        }
        test(grid)
    }
}

internal fun RuntimeEffect.bindGrid(grid: Bitmap, bind: RuntimeShaderBuilder.() -> Unit): Shader =
    RuntimeShaderBuilder(this).use { builder ->
        grid.makeShader().use { child ->
            builder.child("backdrop", child)
            builder.bind()
            builder.makeShader()
        }
    }

internal fun Shader.renderGrid(name: String, inspect: (Bitmap) -> Unit) {
    Bitmap().use { pixels ->
        check(pixels.allocN32Pixels(Width, Height))
        pixels.erase(Color.TRANSPARENT)
        Paint().use { paint ->
            paint.shader = this
            Canvas(pixels).use { it.drawPaint(paint) }
        }
        Image.makeFromBitmap(pixels).use { image ->
            val dir = File("build/reports/glass").apply { mkdirs() }
            checkNotNull(image.encodeToData()).use { File(dir, "$name.png").writeBytes(it.bytes) }
        }
        inspect(pixels)
    }
}
