package com.mejdi14.liquidglass

import kotlin.math.ceil

/** Sample support in physical pixels on each side, including the outermost blur tap. */
internal val ResolvedGlassMaterial.paddingPx: Int
    get() = ceil(refraction + blur).toInt()

/** Shared AGSL and SkSL math. Coordinates start at the top left of the padded input. */
internal const val GlassFunctions: String = """
// Returns the outward normal (xy) and signed distance (z), negative inside.
float3 roundedLens(float2 centered, float2 halfExtent, float radius) {
    float2 q = abs(centered) - halfExtent + float2(radius);
    float nearest = max(q.x, q.y);
    float distancePx = length(max(q, float2(0.0))) + min(nearest, 0.0) - radius;

    // Blend ties within half a pixel of the medial axis. The larger component
    // is always at least 0.5, even at the center of a capsule or a sharp corner.
    float2 gradient = max(q + float2(max(0.5 - nearest, 0.0)), float2(0.0));
    return float3(sign(centered) * normalize(gradient), distancePx);
}

float edgeProfile(float depth, float widthPx) {
    if (widthPx <= 0.0) return 0.0;
    return 1.0 - smoothstep(0.0, widthPx, depth);
}

float2 bentSample(float2 pos, float2 normal, float profile, float strengthPx) {
    return pos + normal * (profile * strengthPx);
}
"""
