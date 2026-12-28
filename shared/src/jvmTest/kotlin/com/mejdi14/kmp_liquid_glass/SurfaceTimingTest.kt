package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassSurface
import java.io.File
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Offscreen CPU timings are observations only. Check invalidation and capture counts in CI. */
class SurfaceTimingTest {
    @Test
    fun scrollOverOneStaticSourceAndSettle() {
        val report = File("build/reports/glass/surface-timing.txt")
        report.parentFile.mkdirs()
        report.writeText(listOf(0, 1, 6).joinToString("\n") { measureScroll(it) })
    }

    private fun measureScroll(lenses: Int): String {
        var captures = 0
        val scroll = ScrollState(0)
        ImageComposeScene(480, 360) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().drawBehind { captures++ }) { GalleryScenery { 0f } }
            }) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp)) {
                    repeat(6) { index ->
                        val frame = Modifier.fillMaxWidth().height(100.dp)
                        if (index < lenses) {
                            GlassSurface(frame, Sample.entries[index % Sample.entries.size].material) {}
                        } else {
                            Spacer(frame)
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            assertFalse(scene.hasInvalidations())
            val profile = System.getenv("GLASS_PROFILE") == "1"
            val warmup = if (profile) 20 else 0
            val times = LongArray(if (profile) 120 else 4)
            repeat(warmup + times.size) { i ->
                val elapsed = measureNanoTime {
                    scroll.dispatchRawDelta(if (i % 40 < 20) 4f else -4f)
                    scene.frame(32L + i * 16)
                }
                if (i >= warmup) times[i - warmup] = elapsed
            }
            assertEquals(if (profile) 80 else 16, scroll.value)
            scene.frame(2400)
            assertFalse(scene.hasInvalidations())
            scene.frame(3400)
            assertFalse(scene.hasInvalidations())
            assertEquals(1, captures)
            if (!profile) return "lenses=$lenses captures=$captures (smoke test)"
            times.sort()
            return "lenses=$lenses medianNs=${times[59]} p95Ns=${times[113]} captures=$captures"
        }
    }
}
