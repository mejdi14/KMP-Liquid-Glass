package com.mejdi14.liquidglass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Phase of one caller-owned action. */
public enum class GlassActionStatus {
    /** Ready to start. */
    Idle,
    /** An attempt is in flight. */
    Pending,
    /** Complete until the host resets the action. */
    Succeeded,
    /** Ready to retry. */
    Failed,
}

/**
 * Localized visible and accessible names. Use [failed] to explain the error and offer retry.
 * All four labels must contain text.
 */
@Immutable
public data class GlassActionLabels(
    public val idle: String,
    public val pending: String,
    public val succeeded: String,
    public val failed: String,
) {
    init {
        require(idle.isNotBlank() && pending.isNotBlank() && succeeded.isNotBlank() && failed.isNotBlank())
    }

    internal operator fun get(status: GlassActionStatus): String = when (status) {
        GlassActionStatus.Idle -> idle
        GlassActionStatus.Pending -> pending
        GlassActionStatus.Succeeded -> succeeded
        GlassActionStatus.Failed -> failed
    }
}

/**
 * Hoist one instance per action. Call operations on the UI thread, including completion.
 * The host owns the job and its cancellation. No automatic retry or timeout runs here.
 */
@Stable
public class GlassActionState {
    /** Observable phase, initially [GlassActionStatus.Idle]. */
    public var status: GlassActionStatus by mutableStateOf(GlassActionStatus.Idle)
        private set

    private var current: GlassActionAttempt? = null

    // A reset can interrupt a confirmation gesture even when the phase stays Idle.
    internal var resetId: Int by mutableIntStateOf(0)
        private set

    /**
     * Start or retry synchronously. Returns null while pending or successful, even before
     * recomposition. The button calls this itself. Use it directly for an external trigger.
     */
    public fun begin(): GlassActionAttempt? {
        if (!status.canStart) return null
        status = GlassActionStatus.Pending
        return GlassActionAttempt(this).also { current = it }
    }

    /** Return to idle and ignore this attempt's future results. Cancel any host job separately. */
    public fun reset() {
        current = null
        resetId++
        status = GlassActionStatus.Idle
    }

    internal fun finish(attempt: GlassActionAttempt, result: GlassActionStatus) {
        if (attempt !== current) return
        current = null
        status = result
    }
}

internal val GlassActionStatus.canStart: Boolean
    get() = this == GlassActionStatus.Idle || this == GlassActionStatus.Failed

/** One result handle. Only the first completion before [GlassActionState.reset] takes effect. */
public class GlassActionAttempt internal constructor(private val owner: GlassActionState) {
    /** Finish successfully and block further activation until reset. */
    public fun succeed(): Unit = owner.finish(this, GlassActionStatus.Succeeded)

    /** Show the failure label and allow another attempt. */
    public fun fail(): Unit = owner.finish(this, GlassActionStatus.Failed)
}
