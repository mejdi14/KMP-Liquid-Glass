package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A request to close a [GlassDialog] without confirming its action. */
public enum class GlassDialogDismissReason {
    /** The safe action labeled by the caller. */
    Cancel,
    /** A press on the dimmed background of a non-alert dialog. */
    Outside,
    /** Escape or Command-period. */
    Escape,
    /** Platform Back or the Back key. */
    Back,
    /** The accessibility dismiss action. */
    Accessibility,
}

/** Coalesce competing input until the owner has had a chance to accept or reject a request. */
internal class DialogSession {
    var pending by mutableStateOf(false)
        private set
    private var active = true

    fun dismiss(reason: GlassDialogDismissReason, alert: Boolean, request: (GlassDialogDismissReason) -> Unit): Boolean {
        if (alert && reason == GlassDialogDismissReason.Outside) return false
        return dispatch { request(reason) }
    }

    fun confirm(enabled: Boolean, action: () -> Unit): Boolean = enabled && dispatch(action)

    fun resume() { pending = false }
    fun close() { active = false }

    private inline fun dispatch(action: () -> Unit): Boolean {
        if (!active || pending) return false
        pending = true
        action()
        return true
    }
}
