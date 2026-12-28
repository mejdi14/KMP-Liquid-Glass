package com.mejdi14.liquidglass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf

/** A localized button. The host removes its message before calling [onClick], at most once. */
@Immutable
public class GlassToastAction(public val label: String, public val onClick: () -> Unit) {
    init {
        require(label.isNotBlank()) { "A toast action needs a label" }
    }
}

/**
 * A bounded queue for one toast host. Remember an instance per screen or window and call its
 * operations on the UI thread. IDs belong to this instance. New arrivals go in front and evict
 * the oldest entry, including a pending one, when [capacity] (five by default) is full.
 *
 * The queue owns no jobs. Keep it across host removal to present the messages again with fresh
 * timers. Use [dismissAll] to discard them. The caller owns any pending work and its cancellation.
 */
@Stable
public class GlassToastState(private val capacity: Int = 5) {
    init {
        require(capacity > 0) { "Toast capacity must be positive" }
    }

    private var nextId = 0L
    private val queue = mutableStateListOf<ToastEntry>()
    internal val entries: List<ToastEntry> get() = queue.toList()

    /** Number of messages including those covered by the newest toast. */
    public val size: Int get() = queue.size

    /**
     * Return a stable ID for a localized [message]. [durationMillis] is positive visible time
     * (five seconds by default). Use [Long.MAX_VALUE] for persistent messages. [pending] holds
     * the toast until updated or removed. Describe the ongoing work in the message itself.
     */
    public fun show(
        message: String,
        durationMillis: Long = 5_000L,
        pending: Boolean = false,
        action: GlassToastAction? = null,
    ): Long {
        val entry = ToastEntry(++nextId, message, durationMillis, pending, action)
        if (queue.size == capacity) queue.removeAt(queue.lastIndex)
        queue.add(0, entry)
        return entry.id
    }

    /**
     * Replace all content in place and restart visible time. By default this completes pending
     * work, removes any old action and starts a five-second timeout. Returns false for a stale ID.
     */
    public fun update(
        id: Long,
        message: String,
        durationMillis: Long = 5_000L,
        pending: Boolean = false,
        action: GlassToastAction? = null,
    ): Boolean {
        val index = queue.indexOfFirst { it.id == id }
        if (index < 0) return false
        queue[index] = ToastEntry(id, message, durationMillis, pending, action)
        return true
    }

    /** Remove one entry without invoking its action. Returns false if already absent. */
    public fun dismiss(id: Long): Boolean {
        val index = queue.indexOfFirst { it.id == id }
        if (index < 0) return false
        queue.removeAt(index)
        return true
    }

    /** Remove all entries without invoking any action. IDs are never recycled on clear. */
    public fun dismissAll(): Unit = queue.clear()

    // Identity guards delayed gestures, timers and accessibility actions across an in-place update.
    internal fun remove(entry: ToastEntry): Boolean = queue.remove(entry)

    internal fun activate(entry: ToastEntry): Boolean {
        val action = entry.action ?: return false
        if (!remove(entry)) return false
        action.onClick()
        return true
    }
}

internal class ToastEntry(
    val id: Long,
    val message: String,
    val durationMillis: Long,
    val pending: Boolean,
    val action: GlassToastAction?,
) {
    init {
        require(message.isNotBlank()) { "A toast needs a message" }
        require(durationMillis > 0) { "Toast duration must be positive" }
    }
}
