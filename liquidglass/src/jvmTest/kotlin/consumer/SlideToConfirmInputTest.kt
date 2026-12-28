package consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassActionStatus
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSlideToConfirm
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SlideToConfirmInputTest {
    private var labels by mutableStateOf(GlassActionLabels("Slide to send", "Sending", "Sent", "Rejected"))
    private var action by mutableStateOf(GlassActionState())
    private var enabled by mutableStateOf(true)
    private val attempts = mutableListOf<GlassActionAttempt>()
    private var time = 0L

    // At density 1 the thumb center travels exactly 200 px, between x = 28 and x = 228.
    private fun withSlide(
        threshold: Float = 0.9f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        preferences: GlassPreferences = GlassPreferences(),
        scroll: ScrollState? = null,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(256, 160) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides preferences,
            ) {
                Column(if (scroll == null) Modifier else Modifier.verticalScroll(scroll)) {
                    GlassSlideToConfirm(
                        state = action,
                        labels = labels,
                        onConfirm = {
                            assertEquals(GlassActionStatus.Pending, action.status)
                            attempts.add(it)
                        },
                        modifier = Modifier.width(256.dp),
                        enabled = enabled,
                        threshold = threshold,
                    )
                    if (scroll != null) Spacer(Modifier.height(400.dp))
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

    private fun ImageComposeScene.button(label: String = labels.idle, available: Boolean = true) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsProperties.ContentDescription in it.config || SemanticsProperties.Text in it.config ||
                SemanticsActions.OnClick in it.config || SemanticsProperties.Role in it.config
        }.also {
            assertEquals(Role.Button, it.config[SemanticsProperties.Role])
            assertEquals(listOf(label), it.config[SemanticsProperties.ContentDescription])
            assertFalse(SemanticsProperties.Text in it.config)
            assertEquals(!available, SemanticsProperties.Disabled in it.config)
            assertEquals(available, SemanticsActions.OnClick in it.config)
        }

    private fun ImageComposeScene.pointer(
        event: PointerEventType,
        x: Float,
        y: Float = 28f,
        type: PointerType = PointerType.Touch,
    ) {
        sendPointerEvent(event, Offset(x, y), timeMillis = time + 32, type = type)
        frame()
    }

    private fun ImageComposeScene.fullSlide() {
        pointer(Press, 28f)
        pointer(Move, 228f)
        pointer(Release, 228f)
    }

    @Test
    fun offCenterGrabUsesTheReleaseDistanceBelowAtAndPastThreshold() = withSlide(
        threshold = 0.75f,
        preferences = GlassPreferences(reducedMotion = true),
    ) {
        // Grab 12 px right of center. The 75% threshold is 150 px from that grab.
        for (x in listOf(189f, 190f, 191f)) {
            val before = attempts.size
            pointer(Press, 40f)
            pointer(Move, x)
            assertEquals(before, attempts.size)
            pointer(Release, x)
            assertEquals(if (x < 190f) before else before + 1, attempts.size)
            action.reset()
            frame()
        }
    }

    @Test
    fun rtlMouseReachesTheEndBeforeReleaseExactlyOnceInFallback() = withSlide(
        direction = LayoutDirection.Rtl,
        preferences = GlassPreferences(reducedMotion = true, forceFallback = true),
    ) {
        pointer(Press, 228f, type = PointerType.Mouse)
        pointer(Move, 29f, type = PointerType.Mouse)
        assertTrue(attempts.isEmpty())
        pointer(Move, 28f, type = PointerType.Mouse)
        assertEquals(1, attempts.size)
        pointer(Release, 28f, type = PointerType.Mouse)
        button(labels.pending, available = false)
        assertEquals(1, attempts.size)
    }

    @Test
    fun tapsTrackDragsAndReversingAfterThresholdNeverConfirm() = withSlide {
        for (x in listOf(28f, 128f, 228f)) {
            pointer(Press, x)
            pointer(Release, x)
        }
        pointer(Press, 100f)
        pointer(Move, 250f)
        pointer(Release, 250f)
        pointer(Press, 28f)
        pointer(Move, 218f)
        pointer(Move, 100f)
        pointer(Release, 100f)
        assertTrue(attempts.isEmpty())
        button()
    }

    @Test
    fun verticalGestureOverThumbLetsParentScrollEvenWhenItEndsAtTheFarEdge() {
        val scroll = ScrollState(0)
        withSlide(scroll = scroll) {
            pointer(Press, 28f, 44f)
            pointer(Move, 30f, 20f)
            pointer(Move, 31f, 4f)
            assertTrue(scroll.value > 0)
            pointer(Move, 240f, 4f)
            pointer(Release, 240f, 4f)
            assertTrue(attempts.isEmpty())
        }
    }

    @Test
    fun disablingOrReplacingTheActionInterruptsEvenAPastThresholdDrag() = withSlide {
        val original = action
        pointer(Press, 28f)
        pointer(Move, 218f)
        enabled = false
        frame()
        button(available = false)
        pointer(Release, 218f)
        fullSlide()
        enabled = true
        frame()
        pointer(Press, 28f)
        pointer(Move, 218f)
        action = GlassActionState()
        frame()
        pointer(Move, 228f)
        pointer(Release, 228f)
        assertTrue(attempts.isEmpty())
        assertEquals(GlassActionStatus.Idle, original.status)
        button()
        fullSlide()
        assertEquals(1, attempts.size)
    }

    @Test
    fun resetOrExternalWorkInvalidatesAnUnfinishedGesture() = withSlide {
        pointer(Press, 28f)
        pointer(Move, 218f)
        action.reset()
        pointer(Release, 218f)
        pointer(Press, 28f)
        pointer(Move, 218f)
        val external = checkNotNull(action.begin())
        frame()
        pointer(Release, 228f)
        external.succeed()
        frame()
        button(labels.succeeded, available = false)
        assertTrue(attempts.isEmpty())
    }

    @Test
    fun oneLocalizedActionRejectsDuplicateInputAndRequiresResetAfterEitherResult() = withSlide {
        assertTrue(button().boundsInRoot.height >= 56f)
        labels = labels.copy(idle = "Glisser pour confirmer l’envoi de votre réservation")
        frame()
        assertTrue(attempts.isEmpty())
        val confirm = button().config[SemanticsActions.OnClick].action!!
        assertTrue(confirm())
        assertFalse(confirm())
        frame()
        button(labels.pending, available = false)
        fullSlide()
        attempts.single().fail()
        frame()
        button(labels.failed, available = false)
        fullSlide()
        assertEquals(1, attempts.size)
        action.reset()
        frame()
        button()
        fullSlide()
        assertEquals(2, attempts.size)
        attempts.last().succeed()
        frame()
        button(labels.succeeded, available = false)
        fullSlide()
        assertEquals(2, attempts.size)
        action.reset()
        frame()
        button()
    }

    @Test
    fun enterAndSpaceRequireMatchingKeyDownAndIgnoreRepeats() = withSlide {
        for (key in listOf(Key.Enter, Key.Spacebar)) {
            assertTrue(button().config[SemanticsActions.RequestFocus].action!!.invoke())
            frame()
            assertTrue(button().config[SemanticsProperties.Focused])
            val before = attempts.size
            sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            sendKeyEvent(KeyEvent(Key.Escape, KeyEventType.KeyDown))
            sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            repeat(2) { sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)) }
            assertEquals(before, attempts.size)
            sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            assertEquals(before + 1, attempts.size)
            frame()
            button(labels.pending, available = false)
            action.reset()
            frame()
        }
    }
}
