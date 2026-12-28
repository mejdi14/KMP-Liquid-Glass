package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class InputDemoTest {
    private fun ImageComposeScene.named(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).filter {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }

    @Test
    @OptIn(InternalComposeUiApi::class)
    fun clearKeepsFocusForKeyboardValidationAndCorrectionOnBothRenderers() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("input") }.use { scene ->
            val name = if (forced) "input-forced" else "input"
            fun duration() = scene.named("Duration in minutes").single().config
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            assertEquals(ImeAction.Done, duration()[SemanticsProperties.ImeAction])
            assertEquals("45", duration()[SemanticsProperties.EditableText].text)

            // Compare only the clear lens, away from the switches and backend badge.
            val clear = scene.named("Clear duration").single().boundsInRoot
            assertTrue(clear.width >= 48f && clear.height >= 48f)
            val idle = scene.render(561_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = clear.center.x.toInt()
                    val y = clear.center.y.toInt()
                    (y - 18..y + 18).map { pixels.getColor(x, it) }
                }
            }
            scene.sendPointerEvent(PointerEventType.Press, clear.center)
            scene.sendPointerEvent(PointerEventType.Release, clear.center)
            for (ms in 576L..640L step 16) scene.frame(ms)
            scene.frame(656, "$name-mid")
            scene.frame(1120)
            scene.frame(1136, "$name-settled")
            assertTrue(scene.named("Clear duration").isEmpty())
            assertTrue(duration()[SemanticsProperties.Focused])
            assertEquals("", duration()[SemanticsProperties.EditableText].text)

            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            scene.frame(1152)
            scene.frame(1168)
            val error = "Enter 1 to 180 minutes."
            assertEquals(error, duration()[SemanticsProperties.Error])
            scene.frame(1680, "$name-error")
            scene.click("Check duration")
            scene.frame(1696)
            assertEquals(error, duration()[SemanticsProperties.Error])
            assertTrue(duration()[SemanticsActions.SetText].action!!.invoke(AnnotatedString("30")))
            scene.frame(1712)
            assertFalse(SemanticsProperties.Error in duration())
            assertTrue(duration()[SemanticsActions.OnImeAction].action!!.invoke())
            scene.frame(1728)
            scene.frame(1744)
            scene.node("Duration confirmed")
            assertFalse(duration()[SemanticsProperties.Focused])
            assertEquals("30", duration()[SemanticsProperties.EditableText].text)
            idle
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @Test
    fun compactSelectionReplacementAndResetUpdateBothFields() {
        ImageComposeScene(360, 1200, Density(1f, 1.3f)) { GalleryApp("input") }.use { scene ->
            fun trip() = scene.named("Trip name").single().config
            fun duration() = scene.named("Duration in minutes").single().config
            scene.frame(0)
            scene.frame(16)
            scene.click("Reduce motion")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, "input-compact")
            val clear = scene.named("Clear duration").single().boundsInRoot
            val editor = scene.named("Duration in minutes").single().boundsInRoot
            assertTrue(editor.left >= 40f && editor.right <= clear.left && clear.right <= 320f)
            assertTrue(trip()[SemanticsActions.RequestFocus].action!!.invoke())
            scene.frame(568)
            assertTrue(trip()[SemanticsActions.SetSelection].action!!.invoke(0, 6, true))
            scene.frame(576, "input-compact-selection")
            assertEquals(TextRange(0, 6), trip()[SemanticsProperties.TextSelectionRange])
            assertTrue(trip()[SemanticsActions.InsertTextAtCursor].action!!.invoke(AnnotatedString("Dawn")))
            assertTrue(duration()[SemanticsActions.SetText].action!!.invoke(AnnotatedString("181")))
            scene.frame(592)
            assertEquals("Dawn sail", trip()[SemanticsProperties.EditableText].text)
            scene.click("Check duration")
            scene.frame(608)
            scene.frame(624, "input-compact-error")
            assertEquals("Enter 1 to 180 minutes.", duration()[SemanticsProperties.Error])
            assertTrue(duration()[SemanticsProperties.Focused])
            assertEquals(editor, scene.named("Duration in minutes").single().boundsInRoot)
            scene.click("Reset")
            scene.frame(640)
            assertFalse(SemanticsProperties.Error in duration())
            assertEquals("Sunset sail", trip()[SemanticsProperties.EditableText].text)
            assertEquals("45", duration()[SemanticsProperties.EditableText].text)
        }
    }
}
