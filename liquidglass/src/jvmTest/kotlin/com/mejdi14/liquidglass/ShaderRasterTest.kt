package com.mejdi14.liquidglass

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.Shader
import java.io.File
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// CPU Skia exercises the common shader source. Android's RenderEffect input needs its own device test.
class ShaderRasterTest {
    @Test
    fun twoLensesShareTheProgramButKeepIndependentRimOffsets() {
        withRasterGrid(GlassShader) { grid, effect ->
            effect.lens(grid).use { clear ->
                effect.lens(grid, refraction = 16f).use { bent ->
                    // Finish binding both before drawing either.
                    clear.renderGrid("glass-clear") { pixels ->
                        for (x in 24..215) assertEquals(grid.getColor(x, 72), pixels.getColor(x, 72), "x=$x")
                        for (y in 24..119) assertEquals(grid.getColor(120, y), pixels.getColor(120, y), "y=$y")
                    }
                    bent.renderGrid("glass-bent") { pixels ->
                        assertEquals(Color.TRANSPARENT, pixels.getColor(24, 24))
                        assertTrue(Color.getA(pixels.getColor(30, 31)) in 1..254, "Antialiased corner")
                        for (x in 55..184) assertEquals(grid.getColor(x, 72), pixels.getColor(x, 72), "x=$x")

                        // At 15.5px depth in a 31px band, the offset is exactly 8px.
                        assertNotEquals(Color.BLACK, grid.getColor(200, 72))
                        assertEquals(Color.BLACK, pixels.getColor(200, 72)) // x=208
                        assertEquals(Color.BLACK, pixels.getColor(120, 104)) // y=112
                        assertEquals(grid.getColor(31, 72), pixels.getColor(39, 72))
                        // Outermost pixels sample beyond the lens, in the recorded padding.
                        assertEquals(grid.getColor(8, 72), pixels.getColor(24, 72))
                        assertEquals(grid.getColor(231, 72), pixels.getColor(215, 72))
                    }
                }
            }
        }
    }

    @Test
    fun blurSoftensGridLinesButPreservesFlatInteriors() {
        withRasterGrid(GlassShader) { grid, effect ->
            Image.makeFromBitmap(grid).use { image ->
                ImageFilter.makeBlur(8f / 3f, 8f / 3f, FilterTileMode.DECAL).use { blur ->
                    Paint().use { paint ->
                        paint.imageFilter = blur
                        Canvas(grid).use { it.drawImage(image, 0f, 0f, paint) }
                    }
                }
            }
            effect.lens(grid).use { shader ->
                shader.renderGrid("glass-blur") { pixels ->
                    val solid = grid.getColor(120, 72)
                    assertTrue(Color.getG(pixels.getColor(112, 72)) in 1 until Color.getG(solid))
                    assertEquals(solid, pixels.getColor(120, 72))
                }
            }
        }
    }

    @Test
    fun tintCompositesOverOpaqueAndTransparentInputInsideTheMask() {
        withRasterGrid(GlassShader) { grid, effect ->
            grid.erase(Color.TRANSPARENT, IRect.makeXYWH(116, 68, 8, 8))
            effect.lens(grid, redAlpha = 0.5f).use { shader ->
                shader.renderGrid("glass-tint") { pixels ->
                    val onBlack = pixels.getColor(112, 72)
                    assertEquals(255, Color.getA(onBlack))
                    assertTrue(Color.getR(onBlack) in 127..128)
                    val onClear = pixels.getColor(120, 72)
                    assertTrue(Color.getA(onClear) in 127..128)
                    assertEquals(255, Color.getR(onClear))
                    assertEquals(Color.TRANSPARENT, pixels.getColor(24, 24))
                }
            }
        }
    }

    @Test
    fun rightLightBrightensTheRightRimAndShadesTheLeft() {
        withRasterGrid(GlassShader) { grid, effect ->
            effect.lens(grid, highlight = 1f).use { shader ->
                shader.renderGrid("glass-light") { pixels ->
                    assertTrue(Color.getB(pixels.getColor(215, 72)) > Color.getB(grid.getColor(215, 72)))
                    assertTrue(Color.getB(pixels.getColor(24, 72)) < Color.getB(grid.getColor(24, 72)))
                    assertEquals(grid.getColor(120, 72), pixels.getColor(120, 72))
                }
            }
        }
    }

    /** CPU timing aid only. No PNG encoding, readback or timing thresholds in the measured loops. */
    @Test
    fun profileFirstUseCachedAndAnimatedDraws() {
        withGrid { grid ->
            Bitmap().use { output ->
                check(output.allocN32Pixels(grid.width, grid.height))
                Canvas(output).use { canvas ->
                    Paint().use { paint ->
                        fun draw(shader: Shader) {
                            paint.shader = shader
                            canvas.drawPaint(paint)
                        }
                        fun distribution(frame: (Int) -> Unit): String {
                            repeat(12, frame)
                            val samples = LongArray(120) { i -> measureNanoTime { frame(i) } }.sorted()
                            return "median=${samples[59]} p95=${samples[113]}"
                        }
                        val start = System.nanoTime()
                        val cold = RuntimeEffect.makeForShader(GlassShader)
                        val compilation = System.nanoTime() - start
                        val first = compilation + measureNanoTime {
                            cold.use { program ->
                                program.lens(grid, 16f).use { draw(it) }
                            }
                        }
                        val plain = grid.makeShader().use { shader -> distribution { draw(shader) } }
                        RuntimeEffect.makeForShader(GlassShader).use { program ->
                            val cached = program.lens(grid, 16f).use { shader -> distribution { draw(shader) } }
                            val animated = distribution { i ->
                                program.lens(grid, (i % 17).toFloat()).use { draw(it) }
                            }
                            val report = File("build/reports/glass/skia-timing.txt")
                            report.parentFile.mkdirs()
                            report.writeText("ns compilation=$compilation first=$first\nplain $plain\ncached $cached\nanimated $animated\n")
                        }
                    }
                }
            }
        }
    }

    private fun RuntimeEffect.lens(
        grid: Bitmap,
        refraction: Float = 0f,
        redAlpha: Float = 0f,
        highlight: Float = 0f,
    ): Shader = bindGrid(grid) {
        uniform("extentPx", 192f, 96f)
        uniform("paddingPx", 24f)
        uniform("radiusPx", 24f)
        uniform("edgePx", 31f)
        uniform("refractionPx", refraction)
        uniform("tint", 1f, 0f, 0f, redAlpha)
        uniform("light", 1f, 0f)
        uniform("highlight", highlight)
        uniform("pressPx", 0f, 0f)
        uniform("pressProgress", 0f)
        uniform("dropPx", 0f, 0f)
    }
}
