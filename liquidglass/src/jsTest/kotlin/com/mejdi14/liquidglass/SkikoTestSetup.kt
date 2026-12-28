package com.mejdi14.liquidglass

import org.jetbrains.skiko.wasm.onWasmReady
import kotlin.js.Promise

// Karma uses Mocha. JS needs the same asynchronous Skiko startup as ComposeViewport.
// Wasm links Skiko as part of module initialization.
private external fun before(hook: () -> Promise<Unit>)

@OptIn(ExperimentalStdlibApi::class)
@EagerInitialization
private val initializeSkiko = before {
    Promise { ready, _ -> onWasmReady { ready(Unit) } }
}
