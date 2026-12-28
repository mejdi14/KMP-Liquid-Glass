package com.mejdi14.liquidglass

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

private val LocalOverlayHost = staticCompositionLocalOf<OverlayStack?> { null }

/**
 * Install once at the window root, outside scrolling and clipping containers. Fills the available
 * space and draws overlays above [content] in registration order. Each overlay inherits the
 * trigger's composition locals, including the nearest [GlassBackdrop] and [LocalGlassPreferences].
 * Only the explicit source of that backdrop is sampled, never the controls or other overlays.
 *
 * A separate Compose window can install its own host. [GlassPopover] and [GlassDialog] also work without a host,
 * using an opaque platform popup instead of replaying pixels across windows.
 */
@Composable
public fun GlassOverlayHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val manager = LocalFocusManager.current
    val stack = remember(manager) { OverlayStack(manager) }
    Box(modifier.fillMaxSize().onPlaced { stack.host = it }) {
        CompositionLocalProvider(LocalOverlayHost provides stack) {
            val background = if (stack.entries.isEmpty()) Modifier
                else Modifier.semantics { hideFromAccessibility() }
            Box(background.focusRequester(stack.background).focusProperties {
                onEnter = { if (stack.entries.any { it.modal }) cancelFocusChange() }
            }.focusGroup()) { content() }
            for (entry in stack.entries) key(entry) {
                Box(Modifier.matchParentSize()) { entry.draw(stack.isTop(entry)) }
            }
        }
    }
}

internal class OverlayEntry(val modal: Boolean = false, val draw: @Composable (top: Boolean) -> Unit)

internal class OverlayStack(val manager: FocusManager? = null) {
    val background = FocusRequester()
    var host: LayoutCoordinates? = null
    val root get() = host?.takeIf { it.isAttached }?.findRootCoordinates()
    val entries = mutableStateListOf<OverlayEntry>()
    fun isTop(entry: OverlayEntry): Boolean = entries.lastOrNull() === entry

    /** Only the top entry can hand focus back. Removing an older owner must not steal it. */
    fun remove(entry: OverlayEntry): Boolean {
        val restore = isTop(entry)
        entries.remove(entry)
        return restore
    }
}

internal class OverlayAnchor(private val actionAnchor: State<(() -> Rect?)?>) {
    val focus = FocusRequester()
    private var trigger by mutableStateOf<IntRect?>(null)
    private var rootOrigin by mutableStateOf(Offset.Zero)
    val measured by derivedStateOf { trigger != null }
    val bounds by derivedStateOf {
        val body = trigger ?: return@derivedStateOf IntRect.Zero
        val action = actionAnchor.value ?: return@derivedStateOf body
        // ButtonGroup reports the visible action in root pixels. Placement uses window pixels.
        val rect = action() ?: return@derivedStateOf IntRect.Zero
        if (rect.isEmpty || !rect.isFinite) IntRect.Zero
        else rect.translate(rootOrigin).roundToIntRect().intersect(body)
    }
    val positioned by derivedStateOf { !bounds.isEmpty }
    var coordinates: LayoutCoordinates? = null
        private set

    fun placed(node: LayoutCoordinates, clip: Boolean) {
        coordinates = node
        if (clip) rootOrigin = node.findRootCoordinates().localToWindow(Offset.Zero)
        trigger = node.boundsInWindow(clipBounds = clip).roundToIntRect()
    }

    fun restoreFocus() {
        if (positioned && coordinates?.isAttached == true) focus.requestFocus()
    }
}

/** Mount once for the lifetime of an overlay, updating its content without changing stack order. */
@Composable
internal fun GlassOverlay(
    anchor: OverlayAnchor?,
    onDismissRequest: () -> Unit,
    returnFocus: FocusRequester? = null,
    content: @Composable (top: Boolean) -> Unit,
) {
    val stack = LocalOverlayHost.current
    val restore by rememberUpdatedState(returnFocus)
    // An unanchored dialog contributes no layout node at its call site. The focus manager
    // identifies its Compose root even when opened during the first composition.
    if (stack == null || stack.manager !== LocalFocusManager.current ||
        (anchor != null && stack.root !== anchor.coordinates?.findRootCoordinates())
    ) {
        Popup(
            popupPositionProvider = WindowOrigin,
            properties = PopupProperties(focusable = true, dismissOnClickOutside = anchor != null),
            onDismissRequest = onDismissRequest,
        ) {
            val preferences = LocalGlassPreferences.current.copy(reducedTransparency = true)
            CompositionLocalProvider(
                LocalBackdrop provides null,
                LocalOverlayHost provides null,
                LocalGlassPreferences provides preferences,
            ) { content(true) }
        }
        DisposableEffect(anchor) {
            onDispose { anchor?.restoreFocus() ?: restore?.requestFocus() }
        }
        return
    }

    val locals by rememberUpdatedState(currentCompositionLocalContext)
    val latest by rememberUpdatedState(content)
    DisposableEffect(stack, anchor) {
        val entry = OverlayEntry(modal = anchor == null) { top ->
            CompositionLocalProvider(locals) {
                val source = LocalBackdrop.current?.coordinates
                if (source != null && (!source.isAttached || source.findRootCoordinates() !== stack.root)) {
                    // This window installed a host but inherited another window's backdrop.
                    CompositionLocalProvider(
                        LocalBackdrop provides null,
                        LocalGlassPreferences provides LocalGlassPreferences.current.copy(reducedTransparency = true),
                    ) { latest(top) }
                } else latest(top)
            }
        }
        val saved = anchor == null && stack.entries.isEmpty() && stack.background.saveFocusedChild()
        stack.entries.add(entry)
        onDispose {
            if (stack.remove(entry) && stack.host?.isAttached == true) {
                if (anchor != null) anchor.restoreFocus()
                else if (restore?.requestFocus() != true && saved) stack.background.restoreFocusedChild()
            }
        }
    }
}

// Use the whole available window so the same measurement and input policy applies on both paths.
private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}
