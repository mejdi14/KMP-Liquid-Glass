package consumer

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Move
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ButtonGroupInputTest {
    private val clicks = mutableListOf<Int>()
    private var anchor: Rect? = null
    private val undo = GlassButtonAction(10, "Undo") { clicks.add(10) }
    private val redo = GlassButtonAction(20, "Redo") { clicks.add(20) }
    private val locked = GlassButtonAction(30, "Paste", enabled = false) { clicks.add(30) }
    private val more = GlassButtonAction(
        40, "More", separatorBefore = true, icon = { BasicText("…") }, revealLabel = true,
        onAnchorChanged = { anchor = it },
    ) { clicks.add(40) }
    private var actions by mutableStateOf(listOf(undo, redo, locked, more))
    private var time = 0L

    private fun withGroup(
        orientation: Orientation = Orientation.Horizontal,
        direction: LayoutDirection = LayoutDirection.Ltr,
        width: Int = 560,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(width, 360) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column {
                    BasicText("Before", Modifier.focusable())
                    GlassButtonGroup(actions, orientation = orientation)
                    BasicText("After", Modifier.focusable())
                }
            }
        }.use { scene ->
            scene.frame()
            scene.test()
        }
    }

    private fun ImageComposeScene.frame() {
        time += 32
        render(time * 1_000_000L).close()
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.node(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.assertFocused(label: String) {
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    private fun ImageComposeScene.enterGroup() {
        assertTrue(node("Before").config[SemanticsActions.RequestFocus].action!!.invoke())
        frame()
        key(Key.Tab)
    }

    private fun ImageComposeScene.pointer(event: PointerEventType, at: Offset, type: PointerType = PointerType.Touch) {
        sendPointerEvent(event, at, timeMillis = time + 32, type = type)
        frame()
    }

    private fun ImageComposeScene.tap(label: String, type: PointerType = PointerType.Touch) {
        val center = node(label).boundsInRoot.center
        pointer(Press, center, type)
        pointer(Release, center, type)
    }

    @Test
    fun eachButtonHasOneAccessibleNameEvenWithACollapsedIconLabel() = withGroup {
        assertEquals(actions.size, nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
        assertEquals(actions.size + 2, nodes().count { SemanticsProperties.Text in it.config })
        for (action in actions) {
            val button = node(action.label)
            assertEquals(Role.Button, button.config[SemanticsProperties.Role])
            assertEquals(!action.enabled, SemanticsProperties.Disabled in button.config)
            assertTrue(button.boundsInRoot.width >= 48f && button.boundsInRoot.height >= 48f, action.label)
            if (action.enabled) assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
        }
        val _ = node("Paste").config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        assertEquals(listOf(10, 20, 40), clicks)
    }

    @Test
    fun oneTabStopWithWrappingArrowsAndDiscoverableDisabledActions() = withGroup {
        enterGroup()
        assertFocused("Undo")
        key(Key.DirectionLeft)
        assertFocused("More")
        key(Key.DirectionRight)
        assertFocused("Undo")
        key(Key.MoveEnd)
        assertFocused("More")
        key(Key.DirectionLeft)
        assertFocused("Paste")
        key(Key.Spacebar)
        key(Key.Enter)
        assertTrue(clicks.isEmpty())
        key(Key.MoveHome)
        assertFocused("Undo")
        key(Key.Enter)
        key(Key.DirectionRight)
        assertFocused("Redo")
        key(Key.Spacebar)
        key(Key.Tab)
        assertFocused("After")
        assertEquals(listOf(10, 20), clicks)
        enterGroup()
        assertFocused("Redo")
    }

    @Test
    fun rtlHorizontalArrowsFollowVisualOrder() = withGroup(direction = LayoutDirection.Rtl) {
        assertTrue(node("Undo").boundsInRoot.left > node("Redo").boundsInRoot.left)
        enterGroup()
        key(Key.DirectionLeft)
        assertFocused("Redo")
        key(Key.DirectionRight)
        assertFocused("Undo")
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun verticalRtlUsesDownAndUpAndWraps() = withGroup(Orientation.Vertical, LayoutDirection.Rtl) {
        assertTrue(node("Undo").boundsInRoot.bottom <= node("Redo").boundsInRoot.top)
        enterGroup()
        key(Key.DirectionDown)
        assertFocused("Redo")
        key(Key.DirectionUp)
        assertFocused("Undo")
        key(Key.DirectionUp)
        assertFocused("More")
        key(Key.Enter)
        assertEquals(listOf(40), clicks)
    }

    @Test
    fun focusTracksTheKeyThenTheSameIndexOrLastRemainingAction() = withGroup {
        enterGroup()
        key(Key.DirectionRight)
        assertFocused("Redo")
        val renamed = GlassButtonAction(redo.key, "Rétablir") { clicks.add(21) }
        actions = listOf(undo, locked, renamed, more)
        repeat(2) { frame() }
        assertFocused("Rétablir")
        key(Key.Enter)
        assertEquals(listOf(21), clicks)
        actions = listOf(undo, locked, more)
        repeat(2) { frame() }
        assertFocused("More")
        actions = listOf(undo, locked)
        repeat(2) { frame() }
        assertFocused("Paste")
        assertEquals(listOf(21), clicks)
    }

    @Test
    fun crossingToANeighborCancelsBeforeIndependentTouchAndMouseClicks() = withGroup {
        val start = node("Undo").boundsInRoot.center
        val end = node("Redo").boundsInRoot.center
        for (type in listOf(PointerType.Touch, PointerType.Mouse)) {
            pointer(Press, start, type)
            pointer(Release, end, type)
            pointer(Press, start, type)
            pointer(Move, end, type)
            pointer(Release, end, type)
        }
        assertTrue(clicks.isEmpty())
        tap("Undo")
        repeat(2) { tap("Redo", PointerType.Mouse) }
        assertEquals(listOf(10, 20, 20), clicks)
    }

    @Test
    fun disablingDuringPressCancelsEvenIfReenabledBeforeRelease() = withGroup {
        val center = node("Undo").boundsInRoot.center
        pointer(Press, center)
        actions = listOf(GlassButtonAction(10, "Undo", enabled = false) { clicks.add(10) }, redo, locked, more)
        frame()
        assertTrue(SemanticsProperties.Disabled in node("Undo").config)
        actions = listOf(undo, redo, locked, more)
        frame()
        pointer(Release, center)
        assertTrue(clicks.isEmpty())
        tap("Undo")
        assertEquals(listOf(10), clicks)
    }

    @Test
    fun allDisabledActionsRemainDiscoverableAndNeverActivate() {
        actions = listOf(locked, GlassButtonAction(10, "Undo", enabled = false) { clicks.add(10) })
        withGroup {
            enterGroup()
            assertFocused("Paste")
            key(Key.Enter)
            key(Key.DirectionRight)
            assertFocused("Undo")
            key(Key.Spacebar)
            key(Key.Tab)
            assertFocused("After")
            tap("Paste")
            tap("Undo", PointerType.Mouse)
            assertTrue(clicks.isEmpty())
        }
    }

    @Test
    fun rootAnchorMovesWithItsActionAndClearsOnRemoval() = withGroup {
        val initial = node("More").boundsInRoot
        assertEquals(initial, anchor)
        actions = listOf(more)
        frame()
        assertNotEquals(initial, anchor)
        assertEquals(node("More").boundsInRoot, anchor)
        enterGroup()
        key(Key.DirectionRight)
        assertFocused("More")
        key(Key.Enter)
        key(Key.Tab)
        assertFocused("After")
        actions = listOf(undo)
        frame()
        assertNull(anchor)
        assertFocused("After")
        assertEquals(listOf(40), clicks)
    }

    @Test
    fun longFirstLabelWrapsAndKeyboardFocusRevealsAClippedAnchor() {
        val translated = "Enregistrer les modifications dans le dossier partagé"
        actions = listOf(undo.copy(label = translated), more)
        withGroup(width = 190) {
            assertTrue(node(translated).boundsInRoot.height > 55f)
            assertNull(anchor)
            enterGroup()
            key(Key.MoveEnd)
            repeat(24) { frame() }
            assertFocused("More")
            assertEquals(node("More").boundsInRoot, anchor)
            assertTrue(requireNotNull(anchor).width > 48f)
            key(Key.MoveHome)
            repeat(24) { frame() }
            assertFocused(translated)
            assertNull(anchor)
        }
    }

    @Test
    fun togglingEnabledWhileSpaceIsHeldKeepsFocusButCancelsTheOriginalPress() = withGroup {
        enterGroup()
        sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyDown))
        actions = listOf(undo.copy(enabled = false), redo)
        repeat(2) { frame() }
        assertFocused("Undo")
        actions = listOf(undo, redo)
        repeat(2) { frame() }
        assertFocused("Undo")
        sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyUp))
        frame()
        assertTrue(clicks.isEmpty())
        key(Key.Spacebar)
        assertEquals(listOf(10), clicks)
    }

    @Test
    fun replacingAnAnchorObserverClearsTheOldOneEvenIfTheButtonDoesNotMove() = withGroup {
        val initial = requireNotNull(anchor)
        var replacement: Rect? = null
        actions = actions.dropLast(1) + more.copy(onAnchorChanged = { replacement = it })
        frame()
        assertNull(anchor)
        assertEquals(initial, replacement)
        actions = emptyList()
        frame()
        assertNull(replacement)
        assertTrue(nodes().none { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
    }
}
