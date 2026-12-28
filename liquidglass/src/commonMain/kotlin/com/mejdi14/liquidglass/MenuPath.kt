package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Inline group headings without making them stops. Only descend into visible branches. */
internal fun <K : Any> menuRows(items: List<GlassMenuEntry<K>>): List<GlassMenuEntry<K>> {
    val rows = if (items.none { it is GlassMenuGroup }) items.toList() else buildList {
        for (item in items) {
            add(item)
            if (item is GlassMenuGroup) addAll(menuRows(item.items))
        }
    }
    require(rows.distinctBy { it.key }.size == rows.size) { "Glass menu keys must be unique within a panel" }
    return rows
}

/**
 * One keyboard cursor and command gate for the entire opening. Each key in [path] names the
 * highlighted parent at that depth. [cursor] tracks the leaf, even when keys repeat across levels.
 */
internal class MenuPath<K : Any>(root: List<GlassMenuEntry<K>>) {
    val cursor = MenuSession(root)
    var path by mutableStateOf(emptyList<K>())
        private set

    fun panels(root: List<GlassMenuEntry<K>>): List<List<GlassMenuEntry<K>>> = buildList {
        add(root)
        for (key in path) {
            val parent = last().firstOrNull { it.key == key && it.enabled } as? GlassSubmenu ?: break
            add(menuRows(parent.items))
        }
    }

    fun reconcile(panels: List<List<GlassMenuEntry<K>>>) {
        if (path.size >= panels.size) {
            cursor.focus(path[panels.lastIndex])
            path = path.take(panels.lastIndex)
        }
        cursor.reconcile(panels.last())
    }

    /** Return false at the root, where Escape should be passed to the owner. */
    fun back(): Boolean {
        val key = path.lastOrNull() ?: return false
        path = path.dropLast(1)
        cursor.focus(key)
        return true
    }

    fun returnTo(depth: Int) {
        while (path.size > depth) back()
    }

    fun highlight(parent: List<K>, row: GlassMenuEntry<K>, openChild: Boolean) {
        if (!cursor.active || !row.enabled || path.take(parent.size) != parent) return
        if (path.getOrNull(parent.size) == row.key) return
        if (openChild && row is GlassSubmenu) {
            path = parent + row.key
            cursor.reset(menuRows(row.items))
        } else {
            path = parent
            cursor.focus(row.key)
        }
    }

    fun activate(
        parent: List<K>,
        row: GlassMenuEntry<K>,
        dismiss: (GlassMenuDismissReason) -> Unit,
    ) {
        if (!cursor.active || !row.enabled || path.take(parent.size) != parent) return
        highlight(parent, row, openChild = true)
        when (row) {
            is GlassMenuItem -> cursor.dispatch(row, dismiss)
            is GlassMenuCheck -> row.onCheckedChange(!row.checked)
            is GlassMenuRadio -> if (!row.selected) row.onClick()
            is GlassMenuGroup, is GlassSubmenu -> Unit
        }
    }
}
