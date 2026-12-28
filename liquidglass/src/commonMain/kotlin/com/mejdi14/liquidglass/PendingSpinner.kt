package com.mejdi14.liquidglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalWindowInfo

internal class PendingSpinner {
    private var placed by mutableStateOf(false)
    private var clipped by mutableStateOf(true)
    val visible get() = placed && !clipped

    // A scroll parent can clip the mark while its coordinates are still in the window.
    val visibility = Modifier
        .onVisibilityChanged(minFractionVisible = 0f) { placed = it }
        .onGloballyPositioned { clipped = it.boundsInWindow().isEmpty }

    var angle by mutableFloatStateOf(0f)
        private set

    suspend fun rotate() {
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                angle = (angle + (now - previous) * 360f / 1_000_000_000f) % 360f
                previous = now
            }
        }
    }
}

@Composable
internal fun rememberPendingSpinner(status: GlassActionStatus, still: Boolean): PendingSpinner? {
    if (status != GlassActionStatus.Pending || still) return null
    val spinner = remember { PendingSpinner() }
    if (spinner.visible && LocalWindowInfo.current.isWindowFocused) {
        LaunchedEffect(spinner) { spinner.rotate() }
    }
    return spinner
}
