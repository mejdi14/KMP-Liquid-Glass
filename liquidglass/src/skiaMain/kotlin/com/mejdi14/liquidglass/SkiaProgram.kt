package com.mejdi14.liquidglass

import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.impl.use

/**
 * Snapshot named uniforms into an owned filter. Skia supplies the current layer as
 * the backdrop child on each draw, optionally through [input]. The filter retains
 * its native dependencies, so the temporary builder and input wrapper can close
 * before rendering. Keep the returned wrapper alive while Compose references it.
 */
internal fun RuntimeEffect.backdropFilter(
    input: ImageFilter? = null,
    bind: RuntimeShaderBuilder.() -> Unit,
): ImageFilter = RuntimeShaderBuilder(this).use { builder ->
    builder.bind()
    ImageFilter.makeRuntimeShader(builder, "backdrop", input)
}
