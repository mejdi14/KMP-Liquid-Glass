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
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMenu
import com.mejdi14.liquidglass.GlassMenuCheck
import com.mejdi14.liquidglass.GlassMenuDismissReason
import com.mejdi14.liquidglass.GlassMenuEntry
import com.mejdi14.liquidglass.GlassMenuGroup
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.GlassMenuRadio
import com.mejdi14.liquidglass.GlassMenuShortcut
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSubmenu
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class MenuInputTest {
    private var expanded by mutableStateOf(false)
    private var showExport by mutableStateOf(true)
    private var enableMail by mutableStateOf(true)
    private var grid by mutableStateOf(false)
    private var dark by mutableStateOf(false)
    private val dismissals = mutableListOf<GlassMenuDismissReason>()
    private val actions = mutableListOf<String>()
    private var time = 0L

    private fun entries() = buildList<GlassMenuEntry<String>> {
        if (showExport) {
            val image = GlassSubmenu("image", "Image", listOf(
                GlassMenuItem("preview", "Preview") { actions.add("Preview") },
                GlassMenuItem("save", "Save", trailing = { GlassMenuShortcut("⌘S") }) {
                    assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
                    actions.add("Save")
                },
            ))
            add(GlassSubmenu("export", "Export", listOf(image)))
        }
        add(GlassSubmenu("share", "Share", listOf(
            GlassMenuItem("mail", "Mail", enabled = enableMail) { actions.add("Mail") },
        )))
        add(GlassSubmenu("view", "View", listOf(
            GlassMenuCheck("grid", "Grid", grid) {
                actions.add("Grid $it")
                grid = it
            },
            GlassMenuCheck("snap", "Snap", false, enabled = false) { actions.add("Snap") },
            GlassMenuGroup("theme", "Theme", listOf(
                GlassMenuRadio("light", "Light", !dark) {
                    actions.add("Light")
                    dark = false
                },
                GlassMenuRadio("dark", "Dark", dark) {
                    actions.add("Dark")
                    dark = true
                },
            )),
        )))
    }

    private fun withMenu(
        direction: LayoutDirection = LayoutDirection.Ltr,
        alignment: Alignment = Alignment.TopStart,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(832, 440) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassOverlayHost {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = alignment) {
                        GlassMenu(
                            expanded, {
                                dismissals.add(it)
                                expanded = false
                            }, entries(),
                        ) {
                            GlassButton({ expanded = true }) { BasicText("More") }
                        }
                    }
                }
            }
        }.use { scene ->
            scene.settle()
            scene.test()
        }
    }

    private fun ImageComposeScene.settle(frames: Int = 5) {
        repeat(frames) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private val SemanticsNode.label get() = config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text
    private fun ImageComposeScene.node(label: String) = nodes().single { it.label == label }
    private fun ImageComposeScene.absent(label: String) = assertTrue(nodes().none { it.label == label }, label)

    private fun ImageComposeScene.assertFocused(label: String) {
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.key(key: Key, code: Int = 0, meta: Boolean = false) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, code, isMetaPressed = meta))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, code, isMetaPressed = meta))
        settle()
    }

    private fun ImageComposeScene.tap(label: String) {
        val center = node(label).boundsInRoot.center
        sendPointerEvent(Press, center, timeMillis = time, type = PointerType.Touch)
        sendPointerEvent(Release, center, timeMillis = time + 8, type = PointerType.Touch)
        settle()
    }

    private fun ImageComposeScene.hover(point: Offset, frames: Int = 14) {
        sendPointerEvent(Move, point, timeMillis = time, type = PointerType.Mouse)
        settle(frames)
    }

    @Test
    fun consecutiveEscapesReturnFocusOneLevelAtATime() = withMenu {
        assertTrue(node("More").config[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        key(Key.Enter)
        assertFocused("Export")
        key(Key.DirectionRight)
        assertFocused("Image")
        key(Key.Enter)
        assertFocused("Preview")
        key(Key.Escape)
        absent("Preview")
        assertFocused("Image")
        key(Key.Escape)
        absent("Image")
        assertFocused("Export")
        assertTrue(dismissals.isEmpty())
        key(Key.Escape)
        absent("Export")
        assertFocused("More")
        assertEquals(listOf(GlassMenuDismissReason.Escape), dismissals)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun rtlLeftOpensAndRightRestoresEachParent() = withMenu(LayoutDirection.Rtl) {
        tap("More")
        key(Key.DirectionLeft)
        assertFocused("Image")
        key(Key.DirectionLeft)
        assertFocused("Preview")
        assertTrue(node("Image").boundsInRoot.right < node("Export").boundsInRoot.left)
        assertTrue(node("Preview").boundsInRoot.right < node("Image").boundsInRoot.left)
        key(Key.DirectionRight)
        absent("Preview")
        assertFocused("Image")
        key(Key.DirectionRight)
        absent("Image")
        assertFocused("Export")
        assertTrue(dismissals.isEmpty())
        assertTrue(actions.isEmpty())
    }

    @Test
    fun shortcutIsOnlyAHintAndTypeAheadThenEnterRunsTheLeafOnce() = withMenu {
        tap("More")
        key(Key.DirectionRight)
        key(Key.DirectionRight)
        key(Key.S, 's'.code, meta = true)
        assertFocused("Preview")
        assertTrue(actions.isEmpty())
        assertEquals(Role.Button, node("Save").config[SemanticsProperties.Role])
        key(Key.S, 's'.code)
        assertFocused("Save")
        key(Key.Enter)
        assertFocused("More")
        assertEquals(listOf("Save"), actions)
        assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
    }

    @Test
    fun touchOpensFlippedPanelsAndRepeatedAccessibilityActionDispatchesOnce() = withMenu(
        alignment = Alignment.BottomEnd,
    ) {
        tap("More")
        tap("Export")
        tap("Image")
        val root = node("Export").boundsInRoot
        val child = node("Image").boundsInRoot
        val leaf = node("Save").boundsInRoot
        assertTrue(root.bottom < node("More").boundsInRoot.top)
        assertTrue(child.right < root.left)
        // There is room for the second child on the same side, clear of the root.
        assertTrue(leaf.right < child.left)
        for (row in listOf(root, child, leaf)) {
            assertTrue(row.left >= 8f && row.right <= 824f && row.top >= 8f && row.bottom <= 432f)
            assertTrue(row.height >= 48f)
        }
        val click = node("Save").config[SemanticsActions.OnClick].action!!
        repeat(2) { val _ = click() }
        settle()
        absent("Export")
        assertEquals(listOf("Save"), actions)
        assertEquals(listOf(GlassMenuDismissReason.Command), dismissals)
    }

    @Test
    fun checkAndRadioExposeControlledValuesAndSkipDisabledRowsAndHeaders() = withMenu {
        tap("More")
        key(Key.MoveEnd)
        assertFocused("View")
        key(Key.DirectionRight)
        assertFocused("Grid")
        assertEquals(Role.Checkbox, node("Grid").config[SemanticsProperties.Role])
        assertEquals(ToggleableState.Off, node("Grid").config[SemanticsProperties.ToggleableState])
        key(Key.Spacebar)
        assertEquals(ToggleableState.On, node("Grid").config[SemanticsProperties.ToggleableState])
        assertTrue(SemanticsProperties.Disabled in node("Snap").config)
        tap("Snap")
        val _ = node("Snap").config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        settle()
        key(Key.DirectionDown)
        assertFocused("Light")
        for (item in listOf("Light", "Dark")) {
            assertEquals(Role.RadioButton, node(item).config[SemanticsProperties.Role])
        }
        assertTrue(node("Light").config[SemanticsProperties.Selected])
        key(Key.DirectionDown)
        assertFocused("Dark")
        assertEquals(false, node("Dark").config[SemanticsProperties.Selected])
        key(Key.Enter)
        assertEquals(false, node("Light").config[SemanticsProperties.Selected])
        assertTrue(node("Dark").config[SemanticsProperties.Selected])
        tap("Dark")
        grid = false
        dark = false
        settle()
        assertEquals(ToggleableState.Off, node("Grid").config[SemanticsProperties.ToggleableState])
        assertTrue(node("Light").config[SemanticsProperties.Selected])
        assertEquals(listOf("Grid true", "Dark"), actions)
        assertTrue(dismissals.isEmpty())
    }

    @Test
    fun crossingTheGapKeepsTheChildOpenAndRapidHoverEndsOnTheLastBranch() = withMenu {
        tap("More")
        val export = node("Export").boundsInRoot
        hover(export.center)
        val image = node("Image").boundsInRoot
        assertTrue(export.right < image.left)
        hover(Offset((export.right + image.left) / 2, export.center.y), frames = 3)
        assertEquals(image, node("Image").boundsInRoot)
        hover(image.center)
        assertTrue(node("Preview").boundsInRoot.height >= 48f)
        val share = node("Share").boundsInRoot.center
        hover(share, frames = 1)
        hover(export.center, frames = 1)
        hover(share)
        absent("Image")
        absent("Preview")
        assertTrue(node("Mail").boundsInRoot.height >= 48f)
        assertTrue(dismissals.isEmpty())
        assertTrue(actions.isEmpty())
    }

    @Test
    fun removingTheParentDuringTouchCancelsTheLeafAndRestoresRootNavigation() = withMenu {
        tap("More")
        tap("Export")
        tap("Image")
        val save = node("Save").boundsInRoot.center
        sendPointerEvent(Press, save, timeMillis = time, type = PointerType.Touch)
        showExport = false
        settle()
        sendPointerEvent(Release, save, timeMillis = time, type = PointerType.Touch)
        settle()
        absent("Export")
        absent("Image")
        absent("Save")
        assertFocused("Share")
        key(Key.DirectionRight)
        assertFocused("Mail")
        assertTrue(actions.isEmpty())
        assertTrue(dismissals.isEmpty())
    }

    @Test
    fun disablingTheLastChildStillAllowsNavigationBackToItsParent() = withMenu {
        tap("More")
        tap("Share")
        assertFocused("Mail")
        enableMail = false
        settle()
        key(Key.Enter)
        assertTrue(actions.isEmpty())
        key(Key.Escape)
        absent("Mail")
        assertFocused("Share")
        key(Key.Tab)
        assertFocused("More")
        assertEquals(listOf(GlassMenuDismissReason.Tab), dismissals)
    }

    @Test
    fun holdingEnterOnASubmenuCannotAlsoRunItsFirstCommand() = withMenu {
        tap("More")
        key(Key.DirectionDown)
        repeat(3) {
            sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            settle()
        }
        sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
        assertTrue(actions.isEmpty())
        assertFocused("Mail")
        key(Key.Enter)
        assertEquals(listOf("Mail"), actions)
    }
}
