package com.mejdi14.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.TimeSource

internal val MenuFrost = GlassMaterial.Frosted.copy(tint = Color(0xB0FFFFFF))

/**
 * A controlled list of commands. Make [trigger] a focusable [GlassButton] or [GlassButtonGroup]
 * and set [expanded] to true from its click. The outer [modifier] wraps that single trigger.
 * By default the whole trigger anchors the panel. For just one action, collect its
 * [GlassButtonAction.onAnchorChanged] into state and return those root bounds from [actionAnchor].
 * Return null while the action is absent. Losing the anchor removes the panel immediately.
 *
 * Set [expanded] to false in [onDismissRequest]. For [GlassMenuDismissReason.Command] this runs
 * before the item's callback. Only one command can run per opening. External closure is silent.
 * Empty [items] show no panel. Use unique, stable lazy-list keys (saveable on Android).
 * For a persistent choice use [GlassSelect].
 *
 * Up and Down wrap among enabled items. Home, End and typing a prefix move focus.
 * Enter and Space run the focused command. Outside presses, Escape, Tab, Back and accessibility
 * dismissal request closure. Focus returns to the attached trigger after the exit transition.
 *
 * Install [GlassOverlayHost] around the screen for backdrop replay. The 232 dp menu flips above
 * when needed, shrinks to the safe viewport and scrolls up to 336 dp. Use a light [material]
 * for dark ink. [onBackendChanged] reports the menu renderer during drawing.
 */
@Composable
public fun <K : Any> GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: (GlassMenuDismissReason) -> Unit,
    items: List<GlassMenuItem<K>>,
    modifier: Modifier = Modifier,
    actionAnchor: (() -> Rect?)? = null,
    material: GlassMaterial = MenuFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
    trigger: @Composable () -> Unit,
) {
    val open = expanded && items.isNotEmpty()
    val rows = items.toList()
    val latest by rememberUpdatedState(rows)
    val dismiss by rememberUpdatedState(onDismissRequest)
    val session = remember(open) { if (open) MenuSession(rows) else null }
    if (session != null) {
        DisposableEffect(session) { onDispose { session.close() } }
        SideEffect { session.reconcile(rows) }
    }
    val clock = remember { TimeSource.Monotonic.markNow() }
    val activate: (K?) -> Unit = { key -> session?.dispatch(latest, key, dismiss) }
    val connection = ConnectedPanel(
        tint = material.tint.takeOrElse { Color.White },
        matchAnchorWidth = false,
        onKeyEvent = { event ->
            session?.handleKey(event, latest, clock.elapsedNow().inWholeMilliseconds, activate, dismiss) == true
        },
    )
    AnchoredOverlay(
        expanded = open, onDismissRequest = onDismissRequest, trigger = trigger, modifier = modifier,
        connection = connection, actionAnchor = actionAnchor, dismissOnAnchorLoss = true,
    ) { progress ->
        val radius = material.cornerRadius.takeIf { it.value > 0f }?.coerceAtMost(24.dp) ?: 0.dp
        val shape = RoundedCornerShape(radius)
        GlassSurface(
            modifier = Modifier.width(232.dp).background(Color(0xE6FFFFFF), shape),
            material = material, cornerRadius = radius, onBackendChanged = onBackendChanged,
        ) {
            val index = rows.indexOfFirst { it.key == session?.focused }
            ConnectedList(rows, index, progress, shape, { it.key }) { position, item ->
                if (position > 0 && item.separatorBefore) {
                    Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        .height(1.dp).background(Color(0x33132441)))
                }
                MenuRow(
                    item, position == index,
                    onFocus = { session?.focus(item.key) },
                    onClick = { activate(item.key) },
                )
            }
        }
    }
}

internal fun <K : Any> MenuSession<K>.handleKey(
    event: KeyEvent,
    rows: List<GlassMenuEntry<K>>,
    millis: Long,
    activate: (K?) -> Unit,
    dismiss: (GlassMenuDismissReason) -> Unit,
): Boolean {
    if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    val down = event.type == KeyEventType.KeyDown
    when (event.key) {
        Key.DirectionDown, Key.DirectionUp -> if (down) move(rows, forward = event.key == Key.DirectionDown)
        Key.MoveHome, Key.MoveEnd -> if (down) move(rows, forward = event.key == Key.MoveHome, edge = true)
        Key.Enter, Key.NumPadEnter, Key.Spacebar -> if (down) activate(focused)
        Key.Tab -> if (down) dismiss(GlassMenuDismissReason.Tab)
        else -> {
            val code = event.utf16CodePoint
            if (code !in 1..0xFFFD || code.toChar().isISOControl() || code.toChar().isWhitespace()) return false
            if (down) type(rows, code.toChar(), millis)
        }
    }
    return true
}

@Composable
internal fun MenuRow(
    item: GlassMenuEntry<*>,
    focused: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = focused,
) {
    val requester = remember { FocusRequester() }
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, item.enabled)
    LaunchedEffect(requestFocus) { if (requestFocus && item.enabled) requester.requestFocus() }
    val command = item as? GlassMenuItem
    val role = when (item) {
        is GlassMenuCheck -> Role.Checkbox
        is GlassMenuRadio -> Role.RadioButton
        else -> Role.Button
    }
    val ink = when {
        !item.enabled -> Color(0xFF38465B)
        command?.destructive == true -> Color(0xFF8A142B)
        else -> Color(0xFF132441)
    }
    val background = when {
        interactions.press != null -> Color(0xFFC6DAFF)
        interactions.hovered -> Color(0xFFCFE3FA)
        focused -> Color(0xFFE0EAFF)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(16.dp)
    val decoration = Modifier.clearAndSetSemantics {}.alpha(if (item.enabled) 1f else 0.55f)
    Row(
        modifier.fillMaxWidth().clip(shape).background(background)
            .then(if (requestFocus) Modifier.border(1.5.dp, Color(0xFF1747A8), shape) else Modifier)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) onFocus() }
            .clickable(source, indication = null, enabled = item.enabled, role = role, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        command?.leading?.let { Box(decoration.widthIn(max = 24.dp)) { it() } }
        BasicText(
            item.label, Modifier.weight(1f),
            style = TextStyle(color = ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        )
        command?.trailing?.let { Box(decoration.widthIn(max = 72.dp)) { it() } }
        if (command == null) MenuMark(item, decoration, ink)
    }
}
