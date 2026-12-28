package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassSurface
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class BackdropRenderTest {
    @Test
    fun twoLensesTrackOneLiveGridWithoutCapturingTheOverlay() {
        val clear = GlassMaterial(cornerRadius = 8.dp, refraction = 0.dp, tint = Color.Transparent, highlight = 0f)
        var host by mutableStateOf(IntOffset(7, 3))
        var first by mutableStateOf(IntOffset(10, 58))
        val second = IntOffset(100, 60)
        var scroll by mutableIntStateOf(0)
        var draws = 0
        var compositions = 0
        ImageComposeScene(224, 144) {
            GlassBackdrop(
                modifier = Modifier.offset { host }.size(184.dp, 112.dp),
                source = {
                    SideEffect { compositions++ }
                    NumberedGrid {
                        draws++
                        scroll
                    }
                },
            ) {
                // Only an actual replay can reveal the lower copy of the grid.
                Box(Modifier.offset(y = 56.dp).size(184.dp, 56.dp).background(Color.Magenta))
                GlassSurface(Modifier.offset { first }.size(64.dp, 48.dp), clear) {
                    Box(Modifier.offset(16.dp, 20.dp).size(1.dp, 8.dp).background(Color.Red))
                }
                GlassSurface(Modifier.offset { second }.size(64.dp, 48.dp), clear) {}
            }
        }.use { scene ->
            fun checkFrame(frame: Int) {
                scene.render(frame * 16_000_000L).use { image ->
                    if (frame == 0 || frame == 6) {
                        val dir = File("build/reports/glass").apply { mkdirs() }
                        checkNotNull(image.encodeToData()).use { File(dir, "grid-$frame.png").writeBytes(it.bytes) }
                    }
                    Bitmap.makeFromImage(image).use { pixels ->
                        fun pixel(x: Int, y: Int) = pixels.getColor(host.x + x, host.y + y)
                        assertEquals(Color.Black.toArgb(), pixel(28 - scroll, 4))
                        assertNotEquals(Color.Black.toArgb(), pixel(29 - scroll, 4))
                        assertEquals(Color.Magenta.toArgb(), pixel(92, 82))
                        for (lens in listOf(first, second)) {
                            assertEquals(Color.Magenta.toArgb(), pixel(lens.x, lens.y))
                            for (dy in 8..39) for (dx in 2..61) {
                                val x = lens.x + dx
                                val y = lens.y + dy
                                val marker = lens == first && dx == 16 && dy in 20..27
                                val expected = if (marker) Color.Red.toArgb() else pixel(x, y - 56)
                                assertEquals(expected, pixel(x, y), "Frame $frame at ($x, $y)")
                            }
                        }
                    }
                }
            }

            checkFrame(0)
            assertEquals(1, draws)
            first = IntOffset(19, 62)
            checkFrame(1)
            host = IntOffset(25, 14)
            checkFrame(2)
            assertEquals(1, draws, "Moving the cached lens or host should reuse the source")
            for (frame in 3..6) {
                val previous = draws
                scroll += 3
                checkFrame(frame)
                assertEquals(previous + 1, draws, "Source draw count at frame $frame")
            }
            checkFrame(7)
            assertEquals(5, draws)
            assertEquals(1, compositions)
            assertFalse(scene.hasInvalidations(), "A static backdrop must stop requesting frames")
        }
    }

    @Composable
    private fun NumberedGrid(scroll: () -> Int) {
        val measurer = rememberTextMeasurer()
        val labels = List(16) { measurer.measure(it.toString()) }
        Canvas(Modifier.fillMaxSize()) {
            val shift = -scroll().toFloat()
            drawRect(Color.Cyan)
            repeat(2) { band ->
                translate(left = shift, top = band * 56f) {
                    for ((i, label) in labels.withIndex()) {
                        val origin = Offset(i % 8 * 28f, i / 8 * 28f)
                        drawRect(Color.Black, origin, Size(1f, 28f))
                        drawRect(Color.Black, origin, Size(28f, 1f))
                        drawText(label, topLeft = origin + Offset(3f, 5f))
                    }
                }
            }
        }
    }
}
