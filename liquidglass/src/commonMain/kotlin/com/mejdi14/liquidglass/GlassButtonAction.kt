package com.mejdi14.liquidglass

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key

/**
 * One command in a glass button group. Choose a stable [key] unique within the toolbar.
 * [label] is the localized, non-blank accessible name, including when only [icon] is visible.
 * Supply non-interactive artwork up to 24 dp. Set [revealLabel] to show the word beside
 * the icon only on hover, focus or press. Without an icon the word is always visible.
 *
 * [separatorBefore] adds a hairline on the leading side, ignored for the first command.
 * Disabled commands remain keyboard discoverable, but only [enabled] commands run [onClick].
 * [onAnchorChanged] receives the visible trigger bounds in Compose root pixels for positioning
 * a same-root menu, or null when clipped out or removed. Keep this callback lightweight.
 */
public data class GlassButtonAction<K : Any>(
    public val key: K,
    public val label: String,
    public val enabled: Boolean = true,
    public val separatorBefore: Boolean = false,
    public val icon: (@Composable () -> Unit)? = null,
    public val revealLabel: Boolean = false,
    public val onAnchorChanged: ((Rect?) -> Unit)? = null,
    public val onClick: () -> Unit,
) {
    init {
        require(label.isNotBlank()) { "GlassButtonAction needs an accessible label" }
    }

    internal fun activate() {
        if (enabled) onClick()
    }
}

/** Remember the last position as well as identity so removal can keep focus nearby. */
internal data class ToolbarStop<K : Any>(val key: K, val index: Int)

internal fun <K : Any> List<GlassButtonAction<K>>.toolbarStop(previous: ToolbarStop<K>?): ToolbarStop<K>? {
    if (isEmpty()) return null
    require(distinctBy { it.key }.size == size) { "GlassButtonGroup needs unique keys" }
    val found = indexOfFirst { it.key == previous?.key }
    val index = if (found >= 0) found else minOf(previous?.index ?: 0, lastIndex)
    return ToolbarStop(this[index].key, index)
}

/** Null leaves unrelated keys, including Tab and cross-axis navigation, to the host. */
internal fun toolbarDestination(
    key: Key,
    index: Int,
    count: Int,
    orientation: Orientation,
    rtl: Boolean,
): Int? {
    val horizontal = orientation == Orientation.Horizontal
    val step = when (key) {
        Key.MoveHome -> return 0
        Key.MoveEnd -> return count - 1
        Key.DirectionLeft -> if (horizontal) -1 else return null
        Key.DirectionRight -> if (horizontal) 1 else return null
        Key.DirectionUp -> if (!horizontal) -1 else return null
        Key.DirectionDown -> if (!horizontal) 1 else return null
        else -> return null
    }
    return (index + (if (horizontal && rtl) -step else step) + count) % count
}
