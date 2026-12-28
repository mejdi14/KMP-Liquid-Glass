package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.LocalGlassPreferences

private const val SampleTrip = "Sunset sail"
private const val SampleDuration = "45"
private enum class DurationStatus { Unchecked, Invalid, Confirmed }

@Composable
internal fun InputDemo(pan: () -> Float) {
    // Keep edits local to this example, out of the gallery's saved state.
    val trip = remember { TextFieldState(SampleTrip) }
    val duration = remember { TextFieldState(SampleDuration) }
    var status by remember(duration.text.toString()) { mutableStateOf(DurationStatus.Unchecked) }
    var failures by remember { mutableIntStateOf(0) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    val focus = LocalFocusManager.current
    val durationFocus = remember { FocusRequester() }

    fun checkDuration() {
        if ((duration.text.toString().toIntOrNull() ?: 0) in 1..180) {
            status = DurationStatus.Confirmed
            focus.clearFocus()
        } else {
            status = DurationStatus.Invalid
            failures++
            durationFocus.requestFocus()
        }
    }

    GalleryStage(pan) {
        Column(
            Modifier.width(408.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            GlassInput(trip, label = "Trip name", modifier = Modifier.fillMaxWidth())
            GlassInput(
                state = duration,
                label = "Duration in minutes",
                // Keep both fields in place when the validation message rises in.
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).focusRequester(durationFocus),
                clearLabel = "Clear duration",
                prefix = { ClockIcon() },
                suffix = { Text("min", style = MaterialTheme.typography.labelLarge) },
                error = if (status == DurationStatus.Invalid) "Enter 1 to 180 minutes." else null,
                validationEvent = failures,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                onKeyboardAction = { checkDuration() },
                onBackendChanged = { backend = it },
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterVertically)) {
            BackendBadge(LocalGlassPreferences.current, backend)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val target = Modifier.heightIn(min = 48.dp)
            if (status == DurationStatus.Confirmed) {
                Text(
                    "Duration confirmed",
                    Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                FilledTonalButton(::checkDuration, target) { Text("Check duration") }
            }
            TextButton(
                onClick = {
                    trip.setTextAndPlaceCursorAtEnd(SampleTrip)
                    duration.setTextAndPlaceCursorAtEnd(SampleDuration)
                    status = DurationStatus.Unchecked
                    focus.clearFocus()
                },
                modifier = target,
            ) { Text("Reset") }
        }
    }
}

@Composable
private fun ClockIcon() {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.8.dp.toPx()
        drawCircle(ink, size.minDimension / 2f - stroke, style = Stroke(stroke))
        drawLine(ink, center, center - Offset(0f, 4.dp.toPx()), stroke, StrokeCap.Round)
        drawLine(ink, center, center + Offset(3.dp.toPx(), 2.dp.toPx()), stroke, StrokeCap.Round)
    }
}
