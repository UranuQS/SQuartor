package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.itshedimisawi.vitro.Glass
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Phase-2 True-Refraction Single-Pass AGSL Liquid Glass Shader (API 33+, Vitro 0.1.0 Optical Parity):
 *
 * Driven via `RenderEffect.createRuntimeShaderEffect(shader, "backdrop")` on a single tight
 * `GraphicsLayer` sampling `SharedPreBlurredVitroBackdrop.outputLayer`:
 * - Exact Vitro rounded-box SDF (`signedDistance`) & outward normal (`outward`) with per-corner radii;
 * - Exact Vitro cubic curved-bevel pixel refraction (`shift = -dir * uDepth * slope^3`) sampling
 *   LIVE backdrop pixels (`backdrop.eval`) — 1 single texture tap/px, 100% genuine curved-edge bending;
 * - Exact Vitro nonlinear `pale`/`deep` iOS 26/27 luminance & vibrancy curve + grazing specular rim;
 * - Exact Vitro analytical outer shadow (`smoothstep(-spread, spread, below)`) folded inline into
 *   the exact same pass — ZERO separate Shadow FBO, ZERO `across` blur pass, ZERO 16-tap blur loop,
 *   ZERO 8-shape / 2x8 inter-shape shadow loops!
 */
private const val TRUE_REFRACTION_SINGLE_AGSL = """
uniform shader backdrop;
uniform float2 uViewSize;
uniform float4 uFrame;
uniform float4 uCorners;
uniform float uDensity;
uniform float uBevel;
uniform float uDepth;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float uHighlight;
uniform float2 uLight;
uniform float4 uTint;
uniform float3 uShadow;
uniform float4 uGlowPosRad;
uniform float4 uGlowParams;

float radiusAt(float2 p, float4 radii) {
    float2 side = p.x < 0.0 ? radii.xw : radii.yz;
    return p.y < 0.0 ? side.x : side.y;
}

float signedDistance(float2 p, float2 halfSize, float4 radii) {
    float r = radiusAt(p, radii);
    float2 q = abs(p) - halfSize + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 outward(float2 p, float2 halfSize, float4 radii) {
    float r = radiusAt(p, radii);
    float2 q = abs(p) - halfSize + r;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return normalize(q) * s;
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

half4 main(float2 coord) {
    float2 p = coord - uFrame.xy;
    float sd = signedDistance(p, uFrame.zw, uCorners);
    float cover = clamp(0.5 - sd, 0.0, 1.0);

    float shadowA = 0.0;
    if (uShadow.z > 0.001 && cover < 0.999) {
        float sigma = max(uShadow.x * 0.5, 1.0);
        float below = signedDistance(p - float2(0.0, uShadow.y), uFrame.zw, uCorners);
        float g = 1.0 / (1.0 + exp(clamp(1.702 * below / sigma, -12.0, 12.0)));
        shadowA = uShadow.z * g * (1.0 - cover);
    }
    if (cover <= 0.001) {
        return shadowA > 0.001 ? half4(0.0, 0.0, 0.0, half(shadowA)) : half4(0.0);
    }

    float inset = max(-sd, 0.0);
    float2 dir = outward(p, uFrame.zw, uCorners);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float2 shift = -dir * uDepth * slope * slope * slope;
    float2 samplePos = clamp(coord + shift, float2(0.5), uViewSize - 0.5);
    float3 color = backdrop.eval(samplePos).rgb;

    float3 weights = float3(0.2126, 0.7152, 0.0722);
    color = max(mix(float3(dot(color, weights)), color, uSaturation), 0.0);

    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.25 * uDensity, inset);
    float edge = rim * (0.11 + 0.89 * abs(facing)) * uHighlight;

    float veil = uBrightness;
    float luma = min(dot(color, weights), 1.0);
    float3 pale = color * (1.0 + veil);
    float3 deep = pale;
    if (veil >= 0.0) {
        pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.32 * luma);
        float lift = 0.19 * pow(1.0 - luma, 16.0);
        float shade = pow(max(luma - 0.33, 0.0), 1.5);
        float3 vivid = max(mix(float3(luma), color, 1.0 + 0.18 * veil), 0.0);
        deep = max(vivid * (1.0 + 0.08 * veil) + veil * (lift - shade), 0.0);
    }

    float3 paleSeen = min(pale, 1.0);
    float paleLit = clamp(dot(paleSeen, weights), 0.02, 1.0);
    float3 paleVivid = max(mix(float3(paleLit), paleSeen, 1.0 + 0.2 * edge), 0.0);
    pale += paleVivid * (1.0 + 0.91 * edge * (1.0 - paleLit) / paleLit) - paleSeen;

    float3 deepSeen = min(deep, 1.0);
    float deepLit = clamp(dot(deepSeen, weights), 0.02, 1.0);
    float3 deepVivid = max(mix(float3(deepLit), deepSeen, 1.0 + 0.58 * edge), 0.0);
    deep += max(deepVivid * (1.0 + edge * (0.14 + 0.045 / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, uDark);
    color = mix(color, uTint.rgb, uTint.a);
    // Preserve crisp grazing optical glass specular rim (restrained velvety glint in Dark Mode).
    float rimRestore = edge * (uDark > 0.5 ? 0.09 : 0.30) * uTint.a;
    color += float3(rimRestore);
    color *= 1.0 - uDimming;
    if (uGlowParams.x > 0.001 || uGlowParams.y > 0.001) {
        float colLuma = dot(color, float3(0.2126, 0.7152, 0.0722));
        float brightDamp = smoothstep(0.12, 0.34, colLuma) * uDark;
        float safeGain = mix(uGlowParams.z, min(uGlowParams.z, 1.32), brightDamp);
        float bigA = uGlowParams.x;
        if (bigA > 0.001) {
            float3 bigC = float3(
                dot(color, float3(1.1575, -0.1431, -0.0144)),
                dot(color, float3(-0.0425, 1.0570, -0.0145)),
                dot(color, float3(-0.0426, -0.1430, 1.1856))
            ) + float3(0.05 * (1.0 - 0.55 * brightDamp));
            color = mix(color, clamp(bigC, 0.0, 1.0), bigA);
        }
        if (uGlowParams.y > 0.001) {
            float2 dg = (coord - uGlowPosRad.xy) / max(uGlowPosRad.zw, float2(1.0));
            float d2 = min(dot(dg, dg), 25.0);
            float gMask = exp(-0.5 * d2);
            float litA = uGlowParams.y * gMask;
            float3 litC = float3(
                dot(color, float3(1.3937, -0.3577, -0.0360)),
                dot(color, float3(-0.1063, 1.1424, -0.0361)),
                dot(color, float3(-0.1064, -0.3575, 1.4639))
            ) * safeGain + float3(0.065 * uDark * (1.0 - brightDamp));
            color = mix(color, clamp(litC, 0.0, 1.0), litA);
        }
    }
    color = clamp(color, 0.0, 1.0);

    return half4(half3(color * cover), half(cover + shadowA));
}
"""

/**
 * Phase-2 True-Refraction Dual-Shape Fused Dock AGSL Shader (API 33+):
 *
 * Renders BOTH Main Navigation Dock Pill AND Contextual `+`/`⇄` Action Orb + their physical
 * `smooth-min` liquid metaball fusion bridge + merged bridge shadow + live continuous Light<->Dark
 * adaptive contrast veil ALL IN ONE SINGLE TIGHT PASS (~960x190px, 0 loops, 1 texture tap/px)!
 */
private const val TRUE_REFRACTION_FUSED_DUAL_AGSL = """
uniform shader backdrop;
uniform float2 uViewSize;
uniform float4 uFrame0;
uniform float uRadius0;
uniform float4 uFrame1;
uniform float uRadius1;
uniform float uHasSecond;
uniform float uBlend;
uniform float uDensity;
uniform float uBevel;
uniform float uDepth;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float uHighlight;
uniform float2 uLight;
uniform float4 uTint;
uniform float4 uAdaptiveVeil;
uniform float3 uShadow;
uniform float4 uGlowPosRad;
uniform float4 uGlowParams;

float sdCapsule(float2 p, float2 halfSize, float r) {
    float rr = min(r, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + rr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rr;
}

float2 outwardCapsule(float2 p, float2 halfSize, float r) {
    float rr = min(r, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + rr;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return normalize(q) * s;
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

half4 main(float2 coord) {
    float2 p0 = coord - uFrame0.xy;
    float d0 = sdCapsule(p0, uFrame0.zw, uRadius0);
    float d1 = 1e6;
    float sd = d0;
    float2 dir = outwardCapsule(p0, uFrame0.zw, uRadius0);

    if (uHasSecond > 0.5) {
        float2 p1 = coord - uFrame1.xy;
        d1 = sdCapsule(p1, uFrame1.zw, uRadius1);
        float2 n1 = outwardCapsule(p1, uFrame1.zw, uRadius1);
        float b = max(uBlend, 0.0001);
        float h = clamp(0.5 + 0.5 * (d0 - d1) / b, 0.0, 1.0);
        sd = mix(d0, d1, h) - uBlend * h * (1.0 - h);
        dir = mix(dir, n1, h);
    }

    float cover = clamp(0.5 - sd, 0.0, 1.0);
    float shadowA = 0.0;
    if (uShadow.z > 0.001 && cover < 0.999) {
        float sigma = max(uShadow.x * 0.5, 1.0);
        float below = sdCapsule(coord - float2(0.0, uShadow.y) - uFrame0.xy, uFrame0.zw, uRadius0);
        if (uHasSecond > 0.5) {
            float below1 = sdCapsule(coord - float2(0.0, uShadow.y) - uFrame1.xy, uFrame1.zw, uRadius1);
            float b = max(uBlend, 0.0001);
            float hs = clamp(0.5 + 0.5 * (below - below1) / b, 0.0, 1.0);
            below = mix(below, below1, hs) - uBlend * hs * (1.0 - hs);
        }
        float g = 1.0 / (1.0 + exp(clamp(1.702 * below / sigma, -12.0, 12.0)));
        shadowA = uShadow.z * g * (1.0 - cover);
    }
    if (cover <= 0.001) {
        return shadowA > 0.001 ? half4(0.0, 0.0, 0.0, half(shadowA)) : half4(0.0);
    }

    float inset = max(-sd, 0.0);
    float rawDirLen = length(dir);
    // Glasmio a479f40: opposing lobe normals cancel across the liquid fusion neck; keep rim specular
    // softened at the join rather than boosting cancelled normals back to full unit strength.
    float neckHighlight = uHasSecond > 0.5 ? min(rawDirLen, 1.0) : 1.0;
    dir = dir / max(rawDirLen, 0.0001);
    float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
    float2 shift = -dir * uDepth * slope * slope * slope;
    float2 samplePos = clamp(coord + shift, float2(0.5), uViewSize - 0.5);
    float3 color = backdrop.eval(samplePos).rgb;

    float3 weights = float3(0.2126, 0.7152, 0.0722);
    color = max(mix(float3(dot(color, weights)), color, uSaturation), 0.0);

    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.25 * uDensity, inset);
    float edge = rim * (0.11 + 0.89 * abs(facing)) * uHighlight * neckHighlight;

    float veil = uBrightness;
    float luma = min(dot(color, weights), 1.0);
    float3 pale = color * (1.0 + veil);
    float3 deep = pale;
    if (veil >= 0.0) {
        pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.32 * luma);
        float lift = 0.19 * pow(1.0 - luma, 16.0);
        float shade = pow(max(luma - 0.33, 0.0), 1.5);
        float3 vivid = max(mix(float3(luma), color, 1.0 + 0.18 * veil), 0.0);
        deep = max(vivid * (1.0 + 0.08 * veil) + veil * (lift - shade), 0.0);
    }

    float3 paleSeen = min(pale, 1.0);
    float paleLit = clamp(dot(paleSeen, weights), 0.02, 1.0);
    float3 paleVivid = max(mix(float3(paleLit), paleSeen, 1.0 + 0.2 * edge), 0.0);
    pale += paleVivid * (1.0 + 0.91 * edge * (1.0 - paleLit) / paleLit) - paleSeen;

    float3 deepSeen = min(deep, 1.0);
    float deepLit = clamp(dot(deepSeen, weights), 0.02, 1.0);
    float3 deepVivid = max(mix(float3(deepLit), deepSeen, 1.0 + 0.58 * edge), 0.0);
    deep += max(deepVivid * (1.0 + edge * (0.14 + 0.045 / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, uDark);
    color = mix(color, uTint.rgb, uTint.a);
    // Match crisp iOS 26 grazing optical specular rim in both Light & Dark Mode
    // (gives the lifted water droplet a real high-contrast physical rim to refract & disperse).
    float rimGain = mix(0.30, 0.09, uDark);
    color += float3(edge * rimGain * uTint.a);
    color *= 1.0 - uDimming;
    // Adaptive contrast guard veil (deepens seamlessly over bright Manga B&W panels in both Light & Dark!)
    if (uAdaptiveVeil.a > 0.002) {
        color = mix(color, uAdaptiveVeil.rgb, uAdaptiveVeil.a);
        color += float3(edge * rimGain * uAdaptiveVeil.a);
    }
    if (uGlowParams.x > 0.001 || uGlowParams.y > 0.001) {
        float colLuma = dot(color, float3(0.2126, 0.7152, 0.0722));
        float brightDamp = smoothstep(0.12, 0.34, colLuma) * uDark;
        float safeGain = mix(uGlowParams.z, min(uGlowParams.z, 1.32), brightDamp);
        float bigMask = (uHasSecond > 0.5)
            ? (uGlowParams.w > 0.5 ? smoothstep(2.0, -2.0, d1) : smoothstep(2.0, -2.0, d0))
            : 1.0;
        float bigA = uGlowParams.x * bigMask;
        if (bigA > 0.001) {
            float3 bigC = float3(
                dot(color, float3(1.1575, -0.1431, -0.0144)),
                dot(color, float3(-0.0425, 1.0570, -0.0145)),
                dot(color, float3(-0.0426, -0.1430, 1.1856))
            ) + float3(0.05 * (1.0 - 0.55 * brightDamp));
            color = mix(color, clamp(bigC, 0.0, 1.0), bigA);
        }
        if (uGlowParams.y > 0.001) {
            float2 dg = (coord - uGlowPosRad.xy) / max(uGlowPosRad.zw, float2(1.0));
            float d2 = min(dot(dg, dg), 25.0);
            float gMask = exp(-0.5 * d2);
            float litA = uGlowParams.y * gMask;
            float3 litC = float3(
                dot(color, float3(1.3937, -0.3577, -0.0360)),
                dot(color, float3(-0.1063, 1.1424, -0.0361)),
                dot(color, float3(-0.1064, -0.3575, 1.4639))
            ) * safeGain + float3(0.065 * uDark * (1.0 - brightDamp));
            color = mix(color, clamp(litC, 0.0, 1.0), litA);
        }
    }
    color = clamp(color, 0.0, 1.0);

    return half4(half3(color * cover), half(cover + shadowA));
}
"""

private object SharedAgslRuntimeShaderPool {
    private var singleShader: RuntimeShader? = null
    private var fusedDualShader: RuntimeShader? = null

    fun single(): RuntimeShader? {
        return singleShader ?: runCatching { RuntimeShader(TRUE_REFRACTION_SINGLE_AGSL) }
            .getOrNull()
            ?.also { singleShader = it }
    }

    fun fusedDual(): RuntimeShader? {
        return fusedDualShader ?: runCatching { RuntimeShader(TRUE_REFRACTION_FUSED_DUAL_AGSL) }
            .getOrNull()
            ?.also { fusedDualShader = it }
    }
}

private fun computeLightDirection(angleDegrees: Float): Pair<Float, Float> {
    val rad = Math.toRadians(angleDegrees.toDouble())
    return cos(rad).toFloat() to sin(rad).toFloat()
}

private class SingleAgslBakedPostSlotMeta {
    var valid: Boolean = false
    var faceKey: Int = Int.MIN_VALUE
    var layerW: Int = -1
    var layerH: Int = -1
    var padPx: Int = -1
    var visW: Float = Float.NaN
    var dark: Float = Float.NaN
    var bright: Float = Float.NaN
    var tintA: Float = Float.NaN
    var tintR: Float = Float.NaN
    var tintG: Float = Float.NaN
    var tintB: Float = Float.NaN

    fun reset() {
        valid = false
        faceKey = Int.MIN_VALUE
    }
}

private class SingleAgslGlassDrawCache {
    var lastLayerW: Int = -1
    var lastLayerH: Int = -1
    var lastRelX: Float = Float.NaN
    var lastRelY: Float = Float.NaN
    var lastInvSx: Float = Float.NaN
    var lastInvSy: Float = Float.NaN
    var lastPadPx: Int = -1
    var lastOutputLayer: GraphicsLayer? = null
    var lastBakeVersion: Long = -1L
    var stableFrames: Int = 0
    var geoUniformStableFrames: Int = 0
    var bakedPostValid: Boolean = false
    val bakedSlot0 = SingleAgslBakedPostSlotMeta()
    val bakedSlot1 = SingleAgslBakedPostSlotMeta()
    var cachedEffect: ComposeRenderEffect? = null
    var uVisW: Float = Float.NaN
    var uVisH: Float = Float.NaN
    var uRTL: Float = Float.NaN
    var uRTR: Float = Float.NaN
    var uRBR: Float = Float.NaN
    var uRBL: Float = Float.NaN
    var uDensity: Float = Float.NaN
    var uBevel: Float = Float.NaN
    var uDepth: Float = Float.NaN
    var uSat: Float = Float.NaN
    var uBright: Float = Float.NaN
    var uDark: Float = Float.NaN
    var uDim: Float = Float.NaN
    var uHi: Float = Float.NaN
    var uLx: Float = Float.NaN
    var uLy: Float = Float.NaN
    var uTintR: Float = Float.NaN
    var uTintG: Float = Float.NaN
    var uTintB: Float = Float.NaN
    var uTintA: Float = Float.NaN
    var uShadR: Float = Float.NaN
    var uShadO: Float = Float.NaN
    var uShadOp: Float = Float.NaN
    var uExtraBlurPx: Float = Float.NaN
    var uGlowCx: Float = Float.NaN
    var uGlowCy: Float = Float.NaN
    var uGlowRx: Float = Float.NaN
    var uGlowRy: Float = Float.NaN
    var uGlowBig: Float = Float.NaN
    var uGlowLit: Float = Float.NaN
    var uGlowGain: Float = Float.NaN
    var uGlowTarget: Float = Float.NaN

    fun reset() {
        lastLayerW = -1
        lastLayerH = -1
        lastRelX = Float.NaN
        lastRelY = Float.NaN
        lastInvSx = Float.NaN
        lastInvSy = Float.NaN
        lastPadPx = -1
        lastOutputLayer = null
        lastBakeVersion = -1L
        stableFrames = 0
        geoUniformStableFrames = 0
        bakedPostValid = false
        bakedSlot0.reset()
        bakedSlot1.reset()
        cachedEffect = null
        uExtraBlurPx = Float.NaN
        uGlowCx = Float.NaN
        uGlowCy = Float.NaN
        uGlowRx = Float.NaN
        uGlowRy = Float.NaN
        uGlowBig = Float.NaN
        uGlowLit = Float.NaN
        uGlowGain = Float.NaN
        uGlowTarget = Float.NaN
    }
}

private class DockFusedAgslDrawCache {
    var lastBoxLeft: Int = Int.MIN_VALUE
    var lastBoxTop: Int = Int.MIN_VALUE
    var lastBoxW: Int = -1
    var lastBoxH: Int = -1
    var lastRelX: Float = Float.NaN
    var lastRelY: Float = Float.NaN
    var lastOutputLayer: GraphicsLayer? = null
    var lastBakeVersion: Long = -1L
    var stableFrames: Int = 0
    var geoUniformStableFrames: Int = 0
    var bakedPostValid: Boolean = false
    var cachedEffect: ComposeRenderEffect? = null
    var uF0x: Float = Float.NaN
    var uF0y: Float = Float.NaN
    var uF0w: Float = Float.NaN
    var uF0h: Float = Float.NaN
    var uR0: Float = Float.NaN
    var uF1x: Float = Float.NaN
    var uF1y: Float = Float.NaN
    var uF1w: Float = Float.NaN
    var uF1h: Float = Float.NaN
    var uR1: Float = Float.NaN
    var uHasSecond: Float = Float.NaN
    var uBlend: Float = Float.NaN
    var uDensity: Float = Float.NaN
    var uBevel: Float = Float.NaN
    var uDepth: Float = Float.NaN
    var uSat: Float = Float.NaN
    var uBright: Float = Float.NaN
    var uDark: Float = Float.NaN
    var uDim: Float = Float.NaN
    var uHi: Float = Float.NaN
    var uTintR: Float = Float.NaN
    var uTintG: Float = Float.NaN
    var uTintB: Float = Float.NaN
    var uTintA: Float = Float.NaN
    var uVeilR: Float = Float.NaN
    var uVeilG: Float = Float.NaN
    var uVeilB: Float = Float.NaN
    var uVeilA: Float = Float.NaN
    var uShadR: Float = Float.NaN
    var uShadO: Float = Float.NaN
    var uShadOp: Float = Float.NaN
    var uGlowCx: Float = Float.NaN
    var uGlowCy: Float = Float.NaN
    var uGlowRx: Float = Float.NaN
    var uGlowRy: Float = Float.NaN
    var uGlowBig: Float = Float.NaN
    var uGlowLit: Float = Float.NaN
    var uGlowGain: Float = Float.NaN
    var uGlowTarget: Float = Float.NaN

    fun reset() {
        lastBoxLeft = Int.MIN_VALUE
        lastBoxTop = Int.MIN_VALUE
        lastBoxW = -1
        lastBoxH = -1
        lastRelX = Float.NaN
        lastRelY = Float.NaN
        lastOutputLayer = null
        lastBakeVersion = -1L
        stableFrames = 0
        geoUniformStableFrames = 0
        bakedPostValid = false
        cachedEffect = null
        uGlowCx = Float.NaN
        uGlowCy = Float.NaN
        uGlowRx = Float.NaN
        uGlowRy = Float.NaN
        uGlowBig = Float.NaN
        uGlowLit = Float.NaN
        uGlowGain = Float.NaN
        uGlowTarget = Float.NaN
    }
}

/**
 * Dual-layer backdrop-aware press-glow parameters passed into single-pass AGSL glass shaders
 * (`BigGlow` full-body vibrant wash + `LittleGlow` droplet-centered Gaussian focus).
 */
@androidx.compose.runtime.Immutable
data class DockAgslPressGlow(
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val radiusX: Float = 1f,
    val radiusY: Float = 1f,
    val bigOpacity: Float = 0f,
    val littleOpacity: Float = 0f,
    val dodgeGain: Float = 1.667f,
    val targetMask: Float = 0f,
) {
    val isActive: Boolean get() = bigOpacity > 0.001f || littleOpacity > 0.001f

    companion object {
        val None = DockAgslPressGlow()
    }
}

private fun nearEq(a: Float, b: Float, eps: Float = 1e-4f): Boolean =
    !a.isNaN() && abs(a - b) <= eps

/**
 * Optional draw-phase reader invoked inside Single-Pass AGSL glass `drawBehind` scopes whenever
 * an ancestor container (`MainBottomNavigationDockSlot` or `LiquidNavigationDock`) slides the
 * Dock vertically via GPU `graphicsLayer { translationY }`. Reading this state guarantees:
 * 1) every 144Hz slide frame re-runs `drawBehind` so `localPositionOf` tracks the live Y position;
 * 2) vertical backdrop sampling stays strictly unclamped in world space (backed by pure canvas
 *    color past the screen edge) so book covers NEVER freeze or drag downward inside the Dock!
 */
internal val LocalDockLiveSlideTickProvider =
    androidx.compose.runtime.staticCompositionLocalOf<(() -> Float)?> { null }

internal fun computeClampedBackdropSampleOrigin(
    rawSampleX: Float,
    rawSampleY: Float,
    boxW: Int,
    boxH: Int,
    backdropW: Float,
    backdropH: Float,
): Offset {
    val maxX = (backdropW - boxW.toFloat()).coerceAtLeast(0f)
    val maxY = (backdropH - boxH.toFloat()).coerceAtLeast(0f)
    return Offset(
        x = rawSampleX.coerceIn(0f, maxX),
        y = rawSampleY.coerceIn(0f, maxY),
    )
}

/**
 * Resolves the world-space backdrop sampling origin for standalone single-pass glass capsules:
 * - Always keeps X strictly unclamped in world space so wide pills sliding horizontally off-screen
 *   (e.g. Online Search Bar during iOS push/predictive-back) refract the exact 1:1 pixels directly
 *   behind them instead of clamping backwards and dragging underlying covers / page-edge shadows
 *   into the middle of the pill.
 * - Keeps Y clamped inside `[0, maxY]` at rest, and unclamped during active live vertical slides.
 */
internal fun resolveSingleGlassWorldSpaceSampleOrigin(
    rawSampleX: Float,
    rawSampleY: Float,
    boxH: Int,
    backdropH: Float,
    liveSlideActive: Boolean,
): Offset {
    if (liveSlideActive || backdropH <= 1f) {
        return Offset(x = rawSampleX, y = rawSampleY)
    }
    val maxY = (backdropH - boxH.toFloat()).coerceAtLeast(0f)
    return Offset(
        x = rawSampleX,
        y = rawSampleY.coerceIn(0f, maxY),
    )
}

/**
 * Single-pass True-Refraction AGSL Liquid Glass modifier for standalone pills, capsules, and cards
 * (API 33+): matches Vitro 0.1.0's curved-bevel pixel refraction, nonlinear pale/deep tone curve,
 * grazing specular rim, and analytical shadow in ONE tight `RenderEffect` pass (0 Shadow FBOs,
 * 0 `across` blur passes, 0 `GlassGroup` overhead), with zero-churn uniform/record caching and
 * automatic `Offscreen` texture caching on settled static-backdrop surfaces (e.g. SeriesModal).
 */
@Composable
internal fun Modifier.trueRefractionAgslLiquidGlass(
    shape: Shape,
    holder: SharedPreBlurredVitroBackdrop?,
    directBackdrop: io.github.itshedimisawi.vitro.GlassBackdrop? = null,
    glass: Glass,
    isDarkSurface: Boolean,
    shadowScale: Float = 1f,
    fallbackColorProvider: () -> Color,
    visibleWidthPxProvider: (() -> Float)? = null,
    alignVisibleWidthRight: Boolean = false,
    suspended: Boolean = false,
    hidden: Boolean = false,
    extraBlurDp: Float = 0f,
    backdropSampleRectProvider: ((LayoutCoordinates) -> Rect)? = null,
    pressGlowProvider: (androidx.compose.ui.unit.Density.(widthPx: Float, heightPx: Float) -> DockAgslPressGlow)? = null,
): Modifier {
    val paneCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val posTracker = remember {
        object {
            var x = Float.NaN
            var y = Float.NaN
            var w = -1
            var h = -1
        }
    }
    var coordsVersion by remember { mutableIntStateOf(0) }
    val latestHolder by rememberUpdatedState(holder)
    val latestDirectBackdrop by rememberUpdatedState(directBackdrop)
    val latestGlass by rememberUpdatedState(glass)
    val latestIsDark by rememberUpdatedState(isDarkSurface)
    val latestShadowScale by rememberUpdatedState(shadowScale.coerceIn(0f, 1.5f))
    val latestFallbackProvider by rememberUpdatedState(fallbackColorProvider)
    val latestVisibleWidthProvider by rememberUpdatedState(visibleWidthPxProvider)
    val latestAlignVisibleWidthRight by rememberUpdatedState(alignVisibleWidthRight)
    val latestSuspended by rememberUpdatedState(suspended)
    val latestHidden by rememberUpdatedState(hidden)
    val latestExtraBlurDp by rememberUpdatedState(extraBlurDp.coerceAtLeast(0f))
    val latestSampleRectProvider by rememberUpdatedState(backdropSampleRectProvider)
    val latestPressGlowProvider by rememberUpdatedState(pressGlowProvider)
    val flipCoordCtx = LocalDualFaceFlipCoordContext.current
    val liveDockSlideTick = LocalDockLiveSlideTickProvider.current

    val refractLayer = rememberGraphicsLayer()
    val refractLayerAlt = if (flipCoordCtx?.hasDualFaces == true) rememberGraphicsLayer() else null
    val bakedPostLayer = if (flipCoordCtx != null) rememberGraphicsLayer() else null
    val bakedPostLayerAlt = if (flipCoordCtx?.hasDualFaces == true) rememberGraphicsLayer() else null
    val drawCachePrimary = remember { SingleAgslGlassDrawCache() }
    val drawCacheAlt = remember(flipCoordCtx?.hasDualFaces == true) {
        if (flipCoordCtx?.hasDualFaces == true) SingleAgslGlassDrawCache() else null
    }
    val outlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            var rimSize: Size = Size.Unspecified
            var rimDark: Boolean = false
            var rimTintAlpha: Float = -1f
            var rimBrush: Brush? = null
            var rimStrokePx: Float = -1f
            var rimStroke: Stroke? = null
        }
    }
    // Shared singleton RuntimeShader: RenderEffect.createRuntimeShaderEffect() snapshots all uniforms
    // synchronously on the UI thread, so pooling eliminates 4~6ms/card of SkSL parsing on every SubPage open!
    val shader = remember { SharedAgslRuntimeShaderPool.single() }
    DisposableEffect(refractLayer, refractLayerAlt, bakedPostLayer, bakedPostLayerAlt) {
        onDispose {
            // Reset Kotlin-side draw cache only; do NOT mutate `refractLayer.renderEffect = null`
            // here because a parent `subPageFrozenLayer` (e.g. AboutSubPage closing over the hero
            // canopy) may still hold a native RenderNode ref to `refractLayer` during the close
            // animation—clearing `renderEffect` strips the AGSL circular mask into a dark square!
            // `rememberGraphicsLayer()` releases the layer cleanly once all parent refs drop.
            drawCachePrimary.reset()
            drawCacheAlt?.reset()
        }
    }

    return this
        .onGloballyPositioned { coords ->
            paneCoordsRef[0] = coords
            if (latestSampleRectProvider != null || latestHidden || flipCoordCtx?.isRotated() == true) return@onGloballyPositioned
            val pos = coords.positionInRoot()
            if (pos.x < -4000f || pos.y < -4000f) return@onGloballyPositioned
            val sz = coords.size
            if (posTracker.x.isNaN() ||
                abs(pos.x - posTracker.x) > 0.25f ||
                abs(pos.y - posTracker.y) > 0.25f ||
                sz.width != posTracker.w ||
                sz.height != posTracker.h
            ) {
                posTracker.x = pos.x
                posTracker.y = pos.y
                posTracker.w = sz.width
                posTracker.h = sz.height
                coordsVersion++
            }
        }
        .drawBehind {
            @Suppress("UNUSED_EXPRESSION")
            coordsVersion
            @Suppress("UNUSED_EXPRESSION")
            latestHolder?.readyTickState?.intValue
            @Suppress("UNUSED_EXPRESSION")
            flipCoordCtx?.liveOffsetInvalidationProvider?.invoke()
            val liveSlideVal = liveDockSlideTick?.invoke() ?: 0f
            val liveSlideActive = liveSlideVal > 0.0005f
            if (latestHidden || size.width <= 1f || size.height <= 1f) return@drawBehind
            val visW = latestVisibleWidthProvider?.invoke()?.coerceIn(2f, size.width) ?: size.width
            val visH = size.height
            val effSize = Size(visW, visH)
            val maxR = minOf(visW, visH) * 0.5f
            val rTL: Float
            val rTR: Float
            val rBR: Float
            val rBL: Float
            if (shape is CornerBasedShape) {
                rTL = shape.topStart.toPx(effSize, this).coerceIn(0f, maxR)
                rTR = shape.topEnd.toPx(effSize, this).coerceIn(0f, maxR)
                rBR = shape.bottomEnd.toPx(effSize, this).coerceIn(0f, maxR)
                rBL = shape.bottomStart.toPx(effSize, this).coerceIn(0f, maxR)
            } else {
                rTL = maxR
                rTR = maxR
                rBR = maxR
                rBL = maxR
            }

            val h = latestHolder
            val directBg = latestDirectBackdrop
            val sourceLayer = h?.outputLayer ?: readVitroBackdropLayer(directBg)
            val bCoords = h?.sourceCoords ?: readAttachedVitroBackdropCoordinates(directBg)
            val pCoords = paneCoordsRef[0]
            val customRectProvider = latestSampleRectProvider
            val sourceReady = if (h != null) h.hasBaked else (sourceLayer != null)
            val canRefract = shader != null &&
                !latestSuspended &&
                sourceReady &&
                sourceLayer != null &&
                bCoords != null &&
                bCoords.isAttached &&
                (customRectProvider != null || (pCoords != null && pCoords.isAttached)) &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            var resolvedBackdropW = 0f
            var resolvedBackdropH = 0f
            val sampleRect = if (canRefract) {
                if (customRectProvider != null) {
                    runCatching { customRectProvider(bCoords) }.getOrNull()
                        ?.takeIf {
                            it.left.isFinite() &&
                                it.top.isFinite() &&
                                it.width > 1f &&
                                it.height > 1f
                        }
                } else if (pCoords != null) {
                    val p0 = resolveBackdropSampleOrigin(bCoords, pCoords, flipCoordCtx)
                    if (p0 != null && p0.x.isFinite() && p0.y.isFinite()) {
                        val directSz = h?.directImageSize ?: IntSize.Zero
                        val bW = if (directSz.width > 0) directSz.width.toFloat() else bCoords.size.width.toFloat()
                        val bH = if (directSz.height > 0) directSz.height.toFloat() else bCoords.size.height.toFloat()
                        resolvedBackdropW = bW
                        resolvedBackdropH = bH
                        val resolvedOrigin = resolveSingleGlassWorldSpaceSampleOrigin(
                            rawSampleX = p0.x,
                            rawSampleY = p0.y,
                            boxH = ceil(size.height).toInt(),
                            backdropH = bH,
                            liveSlideActive = liveSlideActive,
                        )
                        Rect(
                            left = resolvedOrigin.x,
                            top = resolvedOrigin.y,
                            right = resolvedOrigin.x + size.width,
                            bottom = resolvedOrigin.y + size.height,
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }
            } else {
                null
            }
            val sampledRel = sampleRect?.let { Offset(it.left, it.top) }
            val sampledInvSx = if (sampleRect != null) {
                (size.width / sampleRect.width.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
            } else {
                1f
            }
            val sampledInvSy = if (sampleRect != null) {
                (size.height / sampleRect.height.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
            } else {
                1f
            }

            if (sampledRel != null && sourceLayer != null && shader != null) {
                val g = latestGlass
                val sScale = latestShadowScale
                val shadowOp = (g.shadowOpacity * sScale).coerceIn(0f, 1f)
                val shadowRadPx = if (shadowOp > 0.001f) g.shadowRadius.toPx() * sScale else 0f
                val shadowOffPx = if (shadowOp > 0.001f) g.shadowOffset.toPx() * sScale else 0f
                val padPx = if (shadowOp > 0.001f && shadowRadPx > 0.1f) {
                    AppleFloatingGlassShadowSpec.padPx(shadowRadPx, shadowOffPx)
                } else {
                    0
                }
                val layerW = (ceil(size.width).toInt() + padPx * 2).coerceAtLeast(2)
                val layerH = (ceil(visH).toInt() + padPx * 2).coerceAtLeast(2)
                val tintColor = g.tint
                val tintAlpha = if (tintColor != Color.Unspecified) {
                    (tintColor.alpha * AGSL_GLASS_TINT_ALPHA_SCALE).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val tintR = if (tintColor != Color.Unspecified) tintColor.red else 0f
                val tintG = if (tintColor != Color.Unspecified) tintColor.green else 0f
                val tintB = if (tintColor != Color.Unspecified) tintColor.blue else 0f
                val bright = g.brightness.coerceIn(-1f, 1f)
                val darkF = if (latestIsDark) 1f else 0f
                val glow = latestPressGlowProvider?.invoke(this, visW, visH) ?: DockAgslPressGlow.None
                val glowActive = glow.isActive
                val glowCx = if (glowActive) glow.centerX + padPx.toFloat() else 0f
                val glowCy = if (glowActive) glow.centerY + padPx.toFloat() else 0f
                val glowRx = if (glowActive) glow.radiusX.coerceAtLeast(1f) else 1f
                val glowRy = if (glowActive) glow.radiusY.coerceAtLeast(1f) else 1f
                val glowBig = if (glowActive) glow.bigOpacity.coerceIn(0f, 1f) else 0f
                val glowLit = if (glowActive) glow.littleOpacity.coerceIn(0f, 1f) else 0f
                val glowGain = if (glowActive) glow.dodgeGain else 1.667f
                val glowTarget = if (glowActive) glow.targetMask else 0f

                val isRotatedNow = flipCoordCtx?.isRotated() == true
                val curFaceKey = flipCoordCtx?.faceKey() ?: 0
                val useAltSlot = flipCoordCtx?.hasDualFaces == true && (curFaceKey and 1) == 1
                // Keep Front and Back face RenderNodes (`refractLayer` vs `refractLayerAlt`) and
                // uniform caches strictly isolated: `bakedPostLayer.record { drawLayer(refractLayer) }`
                // retains a live child RenderNode reference, so mutating a shared `refractLayer.renderEffect`
                // on the Back face would overwrite the Front face's `uFrame` width inside `bakedPostLayer`
                // and cause a +60~100px width snap on the exact landing frame of every return flip!
                val activeRefractLayer = if (useAltSlot && refractLayerAlt != null) refractLayerAlt else refractLayer
                val drawCache = if (useAltSlot && drawCacheAlt != null) drawCacheAlt else drawCachePrimary
                val activeBakedSlotMeta = if (useAltSlot) drawCache.bakedSlot1 else drawCache.bakedSlot0
                val candidateBakedLayer = if (flipCoordCtx != null) {
                    if (useAltSlot) bakedPostLayerAlt else bakedPostLayer
                } else {
                    null
                }
                if (isRotatedNow) {
                    // Android 16 Skia/HWUI truncates RenderEffect.createRuntimeShaderEffect's
                    // "backdrop" input texture when drawn directly under a 3D perspective rotationY
                    // matrix, leaving a right-edge dark charcoal band.
                    // 1) Fast hit path (0.01ms GPU blit, ZERO RuntimeShader execution during 3D flight):
                    //    reuse the flat-baked Offscreen post-AGSL layer for the active face slot.
                    // 2) Cold first-flip / un-baked face slot: fall through into the real AGSL path
                    //    below and bake ONCE into `activeBakedPost` (CompositingStrategy.Offscreen,
                    //    flat 2D local coordinates) so drop shadow, 12dp curved refraction, and -45deg
                    //    specular rim are 100% pixel-identical from Frame 0 through landing!
                    val canReuseFlatBakedPost = candidateBakedLayer != null &&
                        !glowActive &&
                        activeBakedSlotMeta.valid &&
                        activeBakedSlotMeta.faceKey == curFaceKey &&
                        activeBakedSlotMeta.layerW == layerW &&
                        activeBakedSlotMeta.layerH == layerH &&
                        activeBakedSlotMeta.padPx == padPx &&
                        nearEq(activeBakedSlotMeta.visW, visW, 0.5f) &&
                        nearEq(activeBakedSlotMeta.dark, darkF) &&
                        nearEq(activeBakedSlotMeta.bright, bright) &&
                        nearEq(activeBakedSlotMeta.tintA, tintAlpha) &&
                        nearEq(activeBakedSlotMeta.tintR, tintR) &&
                        nearEq(activeBakedSlotMeta.tintG, tintG) &&
                        nearEq(activeBakedSlotMeta.tintB, tintB)
                    if (canReuseFlatBakedPost) {
                        if (padPx > 0) {
                            translate(left = -padPx.toFloat(), top = -padPx.toFloat()) {
                                drawLayer(candidateBakedLayer)
                            }
                        } else {
                            drawLayer(candidateBakedLayer)
                        }
                        return@drawBehind
                    }
                }
                val geoChanged = layerW != drawCache.lastLayerW ||
                    layerH != drawCache.lastLayerH ||
                    padPx != drawCache.lastPadPx ||
                    drawCache.lastOutputLayer !== sourceLayer ||
                    drawCache.lastRelX.isNaN() ||
                    abs(sampledRel.x - drawCache.lastRelX) > 0.25f ||
                    abs(sampledRel.y - drawCache.lastRelY) > 0.25f ||
                    drawCache.lastInvSx.isNaN() ||
                    abs(sampledInvSx - drawCache.lastInvSx) > 0.001f ||
                    abs(sampledInvSy - drawCache.lastInvSy) > 0.001f

                val (lx, ly) = computeLightDirection(g.lightAngle)
                val bevelPx = g.refractionHeight.toPx().coerceAtLeast(1f)
                val depthPx = g.refractionAmount.toPx().coerceAtLeast(0f)
                val sat = g.saturation
                val dimF = g.dimming.coerceIn(0f, 1f)
                val hiF = g.highlightIntensity
                val extraBlurPx = if (latestExtraBlurDp > 0.05f) latestExtraBlurDp.dp.toPx() else 0f

                val uniformsChanged = drawCache.cachedEffect == null ||
                    layerW != drawCache.lastLayerW ||
                    layerH != drawCache.lastLayerH ||
                    padPx != drawCache.lastPadPx ||
                    !nearEq(drawCache.uVisW, visW, 0.25f) ||
                    !nearEq(drawCache.uVisH, visH, 0.25f) ||
                    !nearEq(drawCache.uRTL, rTL, 0.25f) ||
                    !nearEq(drawCache.uRTR, rTR, 0.25f) ||
                    !nearEq(drawCache.uRBR, rBR, 0.25f) ||
                    !nearEq(drawCache.uRBL, rBL, 0.25f) ||
                    !nearEq(drawCache.uDensity, density) ||
                    !nearEq(drawCache.uBevel, bevelPx, 0.1f) ||
                    !nearEq(drawCache.uDepth, depthPx, 0.1f) ||
                    !nearEq(drawCache.uSat, sat) ||
                    !nearEq(drawCache.uBright, bright) ||
                    !nearEq(drawCache.uDark, darkF) ||
                    !nearEq(drawCache.uDim, dimF) ||
                    !nearEq(drawCache.uHi, hiF) ||
                    !nearEq(drawCache.uLx, lx) ||
                    !nearEq(drawCache.uLy, ly) ||
                    !nearEq(drawCache.uTintR, tintR) ||
                    !nearEq(drawCache.uTintG, tintG) ||
                    !nearEq(drawCache.uTintB, tintB) ||
                    !nearEq(drawCache.uTintA, tintAlpha) ||
                    !nearEq(drawCache.uShadR, shadowRadPx, 0.1f) ||
                    !nearEq(drawCache.uShadO, shadowOffPx, 0.1f) ||
                    !nearEq(drawCache.uShadOp, shadowOp) ||
                    !nearEq(drawCache.uExtraBlurPx, extraBlurPx, 0.25f) ||
                    !nearEq(drawCache.uGlowCx, glowCx, 0.25f) ||
                    !nearEq(drawCache.uGlowCy, glowCy, 0.25f) ||
                    !nearEq(drawCache.uGlowRx, glowRx, 0.25f) ||
                    !nearEq(drawCache.uGlowRy, glowRy, 0.25f) ||
                    !nearEq(drawCache.uGlowBig, glowBig) ||
                    !nearEq(drawCache.uGlowLit, glowLit) ||
                    !nearEq(drawCache.uGlowGain, glowGain) ||
                    !nearEq(drawCache.uGlowTarget, glowTarget)

                val curBakeVersion = h?.bakeVersion ?: -1L
                val bakeChanged = h != null && curBakeVersion != drawCache.lastBakeVersion
                if (geoChanged || uniformsChanged) {
                    drawCache.geoUniformStableFrames = 0
                } else {
                    drawCache.geoUniformStableFrames = (drawCache.geoUniformStableFrames + 1).coerceAtMost(8)
                }
                if (geoChanged || uniformsChanged || bakeChanged) {
                    drawCache.stableFrames = 0
                } else {
                    drawCache.stableFrames = (drawCache.stableFrames + 1).coerceAtMost(8)
                }
                drawCache.lastBakeVersion = curBakeVersion

                // Keep a post-AGSL Offscreen texture cache STRICTLY inside 3D dual-face flip hosts
                // (`flipCoordCtx != null` — ReadingNow cards, TopBar capsules & secondary bar) so
                // 3D rotationY blits the exact flat-baked curved-refraction GPU texture with 0 bevel,
                // shadow, or brightness flash on takeoff and landing. Skip baking only while a
                // variable-width capsule is actively sliding horizontally (> 1.5px/frame at rest)
                // so horizontal tab slides incur 0 extra Offscreen FBO allocations, while the final
                // resting frame AND any rotated 3D flip frame ALWAYS bake the real AGSL texture!
                val canBakeNow = flipCoordCtx != null && isRotatedNow && !glowActive
                val activeBakedPost = if (canBakeNow) candidateBakedLayer else null
                if (activeRefractLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                    activeRefractLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }

                if (geoChanged || bakeChanged) {
                    val sampleExtendsOutsideBackdrop = liveSlideActive ||
                        (resolvedBackdropW > 1f && (sampledRel.x < 0f || sampledRel.x + size.width > resolvedBackdropW)) ||
                        (resolvedBackdropH > 1f && (sampledRel.y < 0f || sampledRel.y + size.height > resolvedBackdropH))
                    activeRefractLayer.clip = true
                    activeRefractLayer.record(size = IntSize(layerW, layerH)) {
                        if (sampleExtendsOutsideBackdrop) {
                            drawRect(if (latestIsDark) Color.Black else Color.White)
                        }
                        withTransform({
                            if (padPx > 0) {
                                translate(left = padPx.toFloat(), top = padPx.toFloat())
                            }
                            if (abs(sampledInvSx - 1f) > 0.001f || abs(sampledInvSy - 1f) > 0.001f) {
                                scale(scaleX = sampledInvSx, scaleY = sampledInvSy, pivot = Offset.Zero)
                            }
                            translate(left = -sampledRel.x, top = -sampledRel.y)
                        }) {
                            val directBmp = h?.directImageBitmap
                            val directSz = h?.directImageSize ?: IntSize.Zero
                            if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                drawImage(
                                    image = directBmp,
                                    dstSize = directSz,
                                    filterQuality = FilterQuality.Low,
                                )
                            } else {
                                drawLayer(sourceLayer)
                            }
                        }
                    }
                    drawCache.lastLayerW = layerW
                    drawCache.lastLayerH = layerH
                    drawCache.lastPadPx = padPx
                    drawCache.lastRelX = sampledRel.x
                    drawCache.lastRelY = sampledRel.y
                    drawCache.lastInvSx = sampledInvSx
                    drawCache.lastInvSy = sampledInvSy
                    drawCache.lastOutputLayer = sourceLayer
                }

                if (uniformsChanged) {
                    val frameCenterX = if (latestAlignVisibleWidthRight) {
                        padPx.toFloat() + (size.width - visW * 0.5f)
                    } else {
                        padPx.toFloat() + visW * 0.5f
                    }
                    shader.setFloatUniform("uViewSize", layerW.toFloat(), layerH.toFloat())
                    shader.setFloatUniform(
                        "uFrame",
                        frameCenterX,
                        padPx.toFloat() + visH * 0.5f,
                        visW * 0.5f,
                        visH * 0.5f,
                    )
                    shader.setFloatUniform("uCorners", rTL, rTR, rBR, rBL)
                    shader.setFloatUniform("uDensity", density)
                    shader.setFloatUniform("uBevel", bevelPx)
                    shader.setFloatUniform("uDepth", depthPx)
                    shader.setFloatUniform("uSaturation", sat)
                    shader.setFloatUniform("uBrightness", bright)
                    shader.setFloatUniform("uDark", darkF)
                    shader.setFloatUniform("uDimming", dimF)
                    shader.setFloatUniform("uHighlight", hiF)
                    shader.setFloatUniform("uLight", lx, ly)
                    shader.setFloatUniform("uTint", tintR, tintG, tintB, tintAlpha)
                    shader.setFloatUniform("uShadow", shadowRadPx, shadowOffPx, shadowOp)
                    shader.setFloatUniform("uGlowPosRad", glowCx, glowCy, glowRx, glowRy)
                    shader.setFloatUniform("uGlowParams", glowBig, glowLit, glowGain, glowTarget)
                    val shaderEff = AndroidRenderEffect.createRuntimeShaderEffect(shader, "backdrop")
                    val eff = (
                        if (extraBlurPx > 0.35f) {
                            // iOS 26 size-adaptive thick-sheet scattering: dissolve busy covers before
                            // AGSL refraction so large sheets feel substantially thicker while keeping
                            // curved bevel lensing and specular rims crisp.
                            val blurEff = AndroidRenderEffect.createBlurEffect(
                                extraBlurPx,
                                extraBlurPx,
                                android.graphics.Shader.TileMode.CLAMP,
                            )
                            AndroidRenderEffect.createChainEffect(shaderEff, blurEff)
                        } else {
                            shaderEff
                        }
                    ).asComposeRenderEffect()
                    drawCache.cachedEffect = eff
                    drawCache.uVisW = visW
                    drawCache.uVisH = visH
                    drawCache.uRTL = rTL
                    drawCache.uRTR = rTR
                    drawCache.uRBR = rBR
                    drawCache.uRBL = rBL
                    drawCache.uDensity = density
                    drawCache.uBevel = bevelPx
                    drawCache.uDepth = depthPx
                    drawCache.uSat = sat
                    drawCache.uBright = bright
                    drawCache.uDark = darkF
                    drawCache.uDim = dimF
                    drawCache.uHi = hiF
                    drawCache.uLx = lx
                    drawCache.uLy = ly
                    drawCache.uTintR = tintR
                    drawCache.uTintG = tintG
                    drawCache.uTintB = tintB
                    drawCache.uTintA = tintAlpha
                    drawCache.uShadR = shadowRadPx
                    drawCache.uShadO = shadowOffPx
                    drawCache.uShadOp = shadowOp
                    drawCache.uExtraBlurPx = extraBlurPx
                    drawCache.uGlowCx = glowCx
                    drawCache.uGlowCy = glowCy
                    drawCache.uGlowRx = glowRx
                    drawCache.uGlowRy = glowRy
                    drawCache.uGlowBig = glowBig
                    drawCache.uGlowLit = glowLit
                    drawCache.uGlowGain = glowGain
                    drawCache.uGlowTarget = glowTarget
                    activeRefractLayer.renderEffect = eff
                }

                val drawnLayer = if (activeBakedPost != null) {
                    val slotMatches = activeBakedSlotMeta.valid &&
                        activeBakedSlotMeta.faceKey == curFaceKey &&
                        activeBakedSlotMeta.layerW == layerW &&
                        activeBakedSlotMeta.layerH == layerH &&
                        activeBakedSlotMeta.padPx == padPx &&
                        nearEq(activeBakedSlotMeta.visW, visW, 0.5f) &&
                        nearEq(activeBakedSlotMeta.dark, darkF) &&
                        nearEq(activeBakedSlotMeta.bright, bright) &&
                        nearEq(activeBakedSlotMeta.tintA, tintAlpha) &&
                        nearEq(activeBakedSlotMeta.tintR, tintR) &&
                        nearEq(activeBakedSlotMeta.tintG, tintG) &&
                        nearEq(activeBakedSlotMeta.tintB, tintB)
                    if (geoChanged || uniformsChanged || bakeChanged || !slotMatches) {
                        if (activeBakedPost.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                            activeBakedPost.compositingStrategy = LayerCompositingStrategy.Offscreen
                        }
                        activeBakedPost.clip = true
                        activeBakedPost.renderEffect = null
                        activeBakedPost.record(size = IntSize(layerW, layerH)) {
                            drawLayer(activeRefractLayer)
                        }
                        drawCache.bakedPostValid = true
                        activeBakedSlotMeta.valid = true
                        activeBakedSlotMeta.faceKey = curFaceKey
                        activeBakedSlotMeta.layerW = layerW
                        activeBakedSlotMeta.layerH = layerH
                        activeBakedSlotMeta.padPx = padPx
                        activeBakedSlotMeta.visW = visW
                        activeBakedSlotMeta.dark = darkF
                        activeBakedSlotMeta.bright = bright
                        activeBakedSlotMeta.tintA = tintAlpha
                        activeBakedSlotMeta.tintR = tintR
                        activeBakedSlotMeta.tintG = tintG
                        activeBakedSlotMeta.tintB = tintB
                    }
                    activeBakedPost
                } else {
                    if (drawCache.bakedPostValid ||
                            bakedPostLayer?.compositingStrategy == LayerCompositingStrategy.Offscreen ||
                            bakedPostLayerAlt?.compositingStrategy == LayerCompositingStrategy.Offscreen
                    ) {
                        drawCache.bakedPostValid = false
                        drawCache.bakedSlot0.reset()
                        drawCache.bakedSlot1.reset()
                        bakedPostLayer?.compositingStrategy = LayerCompositingStrategy.Auto
                        bakedPostLayerAlt?.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    activeRefractLayer
                }

                if (padPx > 0) {
                    translate(left = -padPx.toFloat(), top = -padPx.toFloat()) {
                        drawLayer(drawnLayer)
                    }
                } else {
                    drawLayer(drawnLayer)
                }
            } else {
                if (outlineCache.outline == null ||
                    outlineCache.size != effSize ||
                    outlineCache.layoutDirection != layoutDirection ||
                    outlineCache.density != density ||
                    abs(outlineCache.cornerPx - rTL) > 0.25f
                ) {
                    outlineCache.outline = shape.createOutline(effSize, layoutDirection, this)
                    outlineCache.size = effSize
                    outlineCache.layoutDirection = layoutDirection
                    outlineCache.density = density
                    outlineCache.cornerPx = rTL
                }
                val outline = outlineCache.outline
                if (outline != null) {
                    drawOutline(outline = outline, color = latestFallbackProvider())
                    val g = latestGlass
                    if (g.highlightIntensity > 0.01f) {
                        val tintColor = g.tint
                        val tintAlpha = if (tintColor != Color.Unspecified) (tintColor.alpha * 0.85f).coerceIn(0f, 1f) else 0f
                        if (outlineCache.rimBrush == null ||
                            outlineCache.rimSize != effSize ||
                            outlineCache.rimDark != latestIsDark ||
                            abs(outlineCache.rimTintAlpha - tintAlpha) > 0.005f
                        ) {
                            outlineCache.rimBrush = buildIos27SuspendedOpticalRimBrush(
                                size = effSize,
                                isDark = latestIsDark,
                                tintAlpha = tintAlpha,
                            )
                            outlineCache.rimSize = effSize
                            outlineCache.rimDark = latestIsDark
                            outlineCache.rimTintAlpha = tintAlpha
                        }
                        val rimPx = 0.95.dp.toPx().coerceAtLeast(1f)
                        val rimStroke = outlineCache.rimStroke?.takeIf { abs(outlineCache.rimStrokePx - rimPx) < 0.05f }
                            ?: Stroke(width = rimPx).also {
                                outlineCache.rimStroke = it
                                outlineCache.rimStrokePx = rimPx
                            }
                        outlineCache.rimBrush?.let { rimBrush ->
                            drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
                        }
                    }
                }
            }
        }
}

/**
 * Shared live geometry bridge connecting `LiquidDockPillBase`, `LiquidDockActionOrb`, and
 * `Modifier.trueRefractionFusedDockGlass` on the outer Dock Row so BOTH shapes + their physical
 * smooth-min liquid metaball fusion bridge render in ONE single tight `RenderEffect` pass!
 */
@Stable
internal class DockBatchedGlassGeometry {
    var rowCoords: LayoutCoordinates? = null
    var pillCoords: LayoutCoordinates? = null
    var orbCoords: LayoutCoordinates? = null
    var layoutVersion by mutableIntStateOf(0)
    var orbScaleProvider: (() -> Float)? = null
    var orbVisibleProvider: (() -> Boolean)? = null
    var zeroLayoutPillWidthPxProvider: (() -> Float)? = null
    var zeroLayoutPillHeightPxProvider: (() -> Float)? = null
    var zeroLayoutPillOffsetXPxProvider: (() -> Float)? = null
    var zeroLayoutPillOffsetYPxProvider: (() -> Float)? = null
    var zeroLayoutDockSpanWidthPxProvider: (() -> Float)? = null
    var zeroLayoutStretchPxProvider: (() -> Float)? = null
    var centerZeroLayoutPill: Boolean = false
    var zeroLayoutOrbRevealProvider: (() -> Float)? = null
    var zeroLayoutOrbGapPxProvider: (() -> Float)? = null
    var zeroLayoutOrbDragProvider: (() -> Offset)? = null
    var zeroLayoutOrbRadiusScaleProvider: (() -> Float)? = null
    var zeroLayoutOrbOffsetXPxProvider: (() -> Float)? = null
    var zeroLayoutOrbOffsetYPxProvider: (() -> Float)? = null
    var zeroLayoutOrbFullRadiusDp: Float = 29f
    var zeroLayoutOrbFollowPillRightEdge: Boolean = false

    private var rowX = Float.NaN
    private var rowY = Float.NaN
    private var pillX = Float.NaN
    private var pillY = Float.NaN
    private var pillW = -1
    private var pillH = -1
    private var orbX = Float.NaN
    private var orbY = Float.NaN
    private var orbW = -1
    private var orbH = -1

    fun updateRowCoords(coords: LayoutCoordinates) {
        rowCoords = coords
        val p = coords.positionInRoot()
        if (rowX.isNaN() || abs(p.x - rowX) > 0.25f || abs(p.y - rowY) > 0.25f) {
            rowX = p.x
            rowY = p.y
            layoutVersion++
        }
    }

    fun updatePillCoords(coords: LayoutCoordinates) {
        pillCoords = coords
        val p = coords.positionInRoot()
        val s = coords.size
        if (pillX.isNaN() || abs(p.x - pillX) > 0.25f || abs(p.y - pillY) > 0.25f || s.width != pillW || s.height != pillH) {
            pillX = p.x
            pillY = p.y
            pillW = s.width
            pillH = s.height
            layoutVersion++
        }
    }

    fun updateOrbCoords(coords: LayoutCoordinates) {
        orbCoords = coords
        val p = coords.positionInRoot()
        val s = coords.size
        if (orbX.isNaN() || abs(p.x - orbX) > 0.25f || abs(p.y - orbY) > 0.25f || s.width != orbW || s.height != orbH) {
            orbX = p.x
            orbY = p.y
            orbW = s.width
            orbH = s.height
            layoutVersion++
        }
    }

    fun clearOrb() {
        orbScaleProvider = null
        orbVisibleProvider = null
        orbCoords = null
        orbX = Float.NaN
        orbY = Float.NaN
        orbW = -1
        orbH = -1
        layoutVersion++
    }
}

/**
 * Single-pass True-Refraction + Smooth-Min Metaball Fusion AGSL Glass modifier for `LiquidNavigationDock`:
 * replaces Vitro's `glassEffectContainer(spacing = 6.dp)` + Pill `.glassEffect` + Orb `.glassEffect`
 * + separate Shadow FBO + separate Adaptive Veil Canvas with ONE single tight ~960x190px `RenderEffect`,
 * with zero-churn uniform/record caching and automatic `Offscreen` settle caching!
 */
@Composable
internal fun Modifier.trueRefractionFusedDockGlass(
    geometry: DockBatchedGlassGeometry,
    holder: SharedPreBlurredVitroBackdrop,
    fusionSpacing: Dp = 6.dp,
    appIsLight: Boolean,
    blurLevel: Float,
    darkSurfaceFracProvider: () -> Float,
    buoyancyProvider: () -> Float,
    adaptiveVeilProvider: () -> Color,
    fallbackColorProvider: () -> Color,
    fallbackBorderColor: Color,
    suspended: Boolean = false,
    shadowScaleProvider: () -> Float = { 0f },
    pillVisibleProvider: () -> Boolean = { true },
    pressGlowProvider: (
        androidx.compose.ui.unit.Density.(
            pillW: Float,
            pillH: Float,
            pillCx: Float,
            pillCy: Float,
            orbCx: Float,
            orbCy: Float,
            orbHalf: Float,
        ) -> DockAgslPressGlow
    )? = null,
): Modifier {
    val latestHolder by rememberUpdatedState(holder)
    val latestBlurLevel by rememberUpdatedState(blurLevel.coerceIn(0f, 1f))
    val latestDarkFrac by rememberUpdatedState(darkSurfaceFracProvider)
    val latestBuoyancy by rememberUpdatedState(buoyancyProvider)
    val latestShadowScaleProvider by rememberUpdatedState(shadowScaleProvider)
    val latestPillVisible by rememberUpdatedState(pillVisibleProvider)
    val latestPressGlowProvider by rememberUpdatedState(pressGlowProvider)
    val latestAdaptiveVeil by rememberUpdatedState(adaptiveVeilProvider)
    val latestFallback by rememberUpdatedState(fallbackColorProvider)
    val latestFallbackBorder by rememberUpdatedState(fallbackBorderColor)
    val latestSuspended by rememberUpdatedState(suspended)
    val dockFlipCoordCtx = LocalDualFaceFlipCoordContext.current
    val liveDockSlideTick = LocalDockLiveSlideTickProvider.current

    val dockLayer = rememberGraphicsLayer()
    val drawCache = remember { DockFusedAgslDrawCache() }
    val shader = remember { SharedAgslRuntimeShaderPool.fusedDual() }
    DisposableEffect(dockLayer) {
        onDispose {
            drawCache.reset()
        }
    }

    return this
        .onGloballyPositioned { coords ->
            geometry.updateRowCoords(coords)
        }
        .drawBehind {
            @Suppress("UNUSED_EXPRESSION")
            geometry.layoutVersion
            @Suppress("UNUSED_EXPRESSION")
            latestHolder.readyTickState.intValue
            val liveSlideVal = liveDockSlideTick?.invoke() ?: 0f
            val liveSlideActive = liveSlideVal > 0.0005f
            val rCoords = geometry.rowCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pCoords = geometry.pillCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pillSize = pCoords.size
            if (pillSize.width <= 1 || pillSize.height <= 1) return@drawBehind
            val pillPos = runCatching { rCoords.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
                ?.takeIf { it.x.isFinite() && it.y.isFinite() } ?: return@drawBehind

            val bVal = latestBuoyancy()
            val zeroLayoutPillWProvider = geometry.zeroLayoutPillWidthPxProvider
            val livePillWidthPx = if (zeroLayoutPillWProvider != null) {
                zeroLayoutPillWProvider().coerceIn(2f, pillSize.width * 1.10f)
            } else {
                pillSize.width.toFloat()
            }
            val livePillHeightPx = geometry.zeroLayoutPillHeightPxProvider?.invoke()
                ?.coerceIn(2f, pillSize.height * 1.12f)
                ?: pillSize.height.toFloat()
            val zScale = computeGlasmioPressScale(
                widthDp = livePillWidthPx / density,
                heightDp = livePillHeightPx / density,
                puff = bVal,
            )
            val pillHalfW = livePillWidthPx * 0.5f * zScale
            val pillHalfH = livePillHeightPx * 0.5f * zScale
            val pillOffsetX = geometry.zeroLayoutPillOffsetXPxProvider?.invoke() ?: 0f
            val pillCx = if (geometry.centerZeroLayoutPill) {
                pillPos.x + pillSize.width * 0.5f + (geometry.zeroLayoutStretchPxProvider?.invoke() ?: 0f)
            } else {
                pillPos.x + pillOffsetX + livePillWidthPx * 0.5f
            }
            val baseRowCy = pillPos.y + pillSize.height * 0.5f
            val pillCy = baseRowCy + (geometry.zeroLayoutPillOffsetYPxProvider?.invoke() ?: 0f)
            val pillR = minOf(pillHalfW, pillHalfH)

            val orbVisibleNow = geometry.orbVisibleProvider?.invoke() ?: false
            var hasOrb = false
            var orbCx = 0f
            var orbCy = 0f
            var orbHalf = 0f
            val zeroLayoutOrbRevealProvider = geometry.zeroLayoutOrbRevealProvider
            var followOrbRevealNow = 0f
            val compactOrbRadScale = (geometry.zeroLayoutOrbRadiusScaleProvider?.invoke() ?: 1f).coerceIn(0.55f, 1.25f)
            if (zeroLayoutPillWProvider != null && zeroLayoutOrbRevealProvider != null) {
                if (orbVisibleNow) {
                    val orbReveal = zeroLayoutOrbRevealProvider().coerceIn(0f, 1f)
                    val oScale = (geometry.orbScaleProvider?.invoke() ?: 1f).coerceIn(0.6f, 1.35f)
                    val fullOrbHalfPx = geometry.zeroLayoutOrbFullRadiusDp.dp.toPx() * compactOrbRadScale
                    if (geometry.zeroLayoutOrbFollowPillRightEdge) {
                        if (orbReveal > 0.005f) {
                            followOrbRevealNow = orbReveal
                            val gapPx = geometry.zeroLayoutOrbGapPxProvider?.invoke() ?: 8.dp.toPx()
                            val pitchPx = fullOrbHalfPx * 2f + gapPx
                            val tRad = (orbReveal / 0.14f).coerceIn(0f, 1f)
                            val budRadiusScale = 0.94f + 0.06f * (tRad * tRad * (3f - 2f * tRad))
                            orbHalf = fullOrbHalfPx * budRadiusScale * oScale
                            val drag = geometry.zeroLayoutOrbDragProvider?.invoke() ?: Offset.Zero
                            // Start concentric inside pill's right semicircular cap and bud outward via smin!
                            orbCx = pillCx + pillHalfW - fullOrbHalfPx + pitchPx * orbReveal + drag.x
                            orbCy = pillCy + drag.y
                            hasOrb = true
                        }
                    } else {
                        val minOrbHalfPx = 11.dp.toPx()
                        orbHalf = fullOrbHalfPx * orbReveal * oScale
                        if (orbHalf >= minOrbHalfPx) {
                            val drag = geometry.zeroLayoutOrbDragProvider?.invoke() ?: Offset.Zero
                            val stretchPx = geometry.zeroLayoutStretchPxProvider?.invoke() ?: 0f
                            val gapPx = (geometry.zeroLayoutOrbGapPxProvider?.invoke() ?: 8.dp.toPx()) * orbReveal
                            val baseGapPx = 8.dp.toPx() * orbReveal
                            val dockLeftX = pillPos.x - stretchPx
                            val dockSpanW = geometry.zeroLayoutDockSpanWidthPxProvider?.invoke() ?: pillSize.width.toFloat()
                            val gapDeltaPx = gapPx - baseGapPx
                            val orbOffsetX = geometry.zeroLayoutOrbOffsetXPxProvider?.invoke() ?: 0f
                            orbCx = dockLeftX + dockSpanW - fullOrbHalfPx * orbReveal + gapDeltaPx + orbOffsetX + drag.x
                            orbCy = baseRowCy + (geometry.zeroLayoutOrbOffsetYPxProvider?.invoke() ?: 0f) + drag.y
                            hasOrb = true
                        }
                    }
                }
            } else {
                val oCoords = if (orbVisibleNow) geometry.orbCoords?.takeIf { it.isAttached } else null
                if (oCoords != null && oCoords.size.width > 2 && oCoords.size.height > 2) {
                    val orbPos = runCatching { rCoords.localPositionOf(oCoords, Offset.Zero) }.getOrNull()
                        ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                    if (orbPos != null) {
                        val oScale = (geometry.orbScaleProvider?.invoke() ?: 1f).coerceIn(0.6f, 1.35f)
                        val minOrbHalfPx = 11.dp.toPx()
                        orbHalf = minOf(oCoords.size.width, oCoords.size.height) * 0.5f * oScale
                        if (orbHalf >= minOrbHalfPx) {
                            orbCx = orbPos.x + oCoords.size.width * 0.5f
                            orbCy = orbPos.y + oCoords.size.height * 0.5f
                            hasOrb = true
                        }
                    }
                }
            }

            val pillVisibleNow = latestPillVisible()
            if (!pillVisibleNow && !hasOrb) return@drawBehind

            val darkFrac = latestDarkFrac().coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            val h = latestHolder
            val bCoords = h.sourceCoords
            val canRefract = shader != null &&
                !latestSuspended &&
                h.hasBaked &&
                bCoords != null &&
                bCoords.isAttached &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            val rowRelInBackdrop = if (canRefract) {
                resolveBackdropSampleOrigin(bCoords, rCoords, dockFlipCoordCtx)
                    ?.takeIf { it.x.isFinite() && it.y.isFinite() }
            } else {
                null
            }

            if (rowRelInBackdrop != null && shader != null) {
                val blur = latestBlurLevel
                val orbFullHalfPx = (geometry.zeroLayoutOrbFullRadiusDp * compactOrbRadScale + 2f).dp.toPx().coerceAtLeast(1f)
                val orbSizeFrac = if (!hasOrb) {
                    0f
                } else if (geometry.zeroLayoutOrbFollowPillRightEdge) {
                    val tb = ((followOrbRevealNow - 0.05f) / 0.25f).coerceIn(0f, 1f)
                    tb * tb * (3f - 2f * tb)
                } else {
                    ((orbHalf / orbFullHalfPx) - 0.32f).coerceIn(0f, 0.68f) / 0.68f
                }
                val blendPx = fusionSpacing.toPx().coerceAtLeast(0f) * orbSizeFrac
                // Match `rememberIos27Glass(Chrome)` 1:1 across continuous darkFrac!
                val lightBright = ios27LightGlassBrightness(blur)
                val darkBright = 0.36f + blur * 0.28f
                val effBright = lightBright * lightFrac + darkBright * darkFrac
                val lightSat = IOS27_LIGHT_GLASS_SATURATION
                val darkSat = 1.12f
                val effSat = lightSat * lightFrac + darkSat * darkFrac
                val effDimming = 0f
                val lightHi = 0.98f + blur * 0.14f
                val darkHi = 0.94f + blur * 0.14f
                val effHighlight = lightHi * lightFrac + darkHi * darkFrac

                val lightTint = ios27ChromeTint(ios27BaseTintAlpha(blur, isDark = false), isDark = false)
                val darkTint = ios27ChromeTint(ios27BaseTintAlpha(blur, isDark = true), isDark = true)
                val baseTint = premulLerpColor(lightTint, darkTint, darkFrac)
                val adaptiveVeil = latestAdaptiveVeil()

                // Single unified Apple Light Mode floating glass shadow
                val sScale = latestShadowScaleProvider().coerceIn(0f, 1.5f)
                val shadowOp = if (appIsLight && sScale > 0.001f) {
                    (AppleFloatingGlassShadowSpec.lightOpacity * sScale * lightFrac).coerceIn(0f, 0.25f)
                } else {
                    0f
                }
                val baseShadowRadPx = AppleFloatingGlassShadowSpec.lightBlurRadiusDp.toPx()
                val baseShadowOffPx = AppleFloatingGlassShadowSpec.lightOffsetYDp.toPx()
                val shadowRadPx = if (shadowOp > 0.001f) baseShadowRadPx * sScale else 0f
                val shadowOffPx = if (shadowOp > 0.001f) baseShadowOffPx * sScale else 0f
                val shadowReservePx = AppleFloatingGlassShadowSpec.padPx(baseShadowRadPx, baseShadowOffPx).toFloat()
                val padPx = maxOf(
                    2f + if (hasOrb) ceil(blendPx * 0.5f) else 0f,
                    shadowReservePx,
                ).toInt()

                var minX = if (pillVisibleNow) pillCx - pillHalfW else orbCx - orbHalf
                var minY = if (pillVisibleNow) pillCy - pillHalfH else orbCy - orbHalf
                var maxX = if (pillVisibleNow) pillCx + pillHalfW else orbCx + orbHalf
                var maxY = if (pillVisibleNow) pillCy + pillHalfH else orbCy + orbHalf
                if (pillVisibleNow && hasOrb) {
                    minX = minOf(minX, orbCx - orbHalf)
                    minY = minOf(minY, orbCy - orbHalf)
                    maxX = maxOf(maxX, orbCx + orbHalf)
                    maxY = maxOf(maxY, orbCy + orbHalf)
                }
                // Anchor dockLayer to the Row's constant outer bounds (expanding only on extreme overdrag)
                // and trim shadow padding cleanly to the physical backdrop viewport edge (matching
                // SinglePassAgslPopoverGlass 1:1) so bottom shadow reserve NEVER pushes `rawSampleY + boxH`
                // past `backdropH` and shifts the refracted background by ~26px on Dock `+` orb handoff!
                val rowW = ceil(size.width).toInt().coerceAtLeast(2)
                val rowH = ceil(size.height).toInt().coerceAtLeast(2)
                val directSz = h.directImageSize
                val rawBackdropW = if (directSz.width > 0) directSz.width.toFloat() else (bCoords?.size?.width ?: 0).toFloat()
                val rawBackdropH = if (directSz.height > 0) directSz.height.toFloat() else (bCoords?.size?.height ?: 0).toFloat()
                val rawBoxLeft = minOf(0, kotlin.math.floor(minX - padPx).toInt())
                val rawBoxTop = minOf(0, kotlin.math.floor(minY - padPx).toInt())
                val rawBoxRight = maxOf(rowW, ceil(maxX + padPx).toInt())
                val rawBoxBottom = maxOf(rowH, ceil(maxY + padPx).toInt())
                val minLocalLeft = if (rawBackdropW > 1f) ceil(-rowRelInBackdrop.x).toInt() else rawBoxLeft
                val minLocalTop = if (rawBackdropH > 1f) ceil(-rowRelInBackdrop.y).toInt() else rawBoxTop
                val maxLocalRight = if (rawBackdropW > 1f) kotlin.math.floor(rawBackdropW - rowRelInBackdrop.x).toInt() else rawBoxRight
                val maxLocalBottom = if (rawBackdropH > 1f) kotlin.math.floor(rawBackdropH - rowRelInBackdrop.y).toInt() else rawBoxBottom
                val boxLeft = if (rawBoxLeft < minLocalLeft && minLocalLeft < rawBoxRight - 2) minLocalLeft else rawBoxLeft
                val boxTop = if (rawBoxTop < minLocalTop && minLocalTop < rawBoxBottom - 2) minLocalTop else rawBoxTop
                val boxRight = if (rawBoxRight > maxLocalRight && maxLocalRight > boxLeft + 2) maxLocalRight else rawBoxRight
                val boxBottom = if (!liveSlideActive && rawBoxBottom > maxLocalBottom && maxLocalBottom > boxTop + 2) {
                    maxLocalBottom
                } else {
                    rawBoxBottom
                }
                val boxW = (boxRight - boxLeft).coerceAtLeast(2)
                val boxH = (boxBottom - boxTop).coerceAtLeast(2)

                val f0x = if (pillVisibleNow) pillCx - boxLeft else orbCx - boxLeft
                val f0y = if (pillVisibleNow) pillCy - boxTop else orbCy - boxTop
                val f0w = if (pillVisibleNow) pillHalfW else orbHalf
                val f0h = if (pillVisibleNow) pillHalfH else orbHalf
                val r0 = if (pillVisibleNow) pillR else orbHalf
                val hasSecondShape = pillVisibleNow && hasOrb
                val f1x = if (hasSecondShape) orbCx - boxLeft else 0f
                val f1y = if (hasSecondShape) orbCy - boxTop else 0f
                val f1Half = if (hasSecondShape) orbHalf else 0f
                val hasSecondF = if (hasSecondShape) 1f else 0f
                val effBlendPx = if (hasSecondShape) blendPx else 0f
                val bevelPx = 12.dp.toPx()
                val depthPx = 26.dp.toPx()
                val tintA = baseTint.alpha * AGSL_GLASS_TINT_ALPHA_SCALE
                val veilA = adaptiveVeil.alpha.coerceIn(0f, 0.92f)
                val glow = latestPressGlowProvider?.invoke(
                    this,
                    livePillWidthPx,
                    livePillHeightPx,
                    pillCx,
                    pillCy,
                    orbCx,
                    orbCy,
                    if (hasOrb) orbHalf else 0f,
                ) ?: DockAgslPressGlow.None
                val glowActive = glow.isActive
                val glowCx = if (glowActive) glow.centerX - boxLeft.toFloat() else 0f
                val glowCy = if (glowActive) glow.centerY - boxTop.toFloat() else 0f
                val glowRx = if (glowActive) glow.radiusX.coerceAtLeast(1f) else 1f
                val glowRy = if (glowActive) glow.radiusY.coerceAtLeast(1f) else 1f
                val glowBig = if (glowActive) glow.bigOpacity.coerceIn(0f, 1f) else 0f
                val glowLit = if (glowActive) glow.littleOpacity.coerceIn(0f, 1f) else 0f
                val glowGain = if (glowActive) glow.dodgeGain else 1.667f
                val glowTarget = if (glowActive) glow.targetMask else 0f

                val backdropW = rawBackdropW.coerceAtLeast(boxW.toFloat())
                val backdropH = rawBackdropH.coerceAtLeast(boxH.toFloat())
                val rawSampleX = rowRelInBackdrop.x + boxLeft.toFloat()
                val rawSampleY = rowRelInBackdrop.y + boxTop.toFloat()
                val clampedSample = if (liveSlideActive) {
                    // Live vertical Dock slide: keep Y strictly unclamped in world space so book covers
                    // stay stationary behind the descending/rising glass Dock instead of freezing & dragging!
                    val maxX = (backdropW - boxW.toFloat()).coerceAtLeast(0f)
                    Offset(x = rawSampleX.coerceIn(0f, maxX), y = rawSampleY)
                } else {
                    computeClampedBackdropSampleOrigin(
                        rawSampleX = rawSampleX,
                        rawSampleY = rawSampleY,
                        boxW = boxW,
                        boxH = boxH,
                        backdropW = backdropW,
                        backdropH = backdropH,
                    )
                }

                val geoChanged = boxLeft != drawCache.lastBoxLeft ||
                    boxTop != drawCache.lastBoxTop ||
                    boxW != drawCache.lastBoxW ||
                    boxH != drawCache.lastBoxH ||
                    drawCache.lastOutputLayer !== h.outputLayer ||
                    drawCache.lastRelX.isNaN() ||
                    abs(clampedSample.x - drawCache.lastRelX) > 0.25f ||
                    abs(clampedSample.y - drawCache.lastRelY) > 0.25f

                val uniformsChanged = drawCache.cachedEffect == null ||
                    boxW != drawCache.lastBoxW ||
                    boxH != drawCache.lastBoxH ||
                    !nearEq(drawCache.uF0x, f0x, 0.2f) ||
                    !nearEq(drawCache.uF0y, f0y, 0.2f) ||
                    !nearEq(drawCache.uF0w, f0w, 0.2f) ||
                    !nearEq(drawCache.uF0h, f0h, 0.2f) ||
                    !nearEq(drawCache.uR0, r0, 0.2f) ||
                    !nearEq(drawCache.uHasSecond, hasSecondF) ||
                    (hasSecondShape && (
                        !nearEq(drawCache.uF1x, f1x, 0.2f) ||
                            !nearEq(drawCache.uF1y, f1y, 0.2f) ||
                            !nearEq(drawCache.uF1w, f1Half, 0.2f) ||
                            !nearEq(drawCache.uF1h, f1Half, 0.2f) ||
                            !nearEq(drawCache.uR1, f1Half, 0.2f)
                        )) ||
                    !nearEq(drawCache.uBlend, effBlendPx, 0.1f) ||
                    !nearEq(drawCache.uDensity, density) ||
                    !nearEq(drawCache.uBevel, bevelPx, 0.1f) ||
                    !nearEq(drawCache.uDepth, depthPx, 0.1f) ||
                    !nearEq(drawCache.uSat, effSat) ||
                    !nearEq(drawCache.uBright, effBright) ||
                    !nearEq(drawCache.uDark, darkFrac) ||
                    !nearEq(drawCache.uDim, effDimming) ||
                    !nearEq(drawCache.uHi, effHighlight) ||
                    !nearEq(drawCache.uTintR, baseTint.red) ||
                    !nearEq(drawCache.uTintG, baseTint.green) ||
                    !nearEq(drawCache.uTintB, baseTint.blue) ||
                    !nearEq(drawCache.uTintA, tintA) ||
                    !nearEq(drawCache.uVeilR, adaptiveVeil.red) ||
                    !nearEq(drawCache.uVeilG, adaptiveVeil.green) ||
                    !nearEq(drawCache.uVeilB, adaptiveVeil.blue) ||
                    !nearEq(drawCache.uVeilA, veilA) ||
                    !nearEq(drawCache.uShadR, shadowRadPx, 0.1f) ||
                    !nearEq(drawCache.uShadO, shadowOffPx, 0.1f) ||
                    !nearEq(drawCache.uShadOp, shadowOp) ||
                    !nearEq(drawCache.uGlowCx, glowCx, 0.25f) ||
                    !nearEq(drawCache.uGlowCy, glowCy, 0.25f) ||
                    !nearEq(drawCache.uGlowRx, glowRx, 0.25f) ||
                    !nearEq(drawCache.uGlowRy, glowRy, 0.25f) ||
                    !nearEq(drawCache.uGlowBig, glowBig) ||
                    !nearEq(drawCache.uGlowLit, glowLit) ||
                    !nearEq(drawCache.uGlowGain, glowGain) ||
                    !nearEq(drawCache.uGlowTarget, glowTarget)

                val bakeChanged = h.bakeVersion != drawCache.lastBakeVersion
                if (geoChanged || uniformsChanged) {
                    drawCache.geoUniformStableFrames = 0
                } else {
                    drawCache.geoUniformStableFrames = (drawCache.geoUniformStableFrames + 1).coerceAtMost(8)
                }
                if (geoChanged || uniformsChanged || bakeChanged) {
                    drawCache.stableFrames = 0
                } else {
                    drawCache.stableFrames = (drawCache.stableFrames + 1).coerceAtMost(8)
                }
                drawCache.lastBakeVersion = h.bakeVersion

                if (dockLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                    dockLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }

                if (geoChanged || bakeChanged) {
                    dockLayer.clip = true
                    dockLayer.record(size = IntSize(boxW, boxH)) {
                        if (liveSlideActive) {
                            drawRect(if (darkFrac >= 0.5f) Color.Black else Color.White)
                        }
                        translate(
                            left = -clampedSample.x,
                            top = -clampedSample.y,
                        ) {
                            drawLayer(h.outputLayer)
                        }
                    }
                    drawCache.lastBoxLeft = boxLeft
                    drawCache.lastBoxTop = boxTop
                    drawCache.lastBoxW = boxW
                    drawCache.lastBoxH = boxH
                    drawCache.lastRelX = clampedSample.x
                    drawCache.lastRelY = clampedSample.y
                    drawCache.lastOutputLayer = h.outputLayer
                }

                if (uniformsChanged) {
                    val (lx, ly) = computeLightDirection(-45f)
                    shader.setFloatUniform("uViewSize", boxW.toFloat(), boxH.toFloat())
                    shader.setFloatUniform("uFrame0", f0x, f0y, f0w, f0h)
                    shader.setFloatUniform("uRadius0", r0)
                    shader.setFloatUniform("uFrame1", f1x, f1y, f1Half, f1Half)
                    shader.setFloatUniform("uRadius1", f1Half)
                    shader.setFloatUniform("uHasSecond", hasSecondF)
                    shader.setFloatUniform("uBlend", effBlendPx)
                    shader.setFloatUniform("uDensity", density)
                    shader.setFloatUniform("uBevel", bevelPx)
                    shader.setFloatUniform("uDepth", depthPx)
                    shader.setFloatUniform("uSaturation", effSat)
                    shader.setFloatUniform("uBrightness", effBright)
                    shader.setFloatUniform("uDark", darkFrac)
                    shader.setFloatUniform("uDimming", effDimming)
                    shader.setFloatUniform("uHighlight", effHighlight)
                    shader.setFloatUniform("uLight", lx, ly)
                    shader.setFloatUniform("uTint", baseTint.red, baseTint.green, baseTint.blue, tintA)
                    shader.setFloatUniform("uAdaptiveVeil", adaptiveVeil.red, adaptiveVeil.green, adaptiveVeil.blue, veilA)
                    shader.setFloatUniform("uShadow", shadowRadPx, shadowOffPx, shadowOp)
                    shader.setFloatUniform("uGlowPosRad", glowCx, glowCy, glowRx, glowRy)
                    shader.setFloatUniform("uGlowParams", glowBig, glowLit, glowGain, glowTarget)
                    val eff = AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "backdrop")
                        .asComposeRenderEffect()
                    drawCache.cachedEffect = eff
                    drawCache.uF0x = f0x
                    drawCache.uF0y = f0y
                    drawCache.uF0w = f0w
                    drawCache.uF0h = f0h
                    drawCache.uR0 = r0
                    drawCache.uF1x = f1x
                    drawCache.uF1y = f1y
                    drawCache.uF1w = f1Half
                    drawCache.uF1h = f1Half
                    drawCache.uR1 = f1Half
                    drawCache.uHasSecond = hasSecondF
                    drawCache.uBlend = effBlendPx
                    drawCache.uDensity = density
                    drawCache.uBevel = bevelPx
                    drawCache.uDepth = depthPx
                    drawCache.uSat = effSat
                    drawCache.uBright = effBright
                    drawCache.uDark = darkFrac
                    drawCache.uDim = effDimming
                    drawCache.uHi = effHighlight
                    drawCache.uTintR = baseTint.red
                    drawCache.uTintG = baseTint.green
                    drawCache.uTintB = baseTint.blue
                    drawCache.uTintA = tintA
                    drawCache.uVeilR = adaptiveVeil.red
                    drawCache.uVeilG = adaptiveVeil.green
                    drawCache.uVeilB = adaptiveVeil.blue
                    drawCache.uVeilA = veilA
                    drawCache.uShadR = shadowRadPx
                    drawCache.uShadO = shadowOffPx
                    drawCache.uShadOp = shadowOp
                    drawCache.uGlowCx = glowCx
                    drawCache.uGlowCy = glowCy
                    drawCache.uGlowRx = glowRx
                    drawCache.uGlowRy = glowRy
                    drawCache.uGlowBig = glowBig
                    drawCache.uGlowLit = glowLit
                    drawCache.uGlowGain = glowGain
                    drawCache.uGlowTarget = glowTarget
                    dockLayer.renderEffect = eff
                }

                translate(left = boxLeft.toFloat(), top = boxTop.toFloat()) {
                    drawLayer(dockLayer)
                }
            } else {
                // Suspended / fallback crisp vector pill + orb
                val fb = latestFallback()
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5.dp.toPx())
                if (pillVisibleNow) {
                    drawRoundRect(
                        color = fb,
                        topLeft = Offset(pillCx - pillHalfW, pillCy - pillHalfH),
                        size = Size(pillHalfW * 2f, pillHalfH * 2f),
                        cornerRadius = CornerRadius(pillR, pillR),
                    )
                    drawRoundRect(
                        color = latestFallbackBorder,
                        topLeft = Offset(pillCx - pillHalfW, pillCy - pillHalfH),
                        size = Size(pillHalfW * 2f, pillHalfH * 2f),
                        cornerRadius = CornerRadius(pillR, pillR),
                        style = stroke,
                    )
                }
                if (hasOrb) {
                    drawCircle(color = fb, radius = orbHalf, center = Offset(orbCx, orbCy))
                    drawCircle(color = latestFallbackBorder, radius = orbHalf, center = Offset(orbCx, orbCy), style = stroke)
                }
            }
        }
}
