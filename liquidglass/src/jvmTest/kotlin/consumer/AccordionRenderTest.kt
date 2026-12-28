package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassAccordion
import com.mejdi14.liquidglass.GlassAccordionItem
import com.mejdi14.liquidglass.GlassAccordionStyle
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccordionRenderTest {
    private val items = listOf(GlassAccordionItem(1, "Hours"), GlassAccordionItem(2, "Route"))

    private fun ImageComposeScene.header(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
        }.boundsInRoot

    @Test
    fun interruptedPillAndLateAnswerResizeMoveTheNextHeaderWithinMeasuredBounds() {
        var open by mutableStateOf(false)
        var height by mutableIntStateOf(80)
        var still by mutableStateOf(false)
        ImageComposeScene(320, 420) {
            CompositionLocalProvider(LocalGlassPreferences provides GlassPreferences(reducedMotion = still)) {
                GlassAccordion(items, if (open) setOf(1) else emptySet(), {}, Modifier.width(320.dp)) {
                    Box(Modifier.height(height.dp))
                }
            }
        }.use { scene ->
            var clock = 0L
            fun step(): Float {
                clock += 16_000_000L
                scene.render(clock).close()
                return scene.header("Route").top
            }
            val closed = step()
            val pill = scene.header("Hours").width
            open = true
            val opening = List(7) { step() }
            assertTrue(scene.header("Hours").width in (pill + 1)..319f)
            assertTrue(opening.last() in (closed + 1)..(closed + height))
            open = false
            val reversing = List(6) { step() }
            assertTrue(reversing.last() < opening.last())
            open = true
            val resumed = List(45) { step() }
            val settled = resumed.last()
            val path = opening + reversing + resumed
            assertTrue(path.all { it in closed..settled })
            assertTrue(path.zipWithNext().all { (a, b) -> abs(a - b) < 20f }, "Unexpected jump in $path")
            assertEquals(320f, scene.header("Hours").width)
            assertEquals(scene.header("Hours").bottom + height + 16f + 10f, settled)
            assertFalse(scene.hasInvalidations())

            height += 100
            val growing = List(44) { step() }
            assertTrue(growing.any { it > settled && it < settled + 100 })
            assertTrue(growing.zipWithNext().all { (a, b) -> b - a in 0f..20f })
            assertEquals(settled + 100, growing.last())
            height -= 100
            val shrinking = List(7) { step() }
            assertTrue(shrinking.last() > settled && shrinking.last() < settled + 100)
            still = true
            assertEquals(settled, step())
            open = false
            assertEquals(closed, step())
            assertEquals(pill, scene.header("Hours").width)
        }
    }

    @Test
    fun largeRtlTypeWrapsWithoutClippingHeaderOrAnswer() {
        val label = "أين نلتقي قبل انطلاق الرحلة البحرية؟"
        val answer = "نلتقي عند المدخل الرئيسي للميناء قبل المغادرة."
        ImageComposeScene(224, 760, Density(1f, 1.7f)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassAccordion(listOf(GlassAccordionItem(1, label), items.last()), setOf(1), {}) {
                    // GetTextLayoutResult should inspect the same paragraph used to draw the text.
                    BasicText(AnnotatedString(answer))
                }
            }
        }.use { scene ->
            scene.render(0).close()
            val nodes = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            for (text in listOf(label, answer)) {
                val node = nodes.single { it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == text }
                val results = mutableListOf<TextLayoutResult>()
                assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
                val layout = results.single()
                assertTrue(layout.lineCount > 1)
                assertFalse(layout.hasVisualOverflow, "$text measured ${layout.size} in ${node.boundsInRoot}, " +
                    "paragraph ${layout.multiParagraph.width} × ${layout.multiParagraph.height}")
                assertTrue(node.boundsInRoot.height >= layout.size.height)
                assertTrue(node.boundsInRoot.width >= layout.size.width)
            }
            assertTrue(scene.header(label).bottom <= scene.header(answer).top)
            assertTrue(scene.header(answer).bottom < scene.header("Route").top)
        }
    }

    @Test
    fun liveTilesKeepTheirRendererDuringExpansionAndFallbackRetainsReadableInk() {
        var open by mutableStateOf(false)
        var policy by mutableStateOf(GlassPreferences())
        val reports = mutableListOf<GlassBackend>()
        ImageComposeScene(320, 260) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                CompositionLocalProvider(LocalGlassPreferences provides policy) {
                    GlassAccordion(
                        items = items + GlassAccordionItem(3, "Closed", enabled = false),
                        expandedKeys = if (open) setOf(1) else emptySet(),
                        onExpandedKeysChange = {},
                        modifier = Modifier.padding(12.dp),
                        style = GlassAccordionStyle.Tiles,
                        onBackendChanged = { reports.add(it) },
                    ) { BasicText("Open until dusk") }
                }
            }
        }.use { scene ->
            scene.render(0).close()
            assertEquals(List(3) { GlassBackend.SkSL }, reports)
            val first = scene.header("Hours")
            assertEquals(first.bottom, scene.header("Route").top)
            open = true
            for (ms in 16..800 step 16) scene.render(ms * 1_000_000L).close()
            assertTrue(reports.all { it == GlassBackend.SkSL })
            assertEquals(first, scene.header("Hours"))
            val second = scene.header("Route")
            assertTrue(second.top > first.bottom + 10f)
            assertFalse(scene.hasInvalidations())
            policy = GlassPreferences(forceFallback = true)
            scene.render(816_000_000L).use { image ->
                assertEquals(List(3) { GlassBackend.Compose }, reports.takeLast(3))
                assertEquals(second, scene.header("Route"))
                Bitmap.makeFromImage(image).use { pixels ->
                    assertEquals(Color.Black.toArgb(), pixels.getColor(0, 0))
                    assertEquals(Color.Black.toArgb(), pixels.getColor(14, 14), "Open rounded corner")
                    for (label in listOf("Hours", "Closed")) {
                        val row = scene.header(label)
                        val y = row.center.y.toInt()
                        val paper = Color(pixels.getColor(180, y)).luminance()
                        val ink = (y - 10..y + 10).minOf { line ->
                            (32..90).minOf { x -> Color(pixels.getColor(x, line)).luminance() }
                        }
                        assertTrue((paper + 0.05f) / (ink + 0.05f) >= 4.5f, label)
                    }
                }
            }
            policy = GlassPreferences(reducedTransparency = true)
            scene.render(832_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    assertEquals(Color.White.toArgb(), pixels.getColor(180, first.center.y.toInt()))
                }
            }
        }
    }
}
