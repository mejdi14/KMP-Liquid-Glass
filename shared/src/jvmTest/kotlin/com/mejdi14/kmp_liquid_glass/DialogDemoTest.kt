package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DialogDemoTest {
    private fun ImageComposeScene.editor() =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.SetText in it.config
        }.config

    private fun ImageComposeScene.edit(text: String) {
        assertTrue(editor()[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
    }

    private fun ImageComposeScene.settle(start: Long, name: String? = null) {
        repeat(5) { frame(start + it * 16L) }
        frame(start + 800)
        frame(start + 816)
        frame(start + 832, name)
    }

    @Test
    fun examplesRouteOpensTheModalWithReducedMotion() {
        ImageComposeScene(800, 820) { App() }.use { scene ->
            scene.settle(0)
            scene.click("Examples")
            scene.settle(848)
            scene.click("Dialog")
            scene.settle(1696)
            scene.click("Reduce motion")
            scene.settle(2544)
            scene.click("Time")
            repeat(4) { scene.frame(3392 + 16L * it) }
            assertTrue(scene.node("Cancel").config[SemanticsProperties.Focused])
            scene.click("Cancel")
            repeat(4) { scene.frame(3456 + 16L * it) }
            assertTrue(scene.node("Time").config[SemanticsProperties.Focused])
            scene.node("Sunset sail · 18:30")
        }
    }

    @Test
    fun formOpensWithEditorFocusAndOnlySavesValidDraftsOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("dialog") }.use { scene ->
            val name = if (forced) "dialog-forced" else "dialog"
            // Look at the left side of the panel, away from the editor, triggers and settings.
            fun patch(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    buildList {
                        for (y in 370..450 step 2) {
                            for (x in 175..190) add(pixels.getColor(x, y))
                        }
                    }
                }
            }

            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.settle(32, name)
            val idle = patch(865)
            scene.click("Rename")
            for (ms in 880L..960L step 16) scene.frame(ms)
            scene.frame(976, "$name-mid")
            val mid = patch(977)
            scene.settle(992, "$name-open")
            val open = patch(1825)
            assertNotEquals(idle, mid)
            assertNotEquals(mid, open)
            assertNotEquals(idle, open)

            assertTrue(scene.editor()[SemanticsProperties.Focused])
            assertEquals(ImeAction.Done, scene.editor()[SemanticsProperties.ImeAction])
            scene.edit(" ")
            scene.frame(1840)
            assertTrue(SemanticsProperties.Disabled in scene.node("Save").config)
            assertTrue(scene.editor()[SemanticsActions.OnImeAction].action!!.invoke())
            scene.frame(1856)
            assertTrue(scene.editor()[SemanticsProperties.Focused])
            scene.edit("  Blue hour  ")
            scene.frame(1872)
            if (forced) scene.click("Save") else {
                assertTrue(scene.editor()[SemanticsActions.OnImeAction].action!!.invoke())
            }
            scene.settle(1888, "$name-settled")
            scene.node("Blue hour · 18:30")
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            assertTrue(scene.node("Rename").config[SemanticsProperties.Focused])
            assertEquals(idle, patch(2721))
            open
        }
        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactActionsDiscardTheDraftAndKeepDeletionExplicit() {
        ImageComposeScene(360, 610, Density(1f, 1.3f)) { GalleryApp("dialog") }.use { scene ->
            var time = 0L
            fun settle(name: String? = null) {
                scene.settle(time, name)
                time += 848
            }
            settle()
            val outside = scene.node("Examples").boundsInRoot.center
            fun tapOutside() {
                scene.sendPointerEvent(PointerEventType.Press, outside, type = PointerType.Touch)
                scene.sendPointerEvent(PointerEventType.Release, outside, type = PointerType.Touch)
                settle()
            }
            scene.click("Time")
            settle("dialog-compact-time")
            scene.click("Switch")
            settle()
            scene.node("Sunset sail · 19:00")
            assertTrue(scene.node("Time").config[SemanticsProperties.Focused])

            scene.click("Rename")
            settle("dialog-compact-rename")
            scene.edit("Discard this")
            settle()
            scene.click("Discard")
            settle()
            scene.click("Rename")
            settle()
            assertEquals("Sunset sail", scene.editor()[SemanticsProperties.EditableText].text)
            tapOutside()
            scene.node("Examples")
            assertTrue(scene.node("Rename").config[SemanticsProperties.Focused])

            scene.click("Delete")
            settle("dialog-compact-alert")
            assertTrue(scene.node("Cancel").config[SemanticsProperties.Focused])
            tapOutside()
            val confirm = scene.node("Delete trip", action = true).boundsInRoot
            assertTrue(confirm.height >= 48f && confirm.bottom <= 610f && confirm.right <= 360f, "$confirm")
            scene.click("Delete trip")
            settle()
            scene.node("Examples")
            scene.node("Deletion simulated")
            scene.node("Sunset sail · 19:00")
            assertTrue(scene.node("Delete").config[SemanticsProperties.Focused])
        }
    }
}
