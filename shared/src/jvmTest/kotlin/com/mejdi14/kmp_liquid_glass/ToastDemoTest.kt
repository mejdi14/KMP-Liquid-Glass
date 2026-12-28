package com.mejdi14.kmp_liquid_glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToastDemoTest {
    // Screenshot duration must be independent of host CPU speed. ToastInputTest drives expiry.
    private val hold = object : AccessibilityManager {
        override fun calculateRecommendedTimeoutMillis(
            originalTimeoutMillis: Long,
            containsIcons: Boolean,
            containsText: Boolean,
            containsControls: Boolean,
        ) = Long.MAX_VALUE
    }

    @Composable
    private fun Example() {
        CompositionLocalProvider(LocalAccessibilityManager provides hold) { GalleryApp("toast") }
    }

    private fun ImageComposeScene.pressIcon(label: String) {
        val icon = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }
        val center = icon.boundsInRoot.center
        sendPointerEvent(PointerEventType.Press, center)
        sendPointerEvent(PointerEventType.Release, center)
    }

    @Test
    fun alertsArriveTogetherBesideTheTideReportAndExpandOnFallback() {
        ImageComposeScene(800, 900) { Example() }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.click("Tide report")
            for (ms in 32L..1056L step 64) scene.frame(ms)
            scene.frame(1072, "toast")
            val tide = scene.node("Low tide at 13:15").boundsInRoot
            val alerts = scene.node("Trip alerts").boundsInRoot
            val ferry = scene.node("Check ferry").boundsInRoot
            val center = ((alerts.left + ferry.right) / 2).toInt()
            val top = alerts.bottom.toInt() + 16
            // Sample just the second host, excluding the trigger buttons and renderer badge.
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (y in top until top + 108 step 2) {
                            for (x in center - 170 until center + 170 step 2) add(pixels.getColor(x, y))
                        }
                    }
                }
            }
            val idle = sample(1073)
            scene.click("Trip alerts")
            for (ms in 1088L..1280L step 16) scene.frame(ms)
            scene.frame(1296, "toast-mid")
            val mid = sample(1297)
            for (ms in 1312L..2336L step 64) scene.frame(ms)
            scene.frame(2352, "toast-settled")
            val settled = sample(2353)
            assertTrue(idle != mid && mid != settled && idle != settled, "Expected three distinct arrival frames")
            assertEquals(tide, scene.node("Low tide at 13:15").boundsInRoot)
            scene.node("Skia SkSL")
            val newest = scene.node("Meet at the blue flag").boundsInRoot

            scene.click("Force fallback")
            scene.frame(2368)
            scene.frame(2384)
            scene.frame(2896, "toast-forced")
            scene.node("Compose fallback · forced")
            assertEquals(newest, scene.node("Meet at the blue flag").boundsInRoot)
            assertTrue(settled != sample(2897), "The forced renderer should change the glass on the stack")

            scene.pressIcon("Show all")
            for (ms in 2912L..3008L step 16) scene.frame(ms)
            scene.frame(3024, "toast-opening")
            val opening = scene.node("Meet at the blue flag").boundsInRoot.top
            for (ms in 3040L..3936L step 64) scene.frame(ms)
            scene.frame(3952, "toast-expanded")
            val first = scene.node("Meet at the blue flag").boundsInRoot
            val second = scene.node("Bring your ticket").boundsInRoot
            assertTrue(newest.top < opening && opening < first.top)
            assertTrue(first.bottom < second.top && first.left > tide.right)
            scene.node("Low tide at 13:15")
        }
    }

    @Test
    fun compactFerryRequestOffersDetailsAndDiscardsLateNotifications() {
        ImageComposeScene(360, 1400, Density(1f, 1.5f)) { Example() }.use { scene ->
            var time = 0L
            fun draw(name: String? = null) {
                repeat(3) {
                    scene.frame(time)
                    time += 16
                }
                scene.frame(time, name)
                time += 16
            }
            draw()
            scene.click("Reduce motion")
            draw()
            val trigger = scene.node("Check ferry").boundsInRoot
            assertTrue(scene.node("Tide report").boundsInRoot.bottom < trigger.top)
            scene.click("Check ferry")
            draw("toast-pending")
            scene.node("Checking ferry…")
            assertEquals(trigger, scene.node("See result").boundsInRoot)
            scene.click("See result")
            draw("toast-compact")
            scene.node("On time at 18:30")
            val action = scene.node("Details", action = true).boundsInRoot
            assertTrue(action.height >= 48f && action.left >= 40f && action.right <= 320f)
            scene.click("Details")
            draw()
            scene.node("Board at Pier 4 by 18:15")
            scene.pressIcon("Dismiss")
            draw()
            scene.click("Check ferry")
            draw()
            scene.pressIcon("Dismiss")
            draw()
            scene.click("See result")
            draw()
            scene.node("Ferry on time at 18:30. Board at Pier 4 by 18:15.")
            val nodes = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            assertFalse(nodes.any {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Dismiss") == true
            })
        }
    }
}
