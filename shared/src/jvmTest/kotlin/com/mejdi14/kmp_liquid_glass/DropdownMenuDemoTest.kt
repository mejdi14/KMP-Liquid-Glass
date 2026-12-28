package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DropdownMenuDemoTest {
    private fun ImageComposeScene.tap(point: Offset, type: PointerType) {
        sendPointerEvent(PointerEventType.Press, point, type = type)
        sendPointerEvent(PointerEventType.Release, point, type = type)
    }

    @Test
    fun moreOpensFromOneActionAndReversesOnlyOnceOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("dropdown-menu") }.use { scene ->
            val name = if (forced) "dropdown-menu-forced" else "dropdown-menu"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            val anchor = scene.node("More", action = true).boundsInRoot

            // Include the second row where the backdrop is visible beyond the opaque focus ring.
            fun strip(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = anchor.center.x.toInt()
                    val y = anchor.bottom.toInt()
                    buildList {
                        for (row in y + 20..y + 100 step 2) {
                            for (column in x - 12..x + 12) add(pixels.getColor(column, row))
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
            assertTrue(idle != midway && midway != open && idle != open)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            val disabled = scene.node("Reset route")
            assertTrue(SemanticsProperties.Disabled in disabled.config)
            scene.tap(disabled.boundsInRoot.center, PointerType.Mouse)
            scene.frame(1360)
            scene.node("Coral Bay → Gull Point")
            val reverse = scene.node("Reverse route", action = true)
            assertEquals(Role.Button, reverse.config[SemanticsProperties.Role])
            val row = reverse.boundsInRoot
            assertTrue(row.top > anchor.bottom && row.height >= 48f)
            assertTrue(row.left >= anchor.left && row.left < anchor.right)
            scene.tap(row.center, PointerType.Mouse)
            for (ms in 1376L..2144L step 48) scene.frame(ms)
            scene.frame(2160, "$name-settled")
            scene.node("Gull Point → Coral Bay")
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            assertEquals(anchor, scene.node("More", action = true).boundsInRoot)
            assertTrue(idle == strip(2161))
            open
        }

        assertTrue(capture(forced = false) != capture(forced = true))
    }

    @Test
    fun compactTouchMenusEditTheSameRouteAndKeepTheAdjacentActionIndependent() {
        ImageComposeScene(360, 480, Density(1f, 1.3f)) { GalleryApp("dropdown-menu") }.use { scene ->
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
            fun touch(label: String) {
                scene.tap(scene.node(label, action = true).boundsInRoot.center, PointerType.Touch)
            }

            settle("dropdown-menu-compact")
            val add = scene.node("Add stop", action = true).boundsInRoot
            val more = scene.node("More", action = true).boundsInRoot
            assertTrue(add.bottom < more.top && more.bottom < 480f)
            for (bounds in listOf(add, more)) {
                assertTrue(bounds.left >= 40f && bounds.right <= 320f && bounds.height >= 48f)
            }
            touch("Add stop")
            settle("dropdown-menu-compact-add")
            assertTrue(SemanticsProperties.Disabled in scene.node("Coral Bay").config)
            touch("Pier 4")
            settle()
            scene.node("Coral Bay → Gull Point → Pier 4")
            assertTrue(SemanticsProperties.Disabled in scene.node("Add stop").config)
            touch("Remove last")
            settle()
            scene.node("Coral Bay → Gull Point")
            touch("More")
            settle("dropdown-menu-compact-more")
            val clear = scene.node("Clear route", action = true).boundsInRoot
            assertTrue(clear.left >= 8f && clear.right <= 352f && clear.bottom < more.top)
            touch("Clear route")
            settle("dropdown-menu-compact-settled")
            scene.node("Add a stop to begin")
            assertTrue(SemanticsProperties.Disabled in scene.node("Remove last").config)
        }
    }
}
