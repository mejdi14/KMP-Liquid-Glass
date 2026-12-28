package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** A zero axis selects radial distance. Other axes point away from the starting edge. */
internal class SweepFrame(
    val size: Size,
    val axis: Offset,
    val front: Float,
    val width: Float,
    val strength: Float,
    val travel: Float,
    val colors: GlassSweepColors,
)

internal interface SweepEffect {
    val compiled: Boolean
    fun supported(scope: DrawScope): Boolean
    // Replace any live references to child layers before the caller can reuse those nodes.
    suspend fun freeze(layer: GraphicsLayer, density: Density, direction: LayoutDirection): Boolean
    fun bind(frame: SweepFrame): RenderEffect?
    fun release() {}
}

internal expect fun createSweepEffect(): SweepEffect?

/**
 * The layer supplies only the outgoing scene. Project local pixels onto the travel axis, then
 * perturb the front with two drifting contours. The steep face of the wave gathers the image,
 * softens it along the normal and rolls into a pair of narrow highlights. Premultiplied output.
 */
internal const val SweepShader: String = """
uniform shader backdrop;
uniform float2 extentPx;
uniform float2 axis;
uniform float4 wave; // front px, band width px, gather strength, normalized travel
layout(color) uniform float4 deep;
layout(color) uniform float4 vivid;
layout(color) uniform float4 light;
layout(color) uniform float4 pale;

float4 sceneAt(float2 p) {
    return float4(backdrop.eval(clamp(p, float2(0.5), extentPx - 0.5)));
}

half4 main(float2 pos) {
    float2 local = pos - extentPx * 0.5;
    bool ring = dot(axis, axis) < 0.5;
    float radius = length(local);
    float2 normal = ring ? local / max(radius, 1.0) : axis;
    float distancePx = ring ? radius : dot(local, axis) + dot(extentPx, abs(axis)) * 0.5;
    float u = (distancePx - wave.x) / wave.y;
    if (u < -1.32) return half4(0.0);
    if (u > 1.12 || wave.z == 0.0) return backdrop.eval(pos);

    // Keep the angular seam continuous and flatten the ring at its pole.
    float2 tangent = float2(-normal.y, normal.x);
    float along = dot(local, tangent) / wave.y;
    float t = wave.w;
    float swell = ring ? normal.x * 2.5 + normal.y * 1.8 : along * 0.97;
    float curl = ring ? normal.y * 6.0 - normal.x * 3.2 : along * 2.05;
    float arc = sin(swell - 4.8 * t);
    float ripple = sin(curl + 6.3 * t + arc);
    float drift = (0.154 * arc + 0.056 * ripple) * smoothstep(0.0, 0.14, t);
    float d = u - drift;
    float face = 1.0 - smoothstep(0.0, 0.86, abs(d));
    float crest = 1.0 - smoothstep(0.0, 0.36, abs(d - 0.045));
    float bend = wave.z * wave.y * (0.23 * face - 0.40 * crest);
    float2 source = pos + normal * bend;
    float2 spread = normal * (wave.y * 0.031 * face * wave.z);
    float4 scene = sceneAt(source);
    if (face > 0.0) {
        scene = scene * 0.50 + (sceneAt(source + spread) + sceneAt(source - spread)) * 0.25;
    }

    float4 ink = mix(deep, vivid, smoothstep(-0.88, -0.32, d));
    ink = mix(ink, light, smoothstep(-0.38, 0.025, d));
    ink = mix(ink, pale, smoothstep(0.01, 0.24, d));
    float wake = smoothstep(-1.1, -0.31, d) * (1.0 - smoothstep(-0.08, 0.63, d));
    float filament = 1.0 - smoothstep(0.0, 0.055, abs(d + 0.26 - 0.09 * ripple));
    float rim = 1.0 - smoothstep(0.0, max(0.023, 1.3 / wave.y), abs(d - 0.11));
    float amount = wave.z * ink.a * wake * (0.60 + 0.20 * arc * ripple + 0.10 * crest);
    float4 result = scene * smoothstep(-0.34, 0.04, d);
    result = mix(result, float4(ink.rgb, 1.0), amount);
    float glint = min(1.0, pale.a * wave.z * (1.08 * rim + 0.48 * filament));
    result = mix(result, float4(pale.rgb, 1.0), glint);
    return half4(result);
}
"""
