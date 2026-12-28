package consumer

import androidx.compose.foundation.focusable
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
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabs
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class TabsInputTest {
    private val home = GlassTab(10, "Home")
    private val locked = GlassTab(20, "Locked", enabled = false)
    private val saved = GlassTab(30, "Saved places")
    private val profile = GlassTab(40, "You")
    private var options by mutableStateOf(listOf(home, locked, saved, profile))
    private var selected by mutableStateOf<Int?>(home.key)
    private val requests = mutableListOf<Int>()
    private var time = 0L

    private fun scene(
        direction: LayoutDirection = LayoutDirection.Ltr,
        accept: Boolean = true,
    ) = ImageComposeScene(560, 180) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column {
                BasicText("Before", Modifier.focusable())
                GlassTabs(options, selected, {
                    requests.add(it)
                    if (accept) selected = it
                })
                BasicText("After", Modifier.focusable())
            }
        }
    }

    private fun ImageComposeScene.frame(elapsed: Long = 16) {
        time += elapsed
        render(time * 1_000_000L).close()
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.node(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.assertTabs(expected: GlassTab<Int>?) {
        assertEquals(options.size, nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab })
        for (tab in options) {
            val config = node(tab.label).config
            assertEquals(Role.Tab, config[SemanticsProperties.Role])
            assertEquals(tab == expected, config[SemanticsProperties.Selected], tab.label)
            assertEquals(!tab.enabled, SemanticsProperties.Disabled in config, tab.label)
            if (tab.enabled) assertTrue(SemanticsActions.OnClick in config)
        }
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    private fun ImageComposeScene.enterTabs() {
        assertTrue(node("Before").config[SemanticsActions.RequestFocus].action!!.invoke())
        frame()
        key(Key.Tab)
    }

    private fun ImageComposeScene.pointer(event: PointerEventType, at: Offset, type: PointerType = PointerType.Touch) {
        sendPointerEvent(event, at, timeMillis = time + 32, type = type)
        frame(32)
    }

    private fun ImageComposeScene.tap(tab: GlassTab<Int>, type: PointerType = PointerType.Touch) {
        val center = node(tab.label).boundsInRoot.center
        pointer(Press, center, type)
        pointer(Release, center, type)
    }

    @Test
    fun rejectedRequestsNeverMoveSelectionAndDisabledOrCurrentTabsStaySilent() {
        scene(accept = false).use { scene ->
            scene.frame()
            scene.assertTabs(home)
            scene.tap(home)
            scene.tap(locked, PointerType.Mouse)
            val _ = scene.node(locked.label).config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
            scene.frame()
            assertTrue(requests.isEmpty())
            scene.tap(saved)
            scene.frame(600)
            scene.assertTabs(home)
            scene.tap(saved, PointerType.Mouse)
            assertEquals(listOf(saved.key, saved.key), requests)
            selected = saved.key
            scene.frame()
            scene.assertTabs(saved)
            scene.tap(saved)
            assertEquals(listOf(saved.key, saved.key), requests)
        }
    }

    @Test
    fun arrowsSkipDisabledWrapAndMoveFocusWithSelectionBeforeTheLensSettles() {
        scene().use { scene ->
            scene.frame()
            scene.enterTabs()
            assertTrue(scene.node(home.label).config[SemanticsProperties.Focused])
            for (target in listOf(saved, profile, home)) {
                scene.key(Key.DirectionRight)
                scene.assertTabs(target)
                assertTrue(scene.node(target.label).config[SemanticsProperties.Focused])
            }
            scene.key(Key.DirectionLeft)
            scene.assertTabs(profile)
            assertEquals(listOf(saved.key, profile.key, home.key, profile.key), requests)
        }
    }

    @Test
    fun rtlArrowsFollowVisualOrderAndTabExitsAfterTheSelectedItem() {
        selected = saved.key
        scene(LayoutDirection.Rtl).use { scene ->
            scene.frame()
            assertTrue(scene.node(home.label).boundsInRoot.left > scene.node(saved.label).boundsInRoot.left)
            scene.enterTabs()
            assertTrue(scene.node(saved.label).config[SemanticsProperties.Focused])
            scene.key(Key.DirectionRight)
            scene.assertTabs(home)
            scene.key(Key.DirectionLeft)
            scene.assertTabs(saved)
            scene.key(Key.Tab)
            assertTrue(scene.node("After").config[SemanticsProperties.Focused])
            assertEquals(listOf(home.key, saved.key), requests)
        }
    }

    @Test
    fun nullSelectionEntersAtFirstEnabledAndEnterAndSpaceEachRequestOnce() {
        selected = null
        options = listOf(locked, saved, profile)
        scene(accept = false).use { scene ->
            scene.frame()
            scene.assertTabs(null)
            scene.enterTabs()
            assertTrue(scene.node(saved.label).config[SemanticsProperties.Focused])
            scene.key(Key.Enter)
            scene.key(Key.Spacebar)
            scene.assertTabs(null)
            assertEquals(listOf(saved.key, saved.key), requests)
            selected = locked.key
            scene.frame()
            scene.enterTabs()
            assertTrue(scene.node(saved.label).config[SemanticsProperties.Focused])
            assertEquals(listOf(saved.key, saved.key), requests)
        }
    }

    @Test
    fun reorderedRemovedAndRestoredKeysNeverProduceImplicitRequests() {
        scene().use { scene ->
            scene.frame()
            scene.tap(saved, PointerType.Mouse)
            scene.assertTabs(saved)
            options = listOf(saved, home, locked)
            scene.frame()
            scene.assertTabs(saved)
            assertTrue(scene.node(saved.label).boundsInRoot.left < scene.node(home.label).boundsInRoot.left)
            options = listOf(home, locked)
            scene.frame()
            scene.assertTabs(null)
            options = emptyList()
            scene.frame()
            scene.assertTabs(null)
            scene.enterTabs()
            assertTrue(scene.node("After").config[SemanticsProperties.Focused])
            options = listOf(profile, saved)
            scene.frame()
            scene.assertTabs(saved)
            assertEquals(listOf(saved.key), requests)
        }
    }

    @Test
    fun dragAcrossDisabledTabCommitsOnceOnReleaseAndDisableDuringPressCancels() {
        scene().use { scene ->
            scene.frame()
            val start = scene.node(home.label).boundsInRoot.center
            val end = scene.node(saved.label).boundsInRoot.center
            scene.pointer(Press, start)
            scene.pointer(Move, scene.node(locked.label).boundsInRoot.center)
            scene.pointer(Move, end)
            assertTrue(requests.isEmpty())
            scene.pointer(Release, end)
            scene.assertTabs(saved)
            scene.pointer(Press, start)
            options = listOf(GlassTab(home.key, home.label, enabled = false), locked, saved, profile)
            scene.frame()
            scene.pointer(Release, start)
            scene.assertTabs(saved)
            assertEquals(listOf(saved.key), requests)
        }
    }

    @Test
    fun externalSelectionCancelsAnInFlightGesture() {
        scene().use { scene ->
            scene.frame()
            val start = scene.node(home.label).boundsInRoot.center
            val end = scene.node(saved.label).boundsInRoot.center
            scene.pointer(Press, start)
            scene.pointer(Move, end)
            selected = profile.key
            scene.frame()
            scene.pointer(Release, end)
            scene.assertTabs(profile)
            scene.pointer(Press, end)
            selected = home.key
            scene.frame()
            scene.pointer(Release, end)
            scene.assertTabs(home)
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun customVisualsExposeOnlyTheNamedTabsInReducedMotionFallback() {
        ImageComposeScene(560, 120) {
            CompositionLocalProvider(
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                GlassTabs(options, selected, { selected = it }) { BasicText("★") }
            }
        }.use { scene ->
            scene.frame()
            scene.assertTabs(home)
            assertEquals(options.size, scene.nodes().count { SemanticsProperties.Text in it.config })
            assertTrue(scene.node(saved.label).config[SemanticsActions.OnClick].action!!.invoke())
            scene.frame()
            scene.assertTabs(saved)
        }
    }
}
