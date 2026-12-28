package consumer

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassBadge
import com.mejdi14.liquidglass.GlassBadgeSeparator
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class BadgeInputTest {
    private fun ImageComposeScene.frame(ms: Long) = render(ms * 1_000_000L).close()

    private fun ImageComposeScene.assertSingleReading(label: String) {
        for (merged in listOf(true, false)) {
            val nodes = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = merged)
            val reading = nodes.single { SemanticsProperties.Text in it.config }
            assertEquals(label, reading.config[SemanticsProperties.Text].single().text)
            for (node in nodes) {
                assertFalse(SemanticsProperties.ContentDescription in node.config)
                assertFalse(SemanticsActions.OnClick in node.config)
                assertFalse(SemanticsActions.RequestFocus in node.config)
            }
        }
    }

    @Test
    fun repeatedGlyphsAndSeparatorsRemainSilentAcrossLabelAndPolicyChanges() {
        var label by mutableStateOf("A")
        var preferences by mutableStateOf(GlassPreferences())
        var backend: GlassBackend? = null
        ImageComposeScene(180, 400, Density(1f, 1.6f)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalGlassPreferences provides preferences,
            ) {
                GlassBadge(
                    label, Modifier.width(180.dp), separator = GlassBadgeSeparator.Diamond,
                    onBackendChanged = { backend = it },
                )
            }
        }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.assertSingleReading(label)
            label = "رحلة B12"
            scene.frame(32)
            scene.frame(240)
            scene.assertSingleReading(label)
            preferences = GlassPreferences(reducedMotion = true, forceFallback = true)
            scene.frame(256)
            scene.frame(272)
            assertEquals(GlassBackend.Compose, backend)
            scene.assertSingleReading(label)
            label = "تم تغيير موعد مغادرة الرحلة B12 إلى صباح الغد"
            scene.frame(288)
            scene.assertSingleReading(label)
        }
    }

    @Test
    fun tabSkipsTheBadgeEvenWhenHovered() {
        ImageComposeScene(240, 240) {
            Column {
                BasicText("Before", Modifier.focusable())
                GlassBadge("Live")
                BasicText("After", Modifier.focusable())
            }
        }.use { scene ->
            fun node(label: String) = scene.semanticsOwners.single()
                .getAllSemanticsNodes(mergingEnabled = true).single {
                    it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
                }

            scene.frame(0)
            assertTrue(node("Before").config[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame(16)
            scene.sendPointerEvent(PointerEventType.Move, node("Live").boundsInRoot.center)
            scene.frame(32)
            assertTrue(node("Before").config[SemanticsProperties.Focused])
            scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyUp))
            scene.frame(48)
            assertTrue(node("After").config[SemanticsProperties.Focused])
        }
    }
}
