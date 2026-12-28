package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSearch
import com.mejdi14.liquidglass.GlassSearchItem
import com.mejdi14.liquidglass.GlassSearchResults
import com.mejdi14.liquidglass.GlassSearchSource
import com.mejdi14.liquidglass.GlassSearchStrings
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchRenderTest {
    private val state = TextFieldState()
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private var time = 0L
    private val matches = GlassSearchResults.Ready(
        listOf(GlassSearchItem("1", "Pier"), GlassSearchItem("2", "Harbor")),
    )

    private fun scene(rtl: Boolean = false) = ImageComposeScene(320, 480, Density(1f, if (rtl) 1.5f else 1f)) {
        GlassBackdrop(Modifier.fillMaxSize(), source = {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }) {
            Box(Modifier.fillMaxSize().background(Color.Magenta))
            CompositionLocalProvider(
                LocalGlassPreferences provides preferences,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                GlassSearch(
                    state, if (rtl) "البحث عن الوجهات القريبة من الميناء" else "Explore",
                    listOf(GlassSearchSource.Supplied("id", "Places", "p", matches)),
                    GlassSearchStrings("Clear", "Loading", "None", "Offline"), { _, _ -> },
                    Modifier.offset(20.dp, 12.dp).width(280.dp),
                    onBackendChanged = { backend = it },
                )
            }
        }
    }

    private fun ImageComposeScene.advance(count: Int) = repeat(count) {
        time += 16L
        render(time * 1_000_000L).close()
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
    private fun ImageComposeScene.text(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
    }

    @Test
    fun chipLeavesFieldAndOpeningCanReverseOrSnapWithoutStaleActions() {
        scene().use { scene ->
            val path = List(38) {
                scene.advance(1)
                scene.nodes().firstOrNull {
                    it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == "Places" } == true
                }?.boundsInRoot
            }
            val landed = scene.text("Places").boundsInRoot
            assertTrue(path.first() == null)
            assertTrue(path.filterNotNull().first().center.y < landed.center.y)
            assertTrue(landed.height >= 48f)
            assertFalse(scene.hasInvalidations())
            state.setTextAndPlaceCursorAtEnd("p")
            scene.advance(9)
            val edge = scene.render(time * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    (0 until pixels.height).last { Color(pixels.getColor(160, it)).green > 0.4f }
                }
            }
            state.clearText()
            scene.advance(2)
            assertTrue(scene.nodes().none { it.config.getOrNull(SemanticsProperties.StateDescription) == "Places" })
            state.setTextAndPlaceCursorAtEnd("p")
            preferences = GlassPreferences(reducedMotion = true)
            scene.advance(2)
            val full = scene.text("Harbor").boundsInRoot
            assertTrue(full.height >= 48f && edge > landed.top && edge < full.bottom, "$edge -> $full")
            assertTrue(scene.text("Pier").config[SemanticsProperties.Selected])
            state.clearText()
            scene.advance(1)
            assertEquals(landed, scene.text("Places").boundsInRoot)
            scene.advance(5)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun replayAndBothFallbacksKeepUnselectedTextLegibleAndExteriorUntouched() {
        state.setTextAndPlaceCursorAtEnd("p")
        scene().use { scene ->
            for (policy in listOf(
                GlassPreferences(), GlassPreferences(forceFallback = true), GlassPreferences(reducedTransparency = true),
            )) {
                preferences = policy
                scene.advance(5)
                val rect = scene.text("Harbor").boundsInRoot
                val y = rect.center.y.toInt()
                val x = rect.left.toInt()
                scene.render(time * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use { pixels ->
                        fun pixel(x: Int, y: Int) = Color(pixels.getColor(x, y))
                        assertEquals(Color.Magenta, pixel(4, y))
                        val paper = pixel(x + 170, y)
                        when {
                            policy.reducedTransparency -> assertTrue(paper.green > 0.98f)
                            policy.forceFallback -> assertTrue(paper.red > paper.green + 0.1f)
                            else -> assertTrue(paper.red < 0.9f && paper.blue < 0.9f)
                        }
                        val ink = (x + 12..x + 70).minOf { col -> pixel(col, y).luminance() }
                        assertTrue((paper.luminance() + 0.05f) / (ink + 0.05f) >= 4.5f)
                    }
                }
                assertEquals(if (policy == GlassPreferences()) GlassBackend.SkSL else GlassBackend.Compose, backend)
            }
        }
    }

    @Test
    fun rtlWrapsTheLabelAndKeepsTheFilterAndClearAtLogicalEdges() {
        preferences = GlassPreferences(reducedMotion = true, forceFallback = true)
        scene(rtl = true).use { scene ->
            scene.advance(3)
            val editor = scene.nodes().single { SemanticsProperties.EditableText in it.config }
            assertTrue(editor.boundsInRoot.top > 55f)
            val chip = scene.text("Places")
            assertTrue(chip.boundsInRoot.center.x > 160f)
            assertTrue(chip.config[SemanticsActions.OnClick].action!!.invoke())
            scene.advance(3)
            assertTrue(scene.text("Places").config[SemanticsProperties.Selected])
            state.setTextAndPlaceCursorAtEnd("p")
            scene.advance(3)
            val clear = scene.nodes().single {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Clear") == true
            }
            assertTrue(clear.boundsInRoot.center.x < 100f)
            assertTrue(scene.text("Pier").boundsInRoot.height >= 48f)
        }
    }
}
