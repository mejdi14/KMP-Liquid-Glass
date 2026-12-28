package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One binding to a hoisted action. Reset invalidates even a release in the same frame. */
internal class SlideConfirmation(
    private val state: GlassActionState,
    private val threshold: Float,
    private val onConfirm: (GlassActionAttempt) -> Unit,
) {
    init {
        require(threshold > 0f && threshold <= 1f) { "Expected a release threshold in (0, 1]" }
    }

    private val resetId = state.resetId
    private val ready get() = state.resetId == resetId && state.status == GlassActionStatus.Idle
    var dragging by mutableStateOf(false)
        private set
    var fraction by mutableFloatStateOf(0f)
        private set

    fun start(): Boolean {
        if (!ready || dragging) return false
        dragging = true
        fraction = 0f
        return true
    }

    fun move(progress: Float) {
        if (!dragging) return
        if (!ready || !progress.isFinite()) return cancel()
        fraction = progress.coerceIn(0f, 1f)
        if (fraction == 1f) confirm()
    }

    fun release() {
        if (dragging && fraction >= threshold) confirm() else cancel()
    }

    fun cancel() {
        dragging = false
    }

    /** The same synchronous claim protects keyboard, semantic action and pointer input. */
    fun confirm(): Boolean {
        cancel()
        if (!ready) return false
        val attempt = state.begin() ?: return false
        onConfirm(attempt)
        return true
    }
}
