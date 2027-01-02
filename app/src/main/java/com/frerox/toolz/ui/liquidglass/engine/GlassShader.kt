/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.engine

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density

/**
 * Upper bound on shapes merged into one surface (one [GlassGroup]). The
 * shader's uniform arrays are fixed-size; extra members draw on their own.
 */
const val MAX_GLASS_SHAPES = 8

/**
 * Renders every registered glass shape in one pass: smooth-union SDF merge,
 * beveled height field, refraction with chromatic aberration, per-shape tint,
 * and directional rim lighting. Includes a flat-interior early-out so large
 * buttons and toolbars skip 4-tap normal sampling across most of their area.
 */
internal val GlassShaderSource = """
    uniform shader background;

    uniform int count;
    uniform float2 centers[$MAX_GLASS_SHAPES];
    uniform float2 halfSizes[$MAX_GLASS_SHAPES];
    uniform float4 cornerRadii[$MAX_GLASS_SHAPES];
    uniform float4 tints[$MAX_GLASS_SHAPES];
    uniform float mergeRadii[$MAX_GLASS_SHAPES];

    uniform float extrusion;
    uniform float bevelWidth;
    uniform float strength;
    uniform float aberration;
    uniform float lightAngle;
    uniform float fresnelPower;
    uniform float rimSharpness;
    uniform float rimStrength;
    uniform float rimFloor;

    const int MAX_GLASS = $MAX_GLASS_SHAPES;
    const float eps = 2.0;

    float sdRoundedRect(float2 p, float2 halfSize, float4 radii) {
        float2 side = p.x > 0.0 ? radii.yz : radii.xw;
        float cornerRadius = p.y > 0.0 ? side.y : side.x;
        cornerRadius = clamp(cornerRadius, 0.0, min(halfSize.x, halfSize.y));
        float2 q = abs(p) - halfSize + cornerRadius;
        return -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cornerRadius);
    }

    float smoothUnion(float a, float b, float k) {
        if (k <= 0.0) {
            return max(a, b);
        }
        float h = clamp(0.5 + 0.5 * (a - b) / k, 0.0, 1.0);
        return mix(b, a, h) + k * h * (1.0 - h);
    }

    float sceneSDF(float2 point) {
        float d = -1.0e5;
        float nearest = -1.0e5;
        float nearestMerge = 0.0;
        for (int i = 0; i < MAX_GLASS; i++) {
            if (i >= count) break;
            float di = sdRoundedRect(point - centers[i], halfSizes[i], cornerRadii[i]);
            float merge = mergeRadii[i];
            d = smoothUnion(d, di, max(merge, nearestMerge));
            if (di > nearest) {
                nearest = di;
                nearestMerge = merge;
            }
        }
        return d;
    }

    float sceneSDFTint(float2 point, out float4 tint) {
        float d = -1.0e5;
        float nearest = -1.0e5;
        float nearestMerge = 0.0;
        tint = float4(0.0);
        for (int i = 0; i < MAX_GLASS; i++) {
            if (i >= count) break;
            float di = sdRoundedRect(point - centers[i], halfSizes[i], cornerRadii[i]);
            float merge = mergeRadii[i];
            float k = max(merge, nearestMerge);
            float h = k <= 0.0
                ? (d > di ? 1.0 : 0.0)
                : clamp(0.5 + 0.5 * (d - di) / k, 0.0, 1.0);
            tint = mix(tints[i], tint, h);
            d = smoothUnion(d, di, k);
            if (di > nearest) {
                nearest = di;
                nearestMerge = merge;
            }
        }
        return d;
    }

    float sceneHeight(float2 point) {
        float d = sceneSDF(point);
        float t = clamp(d / bevelWidth, 0.0, 1.0);
        return extrusion * sqrt(1.0 - (1.0 - t) * (1.0 - t));
    }

    float3 sceneNormal(float2 point) {
        float hL = sceneHeight(point - float2(eps, 0.0));
        float hR = sceneHeight(point + float2(eps, 0.0));
        float hD = sceneHeight(point - float2(0.0, eps));
        float hU = sceneHeight(point + float2(0.0, eps));
        return normalize(float3(hL - hR, hD - hU, 2.0 * eps));
    }

    half4 main(float2 point) {
        float4 tint;
        float d = sceneSDFTint(point, tint);
        float aa = 1.0;
        float mask = smoothstep(-aa, aa, d);
        if (mask <= 0.0) {
            return half4(0.0);
        }

        if (d > bevelWidth + eps) {
            half3 seen = background.eval(point).rgb;
            return half4(mix(seen, half3(tint.rgb), tint.a), 1.0);
        }

        float3 n = sceneNormal(point);

        float3 viewDir = float3(0.0, 0.0, 1.0);
        float eta = 1.0 / 1.5;
        float3 refracted = refract(viewDir, n, eta);

        float2 offset = refracted.xy * strength;
        float2 abOffset = refracted.xy * aberration;
        half r = background.eval(point + offset + abOffset).r;
        half g = background.eval(point + offset).g;
        half b = background.eval(point + offset - abOffset).b;
        half3 refracted_color = half3(r, g, b);

        half3 tinted_color = mix(refracted_color, half3(tint.rgb), tint.a);

        float fresnel = pow(1.0 - dot(n, viewDir), fresnelPower);
        float2 lightDir = float2(cos(lightAngle), sin(lightAngle));
        float2 rimDir = normalize(n.xy + float2(1e-5, 0.0));
        float axis = dot(rimDir, lightDir);
        float directional = pow(abs(axis), rimSharpness);
        float rim = fresnel * (rimFloor + (1.0 - rimFloor) * directional) * rimStrength;
        half3 lit = clamp(tinted_color + half3(rim), 0.0, 1.0);

        return mix(half4(0.0), half4(lit, 1.0), mask);
    }
""".trimIndent()

/**
 * Single-shape inline AGSL shader powering [materialGlassSurface]:
 * identical optical math (beveled SDF, refraction, chromatic aberration,
 * directional Fresnel rim, flat-interior early-out) as [GlassShaderSource]
 * without the 8-shape loop (~8x fewer SDF evals per bevel pixel) and driven
 * directly via `ShaderBrush` so inline cards allocate zero GraphicsLayers and
 * trigger zero offscreen FBO switches during scrolling.
 */
internal val SingleGlassShaderSource = """
    uniform shader background;

    uniform float2 center;
    uniform float2 halfSize;
    uniform float4 radii;
    uniform float4 tint;
    uniform float2 bgOrigin;
    uniform float2 bgInvScale;
    uniform float2 bgMaxCoord;

    uniform float extrusion;
    uniform float bevelWidth;
    uniform float strength;
    uniform float aberration;
    uniform float lightAngle;
    uniform float fresnelPower;
    uniform float rimSharpness;
    uniform float rimStrength;
    uniform float rimFloor;
    uniform float fastMode;

    float sdRoundedRect(float2 p, float2 hs, float4 r) {
        float2 side = p.x > 0.0 ? r.yz : r.xw;
        float cornerRadius = p.y > 0.0 ? side.y : side.x;
        cornerRadius = clamp(cornerRadius, 0.0, min(hs.x, hs.y));
        float2 q = abs(p) - hs + cornerRadius;
        return -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cornerRadius);
    }

    float heightAt(float2 point) {
        float d = sdRoundedRect(point - center, halfSize, radii);
        float t = clamp(d / bevelWidth, 0.0, 1.0);
        return extrusion * sqrt(1.0 - (1.0 - t) * (1.0 - t));
    }

    half3 sampleBg(float2 localPoint) {
        float2 uv = clamp((localPoint + bgOrigin) * bgInvScale, float2(0.0), bgMaxCoord);
        return background.eval(uv).rgb;
    }

    half4 main(float2 point) {
        float d = sdRoundedRect(point - center, halfSize, radii);
        float mask = smoothstep(-1.0, 1.0, d);
        if (mask <= 0.0) {
            return half4(0.0);
        }

        if (fastMode > 0.5 || d > bevelWidth + 2.0) {
            half3 seen = sampleBg(point);
            half3 outCol = mix(seen, half3(tint.rgb), tint.a);
            if (fastMode > 0.5 && d <= bevelWidth) {
                float t = clamp(d / max(bevelWidth, 1.0), 0.0, 1.0);
                float edge = 1.0 - t;
                // Analytic rounded-rect normal along corner/edge (matches 4-tap SDF visually at 0 extra texture fetches)
                float2 pRel = point - center;
                float2 side = pRel.x > 0.0 ? radii.yz : radii.xw;
                float cr = clamp(pRel.y > 0.0 ? side.y : side.x, 0.0, min(halfSize.x, halfSize.y));
                float2 q = abs(pRel) - halfSize + cr;
                float2 g = q.x > 0.0 && q.y > 0.0
                    ? normalize(q)
                    : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
                float2 nApprox = g * float2(pRel.x >= 0.0 ? 1.0 : -1.0, pRel.y >= 0.0 ? 1.0 : -1.0);
                float2 lightDir = float2(cos(lightAngle), sin(lightAngle));
                float directional = pow(abs(dot(nApprox, lightDir)), rimSharpness);
                float fresnel = pow(edge, fresnelPower);
                float rim = fresnel * (rimFloor + (1.0 - rimFloor) * directional) * rimStrength * 0.92;
                outCol = clamp(outCol + half3(rim), 0.0, 1.0);
            }
            return half4(outCol * mask, mask);
        }

        float eps = 2.0;
        float hL = heightAt(point - float2(eps, 0.0));
        float hR = heightAt(point + float2(eps, 0.0));
        float hD = heightAt(point - float2(0.0, eps));
        float hU = heightAt(point + float2(0.0, eps));
        float3 n = normalize(float3(hL - hR, hD - hU, 2.0 * eps));

        float3 viewDir = float3(0.0, 0.0, 1.0);
        float3 refracted = refract(viewDir, n, 1.0 / 1.5);

        float2 offset = refracted.xy * strength;
        float2 abOffset = refracted.xy * aberration;
        half3 refractedColor = half3(
            sampleBg(point + offset + abOffset).r,
            sampleBg(point + offset).g,
            sampleBg(point + offset - abOffset).b
        );

        half3 tintedColor = mix(refractedColor, half3(tint.rgb), tint.a);

        float fresnel = pow(1.0 - dot(n, viewDir), fresnelPower);
        float2 lightDir = float2(cos(lightAngle), sin(lightAngle));
        float2 rimDir = normalize(n.xy + float2(1e-5, 0.0));
        float directional = pow(abs(dot(rimDir, lightDir)), rimSharpness);
        float rim = fresnel * (rimFloor + (1.0 - rimFloor) * directional) * rimStrength;
        half3 lit = clamp(tintedColor + half3(rim), 0.0, 1.0);

        return half4(lit * mask, mask);
    }
""".trimIndent()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.setGlassAppearanceUniforms(
    density: Density,
    appearance: GlassAppearance,
) = with(density) {
    setFloatUniform("extrusion", appearance.extrusion.toPx())
    setFloatUniform("bevelWidth", appearance.bevelWidth.toPx().coerceAtLeast(1f))
    setFloatUniform("strength", appearance.strength)
    setFloatUniform("aberration", appearance.aberration)
    setFloatUniform("lightAngle", Math.toRadians(appearance.lightAngleDeg.toDouble()).toFloat())
    setFloatUniform("fresnelPower", 1.35f)
    setFloatUniform("rimSharpness", 4.5f)
    setFloatUniform("rimStrength", appearance.rimStrength)
    setFloatUniform("rimFloor", 0.08f)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.setGlassGeometryUniforms(shapes: List<GlassBounds>, origin: Offset) {
    val active = shapes.take(MAX_GLASS_SHAPES)
    val centers = FloatArray(MAX_GLASS_SHAPES * 2)
    val halfSizes = FloatArray(MAX_GLASS_SHAPES * 2)
    val radii = FloatArray(MAX_GLASS_SHAPES * 4)
    val tints = FloatArray(MAX_GLASS_SHAPES * 4)
    val merges = FloatArray(MAX_GLASS_SHAPES)
    active.forEachIndexed { i, b ->
        merges[i] = b.mergeRadius
        centers[i * 2] = b.center.x - origin.x
        centers[i * 2 + 1] = b.center.y - origin.y
        halfSizes[i * 2] = b.halfSize.width
        halfSizes[i * 2 + 1] = b.halfSize.height
        radii[i * 4] = b.cornerRadii.topLeft
        radii[i * 4 + 1] = b.cornerRadii.topRight
        radii[i * 4 + 2] = b.cornerRadii.bottomRight
        radii[i * 4 + 3] = b.cornerRadii.bottomLeft
        tints[i * 4] = b.tint.red
        tints[i * 4 + 1] = b.tint.green
        tints[i * 4 + 2] = b.tint.blue
        tints[i * 4 + 3] = b.tint.alpha
    }
    setIntUniform("count", active.size)
    setFloatUniform("centers", centers)
    setFloatUniform("halfSizes", halfSizes)
    setFloatUniform("cornerRadii", radii)
    setFloatUniform("tints", tints)
    setFloatUniform("mergeRadii", merges)
}

internal fun glassSampleReach(
    appearance: GlassAppearance,
    mergeRadiusPx: Float,
    blurRadiusPx: Float,
): Float = mergeRadiusPx + appearance.strength + appearance.aberration + blurRadiusPx

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun glassRenderEffect(shader: RuntimeShader, blurRadiusPx: Float): RenderEffect {
    val refraction = RenderEffect.createRuntimeShaderEffect(shader, "background")
    if (blurRadiusPx <= 0f) return refraction
    return RenderEffect.createChainEffect(
        refraction,
        RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP),
    )
}
