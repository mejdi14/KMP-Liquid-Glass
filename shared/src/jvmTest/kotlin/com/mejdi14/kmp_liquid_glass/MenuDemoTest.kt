package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuDemoTest {
    private class Frames(private val scene: ImageComposeScene) {
        var time = 0L
            private set

        fun advance(ms: Long = 16, file: String? = null) {
            time += ms
            scene.frame(time, file)
        }

        fun settle(file: String? = null) {
            repeat(5) { advance() }
            advance(720)
            advance(file = file)
        }
    }

    private fun ImageComposeScene.tap(label: String, type: PointerType) {
        val point = node(label, action = true).boundsInRoot.center
        sendPointerEvent(PointerEventType.Press, point, type = type)
        sendPointerEvent(PointerEventType.Release, point, type = type)
    }

    @Test
    fun mousePicksASideThroughBothSubmenusOnSkiaAndForcedFallback() {
        fun capture(forced: Boolean) = ImageComposeScene(1000, 860) { GalleryApp("menu") }.use { scene ->
            val name = if (forced) "menu-forced" else "menu"
            val frames = Frames(scene)
            fun click(label: String) = scene.tap(label, PointerType.Mouse)

            frames.settle()
            if (forced) click("Force fallback")
            frames.settle(name)
            scene.node("Alt+R is a shortcut hint only.")
            val trigger = scene.node("Sailing", action = true).boundsInRoot

            // This patch crosses the root panel below the trigger, away from the gallery controls.
            fun patch() = scene.render((frames.time + 1) * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = trigger.left.toInt()
                    val y = trigger.bottom.toInt()
                    buildList {
                        for (row in y + 16..y + 140 step 2) {
                            for (column in x + 2..x + 112 step 2) add(pixels.getColor(column, row))
                        }
                    }
                }
            }

            val idle = patch()
            click("Sailing")
            repeat(5) { frames.advance() }
            frames.advance(file = "$name-mid")
            val midway = patch()
            frames.settle("$name-open")
            val open = patch()
            assertTrue(idle != midway && midway != open && idle != open)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            val dinner = scene.node("Include dinner")
            assertEquals(Role.Checkbox, dinner.config[SemanticsProperties.Role])
            assertEquals(ToggleableState.Off, dinner.config[SemanticsProperties.ToggleableState])
            assertTrue(SemanticsProperties.Disabled in scene.node("Reset sailing").config)
            click("Include dinner")
            frames.settle()
            assertEquals(ToggleableState.On, scene.node("Include dinner").config[SemanticsProperties.ToggleableState])
            assertFalse(SemanticsProperties.Disabled in scene.node("Reset sailing").config)

            val seating = scene.node("Seating", action = true).boundsInRoot
            click("Seating")
            frames.settle()
            val side = scene.node("Ship side", action = true).boundsInRoot
            click("Ship side")
            repeat(5) { frames.advance() }
            frames.advance(file = "$name-child-mid")
            frames.settle()
            val choice = scene.node("Starboard", action = true)
            assertEquals(Role.RadioButton, choice.config[SemanticsProperties.Role])
            assertFalse(choice.config[SemanticsProperties.Selected])
            assertTrue(seating.right < side.left && side.right < choice.boundsInRoot.left)
            click("Starboard")
            frames.settle("$name-nested")
            assertTrue(scene.node("Starboard").config[SemanticsProperties.Selected])
            assertFalse(scene.node("Port").config[SemanticsProperties.Selected])
            click("Pan waves")
            frames.settle("$name-settled")
            scene.node("Pan waves")
            scene.node("Sunset · Upper deck · Starboard · 2 guests · Dinner")
            assertTrue(idle == patch(), "Closing the menu should restore the wave backdrop")
            open
        }

        assertTrue(capture(forced = false) != capture(forced = true))
    }

    @Test
    fun compactTouchMenusKeepTheGuestCountWhenSailingOptionsReset() {
        ImageComposeScene(360, 640, Density(1f, 1.3f)) { GalleryApp("menu") }.use { scene ->
            val frames = Frames(scene)
            fun touch(label: String, file: String? = null) {
                val bounds = scene.node(label, action = true).boundsInRoot
                assertTrue(bounds.left >= 8f && bounds.right <= 352f && bounds.height >= 48f, "$label $bounds")
                assertTrue(bounds.top >= 8f && bounds.bottom <= 632f, "$label $bounds")
                scene.tap(label, PointerType.Touch)
                frames.settle(file)
            }

            frames.settle("menu-compact")
            touch("Guests", "menu-compact-guests")
            touch("Add guest")
            scene.node("Sunset · Upper deck · Port · 3 guests")
            touch("Sailing", "menu-compact-open")
            touch("Seating")
            touch("Ship side")
            touch("Starboard", "menu-compact-nested")
            // Here the final column is reused, with a touch target back to each parent.
            for (parent in listOf("Ship side", "Seating")) {
                assertTrue(SemanticsActions.Collapse in scene.node(parent, action = true).config)
                touch(parent)
                assertTrue(scene.node(parent, action = true).config[SemanticsProperties.Focused])
            }
            touch("Pan waves")
            scene.node("Sunset · Upper deck · Starboard · 3 guests")
            touch("Sailing")
            touch("Reset sailing", "menu-compact-settled")
            scene.node("Sunset · Upper deck · Port · 3 guests")
        }
    }
}
