package consumer

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabBar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class TabBarInputTest {
    private val home = GlassTab(10, "Home")
    private val locked = GlassTab(20, "Locked", enabled = false)
    private val saved = GlassTab(30, "Saved")
    private val profile = GlassTab(40, "Profile")
    private var tabs by mutableStateOf(listOf(home, locked, saved, profile))
    private var selected by mutableStateOf(home.key)
    private val requests = mutableListOf<Int>()
    private var time = 0L

    private fun withBar(
        direction: LayoutDirection = LayoutDirection.Ltr,
        accept: Boolean = true,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(560, 180) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText("Before", Modifier.focusable())
                    GlassTabBar(tabs, selected, {
                        requests.add(it)
                        if (accept) selected = it
                    }) { _, _ -> BasicText("★") }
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

    private fun ImageComposeScene.center(tab: GlassTab<Int>) = node(tab.label).boundsInRoot.center

    private fun ImageComposeScene.pointer(event: PointerEventType, at: Offset, type: PointerType = PointerType.Touch) {
        sendPointerEvent(event, at, timeMillis = time + 32, type = type)
        frame()
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    private fun ImageComposeScene.enterBar() {
        assertTrue(node("Before").config[SemanticsActions.RequestFocus].action!!.invoke())
        frame()
        key(Key.Tab)
    }

    private fun ImageComposeScene.assertRoute(tab: GlassTab<Int>, focused: Boolean = false) {
        assertEquals(tab.key, selected)
        for (item in tabs) {
            val config = node(item.label).config
            assertEquals(item == tab, config[SemanticsProperties.Selected], item.label)
        }
        if (focused) assertTrue(node(tab.label).config[SemanticsProperties.Focused], tab.label)
    }

    @Test
    fun labelsAndActionsAreExposedOnceAndTheOwnerCanDecline() = withBar(accept = false) {
        assertEquals(tabs.size, nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab })
        assertEquals(tabs.size + 2, nodes().count { SemanticsProperties.Text in it.config })
        for (tab in tabs) {
            val config = node(tab.label).config
            assertEquals(Role.Tab, config[SemanticsProperties.Role])
            assertEquals(!tab.enabled, SemanticsProperties.Disabled in config)
            if (tab.enabled) assertTrue(SemanticsActions.OnClick in config)
        }
        val _ = node(locked.label).config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        assertTrue(node(saved.label).config[SemanticsActions.OnClick].action!!.invoke())
        frame()
        assertRoute(home)
        enterBar()
        key(Key.DirectionRight)
        assertRoute(home, focused = true)
        assertEquals(listOf(saved.key, saved.key), requests)
    }

    @Test
    fun previewAcrossDisabledDestinationCommitsOnceOnReleaseThenMouseTapNavigates() = withBar {
        pointer(Press, center(home))
        pointer(Move, center(locked))
        pointer(Move, center(saved))
        assertRoute(home)
        assertTrue(requests.isEmpty())
        pointer(Release, center(saved))
        assertRoute(saved)
        assertEquals(listOf(saved.key), requests)
        repeat(2) {
            pointer(Press, center(profile), PointerType.Mouse)
            pointer(Release, center(profile), PointerType.Mouse)
        }
        assertRoute(profile)
        assertEquals(listOf(saved.key, profile.key), requests)
    }

    @Test
    fun disabledTapAndDragsStartingOrEndingOnDisabledDestinationStaySilent() = withBar {
        pointer(Press, center(locked))
        pointer(Release, center(locked))
        for ((from, to) in listOf(home to locked, locked to saved)) {
            pointer(Press, center(from))
            pointer(Move, center(to))
            pointer(Release, center(to))
        }
        assertTrue(requests.isEmpty())
        assertRoute(home)
    }

    @Test
    fun overshootingEitherEndCancelsEvenWhenTheNearestDestinationIsEnabled() {
        selected = saved.key
        withBar {
            val start = center(saved)
            for (edge in listOf(home, profile)) {
                val outside = center(edge) + Offset(if (edge == home) -80f else 80f, 0f)
                pointer(Press, start)
                pointer(Move, center(edge))
                pointer(Move, outside)
                pointer(Release, outside)
                assertRoute(saved)
                assertTrue(requests.isEmpty())
            }
        }
    }

    @Test
    fun externalNavigationInvalidatesBothTapAndDragBeforeRelease() = withBar {
        val target = center(saved)
        pointer(Press, target)
        selected = profile.key
        frame()
        pointer(Release, target)
        assertRoute(profile)
        pointer(Press, center(profile))
        pointer(Move, target)
        selected = home.key
        frame()
        pointer(Release, target)
        assertRoute(home)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun removingAndRestoringDestinationsCancelsTheActiveDrag() = withBar {
        val original = tabs
        val target = center(saved)
        pointer(Press, center(home))
        pointer(Move, target)
        tabs = emptyList()
        frame()
        tabs = original
        frame()
        pointer(Release, target)
        assertTrue(requests.isEmpty())
        assertRoute(home)
    }

    @Test
    fun disablingTheOriginAndVerticalScrollingCancelPendingNavigation() = withBar {
        val start = center(saved)
        pointer(Press, start)
        tabs = tabs.map { if (it == saved) it.copy(enabled = false) else it }
        frame()
        pointer(Release, center(profile))
        pointer(Press, center(home))
        pointer(Move, center(home) + Offset(0f, 50f))
        pointer(Release, center(profile))
        assertTrue(requests.isEmpty())
        assertRoute(home)
    }

    @Test
    fun missingRouteLetsSpaceAndEnterRequestTheFirstEnabledDestinationOnceEach() {
        selected = -1
        withBar(accept = false) {
            enterBar()
            key(Key.Spacebar)
            key(Key.Enter)
            assertEquals(listOf(home.key, home.key), requests)
            assertTrue(tabs.none { node(it.label).config[SemanticsProperties.Selected] })
        }
    }

    @Test
    fun arrowsWrapSkipDisabledAndKeepOneTabStop() = withBar {
        enterBar()
        assertRoute(home, focused = true)
        for (target in listOf(saved, profile, home)) {
            key(Key.DirectionRight)
            assertRoute(target, focused = true)
        }
        key(Key.DirectionLeft)
        assertRoute(profile, focused = true)
        key(Key.Tab)
        assertTrue(node("After").config[SemanticsProperties.Focused])
        assertEquals(listOf(saved.key, profile.key, home.key, profile.key), requests)
    }

    @Test
    fun homeAndEndSkipDisabledEndpoints() {
        tabs = listOf(locked, home, saved, profile, GlassTab(50, "More", enabled = false))
        selected = saved.key
        withBar {
            enterBar()
            key(Key.MoveHome)
            assertRoute(home, focused = true)
            key(Key.MoveEnd)
            assertRoute(profile, focused = true)
            assertEquals(listOf(home.key, profile.key), requests)
        }
    }

    @Test
    fun rtlArrowsAndMouseDragFollowTheVisualOrder() = withBar(LayoutDirection.Rtl) {
        assertTrue(center(home).x > center(saved).x)
        enterBar()
        key(Key.DirectionLeft)
        assertRoute(saved, focused = true)
        key(Key.DirectionRight)
        assertRoute(home, focused = true)
        pointer(Press, center(home), PointerType.Mouse)
        pointer(Move, center(profile), PointerType.Mouse)
        pointer(Release, center(profile), PointerType.Mouse)
        assertRoute(profile)
        assertEquals(listOf(saved.key, home.key, profile.key), requests)
    }
}
