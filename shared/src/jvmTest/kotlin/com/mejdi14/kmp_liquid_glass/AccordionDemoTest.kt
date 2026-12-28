package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AccordionDemoTest {
    @Test
    fun packingListMovesItsNeighborAndRetainsChecksAcrossCollapse() {
        ImageComposeScene(800, 860) { GalleryApp("accordion") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.frame(32, "accordion")
            scene.node("Skia SkSL")
            val trail = scene.node("Tide pools").boundsInRoot
            val closed = scene.node("Last ferry").boundsInRoot.top
            scene.click("Packing list")
            for (ms in 48L..112L step 16) scene.frame(ms)
            scene.frame(128, "accordion-mid")
            val midway = scene.node("Last ferry").boundsInRoot.top
            for (ms in 144L..1200L step 48) scene.frame(ms)
            scene.frame(1216, "accordion-settled")
            val open = scene.node("Last ferry").boundsInRoot.top
            assertTrue(closed < midway && midway < open)
            assertTrue(scene.node("Binoculars").boundsInRoot.bottom <= open)
            assertEquals(trail, scene.node("Tide pools").boundsInRoot)
            scene.node("Look for the coral flag at Pier 3.")
            assertFalse(scene.hasInvalidations())

            // Isolate the glass between the header text and the disclosure arrow.
            val header = scene.node("Packing list").boundsInRoot
            fun sample(ms: Long) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { pixels ->
                    val x = header.center.x.toInt() + 40
                    (header.top.toInt() until header.bottom.toInt()).map { pixels.getColor(x, it) }
                }
            }
            val glass = sample(1217)
            scene.click("Force fallback")
            scene.frame(1232)
            scene.frame(1248)
            scene.frame(1760, "accordion-forced")
            scene.node("Compose fallback · forced")
            assertEquals(header, scene.node("Packing list").boundsInRoot)
            assertNotEquals(glass, sample(1761))

            scene.click("Reduce motion")
            scene.frame(1776)
            scene.frame(1792)
            scene.click("Water bottle")
            scene.frame(1808)
            scene.click("Packing list")
            scene.frame(1824)
            scene.frame(1840)
            assertEquals(closed, scene.node("Last ferry").boundsInRoot.top)
            val nodes = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
            assertFalse(nodes.any { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox })
            scene.click("Packing list")
            scene.frame(1856)
            scene.frame(1872)
            assertEquals(open, scene.node("Last ferry").boundsInRoot.top)
            assertEquals(ToggleableState.On, scene.node("Water bottle").config[SemanticsProperties.ToggleableState])
        }
    }

    @Test
    fun narrowLayoutStacksBothStylesAndFitsWrappedTrailDirections() {
        ImageComposeScene(360, 1400, Density(1f, 1.5f)) { GalleryApp("accordion") }.use { scene ->
            scene.frame(0)
            scene.frame(16)
            scene.click("Lighthouse trail")
            scene.frame(32)
            scene.frame(48)
            scene.frame(1104)
            scene.frame(1120, "accordion-compact")
            val trail = scene.node("Lighthouse trail").boundsInRoot
            val directions = scene.node("Climb the steps behind the boathouse for a view of Coral Bay.")
            val body = directions.boundsInRoot
            val dunes = scene.node("Dune path (closed)")
            assertTrue(SemanticsProperties.Disabled in dunes.config)
            assertTrue(trail.left >= 40f && trail.right <= 320f && trail.height >= 48f)
            assertTrue(body.top >= trail.bottom && body.bottom <= dunes.boundsInRoot.top)
            assertTrue(body.height > 55f && body.height == directions.size.height.toFloat())
            assertTrue(dunes.boundsInRoot.bottom < scene.node("Meeting point").boundsInRoot.top)
            scene.node("Look for the coral flag at Pier 3.")
        }
    }
}
