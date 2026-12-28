package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.popup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/** The trigger stays in its layout. Panels are measured in the host, outside ancestor clips. */
@Composable
internal fun AnchoredOverlay(
    expanded: Boolean,
    onDismissRequest: (GlassMenuDismissReason) -> Unit,
    trigger: @Composable () -> Unit,
    modifier: Modifier,
    connection: ConnectedPanel? = null,
    actionAnchor: (() -> Rect?)? = null,
    dismissOnAnchorLoss: Boolean = false,
    onKeyEvent: ((KeyEvent) -> Boolean)? = connection?.onKeyEvent,
    onPosition: ((viewport: IntRect, panel: IntRect) -> Unit)? = null,
    submenus: @Composable (Modifier) -> Unit = {},
    panel: @Composable (progress: State<Float>) -> Unit,
) {
    val action = rememberUpdatedState(actionAnchor)
    val anchor = remember { OverlayAnchor(action) }
    val still = LocalGlassPreferences.current.reducedMotion
    val transition = if (still) null else updateTransition(expanded, label = "Overlay")
    val amount = transition?.animateFloat(
        transitionSpec = {
            if (targetState) spring(dampingRatio = 0.79f, stiffness = 370f, visibilityThreshold = 0.001f)
            else spring(dampingRatio = 1f, stiffness = 820f, visibilityThreshold = 0.001f)
        },
        label = "Unfold",
    ) { if (it) 1f else 0f } ?: rememberUpdatedState(1f)
    val visible = expanded || transition?.currentState == true || transition?.isRunning == true
    Box(modifier, propagateMinConstraints = true) {
        val fade = if (visible && connection == null) Modifier.graphicsLayer {
            alpha = (1f - 5f * amount.value).coerceIn(0f, 1f)
        } else Modifier
        // Keep the focus requester and tracked coordinates inside the transient layer so
        // removing the fade cannot detach them just as the overlay returns focus.
        Box(fade.focusRequester(anchor.focus).onPlaced { anchor.placed(it, dismissOnAnchorLoss) }) { trigger() }
        if (dismissOnAnchorLoss && expanded && anchor.measured && !anchor.positioned) {
            LaunchedEffect(anchor) { onDismissRequest(GlassMenuDismissReason.AnchorRemoved) }
        }
        if (visible && anchor.positioned) {
            GlassOverlay(anchor, { if (expanded) onDismissRequest(GlassMenuDismissReason.Outside) }) { top ->
                AnchoredPanel(
                    anchor, top && expanded, onDismissRequest, amount, connection, top, onKeyEvent, onPosition, submenus,
                ) { panel(amount) }
            }
        }
    }
}

@Composable
private fun AnchoredPanel(
    anchor: OverlayAnchor,
    active: Boolean,
    onDismissRequest: (GlassMenuDismissReason) -> Unit,
    progress: State<Float>,
    connection: ConnectedPanel?,
    top: Boolean,
    onKeyEvent: ((KeyEvent) -> Boolean)?,
    onPosition: ((IntRect, IntRect) -> Unit)?,
    submenus: @Composable (Modifier) -> Unit,
    content: @Composable () -> Unit,
) {
    val request by rememberUpdatedState(onDismissRequest)
    val focus = remember { FocusRequester() }
    val focused = remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active && !focused.value) focus.requestFocus() }
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = active,
            onBackCompleted = { request(GlassMenuDismissReason.Back) },
        )
    }

    Box(Modifier.fillMaxSize()) {
        // The scrim is a sibling. Downs on blank padding stay inside, and an outside down
        // never enters the underlying tree, even if the caller immediately removes the panel.
        Box(Modifier.matchParentSize().pointerInput(active) {
            awaitEachGesture {
                awaitFirstDown().consume()
                if (active) request(GlassMenuDismissReason.Outside)
            }
        })
        val semantics = if (active) Modifier.semantics {
            popup()
            dismiss {
                request(GlassMenuDismissReason.Accessibility)
                true
            }
        } else Modifier.clearAndSetSemantics {}
        val keys = Modifier.onPreviewKeyEvent {
            if (!active) true
            else if (it.key == Key.Escape || it.key == Key.Back) {
                if (it.type == KeyEventType.KeyDown) {
                    val escape = it.key == Key.Escape
                    request(if (escape) GlassMenuDismissReason.Escape else GlassMenuDismissReason.Back)
                }
                true
            } else onKeyEvent?.invoke(it) ?: false
        }
        val measured = remember { mutableStateOf(IntSize.Zero) }
        PanelLayout(anchor, progress, connection, measured, onPosition) {
            Box(
                semantics.onSizeChanged { if (connection != null) measured.value = it }
                    .pointerInput(Unit) {}
                    .then(keys)
                    .focusProperties {
                        onExit = {
                            val tab = requestedFocusDirection == FocusDirection.Next ||
                                requestedFocusDirection == FocusDirection.Previous
                            if (active && tab) {
                                focus.requestFocus()
                                cancelFocusChange()
                            }
                        }
                    }
                    .focusRequester(focus)
                    .onFocusChanged { focused.value = it.hasFocus }
                    .focusTarget(),
            ) { content() }
        }
        // Share the scrim and key dispatch. A child panel must not cover the parent with
        // another full-window input filter while the pointer traverses the gap.
        if (active) submenus(keys)
        // Block repeat input on closing controls without replacing the subtree on reversal.
        if (!active) {
            var overlayOrigin by remember { mutableStateOf(IntOffset.Zero) }
            val reopen by rememberUpdatedState(connection?.onReopen)
            Box(Modifier.matchParentSize().onPlaced { overlayOrigin = it.positionInWindow().round() }
                .pointerInput(top) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        if (top && anchor.bounds.contains(down.position.round() + overlayOrigin)) reopen?.invoke()
                    }
                })
        }
    }
}

@Composable
private fun PanelLayout(
    anchor: OverlayAnchor,
    progress: State<Float>,
    connection: ConnectedPanel?,
    measured: State<IntSize>,
    onPosition: ((IntRect, IntRect) -> Unit)?,
    content: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    Layout(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)
            .onPlaced { origin = it.positionInWindow().round() }
            .then(if (connection == null) Modifier else Modifier.drawConnection(
                anchor, { origin }, measured, progress, connection.tint,
            )),
        content = content,
    ) { children, constraints ->
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val gap = 8.dp.roundToPx()
        val minimumHeight = 144.dp.roundToPx()
        val position = OverlayPosition(anchor.bounds, IntRect(origin, size), gap, minimumHeight)
        val width = if (connection?.matchAnchorWidth == true) minOf(size.width, position.anchor.width) else size.width
        val panel = children.single().measure(Constraints(maxWidth = width, maxHeight = position.maxHeight))
        val panelSize = IntSize(panel.width, panel.height)
        val direction = layoutDirection
        layout(size.width, size.height) {
            onPosition?.invoke(position.viewport, IntRect(position.place(panelSize, direction), panelSize))
            // Read the latest bounds in the layer too. An ancestor may have scrolled after
            // measurement. Always interpolate from the live trigger, including on reversal.
            panel.placeWithLayer(IntOffset.Zero) {
                val start = anchor.bounds
                val live = if (position.anchor == start && position.viewport.topLeft == origin) position
                    else OverlayPosition(start, IntRect(origin, size), gap, minimumHeight)
                val target = live.place(panelSize, direction)
                if (connection != null) {
                    val bounds = connectedBounds(start, target, panelSize, progress.value)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = bounds.left - origin.x
                    translationY = bounds.top - origin.y
                    scaleX = bounds.width / panel.width.coerceAtLeast(1)
                    scaleY = bounds.height / panel.height.coerceAtLeast(1)
                    alpha = (progress.value * 5f).coerceIn(0f, 1f)
                    return@placeWithLayer
                }
                // Only allow the slight spring overshoot when the panel has room on every side.
                val fold = (1f - progress.value).coerceIn(
                    if (live.hasRoom(target, panelSize)) -0.02f else 0f, 1f,
                )
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = target.x - origin.x + (start.left - target.x) * fold
                translationY = target.y - origin.y + (start.top - target.y) * fold
                scaleX = 1f + (start.width.toFloat() / panel.width.coerceAtLeast(1) - 1f) * fold
                scaleY = 1f + (start.height.toFloat() / panel.height.coerceAtLeast(1) - 1f) * fold
                alpha = (progress.value * 5f).coerceIn(0f, 1f)
            }
        }
    }
}
