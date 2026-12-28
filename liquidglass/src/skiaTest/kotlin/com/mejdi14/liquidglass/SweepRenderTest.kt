package com.mejdi14.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.skiaImageFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.impl.use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class SweepRenderTest {
    private fun ImageComposeScene.frame(ms: Long, inspect: (Bitmap.() -> Unit)? = null) {
        render(ms * 1_000_000L).use { image ->
            if (inspect != null) Bitmap.makeFromImage(image).use { it.inspect() }
        }
    }

    @Test
    fun replacingAndReleasingTheFilterClosesEverySnapshot() {
        val effect = checkNotNull(createSweepEffect())
        assertTrue(effect.compiled)
        val frame = SweepFrame(Size(120f, 160f), Offset.Zero, 50f, 32f, 1f, 0.4f, GlassSweepColors())
        val first = checkNotNull(effect.bind(frame)).skiaImageFilter
        val second = checkNotNull(effect.bind(frame)).skiaImageFilter
        assertTrue(first.isClosed)
        assertFalse(second.isClosed)
        effect.release()
        effect.release()
        assertTrue(second.isClosed)
    }

    @Test
    fun eachFrontSeparatesTwoScenesAndLeavesItsSurroundingsUntouched() {
        for (origin in GlassSweepOrigin.entries) {
            var next by mutableStateOf(false)
            val state = GlassSweepState()
            ImageComposeScene(240, 240) {
                Box(Modifier.fillMaxSize().background(Color.Green), contentAlignment = Alignment.Center) {
                    GlassSweep(state, Modifier.size(200.dp)) {
                        Box(Modifier.fillMaxSize().graphicsLayer().background(if (next) Color.Blue else Color.Red))
                    }
                }
            }.use { scene ->
                scene.frame(0)
                scene.frame(16)
                checkNotNull(state.begin(origin) { next = true }).succeed()
                scene.frame(32)
                scene.frame(48)
                scene.frame(64)
                scene.frame(80)
                scene.frame(464)
                scene.frame(480) {
                    assertTrue(next && state.isRunning)
                    val from = when (origin) {
                        GlassSweepOrigin.Top -> 120 to 22
                        GlassSweepOrigin.Bottom -> 120 to 217
                        GlassSweepOrigin.Left -> 22 to 120
                        GlassSweepOrigin.Right -> 217 to 120
                        GlassSweepOrigin.Center -> 120 to 120
                    }
                    val to = if (origin == GlassSweepOrigin.Center) 217 to 217 else
                        239 - from.first to 239 - from.second
                    assertEquals(Color.Blue.toArgb(), getColor(from.first, from.second), "$origin behind")
                    assertEquals(Color.Red.toArgb(), getColor(to.first, to.second), "$origin ahead")
                    assertEquals(Color.Green.toArgb(), getColor(18, 120))
                    assertEquals(Color.Green.toArgb(), getColor(120, 221))
                    // Only the SkSL color stops can add cyan to this red/blue fixture.
                    assertTrue((20..219).any { (getColor(it, it) shr 8 and 255) > 90 }, "$origin rim")
                }
                scene.frame(1100)
                scene.frame(1200) {
                    assertEquals(Color.Blue.toArgb(), getColor(22, 22))
                    assertEquals(Color.Blue.toArgb(), getColor(217, 217))
                }
                assertFalse(state.isRunning)
                assertFalse(scene.hasInvalidations())
            }
        }
    }

    @Test
    fun clearPaletteStillBendsTheGridNearTheFront() {
        val state = GlassSweepState()
        val clear = Color.Transparent
        val colors = GlassSweepColors(clear, clear, clear, clear)
        var next by mutableStateOf(false)
        ImageComposeScene(240, 160) {
            GlassSweep(state, Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().drawBehind {
                    drawRect(if (next) Color.Red else Color.Black)
                    if (!next) for (x in 0 until 240 step 8) {
                        drawRect(Color.White, Offset(x.toFloat(), 0f), Size(3f, size.height))
                    }
                })
            }
        }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            checkNotNull(state.begin(GlassSweepOrigin.Left, colors) { next = true }).succeed()
            scene.frame(32)
            scene.frame(48)
            scene.frame(64)
            scene.frame(80)
            scene.frame(464)
            scene.frame(480) {
                fun differences(range: IntRange) = range.count { x ->
                    val original = if (x % 8 < 3) Color.White else Color.Black
                    getColor(x, 80) != original.toArgb()
                }
                assertEquals(Color.Red.toArgb(), getColor(8, 80))
                assertTrue(differences(110..148) > 5)
                assertEquals(0, differences(180..239))
            }
        }
        assertFalse(state.isRunning)
    }
}
