package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PopoverDemoTest {
    private fun ImageComposeScene.editor() =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Trip name") == true
        }

    @Test
    fun renameUnfoldsAndSavesOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("popover") }.use { scene ->
            val name = if (forced) "popover-forced" else "popover"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            val anchor = scene.node("Rename", action = true).boundsInRoot

            // Only the unfolding lens crosses this strip below the anchor.
            fun strip(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = anchor.center.x.toInt()
                    val y = anchor.bottom.toInt()
                    buildList {
                        for (row in y + 14..y + 28) {
                            for (column in x - 120..x) add(pixels.getColor(column, row))
                        }
                    }
                }
            }

            val idle = strip(561)
            scene.click("Rename")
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
            val field = scene.editor().boundsInRoot
            assertTrue(field.top > anchor.bottom && field.right < 800f)
            scene.sendPointerEvent(PointerEventType.Press, field.center)
            scene.sendPointerEvent(PointerEventType.Release, field.center)
            scene.frame(1360)
            val editor = scene.editor().config
            assertTrue(editor[SemanticsProperties.Focused])
            assertTrue(editor[SemanticsActions.SetText].action!!.invoke(AnnotatedString(" ")))
            scene.frame(1376)
            assertTrue(SemanticsProperties.Disabled in scene.node("Save").config)
            assertTrue(scene.editor().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("Blue hour")))
            scene.frame(1392)
            scene.click("Save")
            for (ms in 1408L..2160L step 48) scene.frame(ms)
            scene.frame(2176, "$name-settled")
            scene.node("Blue hour · 18:30")
            val restored = scene.node("Rename")
            assertEquals(anchor, restored.boundsInRoot)
            assertTrue(restored.config[SemanticsProperties.Focused])
            assertEquals(idle, strip(2177))
            open
        }
        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactCornersFlipAndOutsidePressDiscardsTheDraftWithoutPanning() {
        ImageComposeScene(360, 610, Density(1f, 1.3f)) { GalleryApp("popover") }.use { scene ->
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
            settle()
            val outside = scene.node("Pan waves", action = true).boundsInRoot.center
            for ((label, title) in listOf(
                "Route" to "Coral Bay", "Boarding" to "Pier 4", "Sunset" to "19:42", "Rename" to "Save",
            )) {
                val anchor = scene.node(label, action = true).boundsInRoot
                assertTrue(anchor.left >= 40f && anchor.right <= 320f && anchor.height >= 48f)
                scene.click(label)
                settle("popover-compact-${label.lowercase()}")
                val content = scene.node(title).boundsInRoot
                assertTrue(content.left >= 40f && content.right <= 320f && content.height > 0f)
                if (label == "Route" || label == "Rename") {
                    assertTrue(content.top > anchor.bottom)
                } else {
                    assertTrue(content.bottom < anchor.top)
                }
                if (label == "Rename") {
                    val edit = scene.editor().config[SemanticsActions.SetText].action!!
                    assertTrue(edit(AnnotatedString("Discard this")))
                    settle()
                }
                scene.sendPointerEvent(PointerEventType.Press, outside)
                scene.sendPointerEvent(PointerEventType.Release, outside)
                settle()
                scene.node("Pan waves")
            }
            scene.click("Rename")
            settle()
            assertEquals("Sunset sail", scene.editor().config[SemanticsProperties.EditableText].text)
            scene.click("Cancel")
            settle()
            scene.node("Sunset sail · 18:30")
        }
    }
}
