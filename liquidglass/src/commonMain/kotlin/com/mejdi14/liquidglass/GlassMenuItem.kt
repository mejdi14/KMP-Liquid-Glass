package com.mejdi14.liquidglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A momentary command in a glass menu. Give each command a stable, unique [key] and a
 * non-blank localized [label]. The label names the button and provides its search text.
 * [leading] and [trailing] are decorative slots for a small icon or shortcut hint.
 * Keep them non-interactive. Include any essential meaning in [label].
 *
 * [separatorBefore] starts a new section after the first row. [destructive] uses red ink.
 * When [enabled] is false the command remains visible but navigation skips it.
 * [onClick] runs only after the menu has requested dismissal, so it can navigate immediately.
 */
public data class GlassMenuItem<K : Any>(
    override val key: K,
    override val label: String,
    override val enabled: Boolean = true,
    public val separatorBefore: Boolean = false,
    public val destructive: Boolean = false,
    public val leading: (@Composable () -> Unit)? = null,
    public val trailing: (@Composable () -> Unit)? = null,
    public val onClick: () -> Unit,
) : GlassMenuEntry<K> {
    init {
        require(label.isNotBlank()) { "GlassMenuItem needs an accessible label" }
    }
}

/** Why a controlled menu requested that its owner close it. */
public enum class GlassMenuDismissReason {
    /** An enabled command is about to run. */
    Command,
    /** A pointer went down outside the menu, including on the trigger. */
    Outside,
    /** Escape was pressed. */
    Escape,
    /** Platform Back was invoked. */
    Back,
    /** Tab or Shift+Tab was pressed. */
    Tab,
    /** The panel's accessibility dismiss action was invoked. */
    Accessibility,
    /** The measured trigger disappeared or was scrolled entirely out of view. */
    AnchorRemoved,
}

/** One opening. The caller owns visibility. Only a command consumes the session synchronously. */
internal class MenuSession<K : Any>(items: List<GlassMenuEntry<K>>) {
    private val navigation = ListNavigation()
    var active = true
        private set
    var focused by mutableStateOf(items.firstOrNull { it.enabled }?.key)
        private set

    fun reconcile(items: List<GlassMenuEntry<K>>) {
        require(items.distinctBy { it.key }.size == items.size) { "Glass menu keys must be unique" }
        if (items.none { it.key == focused && it.enabled }) {
            reset(items)
        }
    }

    fun reset(items: List<GlassMenuEntry<K>>) {
        navigation.reset()
        focused = items.firstOrNull { it.enabled }?.key
    }

    fun move(items: List<GlassMenuEntry<K>>, forward: Boolean, edge: Boolean = false) {
        val index = items.indexOfFirst { it.key == focused }
        val next = navigation.move(index, items.size, forward, edge) { items[it].enabled }
        if (next != null) focused = items[next].key
    }

    fun focus(key: K) {
        if (focused == key) return
        navigation.reset()
        focused = key
    }

    fun type(items: List<GlassMenuEntry<K>>, letter: Char, millis: Long) {
        val index = items.indexOfFirst { it.key == focused }
        val next = navigation.match(index, items.size, letter, millis) { items[it].takeIf { it.enabled }?.label }
        if (next != null) focused = items[next].key
    }

    fun close() {
        active = false
    }

    fun dispatch(items: List<GlassMenuItem<K>>, key: K?, dismiss: (GlassMenuDismissReason) -> Unit) {
        if (!active) return
        val item = items.firstOrNull { it.key == key && it.enabled } ?: return
        dispatch(item, dismiss)
    }

    fun dispatch(item: GlassMenuItem<K>, dismiss: (GlassMenuDismissReason) -> Unit) {
        if (!active || !item.enabled) return
        // A callback can synchronously re-enter, replace the items or remove this screen.
        close()
        dismiss(GlassMenuDismissReason.Command)
        item.onClick()
    }
}
