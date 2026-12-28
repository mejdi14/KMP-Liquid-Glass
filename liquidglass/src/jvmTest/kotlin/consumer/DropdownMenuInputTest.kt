package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Move
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import com.mejdi14.liquidglass.GlassDropdownMenu
import com.mejdi14.liquidglass.GlassMenuDismissReason
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class DropdownMenuInputTest {
    private var expanded by mutableStateOf(false)
    private var navigated by mutableStateOf(false)
    private var anchor by mutableStateOf<Rect?>(null)
    private val dismissals = mutableListOf<GlassMenuDismissReason>()
    private val commands = mutableListOf<String>()
    private var time = 0L
    private val previous = GlassButtonAction(1, "Previous") { commands.add("Previous") }
    private val more = GlassButtonAction(2, "More", onAnchorChanged = { anchor = it }) { expanded = true }
    private var actions by mutableStateOf(listOf(previous, more))
    private var showTrigger by mutableStateOf(true)
    private var items by mutableStateOf(listOf(
        GlassMenuItem(1, "Copy", leading = { BasicText("+") }, trailing = { BasicText("Ctrl C") }) {
            commands.add("Copy")
        },
        GlassMenuItem(2, "Send", enabled = false) { commands.add("Send") },
        GlassMenuItem(3, "Save") { commands.add("Save") },
        GlassMenuItem(4, "Share") { commands.add("Share") },
        GlassMenuItem(5, "Details", separatorBefore = true) {
            assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
            commands.add("Details")
            navigated = true
        },
    ))

    private fun withMenu(
        grouped: Boolean = false,
        acceptDismissal: Boolean = true,
        animate: Boolean = false,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(520, 440) {
            CompositionLocalProvider(
                LocalGlassPreferences provides GlassPreferences(reducedMotion = !animate, forceFallback = true),
            ) {
                GlassOverlayHost {
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        if (navigated) {
                            BasicText("Destination")
                        } else {
                            GlassDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = {
                                    dismissals.add(it)
                                    if (acceptDismissal) expanded = false
                                },
                                items = items,
                                actionAnchor = if (grouped) ({ anchor }) else null,
                            ) {
                                if (grouped) GlassButtonGroup(actions)
                                else if (showTrigger) GlassButton({ expanded = true }) { BasicText("More") }
                            }
                        }
                        GlassButton({ commands.add("Outside") }, Modifier.align(Alignment.BottomEnd)) {
                            BasicText("Outside")
                        }
                    }
                }
            }
        }.use { scene ->
            scene.settle()
            scene.test()
        }
    }

    private fun ImageComposeScene.settle() {
        repeat(5) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.node(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.assertFocused(label: String) {
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.assertClosed() {
        val remaining = nodes()
        assertTrue(remaining.none { SemanticsActions.Dismiss in it.config })
        assertTrue(remaining.none { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Copy" } == true
        })
    }

    private fun ImageComposeScene.key(key: Key, code: Int = 0) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, code))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, code))
        settle()
    }

    private fun ImageComposeScene.tap(label: String, type: PointerType = PointerType.Mouse) {
        val center = node(label).boundsInRoot.center
        sendPointerEvent(Press, center, timeMillis = time, type = type)
        sendPointerEvent(Release, center, timeMillis = time + 8, type = type)
        settle()
    }

    @Test
    fun arrowsWrapSkipDisabledAndTypeAheadMovesFocusUntilEnterDispatches() = withMenu {
        assertTrue(node("More").config[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        key(Key.Enter)
        assertFocused("Copy")
        key(Key.DirectionDown)
        assertFocused("Save")
        key(Key.MoveEnd)
        assertFocused("Details")
        key(Key.DirectionDown)
        assertFocused("Copy")
        key(Key.DirectionUp)
        assertFocused("Details")
        key(Key.MoveHome)
        assertFocused("Copy")
        key(Key.S, 's'.code)
        assertFocused("Save")
        key(Key.H, 'h'.code)
        assertFocused("Share")
        assertTrue(commands.isEmpty())
        key(Key.Enter)
        assertClosed()
        assertFocused("More")
        assertEquals(listOf("Share"), commands)
        assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
    }

    @Test
    fun buttonsHaveSingleLabelsAndDisabledCommandsIgnorePointerAndAccessibility() = withMenu {
        tap("More", PointerType.Touch)
        for (item in items) {
            val row = node(item.label)
            assertEquals(Role.Button, row.config[SemanticsProperties.Role])
            assertEquals(!item.enabled, SemanticsProperties.Disabled in row.config)
            assertNull(row.config.getOrNull(SemanticsProperties.Selected))
            assertTrue(row.boundsInRoot.height >= 48f)
        }
        tap("Send")
        val _ = node("Send").config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        settle()
        assertTrue(commands.isEmpty())
        assertTrue(dismissals.isEmpty())
        tap("Copy", PointerType.Touch)
        assertClosed()
        assertEquals(listOf("Copy"), commands)
        assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
    }

    @Test
    fun escapeBackAndTabReturnFocusWithoutRunningACommand() = withMenu {
        for (dismissKey in listOf(Key.Escape, Key.Back, Key.Tab)) {
            tap("More")
            key(dismissKey)
            assertClosed()
            assertFocused("More")
        }
        assertTrue(commands.isEmpty())
        assertEquals(
            listOf(GlassMenuDismissReason.Escape, GlassMenuDismissReason.Back, GlassMenuDismissReason.Tab),
            dismissals,
        )
    }

    @Test
    fun outsideDownDismissesAndReleaseDoesNotActivateTheUnderlyingButton() = withMenu {
        val point = node("Outside").boundsInRoot.center
        tap("More")
        sendPointerEvent(Press, point, timeMillis = time, type = PointerType.Touch)
        settle()
        assertClosed()
        sendPointerEvent(Release, point, timeMillis = time, type = PointerType.Touch)
        settle()
        assertEquals(listOf(GlassMenuDismissReason.Outside), dismissals)
        assertTrue(commands.isEmpty())
        tap("Outside", PointerType.Touch)
        assertEquals(listOf("Outside"), commands)
    }

    @Test
    fun callerCanRejectAnAccessibilityDismissal() = withMenu(acceptDismissal = false) {
        tap("More")
        val panel = nodes().single { SemanticsActions.Dismiss in it.config }
        assertTrue(panel.config[SemanticsActions.Dismiss].action!!.invoke())
        settle()
        assertFocused("Copy")
        expanded = false
        settle()
        assertClosed()
        assertEquals(listOf(GlassMenuDismissReason.Accessibility), dismissals)
        assertTrue(commands.isEmpty())
    }

    @Test
    fun repeatedActivationBeforeRecompositionNavigatesOnlyOnceAndReleasesTheOverlay() = withMenu {
        tap("More")
        val activate = node("Details").config[SemanticsActions.OnClick].action!!
        repeat(2) { val _ = activate() }
        settle()
        assertClosed()
        assertTrue(node("Destination").boundsInRoot.width > 0f)
        assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
        assertEquals(listOf("Details"), commands)
        tap("Outside")
        assertEquals(listOf("Details", "Outside"), commands)
    }

    @Test
    fun returnAnimationBlocksAnotherTapAndExternalReversalOpensAFreshSession() = withMenu(animate = true) {
        tap("More")
        repeat(8) { settle() }
        val at = node("Copy").boundsInRoot.center
        tap("Copy")
        sendPointerEvent(Press, at, timeMillis = time, type = PointerType.Mouse)
        sendPointerEvent(Release, at, timeMillis = time + 8, type = PointerType.Mouse)
        assertEquals(listOf("Copy"), commands)
        expanded = true
        repeat(10) { settle() }
        assertFocused("Copy")
        key(Key.Enter)
        repeat(8) { settle() }
        assertClosed()
        assertFocused("More")
        assertEquals(listOf("Copy", "Copy"), commands)
        assertEquals(List(2) { GlassMenuDismissReason.Command }, dismissals)
    }

    @Test
    fun removingTheSingleTriggerDuringAPressCancelsTheCommand() = withMenu {
        tap("More")
        val point = node("Copy").boundsInRoot.center
        sendPointerEvent(Press, point, timeMillis = time, type = PointerType.Touch)
        showTrigger = false
        settle()
        assertClosed()
        sendPointerEvent(Release, point, timeMillis = time, type = PointerType.Touch)
        settle()
        assertTrue(commands.isEmpty())
        assertEquals(listOf(GlassMenuDismissReason.AnchorRemoved), dismissals)
    }

    @Test
    fun scrollingCancelsPressAndFocusTracksLiveCommandsByKey() = withMenu {
        items = (1..40).map { id -> GlassMenuItem(id, "Stop $id") { commands.add("Stop $id") } }
        tap("More", PointerType.Touch)
        val start = node("Stop 5").boundsInRoot.center
        sendPointerEvent(Press, start, timeMillis = time, type = PointerType.Touch)
        for (step in 1..5) {
            val point = start - Offset(0f, 36f * step)
            sendPointerEvent(Move, point, timeMillis = time + step * 40, type = PointerType.Touch)
        }
        time += 400
        sendPointerEvent(Release, start - Offset(0f, 180f), timeMillis = time, type = PointerType.Touch)
        settle()
        assertTrue(node("Stop 8").boundsInRoot.height >= 48f)
        assertTrue(commands.isEmpty())
        key(Key.MoveEnd)
        assertFocused("Stop 40")
        items = items.reversed()
        settle()
        assertFocused("Stop 40")
        items = items.map { it.copy(enabled = it.key != 40) }
        settle()
        assertFocused("Stop 39")
        key(Key.Spacebar)
        assertClosed()
        assertEquals(listOf("Stop 39"), commands)
    }

    @Test
    fun secondGroupActionAnchorsAndRegainsFocusThenItsRemovalDismissesOnce() = withMenu(grouped = true) {
        assertTrue(node("Previous").config[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        key(Key.DirectionRight)
        assertFocused("More")
        val bounds = node("More").boundsInRoot
        assertEquals(bounds, anchor)
        key(Key.Enter)
        assertTrue(node("Copy").boundsInRoot.left in bounds.left..bounds.right)
        key(Key.Escape)
        assertFocused("More")
        tap("More")
        assertFocused("Copy")
        actions = listOf(previous)
        settle()
        assertNull(anchor)
        assertClosed()
        assertEquals(listOf(GlassMenuDismissReason.Escape, GlassMenuDismissReason.AnchorRemoved), dismissals)
        tap("Previous")
        assertEquals(listOf("Previous"), commands)
    }
}
