package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SelectDemoTest {
    private fun ImageComposeScene.tap(point: Offset, type: PointerType) {
        sendPointerEvent(PointerEventType.Press, point, type = type)
        sendPointerEvent(PointerEventType.Release, point, type = type)
    }

    @Test
    fun groupedListOpensAndCommitsOnlyOnMouseClickOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("select") }.use { scene ->
            val name = if (forced) "select-forced" else "select"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            val anchor = scene.node("09:30 · Pier 2", action = true).boundsInRoot

            // Sample the opening list against the waves, excluding the trigger and gallery settings.
            val below = Offset(anchor.center.x, anchor.bottom + 38f)
            fun strip(ms: Long, at: Offset = below) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = at.x.toInt()
                    val y = at.y.toInt()
                    buildList {
                        for (row in y - 20..y + 20) {
                            for (column in x - 16..x + 16) add(pixels.getColor(column, row))
                        }
                    }
                }
            }

            val idle = strip(561)
            scene.tap(anchor.center, PointerType.Mouse)
            for (ms in 576L..656L step 16) scene.frame(ms)
            scene.frame(672, "$name-mid")
            val midway = strip(673)
            for (ms in 688L..1328L step 32) scene.frame(ms)
            scene.frame(1344, "$name-open")
            val open = strip(1345)
            assertNotEquals(idle, midway)
            assertNotEquals(midway, open)
            assertNotEquals(idle, open)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            val soldOut = scene.node("17:00 · Sold out")
            assertTrue(SemanticsProperties.Disabled in soldOut.config)
            scene.tap(soldOut.boundsInRoot.center, PointerType.Mouse)
            scene.frame(1360)

            val next = scene.node("11:00 · Pier 3", action = true).boundsInRoot
            assertTrue(next.top > anchor.bottom && next.height >= 48f)
            val beforeHover = strip(1361, next.center)
            scene.sendPointerEvent(PointerEventType.Move, next.center, type = PointerType.Mouse)
            scene.frame(1376)
            scene.frame(1392)
            scene.frame(1600, "$name-hover")
            assertNotEquals(beforeHover, strip(1601, next.center))
            assertFalse(scene.node("11:00 · Pier 3").config[SemanticsProperties.Selected])
            val committed = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                .single { it.config.getOrNull(SemanticsProperties.Selected) == true }
            assertTrue(committed.config[SemanticsProperties.Text].any { it.text == "09:30 · Pier 2" })
            scene.tap(next.center, PointerType.Mouse)
            for (ms in 1616L..2384L step 48) scene.frame(ms)
            scene.frame(2400, "$name-settled")
            val restored = scene.node("11:00 · Pier 3", action = true)
            assertEquals(anchor, restored.boundsInRoot)
            assertTrue(restored.config[SemanticsProperties.Focused])
            assertEquals(idle, strip(2401))
            scene.node("Choose a route", action = true)
            open
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactListFlipsAboveAndTouchSelectionsStayIndependent() {
        ImageComposeScene(360, 480, Density(1f, 1.3f)) { GalleryApp("select") }.use { scene ->
            var time = 0L
            fun settle(name: String? = null) {
                repeat(4) {
                    scene.frame(time)
                    time += 16
                }
                time += 720
                scene.frame(time)
                time += 16
                scene.frame(time, name)
                time += 16
            }

            settle("select-compact")
            val anchor = scene.node("09:30 · Pier 2", action = true).boundsInRoot
            val route = scene.node("Choose a route", action = true).boundsInRoot
            assertTrue(route.bottom < anchor.top && anchor.bottom < 480f)
            assertTrue(anchor.left >= 40f && anchor.right <= 320f && anchor.height >= 48f)
            scene.tap(anchor.center, PointerType.Touch)
            settle("select-compact-open")
            val later = scene.node("11:00 · Pier 3", action = true).boundsInRoot
            assertTrue(later.top >= 8f && later.bottom < anchor.top && later.height >= 48f)
            scene.tap(later.center, PointerType.Touch)
            settle()
            scene.tap(scene.node("Choose a route", action = true).boundsInRoot.center, PointerType.Touch)
            settle("select-compact-routes")
            scene.tap(scene.node("Gull Point", action = true).boundsInRoot.center, PointerType.Touch)
            settle("select-compact-settled")
            assertEquals(route, scene.node("Gull Point", action = true).boundsInRoot)
            assertEquals(anchor, scene.node("11:00 · Pier 3", action = true).boundsInRoot)
        }
    }
}
