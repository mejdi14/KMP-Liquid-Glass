package com.mejdi14.liquidglass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.DoNotInline
import androidx.annotation.RequiresApi

// Keep all signatures referencing framework graphics added after minSdk behind this boundary.
internal fun compileAgsl(source: String): AgslProgram? =
    if (Build.VERSION.SDK_INT >= 33) AgslProgram.compile(source) else null

/** One mutable program per lens. RenderEffect snapshots the configured shader builder. */
@RequiresApi(33)
internal class AgslProgram private constructor(private val shader: RuntimeShader) {
    fun snapshot(bind: RuntimeShader.() -> Unit): RenderEffect {
        shader.bind()
        return RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
    }

    companion object {
        @DoNotInline
        fun compile(source: String): AgslProgram? = try {
            AgslProgram(RuntimeShader(source))
        } catch (failure: RuntimeException) {
            reportAgslFailure("compile", failure)
            null
        }
    }
}

private val reported = mutableSetOf<String>()

internal fun reportAgslFailure(stage: String, failure: RuntimeException) {
    if (Log.isLoggable("LiquidGlass", Log.DEBUG) && synchronized(reported) { reported.add(stage) }) {
        Log.d("LiquidGlass", "AGSL $stage failed, using Compose", failure)
    }
}
