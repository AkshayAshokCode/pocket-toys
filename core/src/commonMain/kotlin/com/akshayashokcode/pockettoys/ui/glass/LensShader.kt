package com.akshayashokcode.pockettoys.ui.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect

/** One piece of glass, in pixels of the layer it is drawn from. */
internal data class LensSpec(
    val center: Offset,
    val size: Size,
    val radius: Float,
    /** How far in from the edge the glass curves. */
    val bevel: Float,
    /** The furthest the edge bends the picture behind it. */
    val depth: Float,
    val blur: Float,
    /** Mixed into what shows through, as strongly as its alpha. */
    val tint: Color,
    /** Width of the bright line along the edge. */
    val rim: Float,
)

/**
 * The glass as a GPU effect: blurs a layer, then bends it through [LENS_SHADER]. Null where
 * the system can't run shaders on a layer (before Android 13); GlassNode then draws
 * the lens in steps instead.
 */
internal expect fun lensEffect(spec: LensSpec): RenderEffect?

/** For tests: draw the lens in steps, as phones before Android 13 do, even where shaders run. */
var forceSteppedLens = false

/** Whether glass must be told to redraw when what's behind it changes. */
internal expect val glassNeedsManualRedraw: Boolean

/** How much the middle of the glass magnifies: 0.12 shows things about 14 % larger. */
internal const val LENS_MAGNIFY = 0.12f

/**
 * A rounded slab of glass, in the shader language Android (AGSL) and Skia (SkSL, on iOS and
 * desktop) share. The rim is a quarter circle in profile, so the picture bends more and more
 * towards the edge; red and blue bend slightly differently, as in real glass. Light comes
 * from the top left and glints off the opposite corner too.
 */
internal const val LENS_SHADER = """
const float MAGNIFY = $LENS_MAGNIFY;
uniform shader background;
uniform float2 center;
uniform float2 halfSize;
uniform float radius;
uniform float bevel;
uniform float depth;
uniform float rim;
uniform float4 tint;

half4 main(float2 p) {
    // Distance to the edge (negative inside) and the direction straight out through it.
    float2 q = p - center;
    float2 s = float2(q.x < 0.0 ? -1.0 : 1.0, q.y < 0.0 ? -1.0 : 1.0);
    float2 c = abs(q) - halfSize + radius;
    float2 m = max(c, float2(0.0));
    float corner = length(m);
    float d = corner + min(max(c.x, c.y), 0.0) - radius;
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);
    float2 n = corner > 0.0 ? s * m / corner : (c.x > c.y ? float2(s.x, 0.0) : float2(0.0, s.y));

    float inside = max(-d, 0.0);
    float t = clamp(1.0 - inside / bevel, 0.0, 1.0);
    float bend = mix(t * t, 1.0 - sqrt(max(1.0 - t * t, 0.0)), 0.35);
    // The whole slab magnifies a little, so lines behind it jump where they meet the edge.
    float2 shift = -n * depth * bend - q * MAGNIFY;
    float3 seen;
    if (t > 0.0) {
        float2 split = n * depth * bend * 0.16;
        seen = float3(
            background.eval(p + shift + split).r,
            background.eval(p + shift).g,
            background.eval(p + shift - split).b);
    } else {
        seen = float3(background.eval(p + shift).rgb);
    }
    // Glass deepens the colours that come through it.
    seen = clamp(mix(float3(dot(seen, float3(0.30, 0.59, 0.11))), seen, 1.3), 0.0, 1.0);
    float3 color = mix(seen, tint.rgb, tint.a);

    // Light: a soft sheen from above, a glow round the curve, and a bright line on the edge.
    float facing = dot(n, float2(-0.6, -0.8));
    float down = q.y / halfSize.y;
    color += 0.07 * clamp(-down, 0.0, 1.0);
    color += 0.16 * bend * max(facing, 0.0);
    color -= 0.22 * bend * max(-facing, 0.0);
    float glint = 0.18 + 0.72 * facing * facing * (facing > 0.0 ? 1.0 : 0.6);
    color += glint * exp(-inside / rim);

    return half4(half3(clamp(color, 0.0, 1.0)) * half(cover), half(cover));
}
"""
