package consumer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSlider
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SliderInputTest {
    private var value by mutableStateOf(0f)
    private var enabled by mutableStateOf(true)
    private val requests = mutableListOf<Float>()
    private var finishes = 0
    private var time = 0L

    private fun withSlider(
        direction: LayoutDirection = LayoutDirection.Ltr,
        preferences: GlassPreferences = GlassPreferences(),
        accept: Boolean = true,
        scroll: ScrollState? = null,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(240, 160) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides preferences,
            ) {
                Column(if (scroll == null) Modifier else Modifier.verticalScroll(scroll)) {
                    GlassSlider(
                        value = value,
                        onValueChange = {
                            requests.add(it)
                            if (accept) value = it
                        },
                        enabled = enabled,
                        steps = 3,
                        onValueChangeFinished = { finishes++ },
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

    private fun ImageComposeScene.slider() =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsProperties.ProgressBarRangeInfo in it.config || SemanticsActions.SetProgress in it.config
        }

    private fun ImageComposeScene.pointer(
        event: PointerEventType,
        x: Float,
        y: Float = 24f,
        type: PointerType = PointerType.Touch,
    ) {
        sendPointerEvent(event, Offset(x, y), timeMillis = time + 32, type = type)
        frame()
    }

    private fun ImageComposeScene.focusSlider() {
        assertTrue(slider().config[SemanticsActions.RequestFocus].action!!.invoke())
        frame()
        assertTrue(slider().config[SemanticsProperties.Focused])
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    @Test
    fun tapNearTopOfTargetThenDragBothWaysFinishesOncePerRelease() = withSlider {
        val bounds = slider().boundsInRoot
        assertEquals(48f, bounds.height)
        pointer(Press, 120f, 2f)
        assertTrue(requests.isEmpty())
        pointer(Release, 120f, 2f)
        assertEquals(listOf(0.5f), requests)
        assertEquals(1, finishes)
        pointer(Press, 120f)
        pointer(Move, 238f)
        assertEquals(1f, value)
        pointer(Move, 2f)
        assertEquals(0f, value)
        assertEquals(bounds, slider().boundsInRoot)
        assertEquals(1, finishes)
        pointer(Release, 2f)
        assertEquals(listOf(0.5f, 1f, 0f), requests)
        assertEquals(2, finishes)
    }

    @Test
    fun continuousTapAndDragMapTheSamePointWhileTheThumbStretches() {
        ImageComposeScene(240, 80) {
            GlassSlider(value, { value = it }, onValueChangeFinished = { finishes++ })
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 160f)
            scene.pointer(Release, 160f)
            val tapped = value
            assertTrue(tapped > 0.5f && tapped < 0.75f)
            scene.pointer(Press, 160f)
            scene.pointer(Move, 48f)
            assertTrue(value < 0.5f)
            scene.pointer(Move, 160f)
            assertEquals(tapped, value, 0.0001f)
            scene.pointer(Release, 160f)
            assertEquals(tapped, value, 0.0001f)
            assertEquals(2, finishes)
        }
    }

    @Test
    fun rtlMouseDragAndArrowsFollowVisualOrderWithReducedPreferences() = withSlider(
        direction = LayoutDirection.Rtl,
        preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true),
    ) {
        pointer(Press, 224f, type = PointerType.Mouse)
        pointer(Move, 120f, type = PointerType.Mouse)
        assertEquals(0.5f, value)
        pointer(Move, 2f, type = PointerType.Mouse)
        assertEquals(1f, value)
        assertEquals(0, finishes)
        pointer(Release, 2f, type = PointerType.Mouse)
        assertEquals(1, finishes)
        focusSlider()
        key(Key.DirectionRight)
        key(Key.DirectionLeft)
        assertEquals(listOf(0.5f, 1f, 0.75f, 1f), requests)
        assertEquals(3, finishes)
    }

    @Test
    fun verticalGestureOverTheTrackScrollsTheParentWithoutEditing() {
        val scroll = ScrollState(0)
        withSlider(scroll = scroll) {
            pointer(Press, 160f, 44f)
            pointer(Move, 162f, 20f)
            pointer(Move, 163f, 4f)
            assertTrue(scroll.value > 0)
            pointer(Release, 163f, 4f)
            assertTrue(requests.isEmpty())
            assertEquals(0, finishes)
        }
    }

    @Test
    fun disablingMidDragCancelsCompletionAndBlocksFurtherInput() = withSlider {
        pointer(Press, 16f)
        pointer(Move, 120f)
        assertEquals(0.5f, value)
        enabled = false
        frame()
        pointer(Move, 238f)
        pointer(Release, 238f)
        pointer(Press, 2f)
        pointer(Release, 2f)
        val disabled = slider().config
        assertTrue(SemanticsProperties.Disabled in disabled)
        assertFalse(SemanticsActions.SetProgress in disabled)
        key(Key.MoveEnd)
        assertEquals(listOf(0.5f), requests)
        assertEquals(0, finishes)
    }

    @Test
    fun declinedChangesLeaveProgressUnderCallerControlAndExternalUpdatesCancelPress() = withSlider(accept = false) {
        repeat(2) {
            pointer(Press, 120f)
            pointer(Release, 120f)
            assertEquals(0f, slider().config[SemanticsProperties.ProgressBarRangeInfo].current)
        }
        val completed = finishes
        pointer(Press, 238f)
        value = 0.25f
        frame()
        pointer(Release, 238f)
        assertEquals(0.25f, slider().config[SemanticsProperties.ProgressBarRangeInfo].current)
        assertEquals(listOf(0.5f, 0.5f), requests)
        assertEquals(completed, finishes)
    }

    @Test
    fun repeatedRightArrowFinishesOnKeyUpAndEndpointsIgnoreNoOps() = withSlider {
        focusSlider()
        repeat(2) {
            sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyDown))
            frame()
        }
        assertEquals(listOf(0.25f, 0.5f), requests)
        assertEquals(0, finishes)
        sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyUp))
        frame()
        assertEquals(1, finishes)
        key(Key.MoveEnd)
        key(Key.DirectionRight)
        key(Key.MoveHome)
        key(Key.DirectionLeft)
        assertEquals(listOf(0.25f, 0.5f, 1f, 0f), requests)
        assertEquals(3, finishes)
    }

    @Test
    fun oneNamedAccessibleSliderSnapsSetProgressAndReportsTheFormattedValue() {
        val label = "Niveau sonore des notifications de votre calendrier"
        ImageComposeScene(240, 400, Density(1f, 1.5f)) {
            GlassSlider(
                value = value,
                onValueChange = {
                    requests.add(it)
                    value = it
                },
                valueRange = -1f..1f,
                steps = 3,
                onValueChangeFinished = { finishes++ },
                label = label,
                valueFormatter = { "$it dB" },
            )
        }.use { scene ->
            scene.frame()
            val initial = scene.slider().config
            assertEquals(listOf(label), initial[SemanticsProperties.ContentDescription])
            assertEquals(ProgressBarRangeInfo(0f, -1f..1f, 3), initial[SemanticsProperties.ProgressBarRangeInfo])
            assertTrue(initial[SemanticsActions.SetProgress].action!!.invoke(-0.4f))
            scene.frame()
            val updated = scene.slider().config
            assertEquals(-0.5f, updated[SemanticsProperties.ProgressBarRangeInfo].current)
            assertEquals("-0.5 dB", updated[SemanticsProperties.StateDescription])
            assertFalse(updated[SemanticsActions.SetProgress].action!!.invoke(-0.6f))
            assertFalse(updated[SemanticsActions.SetProgress].action!!.invoke(Float.NaN))
            assertEquals(listOf(-0.5f), requests)
            assertEquals(1, finishes)
        }
    }

    @Test
    fun grabbingTheThumbOffCenterKeepsTheOriginalPointAndReachesBothEnds() {
        value = 0.5f
        ImageComposeScene(240, 80) {
            GlassSlider(value, { value = it }, onValueChangeFinished = { finishes++ })
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 132f)
            scene.pointer(Release, 132f)
            assertEquals(0.5f, value)
            assertEquals(0, finishes)
            scene.pointer(Press, 132f)
            scene.pointer(Move, 183f)
            assertEquals(0.75f, value)
            scene.pointer(Move, 240f)
            assertEquals(1f, value)
            scene.pointer(Release, 0f)
            assertEquals(0f, value)
            assertEquals(1, finishes)
        }
    }

    @Test
    fun noTravelStillSupportsKeyboardAndAccessibility() {
        ImageComposeScene(32, 80) {
            GlassSlider(value, { value = it }, onValueChangeFinished = { finishes++ })
        }.use { scene ->
            scene.frame()
            scene.pointer(Press, 25f)
            scene.pointer(Release, 25f)
            assertEquals(0f, value)
            assertEquals(0, finishes)
            scene.focusSlider()
            scene.key(Key.PageUp)
            assertEquals(0.1f, value)
            assertTrue(scene.slider().config[SemanticsActions.SetProgress].action!!.invoke(2f))
            assertEquals(1f, value)
            assertEquals(2, finishes)
        }
    }
}
