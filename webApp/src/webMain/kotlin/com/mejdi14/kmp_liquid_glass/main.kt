package com.mejdi14.kmp_liquid_glass

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import org.w3c.dom.AddEventListenerOptions
import org.w3c.dom.Element
import org.w3c.dom.events.Event

fun main() = mountGallery()

private fun mountGallery(saved: Map<String, List<Any?>>? = null) {
    // Keep rememberSaveable choices in memory across a replacement of the GPU surface.
    val registry = SaveableStateRegistry(saved) { true }
    ComposeViewport {
        DisposableEffect(Unit) {
            // Context events don't bubble out of ComposeViewport's shadow root.
            val host = document.querySelector("body > compose-component")
            val canvas = host?.firstElementChild?.shadowRoot?.querySelector("canvas")
            val lost: (Event) -> Unit = { event ->
                if (host != null && canvas != null) {
                    event.preventDefault()
                    recoverGallery(host, canvas, registry.performSave())
                }
            }
            canvas?.addEventListener("webglcontextlost", lost)
            onDispose { canvas?.removeEventListener("webglcontextlost", lost) }
        }
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
            App()
        }
    }
}

private fun recoverGallery(host: Element, canvas: Element, saved: Map<String, List<Any?>>) {
    // Disconnect while GL is lost. After restoration, Skiko's old handles are invalid
    // even for deletion. Disconnecting also stops rendering and releases the filters.
    host.remove()
    val status = document.createElement("p").apply {
        setAttribute("role", "status")
        textContent = "Graphics paused. Waiting for the browser to restore WebGL."
    }
    document.body?.appendChild(status)
    canvas.setAttribute("hidden", "")
    status.appendChild(canvas)
    val restored: (Event) -> Unit = { if (status.isConnected) mountGallery(saved) }
    canvas.addEventListener("webglcontextrestored", restored, AddEventListenerOptions(once = true))
}
