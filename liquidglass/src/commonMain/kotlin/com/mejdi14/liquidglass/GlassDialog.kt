package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

private val DialogFrost = GlassMaterial.Frosted.copy(cornerRadius = 38.dp, tint = Color(0xB0FFFFFF))
private val DialogInk = Color(0xFF152239)
private val QuietAction = GlassMaterial.Clear.copy(tint = Color(0xA6FFFFFF))
private val PrimaryAction = GlassMaterial.Tinted.copy(tint = Color(0xF01746BF), highlight = 0.35f)

/**
 * A controlled modal with a localized [title], [content] and two explicit actions. Set [visible]
 * to false to accept [onDismissRequest] or close after [onConfirm]. Only [confirmLabel] invokes
 * [onConfirm], and only when [confirmEnabled]. [destructive] colors that action red.
 *
 * An [alert] ignores outside presses and announces its title assertively. Focus starts on
 * [cancelLabel] unless [initialFocus] points to a focusable child of [content]. Escape,
 * Command-period, Back and accessibility dismissal request cancellation in either mode.
 * Install a [GlassOverlayHost] around the screen for same-root glass and focus restoration.
 * Set [returnFocus] to the opener for nested focus groups or pointer-only launches.
 * Without a host, a focusable popup uses opaque Compose and explicit [returnFocus].
 *
 * [modifier] applies to the centered panel, up to 448 dp wide (320 dp for alerts). The body
 * scrolls within the safe viewport. Bound any nested scrolling lists. Hoist form values and
 * handle editor IME actions in [content]. The default frosted [material] suits dark ink.
 * [onBackendChanged] reports the panel's actual rendering backend during drawing.
 */
@Composable
public fun GlassDialog(
    visible: Boolean,
    onDismissRequest: (GlassDialogDismissReason) -> Unit,
    title: String,
    cancelLabel: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    alert: Boolean = false,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    initialFocus: FocusRequester? = null,
    returnFocus: FocusRequester? = null,
    material: GlassMaterial = DialogFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    val transition = if (LocalGlassPreferences.current.reducedMotion) null
        else updateTransition(visible, label = "Dialog")
    val progress = transition?.animateFloat(
        transitionSpec = {
            if (targetState) spring(dampingRatio = 0.7f, stiffness = 420f, visibilityThreshold = 0.001f)
            else tween(150)
        },
        label = "Rise",
    ) { if (it) 1f else 0f } ?: rememberUpdatedState(1f)
    if (!visible && transition?.currentState != true && transition?.isRunning != true) return
    require(title.isNotBlank() && cancelLabel.isNotBlank() && confirmLabel.isNotBlank()) {
        "Supply a dialog title and two named actions"
    }

    val session = remember(visible) { DialogSession() }
    DisposableEffect(session) { onDispose { session.close() } }
    // A caller can reject dismissal (for instance, a form with unsaved edits).
    if (session.pending) SideEffect { session.resume() }
    fun dismiss(reason: GlassDialogDismissReason) {
        if (visible) session.dismiss(reason, alert, onDismissRequest)
    }
    GlassOverlay(null, { dismiss(GlassDialogDismissReason.Back) }, returnFocus) { top ->
        val active = top && visible
        val focus = remember { DialogFocus() }
        DialogLayer(top, active, progress, ::dismiss) {
            val semantics = if (active) Modifier.semantics {
                dialog()
                paneTitle = title
                if (alert) liveRegion = LiveRegionMode.Assertive
                dismiss { session.dismiss(GlassDialogDismissReason.Accessibility, alert, onDismissRequest) }
            } else Modifier.clearAndSetSemantics {}
            GlassSurface(
                modifier = modifier.widthIn(max = if (alert) 320.dp else 448.dp).fillMaxWidth()
                    .graphicsLayer {
                        val fraction = progress.value
                        scaleX = 0.88f + 0.12f * fraction
                        scaleY = scaleX
                        // Bring the frost up early so background labels recede before the title settles.
                        alpha = (fraction * 2.2f).coerceIn(0f, 1f)
                    }
                    .pointerInput(Unit) {} // Empty areas of the panel also shield the scrim.
                    .then(semantics),
                material = material,
                onBackendChanged = onBackendChanged,
            ) {
                val radius = material.cornerRadius.takeIf { it.value > 0f } ?: 0.dp
                BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius))) {
                    DialogLayout(title, constraints.maxHeight, focus, active, content) {
                        DialogActions(
                            focus, cancelLabel, confirmLabel, confirmEnabled, destructive,
                            cancel = { if (active) dismiss(GlassDialogDismissReason.Cancel) },
                            confirm = { if (active) session.confirm(confirmEnabled, onConfirm) },
                        )
                    }
                    // Let the controls subscribe to focus interactions before requesting focus.
                    if (active && !focus.inside) LaunchedEffect(focus) { focus.enter(initialFocus) }
                }
            }
        }
    }
}

@Composable
private fun DialogLayer(
    top: Boolean,
    active: Boolean,
    progress: State<Float>,
    dismiss: (GlassDialogDismissReason) -> Unit,
    panel: @Composable () -> Unit,
) {
    val request by rememberUpdatedState(dismiss)
    if (LocalNavigationEventDispatcherOwner.current != null) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = top,
            onBackCompleted = { if (active) request(GlassDialogDismissReason.Back) },
        )
    }
    Box(Modifier.fillMaxSize().onPreviewKeyEvent {
        if (!active) return@onPreviewKeyEvent true
        val reason = when {
            it.key == Key.Back -> GlassDialogDismissReason.Back
            it.key == Key.Escape || (it.key == Key.Period && it.isMetaPressed) -> GlassDialogDismissReason.Escape
            else -> return@onPreviewKeyEvent false
        }
        // Consume key repeat. Closing on release also keeps the up event out of the parent.
        if (it.type == KeyEventType.KeyUp) request(reason)
        true
    }) {
        Box(Modifier.matchParentSize().drawBehind {
            drawRect(Color(0xFF081530), alpha = 0.42f * progress.value.coerceIn(0f, 1f))
        }.pointerInput(active) {
            awaitEachGesture {
                awaitFirstDown().consume()
                if (active) request(GlassDialogDismissReason.Outside)
            }
        })
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) { panel() }
        // Keep the entire pointer stream out of closing controls, including arbitrary body content.
        if (!active) Box(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}

/** Focus requesters on the two scroll groups remember the active child across nested overlays. */
private class DialogFocus {
    val panel = FocusRequester()
    val body = FocusRequester()
    val first = FocusRequester()
    val cancel = FocusRequester()
    val confirm = FocusRequester()
    var inside by mutableStateOf(false)
        private set
    private var saved = false
    private var entered = false

    fun enter(initial: FocusRequester?) {
        if (inside) return
        if (saved) {
            saved = false
            if (panel.restoreFocusedChild()) return
        }
        // Losing a disabled or removed target must leave an operable way out.
        if (entered || initial?.requestFocus() != true) cancel.requestFocus()
        entered = true
    }

    fun boundary(active: Boolean): Modifier = Modifier.focusRequester(panel).onFocusChanged {
        inside = it.hasFocus
    }.focusProperties {
        onExit = {
            if (!active || requestedFocusDirection == FocusDirection.Enter) {
                body.saveFocusedChild()
                saved = panel.saveFocusedChild()
            } else {
                when (requestedFocusDirection) {
                    FocusDirection.Next -> if (!first.requestFocus()) cancel.requestFocus()
                    FocusDirection.Previous -> if (!confirm.requestFocus()) cancel.requestFocus()
                }
                cancelFocusChange()
            }
        }
    }
}

@Composable
private fun DialogLayout(
    title: String,
    viewportHeight: Int,
    focus: DialogFocus,
    active: Boolean,
    content: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    // Pin title and actions around a scrolling body. If the IME or very large text leaves
    // less than a usable line of content, the entire column can scroll as well.
    Layout(
        modifier = focus.boundary(active).verticalScroll(rememberScrollState()).padding(14.dp),
        content = {
            BasicText(
                title, Modifier.padding(8.dp).semantics { heading() },
                style = TextStyle(DialogInk, 20.sp, FontWeight.SemiBold, lineHeight = 26.sp),
            )
            Column(
                Modifier.focusRequester(focus.body).verticalScroll(rememberScrollState())
                    .focusRequester(focus.first).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
            Box(Modifier.padding(top = 10.dp)) { actions() }
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val full = Constraints.fixedWidth(width)
        val heading = children[0].measure(full)
        val footer = children[2].measure(full)
        val available = viewportHeight - 28.dp.roundToPx() - heading.height - footer.height
        val body = children[1].measure(full.copy(maxHeight = available.coerceAtLeast(88.dp.roundToPx())))
        layout(width, heading.height + body.height + footer.height) {
            heading.place(0, 0)
            body.place(0, heading.height)
            footer.place(0, heading.height + body.height)
        }
    }
}

@Composable
private fun DialogActions(
    focus: DialogFocus,
    cancelLabel: String,
    confirmLabel: String,
    enabled: Boolean,
    destructive: Boolean,
    cancel: () -> Unit,
    confirm: () -> Unit,
) {
    val label = TextStyle(DialogInk, 16.sp, FontWeight.SemiBold, textAlign = TextAlign.Center)
    val padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    Layout(content = {
        GlassButton(
            cancel, Modifier.focusRequester(focus.cancel).focusProperties { canFocus = true },
            material = QuietAction, contentPadding = padding,
        ) {
            BasicText(cancelLabel, style = label)
        }
        GlassButton(
            confirm, Modifier.focusRequester(focus.confirm), enabled,
            material = if (destructive || !enabled) QuietAction else PrimaryAction,
            contentPadding = padding,
        ) {
            val ink = if (!enabled) DialogInk else if (destructive) Color(0xFF97112A) else Color.White
            BasicText(confirmLabel, style = label.copy(color = ink))
        }
    }) { children, constraints ->
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val half = (width - gap) / 2
        val stacked = children.any { it.maxIntrinsicWidth(Constraints.Infinity) > half }
        val slot = Constraints.fixedWidth(if (stacked) width else half)
        val safe = children[0].measure(slot)
        val primary = children[1].measure(slot)
        val height = if (stacked) primary.height + gap + safe.height else maxOf(primary.height, safe.height)
        layout(width, height) {
            safe.placeRelative(0, height - safe.height)
            primary.placeRelative(width - primary.width, 0)
        }
    }
}
