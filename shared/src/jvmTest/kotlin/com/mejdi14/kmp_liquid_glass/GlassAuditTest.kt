package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface
import java.io.File
import java.lang.management.ManagementFactory
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The normal suite checks recording and disposal. GLASS_PROFILE=1 also samples CPU cost and heap. */
class GlassAuditTest {
    private enum class Scene { Grid, MovingLens, ScrollingText, Mixed }
    private enum class Path { Plain, Forced, Shader }

    private class Fixture(val scene: Scene, val path: Path) {
        var offset by mutableIntStateOf(0)
        var recordings = 0
        var live = 0
        val backends = arrayOfNulls<GlassBackend>(if (scene == Scene.Mixed) 6 else 1)

        @Composable
        fun Source() {
            Box(Modifier.fillMaxSize().drawWithContent {
                recordings++
                drawRect(Color(0xFFB3E5FF))
                for (i in 0..480 step 24) {
                    val p = i.toFloat()
                    drawLine(Color.Blue, Offset(p, 0f), Offset(p, size.height))
                    drawLine(Color.Blue, Offset(0f, p), Offset(size.width, p))
                }
                val scroll = if (scene == Scene.ScrollingText) offset.toFloat() else 0f
                translate(top = -scroll) { this@drawWithContent.drawContent() }
            }) {
                Column(Modifier.wrapContentHeight(unbounded = true)) {
                    repeat(24) { BasicText("Pier $it    Coast express    07:30    Boarding", Modifier.height(24.dp)) }
                }
            }
        }

        @Composable
        fun Overlay() {
            for (i in backends.indices) {
                val frame = Modifier.offset {
                    val shift = if (scene == Scene.MovingLens || scene == Scene.Mixed) offset else 0
                    IntOffset(16 + i % 2 * 232, 12 + i / 2 * 102 + shift)
                }.size(212.dp, 80.dp)
                val label: @Composable () -> Unit = {
                    DisposableEffect(Unit) {
                        live++
                        onDispose { live-- }
                    }
                    BasicText("Departure $i", Modifier.padding(12.dp))
                }
                if (path == Path.Plain) Box(frame) { label() }
                else GlassSurface(
                    frame, Sample.entries[i % Sample.entries.size].material,
                    preferences = GlassPreferences(forceFallback = path == Path.Forced),
                    onBackendChanged = { backends[i] = it }, content = label,
                )
            }
        }

        fun mount() = ImageComposeScene(480, 360) {
            if (path == Path.Plain) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.graphicsLayer()) { Source() }
                    Overlay()
                }
            } else GlassBackdrop(Modifier.fillMaxSize(), source = { Source() }) { Overlay() }
        }
    }

    @Test
    fun compareFramesAndSettle() {
        val profile = System.getenv("GLASS_PROFILE") == "1"
        val warm = if (profile) 20 else 0
        val reports = mutableListOf<String>()
        for (scene in Scene.entries) for (path in Path.entries) {
            val fixture = Fixture(scene, path)
            val samples = LongArray(if (profile) 120 else 4)
            fixture.mount().use { host ->
                host.frame(0)
                host.frame(16)
                assertFalse(host.hasInvalidations())
                assertEquals(fixture.backends.size, fixture.live)
                repeat(warm + samples.size) { i ->
                    val elapsed = measureNanoTime {
                        if (scene != Scene.Grid) fixture.offset = 40 - abs((i + 1) % 40 - 20) * 2
                        host.frame(32L + i * 16)
                    }
                    if (i >= warm) samples[i - warm] = elapsed
                }
                host.frame(3000)
                assertFalse(host.hasInvalidations())
                val expected = if (scene == Scene.ScrollingText) 1 + warm + samples.size else 1
                assertEquals(expected, fixture.recordings, "$scene $path")
                if (path != Path.Plain) {
                    val backend = if (path == Path.Shader) GlassBackend.SkSL else GlassBackend.Compose
                    fixture.backends.forEach { assertEquals(backend, it) }
                }
            }
            assertEquals(0, fixture.live)
            if (profile) {
                samples.sort()
                reports += "$scene $path sourceDraws=${fixture.recordings} medianNs=${samples[59]} " +
                    "p95Ns=${samples[113]} p99Ns=${samples[118]} over60Hz=${samples.count { it > 16_666_667 }}"
            }
        }
        if (profile) measureDisposal(reports)
    }

    private fun measureDisposal(reports: MutableList<String>) {
        val heap = ManagementFactory.getMemoryMXBean()
        fun retained(): Long {
            heap.gc()
            return heap.heapMemoryUsage.used
        }
        val references = mutableListOf<WeakReference<ImageComposeScene>>()
        reports += "baselineBytes=${retained()}"
        // Keep the strong reference off the stack at the post-disposal checkpoint.
        fun cycle() {
            val fixture = Fixture(Scene.Mixed, Path.Shader)
            fixture.mount().use { host ->
                references += WeakReference(host)
                host.frame(0)
                host.frame(16)
                assertEquals(6, fixture.live)
                assertFalse(host.hasInvalidations())
                if (references.size % 5 == 0) reports += "mountedBytes=${retained()}"
            }
            assertEquals(0, fixture.live)
        }
        repeat(5) { batch ->
            repeat(5) { cycle() }
            val bytes = retained()
            val survivors = references.mapIndexedNotNull { i, ref -> if (ref.get() != null) i + 1 else null }
            reports += "closed=${5 * (batch + 1)} retainedBytes=$bytes reachable=$survivors"
        }
        // Distinguish retention of the last rendered scene from accumulated glass scenes.
        Fixture(Scene.Grid, Path.Plain).mount().use { it.frame(0) }
        reports += "afterPlainBytes=${retained()} reachable=${references.count { it.get() != null }}"
        val report = File("build/reports/glass/audit.txt")
        report.parentFile.mkdirs()
        report.writeText(reports.joinToString("\n"))
    }
}
