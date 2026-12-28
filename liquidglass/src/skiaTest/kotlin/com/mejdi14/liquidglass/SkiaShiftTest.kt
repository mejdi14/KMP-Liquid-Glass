package com.mejdi14.liquidglass

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.impl.use
import kotlin.test.Test
import kotlin.test.assertEquals

internal class SkiaShiftTest {
    @Test
    fun layerChildSurvivesBuilderAndShiftsOneCell() {
        val cell = 16
        RuntimeEffect.makeForShader(ShiftShader).use { program ->
            for (shift in listOf(0, cell)) {
                program.backdropFilter { uniform("shiftPx", shift.toFloat()) }.use { filter ->
                    Paint().use { paint ->
                        paint.imageFilter = filter
                        Bitmap().use { pixels ->
                            check(pixels.allocN32Pixels(96, 48))
                            pixels.erase(Color.TRANSPARENT)
                            Canvas(pixels).use { canvas ->
                                canvas.saveLayer(null, paint)
                                canvas.clear(Color.BLUE)
                                Paint().use { red ->
                                    red.color = Color.RED
                                    for (y in 0..2) for (x in y % 2..5 step 2) {
                                        canvas.drawRect(Rect.makeXYWH(x * 16f, y * 16f, 16f, 16f), red)
                                    }
                                }
                                canvas.restore()
                            }
                            for (y in 0 until pixels.height) for (x in 0 until pixels.width - shift) {
                                val even = ((x + shift) / cell + y / cell) % 2 == 0
                                assertEquals(if (even) Color.RED else Color.BLUE, pixels.getColor(x, y))
                            }
                        }
                    }
                }
            }
        }
    }
}
