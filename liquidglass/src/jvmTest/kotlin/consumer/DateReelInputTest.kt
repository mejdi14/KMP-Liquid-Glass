package consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassDate
import com.mejdi14.liquidglass.GlassDateOrder
import com.mejdi14.liquidglass.GlassDateReel
import com.mejdi14.liquidglass.GlassHourCycle
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassReelField
import com.mejdi14.liquidglass.GlassReelValue
import com.mejdi14.liquidglass.GlassTime
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class DateReelInputTest {
    private fun date(year: Int, month: Int, day: Int) = GlassReelValue(date = GlassDate(year, month, day))
    private fun time(hour: Int, minute: Int) = GlassReelValue(time = GlassTime(hour, minute))

    private var value by mutableStateOf(date(2024, 1, 31))
    private var enabled by mutableStateOf(true)
    private val requests = mutableListOf<GlassReelValue>()
    private var millis = 0L

    private fun accept(next: GlassReelValue) {
        requests.add(next)
        value = next
    }

    private fun withReel(
        reducedMotion: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
        content: @Composable () -> Unit = { GlassDateReel(value, ::accept, enabled = enabled) },
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(480, 400, Density(1f, fontScale)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = reducedMotion, forceFallback = true),
                content = content,
            )
        }.use { scene ->
            scene.frame()
            scene.test()
        }
    }

    private fun ImageComposeScene.frame(deltaMillis: Long = 16) {
        millis += deltaMillis
        render(millis * 1_000_000L).close()
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.wheel(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf(label)
    }

    private fun ImageComposeScene.state(label: String) = wheel(label).config[SemanticsProperties.StateDescription]

    private fun ImageComposeScene.focus(label: String) {
        assertTrue(wheel(label).config[SemanticsActions.RequestFocus].action!!.invoke())
        frame()
        assertTrue(wheel(label).config[SemanticsProperties.Focused])
    }

    private fun ImageComposeScene.key(key: Key, codePoint: Int = 0) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, codePoint))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, codePoint))
        frame()
    }

    private fun ImageComposeScene.pointer(event: PointerEventType, at: Offset, type: PointerType = PointerType.Touch) {
        sendPointerEvent(event, at, timeMillis = millis + 16, type = type)
        frame()
    }

    @Test
    fun monthAndTypedYearEachResolveTheDayInOneRequest() = withReel {
        focus("Month")
        key(Key.DirectionUp)
        assertEquals("29", state("Day"))
        focus("Year")
        key(Key.Two, '2'.code)
        key(Key.Zero, '0'.code)
        key(Key.Two, '2'.code)
        assertEquals(listOf(date(2024, 2, 29)), requests)
        key(Key.Three, '3'.code)
        assertEquals(listOf(date(2024, 2, 29), date(2023, 2, 28)), requests)
        assertEquals("28", state("Day"))
        assertEquals("2023", state("Year"))
    }

    @Test
    fun escapeClearsPartialDigitsAndEnterConfirmsAShortEntry() = withReel {
        focus("Day")
        key(Key.Nine, '9'.code)
        key(Key.Nine, '9'.code)
        key(Key.One, '1'.code)
        key(Key.Escape)
        key(Key.Two, '2'.code)
        assertTrue(requests.isEmpty())
        key(Key.Enter)
        key(Key.Zero, '0'.code)
        key(Key.Nine, '9'.code)
        assertEquals(listOf(date(2024, 1, 2), date(2024, 1, 9)), requests)
    }

    @Test
    fun tabConfirmsLocalizedDigitsAndTraversesInReadingOrder() = withReel {
        focus("Month")
        key(Key.Two, '٢'.code)
        key(Key.Tab)
        assertTrue(wheel("Day").config[SemanticsProperties.Focused])
        assertEquals(listOf(date(2024, 2, 29)), requests)
        key(Key.Zero)
        key(Key.Three)
        key(Key.PageUp)
        key(Key.PageDown)
        assertEquals(listOf(3, 8, 3), requests.drop(1).map { it.date!!.day })
    }

    @Test
    fun fractionalWheelTicksSettleOnceUnderReducedMotion() = withReel {
        val center = wheel("Month").boundsInRoot.center
        repeat(4) {
            sendPointerEvent(
                PointerEventType.Scroll, center, scrollDelta = Offset(0f, 0.25f),
                type = PointerType.Mouse, timeMillis = millis + 16,
            )
            frame()
            assertEquals("Jan", state("Month"))
            assertTrue(requests.isEmpty())
        }
        repeat(8) { frame(32) }
        assertEquals(listOf(date(2024, 2, 29)), requests)
        assertFalse(hasInvalidations())
    }

    @Test
    fun reducingMotionDuringASnapFinishesTheTapOnce() {
        var reduced by mutableStateOf(false)
        withReel(content = {
            GlassDateReel(value, ::accept, preferences = GlassPreferences(reducedMotion = reduced))
        }) {
            val next = wheel("Month").boundsInRoot.center + Offset(0f, 48f)
            pointer(Press, next)
            pointer(Release, next)
            frame(32)
            assertTrue(requests.isEmpty())
            reduced = true
            frame()
            assertEquals(listOf(date(2024, 2, 29)), requests)
            repeat(8) { frame(100) }
            assertEquals(1, requests.size)
            assertFalse(hasInvalidations())
        }
    }

    @Test
    fun typingMinutesAcrossMidnightUpdatesBothPartsWithoutIntermediateCallbacks() {
        value = GlassReelValue(GlassDate(2024, 12, 31), GlassTime(23, 55))
        withReel(content = { GlassDateReel(value, ::accept, minuteStep = 5) }) {
            focus("Minute")
            key(Key.Five, '5'.code)
            key(Key.Eight, '8'.code)
            assertEquals(listOf(GlassReelValue(GlassDate(2025, 1, 1), GlassTime(0, 0))), requests)
            assertEquals("00", state("Minute"))
            assertEquals("Jan", state("Month"))
        }
    }

    @Test
    fun boundedYearsIgnoreArrowsPastTheEnds() = withReel(content = {
        GlassDateReel(value, ::accept, min = date(2022, 1, 1), max = date(2026, 12, 31))
    }) {
        focus("Year")
        key(Key.MoveHome)
        key(Key.DirectionDown)
        key(Key.MoveEnd)
        key(Key.DirectionUp)
        assertEquals(listOf(date(2022, 1, 31), date(2026, 1, 31)), requests)
    }

    @Test
    fun offGridInputAndMalformedOrUnchangedProgressDoNotEchoToTheOwner() {
        value = time(9, 56)
        withReel(content = {
            GlassDateReel(value, ::accept, min = time(9, 3), max = time(10, 4), minuteStep = 15)
        }) {
            assertEquals("10", state("Hour"))
            assertEquals("00", state("Minute"))
            val setMinute = wheel("Minute").config[SemanticsActions.SetProgress].action!!
            assertFalse(setMinute(Float.NaN))
            assertFalse(setMinute(45f))
            focus("Minute")
            key(Key.DirectionUp)
            key(Key.DirectionDown)
            assertTrue(requests.isEmpty())
            assertTrue(wheel("Hour").config[SemanticsActions.SetProgress].action!!.invoke(9f))
            frame()
            assertEquals(listOf(time(9, 15)), requests)
        }
    }

    @Test
    fun accessiblePeriodChangesBetweenMidnightAndNoon() {
        value = time(0, 5)
        withReel(content = { GlassDateReel(value, ::accept, hourCycle = GlassHourCycle.H12) }) {
            assertEquals("05", state("Minute"))
            assertEquals(3, nodes().count { SemanticsActions.SetProgress in it.config })
            assertEquals(LiveRegionMode.Polite, wheel("Period").config[SemanticsProperties.LiveRegion])
            assertTrue(wheel("Period").config[SemanticsActions.SetProgress].action!!.invoke(1f))
            frame()
            assertEquals("PM", state("Period"))
            focus("Period")
            key(Key.DirectionDown)
            assertEquals("AM", state("Period"))
            assertEquals(listOf(time(12, 5), time(0, 5)), requests)
        }
    }

    @Test
    fun mouseTapWithReducedMotionCommitsByReleaseAndRespectsADeclinedValue() = withReel(content = {
        GlassDateReel(value, { requests.add(it) })
    }) {
        val next = wheel("Month").boundsInRoot.center + Offset(0f, 48f)
        pointer(Press, next, PointerType.Mouse)
        assertTrue(requests.isEmpty())
        sendPointerEvent(Release, next, timeMillis = millis + 16, type = PointerType.Mouse)
        assertEquals(listOf(date(2024, 2, 29)), requests)
        frame()
        assertEquals("Jan", state("Month"))
        assertEquals("31", state("Day"))
    }

    @Test
    fun touchFlingAnnouncesOnlyTheSettledMinuteAtTheBound() {
        value = time(10, 30)
        withReel(reducedMotion = false, content = {
            GlassDateReel(value, ::accept, min = time(10, 15), max = time(10, 40), minuteStep = 5)
        }) {
            val center = wheel("Minute").boundsInRoot.center
            pointer(Press, center + Offset(0f, 54f))
            pointer(Move, center + Offset(0f, 18f))
            pointer(Move, center - Offset(0f, 28f))
            pointer(Move, center - Offset(0f, 60f))
            assertEquals("30", state("Minute"))
            assertTrue(requests.isEmpty())
            pointer(Release, center - Offset(0f, 60f))
            repeat(32) { frame(50) }
            assertEquals(listOf(time(10, 40)), requests)
            assertEquals("40", state("Minute"))
            assertFalse(hasInvalidations())
        }
    }

    @Test
    fun disablingMidDragAndReplacingTheDateDuringAFlingCancelPendingEdits() = withReel(reducedMotion = false) {
        val center = wheel("Month").boundsInRoot.center
        pointer(Press, center)
        pointer(Move, center - Offset(0f, 56f))
        enabled = false
        frame()
        pointer(Release, center - Offset(0f, 56f))
        assertTrue(SemanticsProperties.Disabled in wheel("Month").config)
        assertFalse(SemanticsActions.SetProgress in wheel("Month").config)
        key(Key.DirectionUp)
        enabled = true
        frame()
        pointer(Press, center + Offset(0f, 40f))
        pointer(Move, center)
        pointer(Move, center - Offset(0f, 54f))
        pointer(Release, center - Offset(0f, 54f))
        value = date(2025, 9, 8)
        repeat(32) { frame(50) }
        assertEquals("8", state("Day"))
        assertEquals("2025", state("Year"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun rtlLargeTextMirrorsTheRequestedOrderAndExposesEachLocalizedValueOnce() {
        val dayLabel = "اليوم المحدد لموعد الزيارة"
        withReel(direction = LayoutDirection.Rtl, fontScale = 1.8f, content = {
            GlassDateReel(
                value, ::accept,
                dateOrder = GlassDateOrder.DayMonthYear,
                fieldLabel = { if (it == GlassReelField.Day) dayLabel else it.name },
                formatValue = { field, number ->
                    if (field == GlassReelField.Month && number == 1) "يناير" else field.format(number)
                },
            )
        }) {
            val day = wheel(dayLabel).boundsInRoot
            val month = wheel("Month").boundsInRoot
            val year = wheel("Year").boundsInRoot
            assertTrue(year.right <= month.left && month.right <= day.left)
            assertTrue(listOf(day, month, year).all { it.width >= 48f && it.height >= 48f })
            assertEquals("يناير", state("Month"))
            assertEquals(3, nodes().count { SemanticsProperties.StateDescription in it.config })
            assertTrue(nodes().none { SemanticsProperties.Text in it.config })
            focus(dayLabel)
            key(Key.DirectionDown)
            assertEquals(listOf(date(2024, 1, 30)), requests)
        }
    }
}
