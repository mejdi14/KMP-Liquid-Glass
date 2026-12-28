package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.*
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DateReelDemoTest {
    private fun ImageComposeScene.wheel(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true &&
                SemanticsActions.SetProgress in it.config
        }

    private fun ImageComposeScene.band(bounds: Rect, ms: Long) = render(ms * 1_000_000L).use { image ->
        Bitmap.makeFromImage(image).use { pixels ->
            val y = bounds.center.y.toInt()
            buildList {
                for (row in y - 22..y + 22 step 2) {
                    for (x in bounds.left.toInt() until bounds.right.toInt()) add(pixels.getColor(x, row))
                }
            }
        }
    }

    @Test
    fun aDragTurnsOnlyOneWheelInsideTheScrollingGalleryAndCommitsOnSnap() {
        ImageComposeScene(800, 820) { GalleryApp("date-reel") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            val month = scene.wheel("Month").boundsInRoot
            val day = scene.wheel("Day").boundsInRoot
            val january = scene.band(day, 17)
            fun pointer(event: PointerEventType, dy: Float, ms: Long) {
                scene.sendPointerEvent(
                    event, month.center + Offset(0f, dy), type = PointerType.Touch, timeMillis = ms,
                )
            }
            pointer(PointerEventType.Press, 0f, 32)
            scene.frame(32)
            pointer(PointerEventType.Move, -30f, 64)
            scene.frame(64, "date-reel-turn")
            val preview = scene.band(day, 65)
            assertNotEquals(january, preview)
            assertEquals(month, scene.wheel("Month").boundsInRoot)
            assertEquals("31", scene.wheel("Day").config[SemanticsProperties.StateDescription])
            scene.node("Jan 31, 2028 at 10:15 AM")
            pointer(PointerEventType.Release, -30f, 180)
            scene.frame(180)
            scene.frame(260, "date-reel-snap")
            scene.node("Jan 31, 2028 at 10:15 AM")
            repeat(15) { scene.frame(320L + it * 60) }
            scene.frame(1300, "date-reel-landed")
            scene.node("Feb 29, 2028 at 10:15 AM")
            assertEquals("29", scene.wheel("Day").config[SemanticsProperties.StateDescription])
            assertEquals(preview, scene.band(day, 1301))
            assertEquals(month, scene.wheel("Month").boundsInRoot)
            assertFalse(scene.hasInvalidations())
        }
    }

    @Test
    fun wavesMoveBehindTheTimeBandAndFallbackKeepsTheQuarterHourPickerInteractive() {
        ImageComposeScene(800, 820) { GalleryApp("date-reel") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.frame(32, "date-reel")
            scene.node("Skia SkSL")
            scene.node("Jan 31, 2028 at 10:15 AM")
            val minute = scene.wheel("Minute").boundsInRoot
            assertTrue(scene.wheel("Year").boundsInRoot.right < scene.wheel("Hour").boundsInRoot.left)

            val idle = scene.band(minute, 33)
            scene.click("Pan waves")
            scene.frame(48)
            scene.frame(64)
            scene.frame(664, "date-reel-mid")
            val midway = scene.band(minute, 665)
            assertNotEquals(idle, midway)
            assertEquals(minute, scene.wheel("Minute").boundsInRoot)
            scene.frame(1400)
            scene.frame(1600, "date-reel-settled")
            val settled = scene.band(minute, 1601)
            assertNotEquals(midway, settled)
            assertFalse(scene.hasInvalidations())

            scene.click("Force fallback")
            scene.frame(1616)
            scene.frame(1632)
            scene.frame(2200, "date-reel-forced")
            scene.node("Compose fallback · forced")
            assertEquals(minute, scene.wheel("Minute").boundsInRoot)
            assertNotEquals(settled, scene.band(minute, 2201))
            assertTrue(scene.wheel("Minute").config[SemanticsActions.SetProgress].action!!.invoke(30f))
            scene.frame(2224)
            scene.frame(2240)
            scene.frame(3000)
            scene.node("Jan 31, 2028 at 10:30 AM")
            scene.click("Force fallback")
            scene.frame(3016)
            scene.click("Reduce transparency")
            scene.frame(3032)
            scene.frame(3048)
            scene.frame(3600, "date-reel-opaque")
            scene.node("Compose fallback")
            scene.node("Jan 31, 2028 at 10:30 AM")
        }
    }

    @Test
    fun combinedReelChangesLanguageOrderAndClockLiveWithoutProposingANewValue() {
        var arabic by mutableStateOf(false)
        val value = GlassReelValue(GlassDate(2028, 9, 14), GlassTime(16, 5))
        val months = "يناير فبراير مارس أبريل مايو يونيو يوليو أغسطس سبتمبر أكتوبر نوفمبر ديسمبر".split(' ')
        val fields = listOf("السنة", "الشهر", "اليوم", "الساعة", "الدقائق", "الفترة")
        ImageComposeScene(680, 330, Density(1f, 1.65f)) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalGlassPreferences provides GlassPreferences(forceFallback = true),
            ) {
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    GlassDateReel(
                        value, { error("Presentation changed the selection") }, Modifier.width(640.dp),
                        hourCycle = if (arabic) GlassHourCycle.H12 else GlassHourCycle.H24,
                        dateOrder = if (arabic) GlassDateOrder.DayMonthYear else GlassDateOrder.MonthDayYear,
                        fieldLabel = { if (arabic) fields[it.ordinal] else it.label },
                        formatValue = { field, number ->
                            when {
                                !arabic -> field.format(number)
                                field == GlassReelField.Month -> months[number - 1]
                                field == GlassReelField.Period -> if (number == 0) "ص" else "م"
                                else -> field.format(number).map { '٠' + it.digitToInt() }.joinToString("")
                            }
                        },
                    )
                }
            }
        }.use { scene ->
            scene.frame(0)
            assertEquals("16", scene.wheel("Hour").config[SemanticsProperties.StateDescription])
            arabic = true
            scene.frame(16)
            scene.frame(32, "date-reel-rtl")
            val month = scene.wheel("الشهر")
            assertEquals("سبتمبر", month.config[SemanticsProperties.StateDescription])
            assertEquals("٤", scene.wheel("الساعة").config[SemanticsProperties.StateDescription])
            assertEquals("م", scene.wheel("الفترة").config[SemanticsProperties.StateDescription])
            assertTrue(scene.wheel("اليوم").boundsInRoot.left >= month.boundsInRoot.right)
            assertTrue(scene.wheel("الفترة").boundsInRoot.width >= 48f)
            val luminance = scene.band(month.boundsInRoot, 33).map { Color(it).luminance() }
            assertTrue((luminance.max() + 0.05f) / (luminance.min() + 0.05f) >= 4.5f)
        }
    }

    @Test
    fun compactReelsStackAndClampJanuary31ThroughLeapAndCommonYears() {
        ImageComposeScene(360, 1400, Density(1f, 1.3f)) { GalleryApp("date-reel") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.click("Reduce motion")
            scene.frame(32)
            scene.frame(48)
            scene.frame(600, "date-reel-compact")
            val month = scene.wheel("Month").boundsInRoot
            val hour = scene.wheel("Hour").boundsInRoot
            assertTrue(month.left >= 40f && hour.left >= 40f && month.bottom < hour.top)
            assertTrue(month.width >= 48f && hour.width >= 48f)
            assertTrue(scene.wheel("Month").config[SemanticsActions.SetProgress].action!!.invoke(2f))
            scene.frame(616)
            scene.frame(632, "date-reel-leap")
            scene.node("Feb 29, 2028 at 10:15 AM")
            assertTrue(scene.wheel("Year").config[SemanticsActions.SetProgress].action!!.invoke(2029f))
            scene.frame(648)
            scene.frame(664)
            scene.node("Feb 28, 2029 at 10:15 AM")
            assertEquals(hour, scene.wheel("Hour").boundsInRoot)
        }
    }
}
