package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuPathTest {
    private val events = mutableListOf<String>()
    private val command = GlassMenuItem(1, "Save") { events.add("save") }
    private val check = GlassMenuCheck(2, "Visible", false) { events.add("check $it") }
    private val radio = GlassMenuRadio(3, "Nearest", false) { events.add("near") }
    private val chosen = GlassMenuRadio(4, "Farthest", true) { error("Already selected") }
    private val detail = GlassSubmenu(5, "Sort", listOf(check, radio, chosen, command))
    private val parent = GlassSubmenu(1, "Edit", listOf(command.copy(enabled = false), detail))
    private val sibling = GlassSubmenu(2, "Export", listOf(command))
    private val root = menuRows(listOf(GlassMenuGroup(3, "Tools", listOf(parent, sibling))))
    private val menu = MenuPath(root)
    private fun openBoth() {
        menu.highlight(emptyList(), parent, openChild = true)
        menu.activate(listOf(1), detail) { error("Opened a branch") }
    }

    @Test
    fun keysSurviveReorderAndBackRestoresEachParentIndependently() {
        assertEquals(1, menu.cursor.focused)
        openBoth()
        assertEquals(listOf(1, 5), menu.path)
        menu.cursor.move(menu.panels(root).last(), forward = true)
        menu.reconcile(menu.panels(root.reversed()))
        assertEquals(3, menu.cursor.focused)
        assertTrue(menu.back())
        assertEquals(5, menu.cursor.focused)
        assertTrue(menu.back())
        assertEquals(1, menu.cursor.focused)
        assertFalse(menu.back())
        assertTrue(events.isEmpty())
    }

    @Test
    fun truncatedAndDisabledParentsDropOnlyTheirDescendants() {
        openBoth()
        val replacement = GlassSubmenu(1, "Edit", listOf(command))
        menu.reconcile(menu.panels(listOf(replacement, sibling)))
        assertEquals(listOf(1), menu.path)
        assertEquals(1, menu.cursor.focused)
        menu.reconcile(menu.panels(listOf(GlassSubmenu(1, "Edit", emptyList()), sibling)))
        assertTrue(menu.path.isEmpty())
        assertEquals(2, menu.cursor.focused)
        menu.reconcile(menu.panels(emptyList()))
        assertNull(menu.cursor.focused)
    }

    @Test
    fun hoverSwitchRejectsLateDescendantInputEvenWithMatchingKeys() {
        openBoth()
        menu.highlight(emptyList(), sibling, openChild = true)
        menu.highlight(listOf(1), detail, openChild = true)
        menu.activate(listOf(1, 5), command) { error("Stale dismissal") }
        assertEquals(listOf(2), menu.path)
        assertEquals(1, menu.cursor.focused)
        assertTrue(events.isEmpty())
    }

    @Test
    fun callerOwnsValuesAndOnlyTheCommandConsumesTheOpening() {
        openBoth()
        val path = menu.path
        for (row in listOf(check, radio, chosen, command.copy(enabled = false), command, command, check)) {
            menu.activate(path, row) { reason ->
                events.add(reason.name)
                menu.activate(path, command) { error("Re-entry") }
            }
        }
        assertEquals(listOf("check true", "near", "Command", "save"), events)
        assertFalse(check.checked)
        assertFalse(radio.selected)
        assertFalse(menu.cursor.active)
    }

    @Test
    fun nestedGroupsShareOneNavigationAndKeySpace() {
        val group = GlassMenuGroup(7, "Order", listOf(GlassMenuGroup(8, "Distance", listOf(radio))))
        val rows = menuRows(listOf(group, check))
        assertEquals(listOf(7, 8, 3, 2), rows.map { it.key })
        val cursor = MenuSession(rows)
        assertEquals(3, cursor.focused)
        cursor.move(rows, forward = false)
        assertEquals(2, cursor.focused)
        assertFailsWith<IllegalArgumentException> { menuRows(listOf(group, radio)) }
        assertFailsWith<IllegalArgumentException> { GlassSubmenu(1, " ", listOf(command)) }
    }
}
