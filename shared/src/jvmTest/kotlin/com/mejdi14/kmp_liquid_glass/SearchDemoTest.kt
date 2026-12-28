package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SearchDemoTest {
    private fun ImageComposeScene.editor(label: String) =
        semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single {
            SemanticsActions.SetText in it.config &&
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
        }

    private fun ImageComposeScene.searchSaved(query: String) {
        val edit = editor("Saved stops").config[SemanticsActions.SetText].action!!
        assertTrue(edit(AnnotatedString(query)))
    }

    @Test
    fun chipsGiveWayToSuppliedResultsOnSkiaAndForcedFallback() {
        fun capture(forced: Boolean) = ImageComposeScene(800, 820) { GalleryApp("search") }.use { scene ->
            val name = if (forced) "search-forced" else "search"
            scene.frame(0)
            scene.frame(16)
            if (forced) scene.click("Force fallback")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, name)
            scene.node(if (forced) "Compose fallback · forced" else "Skia SkSL")
            scene.node("Places")
            scene.node("Trips")
            val chip = scene.node("Favorites").boundsInRoot
            val saved = scene.editor("Saved stops").boundsInRoot
            assertTrue(saved.right < scene.editor("Explore").boundsInRoot.left)

            // Compare the same area below the editor, away from caret and settings changes.
            fun patch(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = chip.center.x.toInt()
                    val y = chip.center.y.toInt()
                    buildList {
                        for (row in y - 18..y + 18) {
                            for (column in x - 36..x + 36) add(pixels.getColor(column, row))
                        }
                    }
                }
            }

            // Supplied matches depend only on the query and the scene clock.
            val idle = patch(561)
            scene.searchSaved("bay")
            for (ms in 576L..656L step 16) scene.frame(ms)
            scene.frame(672, "$name-mid")
            val mid = patch(673)
            for (ms in 688L..1328L step 32) scene.frame(ms)
            scene.frame(1344, "$name-results")
            val results = patch(1345)
            assertNotEquals(idle, mid)
            assertNotEquals(mid, results)
            assertNotEquals(idle, results)
            assertEquals(saved.top, scene.editor("Saved stops").boundsInRoot.top)
            assertTrue(scene.node("Coral Bay", action = true).boundsInRoot.top > saved.bottom)
            scene.click("Coral Bay")
            scene.frame(1360)
            scene.frame(1376)
            scene.frame(2096)
            scene.frame(2112, "$name-selected")
            scene.node("Selected Coral Bay · Favorites")
            assertEquals("", scene.editor("Saved stops").config[SemanticsProperties.EditableText].text)
            assertEquals(chip, scene.node("Favorites").boundsInRoot)
            results
        }

        assertNotEquals(capture(forced = false), capture(forced = true))
    }

    @OptIn(ExperimentalCoroutinesApi::class, InternalComposeUiApi::class)
    @Test
    fun twoProvidersRespectDebounceAndOnlyPublishTheLatestQuery() {
        val clock = TestCoroutineScheduler()
        val dispatcher = StandardTestDispatcher(clock)
        ImageComposeScene(800, 820, coroutineContext = dispatcher) { GalleryApp("search") }.use { scene ->
            // Advance service time independently of the scene's animation frames.
            var time = 0L
            fun settle(elapsed: Long = 0, capture: String? = null) {
                clock.advanceTimeBy(elapsed)
                repeat(3) {
                    clock.runCurrent()
                    scene.frame(time)
                    time += 16
                }
                time += 600
                scene.frame(time, capture)
                clock.runCurrent()
            }
            fun edit(text: String) {
                assertTrue(scene.editor("Explore").config[SemanticsActions.SetText].action!!(AnnotatedString(text)))
                settle()
            }
            fun count(label: String) = scene.semanticsOwners.single().getAllSemanticsNodes(true).count {
                it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == label } == true
            }
            fun press(key: Key) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                settle()
            }

            settle()
            assertTrue(scene.editor("Explore").config[SemanticsActions.RequestFocus].action!!())
            edit("dawn")
            settle(150)
            edit("bay")
            settle(299)
            assertEquals(2, count("Searching…"))
            settle(1, "search-partial")
            assertEquals(1, count("Coral Bay"))
            assertEquals(1, count("Searching…"))
            settle(580, "search-both")
            assertEquals(2, count("Coral Bay"))
            assertEquals(0, count("Temporarily offline"))
            press(Key.DirectionDown)
            press(Key.Enter)
            scene.node("Selected Coral Bay · Trips")
            edit("bay")
            settle(300)
            press(Key.Escape)
            settle(900)
            assertEquals(0, count("Coral Bay"))
            assertEquals(0, count("Searching…"))
            edit("dawn")
            settle(880, "search-offline")
            scene.node("Temporarily offline")
            scene.node("Dawn cruise", action = true)
            press(Key.Enter)
            scene.node("Selected Dawn cruise · Trips")
        }
    }

    @Test
    fun compactSearchWrapsAndSupportsTouchWithReducedMotion() {
        ImageComposeScene(360, 1280, Density(1f, 1.3f)) { GalleryApp("search") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.click("Reduce motion")
            scene.frame(32)
            scene.frame(48)
            scene.frame(560, "search-compact")
            assertTrue(scene.node("Favorites").boundsInRoot.bottom < scene.editor("Explore").boundsInRoot.top)
            scene.searchSaved("Lighthouse")
            scene.frame(576)
            scene.frame(592, "search-compact-results")
            val stop = scene.node("Lighthouse Cove", action = true).boundsInRoot
            assertTrue(stop.left >= 40f && stop.right <= 320f && stop.height >= 48f, "$stop")
            assertTrue(stop.bottom < scene.editor("Explore").boundsInRoot.top)
            scene.sendPointerEvent(PointerEventType.Press, stop.center, type = PointerType.Touch)
            scene.sendPointerEvent(PointerEventType.Release, stop.center, type = PointerType.Touch)
            scene.frame(608)
            scene.frame(624, "search-compact-selected")
            scene.node("Selected Lighthouse Cove · Favorites")
            scene.node("Favorites")
            assertEquals("", scene.editor("Explore").config[SemanticsProperties.EditableText].text)
        }
    }
}
