package com.mejdi14.liquidglass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified

/** Physical edge of the host, or a ring expanding from its center. Independent of reading direction. */
public enum class GlassSweepOrigin {
    /** Travel down. */
    Top,
    /** Travel up. */
    Bottom,
    /** Travel right. */
    Left,
    /** Travel left. */
    Right,
    /** Travel radially outwards. */
    Center,
}

/**
 * Four specified colors from the trailing wake to the leading rim. Defaults to indigo through mint.
 * Alpha controls how much of each color washes over the bending scene.
 */
@Immutable
public data class GlassSweepColors(
    public val deep: Color = Color(0xFF4424A6),
    public val vivid: Color = Color(0xFF4064FF),
    public val light: Color = Color(0xFF3DDFF7),
    public val pale: Color = Color(0xFFD8FFF3),
) {
    init {
        require(deep.isSpecified && vivid.isSpecified && light.isSpecified && pale.isSpecified)
    }
}

/**
 * Hoist one instance per sweep host. Call operations on the UI thread. The caller owns the job,
 * its cancellation and the destination. An in-flight transition is deliberately not saveable.
 */
@Stable
public class GlassSweepState {
    private var canAnimate: (() -> Boolean)? = null
    private var current by mutableStateOf<SweepTurn?>(null)

    /** True from acceptance through the end of the reveal, including time spent waiting for work. */
    public val isRunning: Boolean get() = current != null

    /** Fraction of the animation, from 0 to 1. Zero while waiting, after cancellation and at rest. */
    public var progress: Float by mutableFloatStateOf(0f)
        private set

    /**
     * Reserve a turn. Returns null when detached or busy, even on a second click in the same frame.
     * Report work completion on the returned request. On success, [onChange] runs once at the end
     * of the gather, or synchronously on success when motion is unavailable. Switch content there,
     * using a loading view if necessary. Failure or cancellation before that point discards it.
     */
    public fun begin(
        origin: GlassSweepOrigin = GlassSweepOrigin.Top,
        colors: GlassSweepColors = GlassSweepColors(),
        onChange: () -> Unit,
    ): GlassSweepRequest? {
        if (canAnimate == null || isRunning) return null
        val request = GlassSweepRequest(this)
        current = SweepTurn(request, origin, colors, onChange)
        return request
    }

    /** Invalidate pending results or stop a reveal. Never rolls back a delivered change. */
    public fun cancel() {
        current = null
        progress = 0f
    }

    internal fun attach(canAnimate: () -> Boolean) {
        check(this.canAnimate == null) { "A GlassSweepState can only drive one host" }
        this.canAnimate = canAnimate
    }

    internal fun detach() {
        canAnimate = null
        cancel()
    }

    internal val animation: SweepTurn? get() = current?.takeIf { it.succeeded }

    internal fun complete(request: GlassSweepRequest, success: Boolean) {
        val turn = current ?: return
        if (turn.request !== request || turn.succeeded) return
        if (!success) return cancel()
        turn.succeeded = true
        if (canAnimate?.invoke() != true) advance(turn, 1f)
    }

    internal fun advance(turn: SweepTurn, fraction: Float) {
        if (animation !== turn) return
        progress = fraction.coerceIn(progress, 1f)
        if (progress < GatherFraction) return
        // Consume before calling out. A change can cancel, start a new turn or remove the host.
        val deliver = turn.change
        turn.change = null
        try {
            deliver?.invoke()
        } catch (failure: Throwable) {
            if (current === turn) cancel()
            throw failure
        }
        if (progress == 1f && current === turn) cancel()
    }
}

/** Only the first result of a still-current request counts. Late or duplicate results are ignored. */
public class GlassSweepRequest internal constructor(private val state: GlassSweepState) {
    /** Start the gather, or deliver the change immediately if animation is unavailable. */
    public fun succeed(): Unit = state.complete(this, true)

    /** Keep the existing content and permit another attempt. */
    public fun fail(): Unit = state.complete(this, false)
}

internal const val GatherFraction = 0.2f

internal class SweepTurn(
    val request: GlassSweepRequest,
    val origin: GlassSweepOrigin,
    val colors: GlassSweepColors,
    var change: (() -> Unit)?,
) {
    var succeeded by mutableStateOf(false)
}
