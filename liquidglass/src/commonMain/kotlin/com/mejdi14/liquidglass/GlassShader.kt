package com.mejdi14.liquidglass

/**
 * One pass over [BackdropReplay]'s padded child. Bind distances in physical pixels,
 * the unit vector toward the light in y-down coordinates and a straight RGBA tint.
 * The child, intermediate samples and returned fragment use premultiplied alpha.
 */
internal const val GlassShader: String = """
uniform shader backdrop;
uniform float2 extentPx;
uniform float paddingPx;
uniform float radiusPx;
uniform float edgePx;
uniform float refractionPx;
layout(color) uniform float4 tint;
uniform float2 light;
uniform float highlight;
uniform float2 pressPx;
uniform float pressProgress;
// Signed end-cap separation and smooth union width. Both zero on a plain lens.
uniform float2 dropPx;

$GlassFunctions

half4 main(float2 pos) {
    float2 halfExtent = extentPx * 0.5;
    float2 centered = pos - float2(paddingPx) - halfExtent;
    float2 shift = float2(dropPx.x * 0.5, 0.0);
    float3 lens = roundedLens(centered + shift, halfExtent - abs(shift), radiusPx);
    if (dropPx.x != 0.0) {
        float2 deltaDrop = centered - float2(sign(dropPx.x) * (halfExtent.x - radiusPx), 0.0);
        float3 drop = roundedLens(deltaDrop, float2(radiusPx), radiusPx);
        // Polynomial smooth minimum and its gradient. Opposing normals cancel at the neck.
        float k = max(dropPx.y, 0.0001);
        float t = clamp(0.5 + 0.5 * (lens.z - drop.z) / k, 0.0, 1.0);
        float2 gradient = mix(lens.xy, drop.xy, t);
        lens = float3(gradient / max(length(gradient), 0.001),
                      mix(lens.z, drop.z, t) - k * t * (1.0 - t));
    }
    float coverage = clamp(0.5 - lens.z, 0.0, 1.0);
    if (coverage <= 0.0) return half4(0.0);

    float depth = max(-lens.z, 0.0);
    float profile = edgeProfile(depth, edgePx);
    // Flatten the band locally under pressure. Displacement never exceeds the static padding.
    float2 delta = pos - float2(paddingPx) - pressPx;
    float reach = max(1.0, min(extentPx.x, extentPx.y) * 0.8);
    float pressure = pressProgress * (1.0 - smoothstep(0.0, reach * reach, dot(delta, delta)));
    float2 local = centered / max(halfExtent, float2(1.0));
    float shoulder = 4.0 * profile * (1.0 - profile);
    float strength = refractionPx * (1.0 - 0.45 * pressure);
    float2 source = bentSample(pos, lens.xy, profile, strength);
    // Gather the reflected scene along the curved shoulder, tapering to zero
    // both at the lip and in the flat center. Keep the offset inside the padding.
    float2 tangent = float2(-lens.y, lens.x);
    float gather = clamp(dot(tangent, local), -1.0, 1.0);
    source -= tangent * (0.42 * shoulder * gather * strength);
    float4 color = float4(backdrop.eval(source));
    // The bevel gathers more of the environment than the flat reading area.
    // Preserve solid pigments, the unlit path and the exact center tint.
    float bevel = highlight * profile;
    float transmission = bevel * (1.0 - smoothstep(0.82, 1.0, tint.a)) * (1.0 - 0.8 * pressure);
    float pigment = tint.a * (1.0 - 0.68 * transmission);
    color = mix(color, float4(tint.rgb, 1.0), pigment);

    // Vary the reflected light along the long straight sides as well as the corners.
    float facing = dot(lens.xy, light);
    float slope = clamp(facing + 0.32 * dot(local, light), -1.0, 1.0);
    float key = max(slope, 0.0);
    float bounce = max(-slope, 0.0);
    float lip = clamp(edgePx * 0.14, 1.5, 5.0);
    float rim = edgeProfile(depth, lip);
    float shade = bevel * (0.08 + 0.25 * max(-facing, 0.0) + 0.045 * max(facing, 0.0) * shoulder);
    // Retain the hue of saturated controls under the inner shadow.
    float chroma = max(max(color.r, color.g), color.b) - min(min(color.r, color.g), color.b);
    color.rgb *= 1.0 - shade * (1.0 - 0.62 * chroma);

    // A broad reflected arc inside the narrow specular line reads on both dark
    // and light backgrounds. No extra backdrop fetches or animated noise.
    float arc = shoulder * facing * facing * (0.225 - 0.045 * facing) *
        (1.0 - smoothstep(0.9, 1.0, tint.a));
    float glint = rim * (0.24 * (1.0 - bounce) + 0.86 * key + 0.56 * bounce * (1.0 - rim));
    // A second narrow reflection just inside the shadow on the opposite edge.
    glint += 0.68 * bounce * bounce * edgeProfile(abs(depth - 1.12 * lip), 0.64 * lip);
    float energy = highlight * (1.0 + 0.4 * pressure);
    color = mix(color, float4(1.0), clamp(energy * (glint + arc), 0.0, 1.0));
    return half4(color * coverage);
}
"""
