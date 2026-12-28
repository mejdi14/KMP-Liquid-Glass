package consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import com.mejdi14.liquidglass.GlassDropdownMenu
import com.mejdi14.liquidglass.GlassMenuDismissReason
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DropdownMenuRenderTest {
    private var expanded by mutableStateOf(false)
    private var preferences by mutableStateOf(GlassPreferences())
    private val scroll = ScrollState(0)
    private var backend: GlassBackend? = null
    private val dismissals = mutableListOf<GlassMenuDismissReason>()
    private val longLabel = "إرسال نسخة من خط سير الرحلة إلى جميع المشاركين"
    private fun items(rtl: Boolean) = listOf(if (rtl) longLabel else "Mail", "Copy", "Move").map {
        GlassMenuItem(it, it) {}
    }

    private fun scene(rtl: Boolean = false) = ImageComposeScene(480, 440) {
        GlassOverlayHost(Modifier.padding(12.dp)) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalGlassPreferences provides preferences,
                ) {
                    Column(Modifier.fillMaxSize().background(Color.Magenta).verticalScroll(scroll)) {
                        Spacer(Modifier.height(if (rtl) 328.dp else 96.dp))
                        GlassDropdownMenu(
                            expanded, {
                                dismissals.add(it)
                                expanded = false
                            }, items(rtl),
                            modifier = Modifier.padding(start = 32.dp),
                            onBackendChanged = { backend = it },
                        ) {
                            GlassButtonGroup(
                                listOf(
                                    GlassButtonAction(1, "Edit") {},
                                    GlassButtonAction(2, "More") { expanded = true },
                                ),
                                Modifier.testTag("toolbar"),
                            )
                        }
                        Spacer(Modifier.height(480.dp))
                    }
                }
            }
        }
    }

    private fun ImageComposeScene.frame(ms: Int) = render(ms * 1_000_000L).close()
    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
    private fun ImageComposeScene.panel() = nodes().single { SemanticsActions.Dismiss in it.config }.boundsInRoot
    private fun ImageComposeScene.toolbar() = nodes().single {
        it.config.getOrNull(SemanticsProperties.TestTag) == "toolbar"
    }.boundsInRoot

    @Test
    fun wholeGroupConnectsThenSeparatesAndFollowsScrollUntilClipped() = scene().use { scene ->
        scene.frame(0)
        val group = scene.toolbar()
        expanded = true
        val widths = mutableListOf<Int>()
        for (ms in 16..320 step 16) {
            scene.render(ms * 1_000_000L).use sample@{ image ->
                if (ms < 64) return@sample
                val panel = scene.panel()
                assertEquals(group, scene.toolbar())
                val y = ((panel.top + group.bottom) / 2f).toInt()
                Bitmap.makeFromImage(image).use { bitmap ->
                    val line = (0 until bitmap.width).filter { Color(bitmap.getColor(it, y)).green > 0.4f }
                    if (line.isNotEmpty()) assertEquals(group.center.x, line.average().toFloat(), 2f)
                    widths.add(line.size)
                }
            }
        }
        assertTrue(widths.indexOfFirst { it > 18 } in 0 until widths.indexOfLast { it in 1..16 }, "$widths")
        assertEquals(0, widths.last())
        for (ms in 336..1008 step 32) scene.frame(ms)
        assertFalse(scene.hasInvalidations())
        assertEquals(group.left, scene.panel().left)
        assertEquals(group.bottom + 8f, scene.panel().top)
        assertEquals(232f, scene.panel().width)
        assertEquals(40f, scroll.dispatchRawDelta(40f))
        repeat(3) { scene.frame(1024 + it * 16) }
        assertEquals(group.bottom - 32f, scene.panel().top)
        assertEquals(152f, scroll.dispatchRawDelta(152f))
        repeat(6) { scene.frame(1072 + it * 16) }
        assertEquals(listOf(GlassMenuDismissReason.AnchorRemoved), dismissals)
        assertTrue(scene.nodes().none { SemanticsActions.Dismiss in it.config })
    }

    @Test
    fun reducedMotionFinishesOpeningAboveRtlGroupAndResizesToSafeEdges() = scene(rtl = true).use { scene ->
        scene.frame(0)
        expanded = true
        for (ms in 16..96 step 16) scene.frame(ms)
        assertTrue(scene.panel().width < 232f)
        preferences = GlassPreferences(reducedMotion = true)
        repeat(4) { scene.frame(112 + it * 16) }
        assertEquals(scene.toolbar().right, scene.panel().right)
        assertEquals(scene.toolbar().top - 8f, scene.panel().bottom)
        scene.constraints = Constraints.fixed(244, 440)
        repeat(4) { scene.frame(176 + it * 16) }
        assertEquals(20f, scene.panel().left)
        assertEquals(224f, scene.panel().right)
        val wrapped = scene.nodes().single {
            it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == longLabel
        }.boundsInRoot
        assertTrue(wrapped.height > 48f && wrapped.left >= 20f && wrapped.right <= 224f)
        expanded = false
        repeat(4) { scene.frame(240 + it * 16) }
        assertTrue(scene.nodes().none { SemanticsActions.Dismiss in it.config })
        assertTrue(dismissals.isEmpty())
    }

    @Test
    fun menuReplaysBlackBehindMagentaAndKeepsInkSharpWithoutShaders() = scene().use { scene ->
        preferences = GlassPreferences(reducedMotion = true)
        expanded = true
        fun sample(ms: Int): Color {
            repeat(5) { scene.frame(ms + 16 * it) }
            val panel = scene.panel()
            val y = panel.center.y.toInt()
            val x = panel.left.toInt()
            return scene.render((ms + 80) * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    assertEquals(Color.Magenta.toArgb(), bitmap.getColor(24, y))
                    val ink = Color(0xFF132441)
                    assertTrue((y - 10..y + 10).any { row ->
                        (x + 18..x + 62).any { bitmap.getColor(it, row) == ink.toArgb() }
                    })
                    val paper = Color(bitmap.getColor(x + 120, y))
                    assertTrue((paper.luminance() + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f)
                    paper
                }
            }
        }
        val live = sample(0)
        assertEquals(GlassBackend.SkSL, backend)
        assertEquals(live.red, live.green, 0.01f)
        preferences = preferences.copy(forceFallback = true)
        val forced = sample(96)
        assertEquals(GlassBackend.Compose, backend)
        assertTrue(forced.red > live.red + 0.1f && forced.green < forced.red)
        preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
        assertEquals(Color.White.toArgb(), sample(192).toArgb())
        assertEquals(GlassBackend.Compose, backend)
    }
}
