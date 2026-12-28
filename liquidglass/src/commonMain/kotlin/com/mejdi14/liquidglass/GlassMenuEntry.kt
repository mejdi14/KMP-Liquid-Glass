package com.mejdi14.liquidglass

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * One row of a structured glass menu. [key] is a stable lazy-list key, unique within a panel
 * including its group headings and their contents. Different submenus may reuse keys.
 * [label] is a non-blank localized name. Navigation skips rows where [enabled] is false.
 */
public sealed interface GlassMenuEntry<K : Any> {
    public val key: K
    public val label: String
    public val enabled: Boolean
}

/** A non-interactive heading followed by [items] in the same panel. Groups may nest. */
public class GlassMenuGroup<K : Any>(
    override val key: K,
    override val label: String,
    public val items: List<GlassMenuEntry<K>>,
) : GlassMenuEntry<K> {
    override val enabled: Boolean get() = false
    init { require(label.isNotBlank()) }
}

/** Opens [items] in a child panel. An empty submenu is disabled. */
public class GlassSubmenu<K : Any>(
    override val key: K,
    override val label: String,
    public val items: List<GlassMenuEntry<K>>,
    enabled: Boolean = true,
) : GlassMenuEntry<K> {
    override val enabled: Boolean = enabled && items.isNotEmpty()
    init { require(label.isNotBlank()) }
}

/** A caller-controlled check. Requests the inverse of [checked] and keeps the menu open. */
public class GlassMenuCheck<K : Any>(
    override val key: K,
    override val label: String,
    public val checked: Boolean,
    override val enabled: Boolean = true,
    public val onCheckedChange: (Boolean) -> Unit,
) : GlassMenuEntry<K> {
    init { require(label.isNotBlank()) }
}

/**
 * One choice in a caller-controlled set. Derive [selected] from a single shared value.
 * Activating an unselected row requests [onClick] without closing the menu.
 */
public class GlassMenuRadio<K : Any>(
    override val key: K,
    override val label: String,
    public val selected: Boolean,
    override val enabled: Boolean = true,
    public val onClick: () -> Unit,
) : GlassMenuEntry<K> {
    init { require(label.isNotBlank()) }
}

/**
 * Decorative shortcut hint for [GlassMenuItem.trailing]. Does not bind keys.
 * Register actual shortcuts in the host and include essential instructions in the label.
 */
@Composable
public fun GlassMenuShortcut(hint: String) {
    BasicText(hint, style = TextStyle(color = Color(0xFF425578), fontSize = 13.sp))
}
