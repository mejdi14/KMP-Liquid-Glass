package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.input.CommitTextCommand
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassDialog
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlinx.coroutines.awaitCancellation
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class DialogRenderTest {
    private var visible by mutableStateOf(false)
    private var policy by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private val ink = Color(0xFF152239)
    private var dismissals = 0

    private fun scene() = ImageComposeScene(600, 440) {
        GlassOverlayHost {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }) {
                Box(Modifier.fillMaxSize().background(Color.Magenta))
                CompositionLocalProvider(LocalGlassPreferences provides policy) {
                    GlassDialog(
                        visible, { dismissals++; visible = false }, "Journey", "Cancel", "Save",
                        onConfirm = { error("Unexpected submission") },
                        modifier = Modifier.testTag("panel"),
                        onBackendChanged = { backend = it },
                    ) {
                        Box(Modifier.testTag("body").fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(2.dp, 12.dp).background(ink))
                        }
                    }
                }
            }
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
    private fun ImageComposeScene.bounds(tag: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false).single {
            it.config.getOrNull(SemanticsProperties.TestTag) == tag
        }.boundsInRoot

    private fun ImageComposeScene.text(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.frame(ms: Int) = render(ms * 1_000_000L).close()

    @Test
    fun liveReplayUsesOnlyTheSourceAndBothOverridesKeepSharpInk() {
        policy = GlassPreferences(reducedMotion = true)
        visible = true
        scene().use { scene ->
            fun sample(ms: Int): Color {
                repeat(4) { scene.frame(ms + 16 * it) }
                val panel = scene.bounds("panel")
                assertEquals(Offset(300f, 220f), panel.center, "Centered panel")
                assertEquals(448f, panel.width)
                val y = scene.bounds("body").center.y.toInt()
                return scene.render((ms + 64) * 1_000_000L).use { image ->
                    Bitmap.makeFromImage(image).use { pixels ->
                        val dim = Color(pixels.getColor(5, y))
                        assertTrue(dim.red in 0.55f..0.65f && dim.blue > dim.red, "Dimmed backdrop: $dim")
                        assertEquals(ink.toArgb(), pixels.getColor(300, y))
                        val tint = Color(pixels.getColor(250, y))
                        assertTrue((tint.luminance() + 0.05f) / (ink.luminance() + 0.05f) > 4.5f)
                        tint
                    }
                }
            }
            val replay = sample(0)
            assertEquals(GlassBackend.SkSL, backend)
            assertEquals(replay.red, replay.green, 0.01f)
            policy = policy.copy(forceFallback = true)
            val forced = sample(80)
            assertEquals(GlassBackend.Compose, backend)
            assertTrue(forced.red > forced.green + 0.06f)
            policy = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            assertEquals(Color.White.toArgb(), sample(160).toArgb())
            assertEquals(GlassBackend.Compose, backend)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun reversingAndInterruptingMotionKeepsOnePanelAndGuardsClosingActions() {
        scene().use { scene ->
            scene.frame(0)
            visible = true
            scene.frame(16)
            fun sample(ms: Int) {
                scene.frame(ms)
                assertEquals(GlassBackend.SkSL, backend, "Replay lost at $ms ms")
            }
            for (ms in 32..112 step 16) sample(ms)
            val opening = scene.bounds("body").width
            assertTrue(opening in 355f..403f, "$opening")
            visible = false
            for (ms in 128..208 step 16) sample(ms)
            assertTrue(scene.bounds("body").width < opening)
            val point = Offset(410f, 294f)
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            visible = true
            for (ms in 224..288 step 16) sample(ms)
            policy = GlassPreferences(reducedMotion = true)
            repeat(4) { scene.frame(304 + 16 * it) }
            assertEquals(448f, scene.bounds("panel").width)
            assertEquals(0, dismissals)
            visible = false
            repeat(4) { scene.frame(384 + 16 * it) }
            assertTrue(scene.nodes().none { SemanticsProperties.IsDialog in it.config })
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun unhostedPopupKeepsOpaqueBackingWithoutCrossRootSampling() {
        ImageComposeScene(480, 360) {
            GlassBackdrop(Modifier.fillMaxSize(), source = { Box(Modifier.fillMaxSize().background(Color.Red)) }) {
                GlassDialog(true, {}, "Confirm", "Cancel", "Save", {}, onBackendChanged = { backend = it }) {
                    Box(Modifier.fillMaxWidth().height(80.dp))
                }
            }
        }.use { scene ->
            repeat(5) { scene.frame(it * 16) }
            assertEquals(2, scene.semanticsOwners.size)
            assertEquals(GlassBackend.Compose, backend)
            scene.render(96_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    assertEquals(Color.White.toArgb(), pixels.getColor(170, 180))
                }
            }
        }
    }

    @Test
    fun longRtlFormKeepsActionsVisibleAndImeCompositionAcrossKeyboardResize() {
        val draft = TextFieldState()
        val editor = FocusRequester()
        val save = "Änderungen übernehmen"
        lateinit var ime: PlatformTextInputMethodRequest
        val interceptor = PlatformTextInputInterceptor { request, _ ->
            ime = request
            awaitCancellation()
        }
        ImageComposeScene(340, 640, Density(1f, 1.3f)) {
            InterceptPlatformTextInput(interceptor) {
                GlassOverlayHost {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        GlassDialog(true, {}, "تفاصيل الرحلة", "إلغاء", save, {}, initialFocus = editor) {
                            repeat(24) { BasicText("Port $it") }
                            GlassInput(draft, "المدينة", Modifier.focusRequester(editor))
                        }
                    }
                }
            }
        }.use { scene ->
            for (ms in 0..800 step 32) scene.frame(ms)
            val cancel = scene.text("إلغاء").boundsInRoot
            val primary = scene.text(save).boundsInRoot
            assertTrue(primary.bottom < cancel.top && cancel.bottom < 640f, "$primary / $cancel")
            assertEquals(48f, cancel.height, 1f)
            ime.onEditCommand(listOf(SetComposingTextCommand("とうきょう", 1)))
            scene.constraints = Constraints.fixed(340, 376)
            for (ms in 832..1632 step 32) scene.frame(ms)
            val field = scene.nodes().single { SemanticsActions.SetText in it.config }
            assertTrue(field.config[SemanticsProperties.Focused])
            assertTrue(field.boundsInRoot.height >= 44f, "Clipped editor: ${field.boundsInRoot}")
            assertTrue(scene.text("إلغاء").boundsInRoot.bottom <= 360f)
            assertEquals("とうきょう", draft.text.toString())
            assertEquals(5, draft.composition?.length)
            ime.onEditCommand(listOf(CommitTextCommand("東京", 1)))
            scene.frame(1664)
            assertEquals("東京", draft.text.toString())
        }
    }
}
