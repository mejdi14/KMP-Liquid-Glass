package com.mejdi14.liquidglass

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF11213B)
private val MessageStyle = TextStyle(color = Ink, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
private val ButtonStyle = TextStyle(color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)

/**
 * Present [state] in a non-modal, newest-first stack. Put this once in the overlay of a
 * [GlassBackdrop], aligned and inset by the caller. It takes up to 380 dp of width and scrolls
 * within 480 dp or the available height. An empty stack contributes no layout or focus target.
 * The default [material] is light card frost. Choose a light tint for the dark foreground.
 *
 * Tap the pile or activate [expandLabel] to show covered messages. [collapseLabel] folds the
 * stack and [clearLabel] removes every message. Swipe horizontally, press Escape within a row
 * or use its [dismissLabel] button to dismiss just that message. Supply localized button labels.
 *
 * Covered entries wait. Hover, focus, a held pointer and inactive windows pause visible timers.
 * The platform accessibility manager may extend them. Removing this host cancels its jobs.
 * [LocalGlassPreferences] governs motion and sampling. [onBackendChanged] reports the front lens.
 */
@Composable
public fun GlassToast(
    state: GlassToastState,
    modifier: Modifier = Modifier,
    material: GlassMaterial = CardFrost,
    dismissLabel: String = "Dismiss",
    expandLabel: String = "Show all",
    collapseLabel: String = "Show less",
    clearLabel: String = "Clear",
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val entries = state.entries
    if (entries.isEmpty()) return
    require(dismissLabel.isNotBlank() && expandLabel.isNotBlank() && collapseLabel.isNotBlank() && clearLabel.isNotBlank())
    key(state) {
        val multiple = entries.size > 1
        var expanded by remember(multiple) { mutableStateOf(false) }
        val still = LocalGlassPreferences.current.reducedMotion
        val id = entries.first().id
        var newest by remember { mutableLongStateOf(0L) }
        val arrival = remember(id) { ToastArrival(id > newest && !still) }
        LaunchedEffect(arrival, still) {
            newest = maxOf(newest, id)
            arrival.show(still)
        }

        val hover = remember { MutableInteractionSource() }
        val hovered by hover.collectIsHoveredAsState()
        var focused by remember { mutableStateOf(false) }
        var pressed by remember { mutableStateOf(false) }
        val toggle = remember { FocusRequester() }
        var followToggle by remember(multiple) { mutableStateOf(false) }
        fun setExpanded(value: Boolean) {
            followToggle = focused
            expanded = value
        }
        LaunchedEffect(expanded) {
            if (followToggle && multiple) toggle.requestFocus()
            followToggle = false
        }
        val scroll = rememberScrollState()
        val paused = focused || hovered || pressed || scroll.isScrollInProgress || !LocalWindowInfo.current.isWindowFocused
        val stack = modifier.widthIn(max = 380.dp).heightIn(max = 480.dp)
            .onFocusChanged { focused = it.hasFocus }.focusGroup().hoverable(hover)
            .pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            pressed = event.changes.any { it.pressed }
                        }
                    }
                } finally {
                    pressed = false
                }
            }
            .toastRipple(arrival, material)
            .verticalScroll(scroll)
            .padding(vertical = 6.dp)
        Column(stack) {
            val unfold = if (still) null else animateFloatAsState(
                if (expanded) 1f else 0f, spring(stiffness = 360f), label = "Toast list",
            )
            Box(Modifier.fillMaxWidth().unfoldToast(unfold, expanded)) {
                if (expanded) FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassButton({ setExpanded(false) }, Modifier.focusRequester(toggle)) {
                        BasicText(collapseLabel, style = ButtonStyle)
                    }
                    GlassButton(state::dismissAll) { BasicText(clearLabel, style = ButtonStyle) }
                }
            }
            for ((index, entry) in entries.withIndex()) key(entry.id) {
                val front = index == 0
                val envelope = when {
                    still -> Modifier
                    front -> Modifier.animateContentSize(spring(stiffness = 360f))
                    else -> Modifier.unfoldToast(unfold, expanded)
                }
                Box(Modifier.fillMaxWidth().then(envelope)) {
                    ToastRow(
                        state, entry, material, dismissLabel, expandLabel, toggle, paused, front || expanded,
                        depth = if (expanded) 0 else entries.lastIndex,
                        arrival = if (front) arrival else null,
                        expandStack = { setExpanded(true) },
                        onBackendChanged = if (front) onBackendChanged else ({}),
                    )
                }
            }
        }
    }
}

// Survives covering and uncovering this ID. Only a change of message rearms its live region.
private class Announcement(var shown: Boolean = false)

@Composable
private fun ToastRow(
    state: GlassToastState,
    entry: ToastEntry,
    material: GlassMaterial,
    dismissLabel: String,
    expandLabel: String,
    toggle: FocusRequester,
    paused: Boolean,
    visible: Boolean,
    depth: Int,
    arrival: ToastArrival?,
    expandStack: () -> Unit,
    onBackendChanged: (GlassBackend) -> Unit,
) {
    val still = LocalGlassPreferences.current.reducedMotion
    var inView by remember(visible) { mutableStateOf(false) }
    ToastTimeout(state, entry, paused || !visible || !inView)
    val swipe = key(entry) { rememberSwipe() }
    LaunchedEffect(swipe, still) {
        if (still) {
            swipe.stopMotion()
            if (swipe.leaving) state.remove(entry)
        }
    }
    val message = remember(entry.message) { Announcement() }
    if (!visible) return
    val announce = remember(message) { !message.shown }
    SideEffect { message.shown = true }

    val level = depth.coerceAtMost(2)
    val spread = if (still) level.toFloat() else animateFloatAsState(
        level.toFloat(), spring(stiffness = 340f), label = "Toast stack",
    ).value.coerceIn(0f, 2f)
    val space = if (arrival == null) Modifier.padding(top = 10.dp) else Modifier
    Box(space.onGloballyPositioned { inView = !it.boundsInWindow().isEmpty }.padding(bottom = 10.dp * spread)) {
        for (i in 2 downTo 1) {
            val distance = minOf(spread, i.toFloat())
            if (spread > i - 1) GlassSurface(
                modifier = Modifier.matchParentSize().offset(y = 10.dp * distance)
                    .padding(horizontal = 12.dp * distance),
                material = material,
            ) {}
        }
        val dismiss = { state.remove(entry) }
        val tap = if (depth == 0) Modifier else Modifier.pointerInput(entry) {
            detectTapGestures { expandStack() }
        }
        val entrance = if (arrival == null) Modifier else Modifier.onPlaced { arrival.front = it }.graphicsLayer {
            val fraction = if (still) 1f else (arrival.progress * 1.6f).coerceIn(0f, 1f)
            val remaining = (1f - fraction) * (1f - fraction)
            alpha = 1f - remaining
            scaleX = 1f - 0.065f * remaining
            scaleY = scaleX
            translationY = 12.dp.toPx() * remaining
        }
        GlassSurface(
            modifier = entrance.then(swipe.modifier(still) { val _ = dismiss() }).then(tap)
                .onKeyEvent { it.key == Key.Escape && it.type == KeyEventType.KeyDown && dismiss() }
                .semantics {
                    dismiss { dismiss() }
                    if (depth > 0) expand {
                        expandStack()
                        true
                    }
                },
            material = material,
            press = {
                val t = arrival?.progress ?: 1f
                if (t in 0f..<0.6f) GlassPress(progress = 1f - t / 0.6f) else null
            },
            onBackendChanged = onBackendChanged,
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                ToastMessage(entry, announce) {
                    if (depth > 0) ExpandButton(depth + 1, expandLabel, toggle, expandStack)
                    key(entry) { DismissButton(dismissLabel) { val _ = dismiss() } }
                }
                if (entry.action != null) key(entry) {
                    GlassButton(
                        { val _ = state.activate(entry) },
                        // A service may still hold the action after expiry. Resolve it by entry
                        // identity without touching Foundation's detached clickable node.
                        Modifier.align(Alignment.End).padding(top = 8.dp).semantics {
                            onClick { !swipe.leaving && state.activate(entry) }
                        },
                        enabled = !swipe.leaving,
                        material = CardFrost,
                    ) { BasicText(AnnotatedString(entry.action.label), style = ButtonStyle) }
                }
            }
        }
    }
}

// Keep a single text node across resizes. Move controls below it when the line gets too short.
@Composable
private fun ToastMessage(entry: ToastEntry, announce: Boolean, buttons: @Composable RowScope.() -> Unit) {
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entry.pending) ClockMark()
                BasicText(
                    AnnotatedString(entry.message),
                    Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                        .semantics { if (announce) liveRegion = LiveRegionMode.Polite },
                    style = MessageStyle,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = buttons)
        },
    ) { children, constraints ->
        val controls = children[1].measure(constraints)
        val width = constraints.maxWidth
        val available = width - controls.width
        val stacked = available < 112.dp.toPx() * fontScale
        val text = children[0].measure(constraints.copy(maxWidth = if (stacked) width else available))
        val height = if (stacked) text.height + controls.height else maxOf(text.height, controls.height)
        layout(width, height) {
            text.placeRelative(0, if (stacked) 0 else (height - text.height) / 2)
            controls.placeRelative(available, if (stacked) text.height else (height - controls.height) / 2)
        }
    }
}

@Composable
private fun ExpandButton(count: Int, label: String, toggle: FocusRequester, onClick: () -> Unit) {
    GlassButton(
        onClick, Modifier.padding(end = 8.dp).focusRequester(toggle),
        contentDescription = label, contentPadding = PaddingValues(8.dp),
    ) {
        BasicText(count.toString(), style = ButtonStyle)
        Canvas(Modifier.size(14.dp)) {
            val tip = Offset(center.x, size.height * 0.65f)
            val arm = Offset(size.width * 0.25f, size.height * 0.4f)
            drawLine(Ink, arm, tip, 1.6.dp.toPx(), StrokeCap.Round)
            drawLine(Ink, Offset(size.width - arm.x, arm.y), tip, 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun DismissButton(label: String, onClick: () -> Unit) {
    GlassButton(onClick, contentDescription = label, contentPadding = PaddingValues(12.dp)) {
        Canvas(Modifier.size(16.dp)) {
            val arm = Offset(5.dp.toPx(), 5.dp.toPx())
            val other = Offset(arm.x, -arm.y)
            drawLine(Ink, center - arm, center + arm, 1.8.dp.toPx(), StrokeCap.Round)
            drawLine(Ink, center - other, center + other, 1.8.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun rememberSwipe(): ToastSwipe {
    val scope = rememberCoroutineScope()
    return remember { ToastSwipe(scope) }
}

@Composable
private fun ClockMark() {
    Canvas(Modifier.padding(end = 4.dp).size(18.dp)) {
        val width = 1.6.dp.toPx()
        drawCircle(Ink, radius = center.x - width, style = Stroke(width))
        drawLine(Ink, center, center - Offset(0f, 4.dp.toPx()), width, StrokeCap.Round)
        drawLine(Ink, center, center + Offset(3.dp.toPx(), 1.dp.toPx()), width, StrokeCap.Round)
    }
}
