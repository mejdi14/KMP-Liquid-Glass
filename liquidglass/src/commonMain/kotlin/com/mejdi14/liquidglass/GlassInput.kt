package com.mejdi14.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val FieldMaterial = GlassMaterial.Hybrid.copy(blur = 3.5.dp, tint = Color(0xBAFFFFFF))
private val Ink = Color(0xFF14233D)
private val Selection = TextSelectionColors(Color(0xFF143FA6), Color(0x40235FE6))

/**
 * A single-line editor. Hoist [state] to own text, selection and IME composition. Use
 * [TextFieldState.edit] for external changes. [keyboardOptions] and [onKeyboardAction]
 * go to Foundation's [BasicTextField].
 *
 * Provide a localized [label] and optionally a [clearLabel] to enable a separate clear button.
 * The button returns focus to the editor and invokes [onClear], which defaults to
 * [TextFieldState.clearText]. [readOnly] allows selection and copying.
 * Setting [enabled] to false disables the field. Neither offers clear.
 *
 * [prefix] and [suffix] are small, non-interactive decorations outside the editable value.
 * Include any meaningful units in [label]. The localized [error] remains until cleared by the
 * caller. Showing an error starts one shake. Change [validationEvent] for each subsequent
 * failed submission, even when the words stay the same. Editing or translating the message
 * alone never replays the motion. [LocalGlassPreferences] can suppress all decorative motion.
 *
 * [modifier] applies to the whole column, 288 dp wide by default. [onBackendChanged] reports
 * the actual field renderer as in [GlassSurface].
 */
@Composable
public fun GlassInput(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    clearLabel: String? = null,
    onClear: () -> Unit = state::clearText,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    error: String? = null,
    validationEvent: Int = 0,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    require(label.isNotBlank()) { "GlassInput needs an accessible label" }
    require(clearLabel == null || clearLabel.isNotBlank()) { "Supply a name for the clear button" }
    val focus = remember { FocusRequester() }
    val hasText by remember(state) { derivedStateOf { state.text.isNotEmpty() } }
    val clear = clearLabel?.takeIf { enabled && !readOnly && hasText }
    val still = !enabled || LocalGlassPreferences.current.reducedMotion
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val separation = with(LocalDensity.current) { 56.dp.toPx() }
    val target = if (clear == null) 1f else 0f
    val merge = if (still) null else key(state) {
        animateFloatAsState(target, spring(dampingRatio = 0.9f, stiffness = 420f), label = "Clear droplet")
    }
    val progress = { merge?.value?.coerceIn(0f, 1f) ?: target }
    val failure = if (error == null) null else failureMotion(state, validationEvent, still)
    Column(
        modifier.width(288.dp).shake(failure),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FieldCaption(label)
        Row(
            Modifier.actionLens(
                FieldMaterial,
                progress = progress,
                press = {
                    if (still || interactions.press == null) null else {
                        val shift = when {
                            !rtl -> 0f
                            clear != null -> separation
                            else -> separation * (1f - progress())
                        }
                        GlassPress(interactions.position + Offset(shift, 0f))
                    }
                },
                onBackendChanged = onBackendChanged,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val outline = if (error == null) Modifier else {
                Modifier.border(1.dp, Color(0xFF9B1C32), RoundedCornerShape(24.dp))
            }
            CompositionLocalProvider(LocalTextSelectionColors provides Selection) {
                BasicTextField(
                    state = state,
                    modifier = Modifier.weight(1f).glassFocusRing(interactions).then(outline)
                        .focusRequester(focus).semantics {
                            contentDescription = label
                            if (error != null) error(error)
                        },
                    enabled = enabled,
                    readOnly = readOnly,
                    textStyle = TextStyle(color = if (enabled) Ink else Color(0xFF354255), fontSize = 16.sp),
                    cursorBrush = SolidColor(Selection.handleColor),
                    keyboardOptions = keyboardOptions,
                    onKeyboardAction = if (enabled && !readOnly) onKeyboardAction else null,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    interactionSource = source,
                    decorator = { editor -> FieldContent(prefix, suffix, editor) },
                )
            }
            if (clear != null) key(state) {
                ClearButton(clear, progress) {
                    if (state.text.isNotEmpty()) {
                        focus.requestFocus()
                        onClear()
                    }
                }
            } else if (merge != null) {
                // Remove the button immediately, but keep the suffix on the retreating end cap.
                Layout(content = {}) { _, constraints ->
                    val width = (separation * (1f - progress())).roundToInt()
                    layout(constraints.constrainWidth(width), 0) {}
                }
            }
        }
        if (error != null) FieldCaption(error, failure)
    }
}

@Composable
private fun FieldContent(
    prefix: (@Composable () -> Unit)?,
    suffix: (@Composable () -> Unit)?,
    editor: @Composable () -> Unit,
) {
    Row(
        Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (prefix != null) Box(Modifier.clearAndSetSemantics {}) { prefix() }
        Box(Modifier.weight(1f)) { editor() }
        if (suffix != null) Box(Modifier.clearAndSetSemantics {}) { suffix() }
    }
}

@Composable
private fun failureMotion(state: TextFieldState, event: Int, still: Boolean): () -> Float {
    // Changing policy can end an event, never replay it.
    val progress = remember(state, event) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(progress, still) {
        if (still) progress.snapTo(1f)
        else if (progress.value < 1f) progress.animateTo(1f, tween(200, easing = LinearEasing))
    }
    return { if (still) 1f else progress.value }
}

// Translate the picture only. Never move a target under a pointer during validation.
private fun Modifier.shake(failure: (() -> Float)?): Modifier =
    if (failure == null) this else drawWithContent {
        val dx = 2.dp.toPx() * sin(failure() * 4f * PI).toFloat()
        translate(left = dx.roundToInt().toFloat()) { this@drawWithContent.drawContent() }
    }

@Composable
private fun ClearButton(label: String, progress: () -> Float, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled = true)
    Canvas(
        Modifier.padding(start = 8.dp).size(48.dp)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .glassFocusRing(interactions),
    ) {
        val alpha = (1f - 1.5f * progress()).coerceAtLeast(0f)
        val ink = Ink.copy(alpha = alpha)
        if (interactions.press != null || interactions.hovered) {
            drawCircle(Ink.copy(alpha = if (interactions.press != null) 0.16f else 0.07f))
        }
        val arm = 6.dp.toPx()
        val stroke = 2.dp.toPx()
        drawLine(ink, center - Offset(arm, arm), center + Offset(arm, arm), stroke, StrokeCap.Round)
        drawLine(ink, center - Offset(arm, -arm), center + Offset(arm, -arm), stroke, StrokeCap.Round)
    }
}

// Compose Web 1.13 does not map SemanticsProperties.Error into the browser accessibility tree.
internal expect val exposeInputErrorCaption: Boolean

@Composable
private fun FieldCaption(text: String, failure: (() -> Float)? = null) {
    val invalid = failure != null
    val rise = if (failure == null) Modifier else Modifier.drawWithContent {
        val remaining = 1f - failure()
        translate(top = (6.dp.toPx() * remaining * remaining).roundToInt().toFloat()) {
            this@drawWithContent.drawContent()
        }
    }
    val caption = if (invalid && exposeInputErrorCaption) {
        rise.semantics { liveRegion = LiveRegionMode.Polite }
    } else {
        // The editor already exposes the label and, on native targets, the error.
        rise.clearAndSetSemantics {}
    }
    BasicText(
        text,
        caption
            .background(if (invalid) Color(0xFFFFECEC) else Color(0xEEF9FAFE), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = TextStyle(
            color = if (invalid) Color(0xFF8A142A) else Ink,
            fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp,
        ),
    )
}
