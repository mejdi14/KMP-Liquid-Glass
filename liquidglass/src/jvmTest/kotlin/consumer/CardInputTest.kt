package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassCard
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CardInputTest {
    @Test
    @OptIn(InternalComposeUiApi::class)
    fun nestedButtonRetainsKeyboardAndPointerInputInNarrowFallback() {
        var outer = 0
        var inner = 0
        val title = "Prochain départ du bateau"
        val ink = Color(0xFF152239)
        ImageComposeScene(180, 400, Density(1f, 1.6f)) {
            Box(Modifier.background(Color.Black)) {
                CompositionLocalProvider(LocalGlassPreferences provides GlassPreferences(forceFallback = true)) {
                    GlassCard(Modifier.width(180.dp).clickable { outer++ }) {
                        BasicText(title, style = TextStyle(color = ink, fontSize = 16.sp))
                        Box(Modifier.size(72.dp, 48.dp).clickable(role = Role.Button) { inner++ }) {
                            BasicText("Go", style = TextStyle(color = ink))
                        }
                    }
                }
            }
        }.use { scene ->
            scene.render(0).use { image ->
                val actions = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                    .filter { SemanticsActions.OnClick in it.config }
                assertEquals(2, actions.size)
                val child = actions.single { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                val card = actions.single { it != child }
                assertEquals(title, card.config[SemanticsProperties.Text].single().text)
                assertEquals("Go", child.config[SemanticsProperties.Text].single().text)
                assertTrue(child.boundsInRoot.top > 80f, "Title wraps at large font scale")
                assertEquals(48f, child.boundsInRoot.height)
                assertEquals(card.boundsInRoot.bottom - 16f, child.boundsInRoot.bottom)
                Bitmap.makeFromImage(image).use { pixels ->
                    val paper = Color(pixels.getColor(10, 48))
                    assertTrue((paper.luminance() + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f)
                }
                assertTrue(child.config[SemanticsActions.RequestFocus].action!!.invoke())
                scene.render(16_000_000L).close()
                scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
                assertEquals(1, inner)
                fun tap(position: Offset) {
                    scene.sendPointerEvent(PointerEventType.Press, position)
                    scene.sendPointerEvent(PointerEventType.Release, position)
                }
                tap(child.boundsInRoot.center)
                assertEquals(2, inner)
                assertEquals(0, outer)
                tap(Offset(40f, 32f))
                assertEquals(1, outer)
            }
        }
    }
}
