package consumer

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassCheckbox
import com.mejdi14.liquidglass.GlassCheckboxShape
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class CheckboxInputTest {
    private var checked by mutableStateOf(false)
    private val requests = mutableListOf<Boolean>()

    private fun update(value: Boolean) {
        requests.add(value)
        checked = value
    }

    private fun ImageComposeScene.frame(ms: Long, expected: ToggleableState): SemanticsNode {
        render(ms * 1_000_000L).close()
        val checkbox = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.OnClick in it.config || SemanticsProperties.ToggleableState in it.config ||
                it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox
        }
        assertEquals(Role.Checkbox, checkbox.config[SemanticsProperties.Role])
        assertEquals(expected, checkbox.config[SemanticsProperties.ToggleableState])
        return checkbox
    }

    @Test
    fun labelClickAndRapidReversalsRespectDeclinedChangesAndExternalReset() {
        var accept = false
        ImageComposeScene(280, 100) {
            GlassCheckbox(
                checked, { if (accept) update(it) else requests.add(it) },
                label = "Share with the team",
            )
        }.use { scene ->
            scene.frame(0, ToggleableState.Off)
            val label = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false)
                .single { SemanticsProperties.Text in it.config }.boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, label)
            scene.sendPointerEvent(PointerEventType.Release, label)
            var checkbox = scene.frame(16, ToggleableState.Off)
            assertEquals(listOf(true), requests)

            accept = true
            for ((index, state) in listOf(ToggleableState.On, ToggleableState.Off, ToggleableState.On).withIndex()) {
                assertTrue(checkbox.config[SemanticsActions.OnClick].action!!.invoke())
                checkbox = scene.frame(32L + index * 16, state)
                assertEquals(index + 2, requests.size)
                assertEquals(state == ToggleableState.On, requests.last())
            }
            checked = false
            scene.frame(80, ToggleableState.Off)
            scene.frame(600, ToggleableState.Off)
            assertEquals(listOf(true, true, false, true), requests)
        }
    }

    @Test
    fun largeRtlLabelAndDescriptionShareOneKeyboardTargetInReducedMotionFallback() {
        val label = "إرسال إشعار عند تغيير موعد مغادرة الرحلة القادمة"
        val description = "يمكنك تغيير هذا الخيار لاحقًا"
        ImageComposeScene(200, 480, Density(1f, 1.6f)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassCheckbox(
                    checked, ::update, Modifier.width(200.dp),
                    label = label, description = description, shape = GlassCheckboxShape.Circle,
                )
            }
        }.use { scene ->
            val checkbox = scene.frame(0, ToggleableState.Off)
            assertEquals(listOf(label, description), checkbox.config[SemanticsProperties.Text].map { it.text })
            assertTrue(checkbox.boundsInRoot.height > 100f, "Wrapped text grows the target")
            assertTrue(checkbox.config[SemanticsActions.RequestFocus].action!!.invoke())
            assertTrue(scene.frame(16, ToggleableState.Off).config[SemanticsProperties.Focused])
            for ((index, key) in listOf(Key.Spacebar, Key.Enter).withIndex()) {
                repeat(2) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)) }
                assertEquals(index, requests.size)
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                scene.frame(32L + index * 16, if (index == 0) ToggleableState.On else ToggleableState.Off)
                assertEquals(index + 1, requests.size)
            }
            assertEquals(listOf(true, false), requests)
        }
    }

    @Test
    fun disablingDuringTouchCancelsThePressAndBlocksFurtherActivationUntilReenabled() {
        var enabled by mutableStateOf(true)
        checked = true
        ImageComposeScene(160, 100) {
            GlassCheckbox(
                checked, ::update,
                Modifier.semantics { contentDescription = "Sync" }, enabled = enabled,
            )
        }.use { scene ->
            val checkbox = scene.frame(0, ToggleableState.On)
            assertEquals(listOf("Sync"), checkbox.config[SemanticsProperties.ContentDescription])
            val bounds = checkbox.boundsInRoot
            assertTrue(bounds.width >= 48f && bounds.height >= 48f)
            fun touch(event: PointerEventType) = scene.sendPointerEvent(event, bounds.center, type = PointerType.Touch)
            touch(PointerEventType.Press)
            scene.frame(16, ToggleableState.On)
            enabled = false
            val disabled = scene.frame(32, ToggleableState.On)
            assertTrue(SemanticsProperties.Disabled in disabled.config)
            touch(PointerEventType.Release)
            touch(PointerEventType.Press)
            touch(PointerEventType.Release)
            val _ = disabled.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            scene.frame(48, ToggleableState.On)
            assertTrue(requests.isEmpty())
            enabled = true
            scene.frame(64, ToggleableState.On)
            touch(PointerEventType.Press)
            touch(PointerEventType.Release)
            scene.frame(80, ToggleableState.Off)
            assertEquals(listOf(false), requests)
        }
    }
}
