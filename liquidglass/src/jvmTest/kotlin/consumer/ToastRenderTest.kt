package consumer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.*
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToastRenderTest {
    private val state = GlassToastState()
    private var policy by mutableStateOf(GlassPreferences())
    private val reports = mutableListOf<GlassBackend>()

    @Test
    fun arrivalDisplacesOnlyNearbyStripesAndReleasesTheBackdropAtRest() {
        ImageComposeScene(480, 240) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Canvas(Modifier.fillMaxSize().background(Color.Black)) {
                    for (x in 0 until 480 step 8) drawRect(Color.White, Offset(x.toFloat(), 0f), Size(4f, size.height))
                }
            }) {
                CompositionLocalProvider(LocalGlassPreferences provides policy) {
                    GlassToast(state, Modifier.offset(90.dp, 90.dp).width(300.dp), onBackendChanged = { reports.add(it) })
                }
            }
        }.use { scene ->
            fun samples(ms: Long): Int = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    fun changed(y: Int) = (100..380).count { x ->
                        val expected = if (x % 8 < 4) Color.White else Color.Black
                        bitmap.getColor(x, y) != expected.toArgb()
                    }
                    assertEquals(0, changed(40), "Far field at $ms")
                    // The lens starts at y=96. Look only above the entire lens and its shadow.
                    (54..92).sumOf { changed(it) }
                }
            }
            assertEquals(0, samples(0))
            state.show("Departing", Long.MAX_VALUE)
            for (ms in 16..192 step 16) scene.render(ms * 1_000_000L).close()
            assertTrue(samples(208) > 200)
            assertEquals(GlassBackend.SkSL, reports.last())
            for (ms in 224..768 step 16) scene.render(ms * 1_000_000L).close()
            assertEquals(0, samples(784))
            assertFalse(scene.hasInvalidations())
            state.show("Changed gate", Long.MAX_VALUE)
            for (ms in 800..960 step 16) scene.render(ms * 1_000_000L).close()
            assertTrue(samples(976) > 200)
            policy = GlassPreferences(reducedMotion = true)
            assertEquals(0, samples(992))
            assertEquals(GlassBackend.SkSL, reports.last())
            policy = GlassPreferences(forceFallback = true)
            state.show("Arrived", Long.MAX_VALUE)
            for (ms in 1_008..1_200 step 16) scene.render(ms * 1_000_000L).close()
            assertEquals(0, samples(1_216))
            assertEquals(GlassBackend.Compose, reports.last())
        }
    }

    @Test
    fun largeRtlMessageAndActionWrapOnFrostWithoutAShader() {
        val message = "تم تغيير موعد مغادرة الرحلة البحرية"
        val action = "مراجعة الحجز"
        state.show(message, Long.MAX_VALUE, action = GlassToastAction(action) {})
        policy = GlassPreferences(reducedMotion = true, forceFallback = true)
        ImageComposeScene(248, 600, Density(1f, 1.6f)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                CompositionLocalProvider(
                    LocalGlassPreferences provides policy,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                ) {
                    GlassToast(state, Modifier.width(248.dp), onBackendChanged = { reports.add(it) })
                }
            }
        }.use { scene ->
            scene.render(0).close()
            val nodes = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            fun node(label: String) = nodes.single {
                it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
            }
            for (label in listOf(message, action)) {
                val results = mutableListOf<TextLayoutResult>()
                assertTrue(node(label).config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
                assertFalse(results.single().hasVisualOverflow)
                if (label == message) assertTrue(results.single().lineCount > 1)
            }
            val bounds = node(message).boundsInRoot
            assertTrue(bounds.bottom < node(action).boundsInRoot.top)
            val mid = bounds.center.y.toInt()
            scene.render(16_000_000).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    val paper = Color(bitmap.getColor(238, mid)).luminance()
                    val ink = (bounds.top.toInt() until bounds.bottom.toInt()).minOf { y ->
                        (bounds.left.toInt() until bounds.right.toInt()).minOf { x ->
                            Color(bitmap.getColor(x, y)).luminance()
                        }
                    }
                    assertTrue((paper + 0.05f) / (ink + 0.05f) >= 4.5f)
                }
            }
            assertEquals(GlassBackend.Compose, reports.last())
            policy = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            scene.render(32_000_000).use { image ->
                Bitmap.makeFromImage(image).use { assertEquals(Color.White.toArgb(), it.getColor(238, mid)) }
            }
        }
    }
}
