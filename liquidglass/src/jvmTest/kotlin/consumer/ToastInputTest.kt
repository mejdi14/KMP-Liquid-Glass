package consumer

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassToast
import com.mejdi14.liquidglass.GlassToastAction
import com.mejdi14.liquidglass.GlassToastState
import com.mejdi14.liquidglass.LocalGlassPreferences
import com.mejdi14.liquidglass.LocalToastClock
import com.mejdi14.liquidglass.ToastClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ToastInputTest {
    private val state = GlassToastState(capacity = 5)
    private var mounted by mutableStateOf(true)
    private var still by mutableStateOf(true)
    private var manager: AccessibilityManager? = null
    private var time = 0L
    private val clock = object : ToastClock {
        var sleepers = 0

        override fun nowMillis() = time

        override suspend fun sleep(millis: Long) {
            val start = time
            sleepers++
            try {
                while (time - start < millis) withFrameMillis { }
            } finally {
                sleepers--
            }
        }
    }

    private fun withToast(test: ImageComposeScene.() -> Unit) {
        ImageComposeScene(480, 560) {
            CompositionLocalProvider(
                LocalToastClock provides clock,
                LocalAccessibilityManager provides manager,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = still, forceFallback = true),
            ) {
                Column {
                    BasicText("Document", Modifier.focusable())
                    if (mounted) GlassToast(state, Modifier.width(380.dp))
                }
            }
        }.use { scene ->
            scene.advance()
            scene.test()
        }
    }

    // Include two frames for effects and semantics to settle after each time jump.
    private fun ImageComposeScene.advance(millis: Long = 48) {
        time += millis - 48
        repeat(3) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).filter { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }

    private fun ImageComposeScene.node(label: String) = nodes(label).single()

    private fun ImageComposeScene.focus(label: String) {
        assertTrue(node(label).config[SemanticsActions.RequestFocus].action!!.invoke())
        advance()
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        advance()
    }

    private fun ImageComposeScene.touch(event: PointerEventType, point: Offset) {
        sendPointerEvent(event, point, timeMillis = time, type = PointerType.Touch)
        advance()
    }

    private fun ImageComposeScene.tap(label: String) {
        val point = node(label).boundsInRoot.center
        touch(Press, point)
        touch(Release, point)
    }

    @Test
    fun accessibilityCanExtendOrDisableExpiryForFocusableControls() {
        manager = object : AccessibilityManager {
            override fun calculateRecommendedTimeoutMillis(
                originalTimeoutMillis: Long,
                containsIcons: Boolean,
                containsText: Boolean,
                containsControls: Boolean,
            ): Long {
                assertTrue(containsText && containsIcons && containsControls)
                return if (originalTimeoutMillis == 500L) 3_000L else Long.MAX_VALUE
            }
        }
        withToast {
            state.show("Saved", 500L)
            advance()
            advance(2_000)
            assertEquals(1, state.size)
            advance(1_200)
            assertEquals(0, state.size)
            state.show("Deleted", 1_000L, action = GlassToastAction("Undo") {})
            advance()
            advance(60_000)
            assertEquals(0, clock.sleepers)
            tap("Undo")
            assertEquals(0, state.size)
        }
    }

    @Test
    fun onlyMessageTextIsLiveAndCoveringItDoesNotAnnounceItAgain() = withToast {
        fun live() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            .filter { it.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite }
        val id = state.show("Checking ticket", pending = true)
        advance()
        val message = node("Checking ticket").id
        assertEquals(message, live().single().id)
        state.update(id, "Accepted", action = GlassToastAction("View") {})
        advance()
        assertEquals(message, node("Accepted").id)
        assertEquals(message, live().single().id)
        val newer = state.show("Board now")
        advance()
        assertEquals(node("Board now").id, live().single().id)
        focus("Show all")
        key(Key.Spacebar)
        assertTrue(node("Show less").config[SemanticsProperties.Focused])
        assertEquals(1, nodes("Accepted").size)
        assertEquals(node("Board now").id, live().single().id)
        key(Key.Enter)
        assertTrue(node("Show all").config[SemanticsProperties.Focused])
        assertTrue(state.dismiss(newer))
        advance()
        assertEquals(1, nodes("Accepted").size)
        assertTrue(live().isEmpty())
        state.update(id, "Gate changed")
        advance()
        assertEquals(node("Gate changed").id, live().single().id)
    }

    @Test
    fun interruptedSwipeReturnsAndAcceptedSwipeFinishesWhenMotionIsDisabled() = withToast {
        still = false
        state.show("Ticket", Long.MAX_VALUE)
        advance()
        advance(600)
        val start = node("Ticket").boundsInRoot.center
        touch(Press, start)
        touch(Move, start + Offset(70f, 0f))
        val dragged = node("Ticket").boundsInRoot.center
        assertTrue(dragged.x > start.x + 30f)
        touch(Release, start + Offset(70f, 0f))
        advance(1_000)
        assertEquals(start, node("Ticket").boundsInRoot.center)
        touch(Press, start)
        touch(Move, start - Offset(200f, 0f))
        touch(Release, start - Offset(200f, 0f))
        assertEquals(1, state.size)
        still = true
        advance()
        assertEquals(0, state.size)
    }

    @Test
    fun tappingThePileAndSwipingAMiddleRowLeavesANonAnimatingPair() = withToast {
        still = false
        state.show("First", Long.MAX_VALUE)
        state.show("Middle", Long.MAX_VALUE, action = GlassToastAction("Undo") { error("Swiped") })
        state.show("Newest", Long.MAX_VALUE)
        advance()
        advance(600)
        tap("Newest")
        advance(800)
        assertEquals(3, nodes("Dismiss").size)
        val start = node("Middle").boundsInRoot.center
        touch(Press, start)
        touch(Move, start + Offset(190f, 0f))
        touch(Release, start + Offset(190f, 0f))
        repeat(24) { advance() }
        assertEquals(2, state.size)
        assertTrue(nodes("Middle").isEmpty())
        assertTrue(nodes("Undo").isEmpty())
        assertTrue(node("First").boundsInRoot.top > node("Newest").boundsInRoot.bottom)
        assertFalse(hasInvalidations())
    }

    @Test
    fun pendingUpdateStartsItsOwnTimeoutAndExpiredActionsStayInert() = withToast {
        var clicks = 0
        val id = state.show("Uploading", durationMillis = 500, pending = true)
        advance()
        advance(10_000)
        assertEquals(1, nodes("Uploading").size)
        assertTrue(state.update(id, "Uploaded", durationMillis = 1_000, action = GlassToastAction("Undo") { clicks++ }))
        advance()
        assertTrue(nodes("Uploading").isEmpty())
        val staleClick = node("Undo").config[SemanticsActions.OnClick].action!!
        advance(800)
        assertEquals(1, nodes("Uploaded").size)
        advance(300)
        assertEquals(0, state.size)
        assertTrue(nodes("Undo").isEmpty())
        assertFalse(staleClick())
        assertEquals(0, clicks)
        assertFalse(state.dismiss(id))
    }

    @Test
    fun removingTheHostCancelsItsTimerAndKeepsCallerState() = withToast {
        state.show("Saved", durationMillis = 1_000)
        advance()
        assertEquals(1, clock.sleepers)
        mounted = false
        advance()
        assertEquals(0, clock.sleepers)
        advance(5_000)
        assertEquals(1, state.size)
        mounted = true
        advance()
        assertEquals(1, nodes("Saved").size)
        assertEquals(1, clock.sleepers)
        advance(1_100)
        assertEquals(0, state.size)
        assertEquals(0, clock.sleepers)
    }

    @Test
    fun hiddenRowsWaitForTheNewestToLeaveBeforeCountingDown() = withToast {
        state.show("Copied", durationMillis = 1_000)
        state.show("Sending", pending = true)
        advance()
        advance(5_000)
        assertEquals(2, state.size)
        assertTrue(nodes("Copied").isEmpty())
        tap("Dismiss")
        assertEquals(1, nodes("Copied").size)
        advance(1_100)
        assertEquals(0, state.size)
    }

    @Test
    fun simultaneousArrivalsExpandCollapseAndClearFromVisibleControls() = withToast {
        val messages = listOf("Draft", "Comment", "Mention")
        messages.forEach { state.show(it) }
        advance()
        assertEquals(1, nodes("Mention").size)
        assertEquals(1, nodes("Dismiss").size)
        tap("Show all")
        for (message in messages) assertEquals(1, nodes(message).size, message)
        assertEquals(3, nodes("Dismiss").size)
        tap("Show less")
        assertEquals(1, nodes("Dismiss").size)
        assertTrue(nodes("Draft").isEmpty())
        tap("Show all")
        tap("Clear")
        assertEquals(0, state.size)
        assertTrue(nodes("Dismiss").isEmpty())
    }

    @Test
    fun arrivalAndUpdateLeaveFocusAloneAndEscapeOnlyDismissesFromInside() = withToast {
        var clicks = 0
        focus("Document")
        val id = state.show("Saving", pending = true)
        advance()
        assertTrue(node("Document").config[SemanticsProperties.Focused])
        assertTrue(state.update(id, "Saved", action = GlassToastAction("Undo") { clicks++ }))
        advance()
        assertTrue(node("Document").config[SemanticsProperties.Focused])
        key(Key.Escape)
        assertEquals(1, state.size)
        focus("Undo")
        key(Key.Enter)
        assertEquals(1, clicks)
        assertEquals(0, state.size)
        state.show("Archived", action = GlassToastAction("Undo") { clicks++ })
        advance()
        focus("Undo")
        key(Key.Escape)
        assertEquals(0, state.size)
        assertEquals(1, clicks)
    }

    @Test
    fun focusHoverAndTouchEachPauseAndResumeTheRemainingTime() = withToast {
        for (input in listOf("focus", "hover", "touch")) {
            state.show("Saved", durationMillis = 2_000)
            advance()
            advance(900)
            val point = node("Saved").boundsInRoot.center
            when (input) {
                "focus" -> focus("Dismiss")
                "hover" -> sendPointerEvent(Move, point, timeMillis = time)
                "touch" -> touch(Press, point)
            }
            advance()
            advance(4_000)
            assertEquals(1, state.size, "$input must pause expiry")
            when (input) {
                "focus" -> focus("Document")
                "hover" -> sendPointerEvent(Move, Offset(460f, 520f), timeMillis = time)
                "touch" -> touch(Release, point)
            }
            advance()
            advance(500)
            assertEquals(1, state.size, "$input must retain the remaining time")
            advance(750)
            assertEquals(0, state.size, "$input must not restart the entire timeout")
        }
    }

    @Test
    fun reversingOrUpdatingMidSwipeCancelsButAFullSwipeRemovesOnlyThatEntry() = withToast {
        state.show("First")
        val id = state.show("Second", pending = true)
        advance()
        val initial = node("Second").boundsInRoot
        val start = initial.centerLeft + Offset(8f, 0f)
        val end = start + Offset(260f, 0f)
        touch(Press, start)
        touch(Move, end)
        touch(Move, start)
        touch(Release, start)
        assertEquals(2, state.size)
        assertEquals(initial, node("Second").boundsInRoot)
        touch(Press, start)
        touch(Move, end)
        assertTrue(state.update(id, "Updated"))
        advance()
        touch(Release, end)
        assertEquals(2, state.size)
        val updated = node("Updated").boundsInRoot.centerLeft + Offset(8f, 0f)
        touch(Press, updated)
        touch(Move, updated + Offset(40f, 0f))
        touch(Move, updated + Offset(260f, 0f))
        touch(Release, updated + Offset(260f, 0f))
        assertEquals(1, state.size)
        assertEquals(1, nodes("First").size)
        assertFalse(state.dismiss(id))
    }
}
