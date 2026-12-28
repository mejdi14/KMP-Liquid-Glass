package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Move
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSelect
import com.mejdi14.liquidglass.GlassSelectOption
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SelectInputTest {
    private val tunis = GlassSelectOption(1, "Tunis")
    private val locked = GlassSelectOption(2, "Sousse", enabled = false)
    private val sfax = GlassSelectOption(3, "Sfax")
    private var options by mutableStateOf(listOf(tunis, locked, sfax))
    private var selected by mutableStateOf<Int?>(tunis.key)
    private val requests = mutableListOf<Int>()
    private var time = 0L

    private fun withSelect(
        alignment: Alignment = Alignment.TopStart,
        accept: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(420, 400) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassOverlayHost {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = alignment) {
                        GlassSelect(options, selected, {
                            requests.add(it)
                            if (accept) selected = it
                        }, placeholder = "Choose a city")
                    }
                }
            }
        }.use { scene ->
            scene.settle()
            scene.test()
        }
    }

    private fun ImageComposeScene.settle() {
        // Allow the host to register, measure the lazy rows and deliver focus.
        repeat(5) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.trigger() = nodes().single {
        it.config.getOrNull(SemanticsProperties.Role) == Role.DropdownList
    }

    private fun ImageComposeScene.rows() = nodes().filter {
        it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton
    }.sortedBy { it.boundsInRoot.top }

    private val SemanticsNode.label get() = config[SemanticsProperties.Text].single().text
    private val SemanticsNode.focused get() = config.getOrNull(SemanticsProperties.Focused) == true
    private val SemanticsNode.chosen get() = config[SemanticsProperties.Selected]

    private fun ImageComposeScene.key(key: Key, codePoint: Int = 0) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, codePoint))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, codePoint))
        settle()
    }

    private fun ImageComposeScene.tap(node: SemanticsNode, type: PointerType = PointerType.Mouse) {
        val center = node.boundsInRoot.center
        sendPointerEvent(Press, center, timeMillis = time, type = type)
        sendPointerEvent(Release, center, timeMillis = time + 8, type = type)
        settle()
    }

    private fun ImageComposeScene.assertClosed() {
        assertTrue(rows().isEmpty())
        assertTrue(nodes().none { SemanticsActions.Dismiss in it.config })
    }

    @Test
    fun arrowsSkipDisabledWithoutCommittingAndEscapeReturnsFocusForTheNextEnter() = withSelect {
        assertTrue(trigger().config[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        key(Key.Enter)
        assertEquals("Tunis", rows().single { it.focused }.label)
        key(Key.DirectionDown)
        assertEquals("Sfax", rows().single { it.focused }.label)
        assertEquals("Tunis", rows().single { it.chosen }.label)
        key(Key.Escape)
        assertClosed()
        assertTrue(requests.isEmpty())
        assertTrue(trigger().focused)
        assertEquals("Tunis", trigger().label)

        key(Key.Enter)
        assertEquals("Tunis", rows().single { it.focused }.label)
        key(Key.DirectionDown)
        key(Key.Enter)
        assertClosed()
        assertEquals(listOf(sfax.key), requests)
        assertTrue(trigger().focused)
        assertEquals("Sfax", trigger().label)
    }

    @Test
    fun pointerChoosesTheSecondIdenticalLabelByKeyAndDisabledRowsStaySilent() {
        selected = null
        options = listOf(tunis, locked, GlassSelectOption(4, "Tunis"))
        withSelect {
            assertEquals("Choose a city", trigger().label)
            tap(trigger(), PointerType.Touch)
            assertTrue(rows().none { it.chosen })
            val disabled = rows().single { it.label == locked.label }
            assertTrue(SemanticsProperties.Disabled in disabled.config)
            tap(disabled)
            assertTrue(requests.isEmpty())
            tap(rows().last { it.label == "Tunis" })
            assertClosed()
            assertEquals(listOf(4), requests)
            tap(trigger())
            assertEquals(listOf(false, true), rows().filter { it.label == "Tunis" }.map { it.chosen })
            tap(rows().first { it.label == "Tunis" }, PointerType.Touch)
            assertClosed()
            assertEquals(listOf(4, tunis.key), requests)
        }
    }

    @Test
    fun reorderingKeepsTheHighlightedKeyAndRemovingAllEnabledRowsClosesThePanel() = withSelect {
        tap(trigger())
        key(Key.DirectionDown)
        options = listOf(GlassSelectOption(sfax.key, "Sfax Centre"), tunis)
        settle()
        assertEquals("Sfax Centre", rows().single { it.focused }.label)
        assertEquals("Tunis", rows().single { it.chosen }.label)
        options = listOf(locked)
        settle()
        assertClosed()
        assertTrue(SemanticsProperties.Disabled in trigger().config)
        tap(trigger())
        assertClosed()
        assertTrue(requests.isEmpty())
    }

    @Test
    fun selectedRowIsVisibleAboveBottomTriggerAndTypeAheadReachesOffscreenRows() {
        options = listOf(GlassSelectOption(0, "Sfax"), GlassSelectOption(1, "Siliana")) +
            (2..80).map { GlassSelectOption(it, "City $it") }
        selected = 75
        withSelect(Alignment.BottomStart) {
            val top = trigger().boundsInRoot.top
            tap(trigger())
            val current = rows().single { it.chosen }
            assertEquals("City 75", current.label)
            assertTrue(current.focused)
            assertTrue(current.boundsInRoot.height >= 48f)
            assertTrue(rows().all { it.boundsInRoot.bottom <= top })
            assertTrue(rows().none { it.label == "Siliana" })

            key(Key.S, 's'.code)
            assertEquals("Sfax", rows().single { it.focused }.label)
            key(Key.I, 'i'.code)
            val target = rows().single { it.focused }
            assertEquals("Siliana", target.label)
            assertFalse(target.chosen)
            assertTrue(target.boundsInRoot.height >= 48f)
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun externalSelectionReplacesTheHighlightAndTabDismissesWithoutAnEdit() = withSelect {
        assertTrue(trigger().config[SemanticsActions.Expand].action!!.invoke())
        settle()
        key(Key.MoveEnd)
        assertEquals("Sfax", rows().single { it.focused }.label)
        selected = sfax.key
        settle()
        key(Key.MoveHome)
        assertEquals("Tunis", rows().single { it.focused }.label)
        selected = tunis.key
        settle()
        selected = sfax.key
        settle()
        assertTrue(rows().single { it.chosen }.focused)
        key(Key.Tab)
        assertClosed()
        assertTrue(requests.isEmpty())
        assertTrue(trigger().focused)
        key(Key.DirectionUp)
        key(Key.DirectionUp)
        key(Key.Spacebar)
        assertClosed()
        assertEquals(listOf(tunis.key), requests)
    }

    @Test
    fun touchDragScrollsAndCancelsThePressedChoice() {
        options = (1..50).map { GlassSelectOption(it, "City $it") }
        withSelect {
            tap(trigger(), PointerType.Touch)
            val point = rows().single { it.label == "City 5" }.boundsInRoot.center
            sendPointerEvent(Press, point, timeMillis = time, type = PointerType.Touch)
            for (step in 1..5) {
                val at = point - Offset(0f, step * 36f)
                sendPointerEvent(Move, at, timeMillis = time + step * 40, type = PointerType.Touch)
            }
            sendPointerEvent(Release, point - Offset(0f, 180f), timeMillis = time + 400, type = PointerType.Touch)
            time += 400
            settle()
            assertTrue(requests.isEmpty())
            val revealed = rows().first { it.label.removePrefix("City ").toInt() >= 8 && it.boundsInRoot.height >= 48f }
            val key = revealed.label.removePrefix("City ").toInt()
            tap(revealed, PointerType.Touch)
            assertClosed()
            assertEquals(listOf(key), requests)
        }
    }

    @Test
    fun longRtlLabelsWrapInThePanelAndMissingKeysShowThePlaceholder() {
        val label = "جولة بحرية على طول الساحل الشمالي عند غروب الشمس"
        options = listOf(GlassSelectOption(4, label), sfax)
        withSelect(direction = LayoutDirection.Rtl) {
            assertEquals("Choose a city", trigger().label)
            tap(trigger())
            val long = rows().single { it.label == label }
            assertTrue(long.boundsInRoot.height > 48f)
            assertFalse(long.chosen)
            tap(long)
            assertEquals(listOf(4), requests)
            assertEquals(label, trigger().label)
            options = emptyList()
            settle()
            assertTrue(SemanticsProperties.Disabled in trigger().config)
            assertEquals("Choose a city", trigger().label)
            assertClosed()
        }
    }

    @Test
    fun accessibilityRequestsOneChangeAndTheCallerCanRejectIt() = withSelect(accept = false) {
        assertTrue(trigger().config[SemanticsActions.OnClick].action!!.invoke())
        settle()
        val target = rows().single { it.label == "Sfax" }
        assertTrue(target.config[SemanticsActions.OnClick].action!!.invoke())
        settle()
        assertClosed()
        assertEquals(listOf(sfax.key), requests)
        assertEquals("Tunis", trigger().label)
    }
}
