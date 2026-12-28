package consumer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSweep
import com.mejdi14.liquidglass.GlassSweepState
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class GlassSweepTest {
    private val state = GlassSweepState()
    private var mounted by mutableStateOf(true)
    private var preferences by mutableStateOf(GlassPreferences())
    private var page by mutableStateOf("Departures")
    private var liveTrees = 0
    private var changes = 0
    private val clicks = mutableListOf<String>()
    private var time = 0L

    private fun withSweep(test: ImageComposeScene.() -> Unit) {
        ImageComposeScene(256, 96) {
            CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                if (mounted) GlassSweep(state, Modifier.fillMaxSize()) {
                    DisposableEffect(Unit) {
                        liveTrees++
                        assertEquals(1, liveTrees, "Only one caller subtree can be mounted")
                        onDispose { liveTrees-- }
                    }
                    val label = page
                    BasicText(label, Modifier.fillMaxSize().clickable { clicks.add(label) })
                }
            }
        }.use { scene ->
            scene.advance()
            scene.test()
        }
        assertEquals(0, liveTrees)
    }

    // Leave two frames for effects and semantics after a jump in the frame clock.
    private fun ImageComposeScene.advance(millis: Long = 48) {
        time += millis - 48
        repeat(3) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.action(expected: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.OnClick in it.config || SemanticsProperties.Text in it.config
        }.also {
            assertTrue(SemanticsActions.OnClick in it.config)
            assertEquals(expected, it.config[SemanticsProperties.Text].single().text)
        }

    private fun ImageComposeScene.tap(expected: String, type: PointerType = PointerType.Touch) {
        val at = action(expected).boundsInRoot.center
        sendPointerEvent(Press, at, timeMillis = time, type = type)
        advance()
        sendPointerEvent(Release, at, timeMillis = time, type = type)
        advance()
    }

    private fun begin(destination: String = "Arrivals") = checkNotNull(state.begin {
        changes++
        page = destination
    })

    private fun ImageComposeScene.start(destination: String = "Arrivals") {
        begin(destination).succeed()
        repeat(2) { advance() }
        assertTrue(state.isRunning)
        assertTrue(state.progress > 0f)
    }

    private fun assertIdle(expectedChanges: Int) {
        assertFalse(state.isRunning)
        assertEquals(0f, state.progress)
        assertEquals(expectedChanges, changes)
    }

    @Test
    fun pendingAndFailedWorkKeepTheOriginalSceneInteractive() = withSweep {
        val request = begin()
        advance(5_000)
        assertTrue(state.isRunning)
        assertEquals(0f, state.progress)
        assertFalse(hasInvalidations())
        assertNull(state.begin { error("Re-entry") })
        tap("Departures")
        assertTrue(state.isRunning)
        request.fail()
        request.succeed()
        advance(1_200)
        assertIdle(0)
        tap("Departures", PointerType.Mouse)
        assertEquals(listOf("Departures", "Departures"), clicks)
    }

    @Test
    fun slowIncomingDataUpdatesTheOnlyLiveTreeWithoutRepeatingNavigation() = withSweep {
        start("Loading")
        assertEquals(0, changes)
        action("Departures")
        advance(352)
        assertTrue(state.progress in 0.3f..0.6f)
        assertEquals(1, changes)
        action("Loading")
        assertNull(state.begin { error("Re-entry") })
        advance(1_200)
        assertIdle(1)
        action("Loading")
        page = "Arrivals"
        advance(4_000)
        assertIdle(1)
        assertFalse(hasInvalidations())
        tap("Arrivals")
        assertEquals(listOf("Arrivals"), clicks)
    }

    @Test
    fun cancelAndRestartInTheSameFrameCannotDeliverTheOldDestination() = withSweep {
        start("Cancelled")
        state.cancel()
        start()
        advance(352)
        action("Arrivals")
        assertEquals(1, changes)
        state.cancel()
        advance(1_200)
        assertIdle(1)
        action("Arrivals")
        assertFalse(hasInvalidations())
    }

    @Test
    fun removalInvalidatesPendingAndUncommittedWorkAndNeverReplaysTheChange() = withSweep {
        val stale = begin()
        mounted = false
        advance()
        assertIdle(0)
        mounted = true
        advance()
        stale.succeed()
        assertIdle(0)
        start()
        mounted = false
        advance()
        assertIdle(0)
        mounted = true
        advance(1_200)
        action("Departures")
        start()
        advance(352)
        assertEquals(1, changes)
        mounted = false
        advance()
        assertIdle(1)
        mounted = true
        advance(1_200)
        assertIdle(1)
        tap("Arrivals")
        assertEquals(listOf("Arrivals"), clicks)
    }

    @Test
    fun inheritedFallbackAndMotionPreferencesApplySuccessBeforeAnotherFrame() = withSweep {
        val policies = listOf(
            GlassPreferences(forceFallback = true),
            GlassPreferences(reducedMotion = true),
            GlassPreferences(reducedTransparency = true),
        )
        for ((index, policy) in policies.withIndex()) {
            preferences = policy
            advance()
            val label = "Route $index"
            val request = begin(label)
            assertEquals(index, changes)
            request.succeed()
            assertIdle(index + 1)
            request.succeed()
            advance(1_200)
            assertIdle(index + 1)
            tap(label)
            assertEquals(label, clicks.last())
        }
    }

    @Test
    fun switchingPolicyOnEitherSideOfTheHandoffSettlesExactlyOnce() = withSweep {
        start()
        assertEquals(0, changes)
        preferences = GlassPreferences(reducedMotion = true)
        advance()
        assertIdle(1)
        action("Arrivals")
        preferences = GlassPreferences()
        advance()
        start("Connections")
        advance(352)
        assertTrue(state.isRunning)
        assertEquals(2, changes)
        preferences = GlassPreferences(forceFallback = true)
        advance()
        assertIdle(2)
        preferences = GlassPreferences()
        advance(1_200)
        assertIdle(2)
        action("Connections")
        assertFalse(hasInvalidations())
    }

    @Test
    fun focusedContentReceivesEnterWhileTheWaveIsStillVisible() = withSweep {
        assertTrue(action("Departures").config[SemanticsActions.RequestFocus].action!!.invoke())
        advance()
        start()
        advance(352)
        assertTrue(state.isRunning)
        assertTrue(action("Arrivals").config[SemanticsProperties.Focused])
        sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
        advance()
        assertIdle(1)
        sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
        advance()
        assertEquals(listOf("Arrivals"), clicks)
    }

    @Test
    fun resizingBeforeAndAfterHandoffReleasesTheOldBoundsAndAllowsReuse() {
        var width by mutableStateOf(240.dp)
        ImageComposeScene(256, 96) {
            GlassSweep(state, Modifier.width(width)) {
                BasicText(page, Modifier.fillMaxSize().clickable { clicks.add(page) })
            }
        }.use { scene ->
            scene.advance()
            scene.start()
            assertEquals(0, changes)
            width = 128.dp
            scene.advance()
            scene.advance()
            assertIdle(1)
            assertEquals(128f, scene.action("Arrivals").boundsInRoot.width)
            scene.start("Connections")
            scene.advance(352)
            assertEquals(2, changes)
            width = 200.dp
            scene.advance()
            scene.advance()
            assertIdle(2)
            assertEquals(200f, scene.action("Connections").boundsInRoot.width)
            scene.tap("Connections")
            assertEquals(listOf("Connections"), clicks)
        }
    }

    @Test
    fun emptySweepDoesNotBlockASiblingBeforeDuringOrAfterMotion() {
        ImageComposeScene(256, 96) {
            Box {
                BasicText("Behind", Modifier.fillMaxSize().clickable { clicks.add("Behind") })
                GlassSweep(state, Modifier.fillMaxSize()) {}
            }
        }.use { scene ->
            scene.advance()
            scene.tap("Behind")
            scene.start()
            scene.advance(352)
            scene.tap("Behind")
            scene.advance(1_200)
            scene.tap("Behind")
            assertIdle(1)
            assertEquals(3, clicks.size)
        }
    }

    @Test
    fun pointerPressEndsTheRevealWithoutSwallowingTheClick() = withSweep {
        for ((index, type) in listOf(PointerType.Touch, PointerType.Mouse).withIndex()) {
            val label = "Route $index"
            start(label)
            advance(352)
            assertTrue(state.isRunning)
            tap(label, type)
            assertIdle(index + 1)
            assertEquals(index + 1, clicks.size)
            assertEquals(label, clicks.last())
        }
    }
}
