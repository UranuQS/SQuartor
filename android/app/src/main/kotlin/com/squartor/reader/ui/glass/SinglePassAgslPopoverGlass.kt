package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single-Pass True-Refraction Popover Liquid Glass AGSL Shader (API 33+):
 *
 * Unifies:
 * 1. SQuartor's single-pass curved-bevel pixel refraction + iOS 26/27 pale/deep tone curve +
 *    grazing specular rim (100% optical parity with Main Dock & Mini-Dock);
 * 2. `NEORUAA/Glasmio` (Apache 2.0) continuous supercircle SDF (`nativeGlassRoundedField`),
 *    QuartzCore opposing-gradient dual-lobe union (`0.5 - 0.5 * dot(n0, n1)`), and quarter-circle
 *    dynamic morph lens displacement (`uMorphLens`) for `Grow` menus;
 * 3. `bilalgursen/liquid-glass` (MIT) peaked liquid-neck smooth-min union (`peakedNeckK`)
 *    melting panel & anchor seamlessly across the bridge for `Stretch` popups;
 * 4. `mochi-compose` (Apache 2.0) monotonic sweep-rect recording with Frame-0 target pre-reservation
 *    so the offscreen backdrop layer records ONCE per popup lifecycle with zero FBO churn at 144Hz.
 */
private const val TRUE_REFRACTION_POPOVER_AGSL = """
uniform shader backdrop;
uniform float2 uViewSize;
uniform float4 uFrame0;      // panel: (cx, cy, hx, hy) in layer px
uniform float2 uRadius0;     // panel elliptical corner radii (rx, ry) in px
uniform float4 uFrame1;      // optional source/anchor lobe: (cx, cy, hx, hy)
uniform float2 uRadius1;     // source/anchor corner radii (rx, ry) in px
uniform float uHasAnchor;    // > 0.5 enables dual-body liquid union
uniform float uUnionMode;    // > 0.5 = Glasmio iOS 27 supercircle + opposing-gradient union; <= 0.5 = Stretch peaked neck
uniform float uBlend;        // base smooth-min softness (px)
uniform float2 uNeck;        // (neckCenterX in layer px, neckWidth px)
uniform float2 uMorphLens;   // (morphLensHeightPx, morphLensAmountPx) dynamic quarter-circle morph refraction
uniform float uDensity;
uniform float uBevel;
uniform float uDepth;
uniform float uSaturation;
uniform float uBrightness;
uniform float uDark;
uniform float uDimming;
uniform float uHighlight;
uniform float2 uLight;
uniform float4 uPanelTint;   // panel frost/color tint (rgb + alpha)
uniform float4 uAnchorTint;  // anchor frost/color tint (rgb + alpha)
uniform float uRimGain;      // specular rim restoration gain matching resting Chrome / Dock AGSL
uniform float3 uShadow;      // (spreadPx, offsetYPx, opacity)
uniform float4 uPointer;     // (px, py, radiusPx, strength)
uniform float4 uGlowPosRad;  // (cx, cy, rx, ry) in layer px
uniform float4 uGlowParams;  // (bigOpacity, littleOpacity, dodgeGain, targetMask)
uniform float uAlpha;        // overall opacity (0..1)

float2 safeNorm(float2 v) {
    return v / max(length(v), 0.000001);
}

float sdRoundBox(float2 p, float2 halfSize, float r) {
    float rr = min(r, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + rr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rr;
}

float2 outwardRoundBox(float2 p, float2 halfSize, float r) {
    float rr = min(r, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + rr;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return normalize(q) * s;
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

// iOS 27 continuous supercircle boundary SDF with elliptical radii (ported from Glasmio GlassSdf.kt, Apache 2.0).
// Returns (isotropicPixelSignedDist, unitOutwardNormal.x, unitOutwardNormal.y).
float3 supercircleIsoField(float2 point, float2 halfExtent, float2 radii) {
    float2 r = clamp(abs(radii), float2(0.001), max(halfExtent, float2(0.001)));
    float radius = min(r.x, r.y);
    float2 inverseAxis = radius / r;
    float2 local = point * inverseAxis;
    float2 extent = halfExtent * inverseAxis;
    float expandedRadius = radius * 1.5286649465560913;
    float2 curvature = clamp(2.8915570351735034 -
        1.4457785175867517 * (extent * 2.0) / expandedRadius, 0.0, 1.0);
    float baseRadius = mix(expandedRadius, radius, max(curvature.x, curvature.y));
    float2 edge = abs(local) - extent;
    float2 circle = edge + baseRadius;
    float interior = min(max(circle.x, circle.y), 0.0);
    float2 z = max((edge + expandedRadius) / expandedRadius, 0.0);
    float largest = max(z.x, z.y);
    float t = largest > 0.0 ? clamp(min(z.x, z.y) / largest, 0.0, 1.0) : 0.0;
    float d = length(z);
    float polynomial = ((((-0.926054 * t + 3.15601) * t - 3.64122) * t +
        1.26803) * t + 0.268531) * t * t;
    float raw = d + 1.0 - 1.0 / max(1.0 - polynomial * clamp(d, 0.0, 1.0), 0.0001);
    float alternate = 0.3458344340324402 +
        0.6541655659675598 * length(max(1.5286649465560913 * z - 0.528665, 0.0));
    float weight = clamp((z.y > z.x ? 1.0 : -1.0) * (t - 1.0) + 0.5, 0.0, 1.0);
    float corrected = mix(mix(raw, alternate, curvature.x), mix(raw, alternate, curvature.y), weight);
    float distance = interior + expandedRadius * (corrected - 1.0);
    float2 positiveNormal = safeNorm(max(circle, 0.0));
    if (positiveNormal.x + positiveNormal.y <= 0.0) {
        positiveNormal = circle.x > circle.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    }
    float2 normal = positiveNormal * float2(local.x < 0.0 ? -1.0 : 1.0, local.y < 0.0 ? -1.0 : 1.0);
    float2 rawGrad = normal * inverseAxis;
    float gradLen = max(length(rawGrad), 0.0001);
    return float3(distance / gradLen, rawGrad / gradLen);
}

float peakedNeckK(float2 coord) {
    float k = uBlend;
    if (uNeck.y > 0.5) {
        float n = (coord.x - uNeck.x) / uNeck.y;
        k *= exp(0.2 - sqrt(n * n + 0.04));
    }
    return max(k, 0.0001);
}

// Returns (sdPx, normalX, normalY, anchorMix)
float4 evalPopoverField(float2 coord) {
    if (uUnionMode > 0.5) {
        float3 f0 = supercircleIsoField(coord - uFrame0.xy, uFrame0.zw, uRadius0);
        if (uHasAnchor <= 0.5) {
            return float4(f0, 0.0);
        }
        // Anchor lobes are CircleShape capsules/orbs rendered by sdRoundBox in SinglePassAgslLiquidGlass;
        // matching their exact circular SDF eliminates any endcap contour jump on resting handoff.
        float r1 = min(uRadius1.x, uRadius1.y);
        float2 p1 = coord - uFrame1.xy;
        float3 f1 = float3(sdRoundBox(p1, uFrame1.zw, r1), outwardRoundBox(p1, uFrame1.zw, r1));
        float k = uBlend * clamp(0.5 - 0.5 * dot(f0.yz, f1.yz), 0.0, 1.0);
        if (k <= 0.0001) {
            return f0.x <= f1.x ? float4(f0, 0.0) : float4(f1, 1.0);
        }
        float h = clamp(0.5 + 0.5 * (f0.x - f1.x) / k, 0.0, 1.0);
        float sd = mix(f0.x, f1.x, h) - k * h * (1.0 - h);
        float2 n = safeNorm(mix(f0.yz, f1.yz, h));
        return float4(sd, n, h);
    }
    float r0 = min(uRadius0.x, uRadius0.y);
    float2 p0 = coord - uFrame0.xy;
    float d0 = sdRoundBox(p0, uFrame0.zw, r0);
    float2 n0 = outwardRoundBox(p0, uFrame0.zw, r0);
    if (uHasAnchor <= 0.5) {
        return float4(d0, n0, 0.0);
    }
    float r1 = min(uRadius1.x, uRadius1.y);
    float2 p1 = coord - uFrame1.xy;
    float d1 = sdRoundBox(p1, uFrame1.zw, r1);
    float2 n1 = outwardRoundBox(p1, uFrame1.zw, r1);
    if (uBlend > 0.05) {
        float k = peakedNeckK(coord);
        float h = clamp(0.5 + 0.5 * (d0 - d1) / k, 0.0, 1.0);
        float sd = mix(d0, d1, h) - k * h * (1.0 - h);
        return float4(sd, safeNorm(mix(n0, n1, h)), h);
    }
    return d1 < d0 ? float4(d1, n1, 1.0) : float4(d0, n0, 0.0);
}

half4 main(float2 coord) {
    if (uAlpha <= 0.002) return half4(0.0);

    float4 field = evalPopoverField(coord);
    float sd = field.x;
    float2 dir = field.yz;
    float anchorMix = field.w;

    float cover = clamp(0.5 - sd, 0.0, 1.0);
    float shadowA = 0.0;
    if (uShadow.z > 0.001 && cover < 0.999 && sd < (uShadow.x * 4.5 + abs(uShadow.y) + 4.0)) {
        float sigma = max(uShadow.x * 0.5, 1.0);
        float below = evalPopoverField(coord - float2(0.0, uShadow.y)).x;
        float g = 1.0 / (1.0 + exp(clamp(1.702 * below / sigma, -12.0, 12.0)));
        shadowA = uShadow.z * g * (1.0 - cover);
    }
    if (cover <= 0.001) {
        float sa = shadowA * uAlpha;
        return sa > 0.001 ? half4(0.0, 0.0, 0.0, half(sa)) : half4(0.0);
    }

    float inset = max(-sd, 0.0);
    dir = safeNorm(dir);
    float facing = dot(dir, uLight);
    float rim = 1.0 - smoothstep(0.75 * uDensity, 1.25 * uDensity, inset);
    float edge = rim * (0.11 + 0.89 * abs(facing)) * uHighlight;
    float4 activeTint = mix(uPanelTint, uAnchorTint, anchorMix);
    float3 color;
    if (activeTint.a >= 0.998 && inset > max(uBevel, uMorphLens.x)) {
        // 100% solid interior away from refraction bevel/lens: mix(color, activeTint.rgb, 1.0)
        // discards the backdrop sample completely — skip backdrop.eval and tone math bit-identically.
        color = activeTint.rgb;
    } else {
        float slope = 1.0 - clamp(inset / max(uBevel, 1.0), 0.0, 1.0);
        float2 shift = -dir * uDepth * slope * slope * slope;
        if (uMorphLens.x > 0.5 && uMorphLens.y > 0.05) {
            float mu = clamp(inset / uMorphLens.x, 0.0, 1.0);
            float mProf = 1.0 - sqrt(max(mu * (2.0 - mu), 0.0));
            shift += -dir * (uMorphLens.y * mProf);
        }
        float2 samplePos = clamp(coord + shift, float2(0.5), uViewSize - 0.5);
        color = backdrop.eval(samplePos).rgb;

        float3 weights = float3(0.2126, 0.7152, 0.0722);
        color = max(mix(float3(dot(color, weights)), color, uSaturation), 0.0);

        float veil = uBrightness;
        float luma = min(dot(color, weights), 1.0);
        // Uniform-only dark/light branch (zero GPU warp divergence, eliminates dead pow() ops).
        if (uDark > 0.5) {
            float3 deep = color * (1.0 + veil);
            if (veil >= 0.0) {
                float lift = 0.19 * pow(1.0 - luma, 16.0);
                float shade = pow(max(luma - 0.33, 0.0), 1.5);
                float3 vivid = max(mix(float3(luma), color, 1.0 + 0.18 * veil), 0.0);
                deep = max(vivid * (1.0 + 0.08 * veil) + veil * (lift - shade), 0.0);
            }
            float3 deepSeen = min(deep, 1.0);
            float deepLit = clamp(dot(deepSeen, weights), 0.02, 1.0);
            float3 deepVivid = max(mix(float3(deepLit), deepSeen, 1.0 + 0.58 * edge), 0.0);
            deep += max(deepVivid * (1.0 + edge * (0.14 + 0.045 / deepLit)) - deepSeen, 0.0);
            color = deep;
        } else {
            float3 pale = color * (1.0 + veil);
            if (veil >= 0.0) {
                pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.32 * luma);
            }
            float3 paleSeen = min(pale, 1.0);
            float paleLit = clamp(dot(paleSeen, weights), 0.02, 1.0);
            float3 paleVivid = max(mix(float3(paleLit), paleSeen, 1.0 + 0.2 * edge), 0.0);
            pale += paleVivid * (1.0 + 0.91 * edge * (1.0 - paleLit) / paleLit) - paleSeen;
            color = pale;
        }

        color = mix(color, activeTint.rgb, activeTint.a);
    }

    float neckSpec = (uUnionMode < 0.5) ? smoothstep(0.5, 16.0, uBlend) * 0.58 : 0.0;
    color += float3(edge * uRimGain * max(activeTint.a, neckSpec));
    color *= 1.0 - uDimming;

    // Subtle tactile inner finger spotlight inside glass
    if (uPointer.w > 0.002) {
        float pDist = length(coord - uPointer.xy) / max(uPointer.z, 1.0);
        float pGlow = uPointer.w * max(1.0 - pDist, 0.0);
        pGlow = pGlow * pGlow;
        color = mix(color, float3(1.0), clamp(pGlow, 0.0, 0.45));
    }

    // Glasmio dual-layer backdrop-aware BigGlow + LittleGlow opening/press illumination
    // (luma-safe dark dodge headroom keeps full 4x sparkle on dark OLED backdrops while
    // preventing bright cards/covers behind dark glass from blowing out into neon white-pink).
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
    float outCover = cover * uAlpha;
    float outShadow = shadowA * uAlpha;
    return half4(half3(color * outCover), half(outCover + outShadow));
}
"""

/**
 * Experimental reversible switch for downsampled thick-glass pre-blur on expanded popovers &
 * Reader full-screen sheets (e.g. `书内插图`).
 * - `true`: pre-bakes the extra `12..22.dp` Gaussian blur ONCE into a `0.25x` offscreen texture
 *   per `(geometry, backdrop bakeVersion, blurLevel)` and crossfades by `thickMix` inside
 *   `popoverLayer` (0 full-res Gaussian blur passes on open/close animation frames!).
 * - `false`: instant 1-line rollback to the original per-frame full-res `createChainEffect` path.
 */
internal const val USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR: Boolean = true
private const val POPOVER_THICK_GLASS_DOWNSAMPLE_SCALE: Float = 0.25f

private object SharedPopoverAgslShaderPool {
    private var shader: RuntimeShader? = null

    fun get(): RuntimeShader? {
        return shader ?: runCatching { RuntimeShader(TRUE_REFRACTION_POPOVER_AGSL) }
            .getOrNull()
            ?.also { shader = it }
    }
}

/** Pre-compiles `TRUE_REFRACTION_POPOVER_AGSL` once on idle so the first sheet open has 0 compile stall. */
internal fun prewarmPopoverAgslShader() {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
    if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
    SharedPopoverAgslShaderPool.get()
}

private class PopoverAgslDrawCache {
    var heldLeft = Int.MAX_VALUE
    var heldTop = Int.MAX_VALUE
    var heldRight = Int.MIN_VALUE
    var heldBottom = Int.MIN_VALUE

    var lastBoxLeft = Int.MIN_VALUE
    var lastBoxTop = Int.MIN_VALUE
    var lastBoxW = -1
    var lastBoxH = -1
    var lastRelX = Float.NaN
    var lastRelY = Float.NaN
    var lastBakeVersion = -1L
    var lastOutputLayer: GraphicsLayer? = null
    var lastThickMix = Float.NaN
    var thickBakedValid = false
    var thickBakedBoxW = -1
    var thickBakedBoxH = -1
    var thickBakedDsW = -1
    var thickBakedDsH = -1
    var thickBakedRelX = Float.NaN
    var thickBakedRelY = Float.NaN
    var thickBakedVersion = -1L
    var thickBakedOutputLayer: GraphicsLayer? = null
    var thickBakedBlurPx = Float.NaN
    var thickCachedBlurEffect: ComposeRenderEffect? = null
    var thickCachedBlurRadiusPx = Float.NaN

    var cachedEffect: ComposeRenderEffect? = null

    var uViewW = Float.NaN; var uViewH = Float.NaN
    var uF0x = Float.NaN; var uF0y = Float.NaN; var uF0w = Float.NaN; var uF0h = Float.NaN
    var uR0x = Float.NaN; var uR0y = Float.NaN
    var uF1x = Float.NaN; var uF1y = Float.NaN; var uF1w = Float.NaN; var uF1h = Float.NaN
    var uR1x = Float.NaN; var uR1y = Float.NaN
    var uHasAnchor = Float.NaN; var uUnionMode = Float.NaN; var uBlend = Float.NaN
    var uNeckX = Float.NaN; var uNeckW = Float.NaN
    var uLensH = Float.NaN; var uLensA = Float.NaN
    var uDensity = Float.NaN; var uBevel = Float.NaN; var uDepth = Float.NaN
    var uSat = Float.NaN; var uBright = Float.NaN; var uDark = Float.NaN
    var uDim = Float.NaN; var uHi = Float.NaN
    var uLx = Float.NaN; var uLy = Float.NaN
    var uPR = Float.NaN; var uPG = Float.NaN; var uPB = Float.NaN; var uPA = Float.NaN
    var uAR = Float.NaN; var uAG = Float.NaN; var uAB = Float.NaN; var uAA = Float.NaN
    var uRimGain = Float.NaN
    var uShadR = Float.NaN; var uShadO = Float.NaN; var uShadOp = Float.NaN
    var uPtrX = Float.NaN; var uPtrY = Float.NaN; var uPtrRad = Float.NaN; var uPtrStr = Float.NaN
    var uGlowCx = Float.NaN; var uGlowCy = Float.NaN; var uGlowRx = Float.NaN; var uGlowRy = Float.NaN
    var uGlowBig = Float.NaN; var uGlowLit = Float.NaN; var uGlowGain = Float.NaN; var uGlowTarget = Float.NaN
    var uAlpha = Float.NaN
    var uExtraBlurPx = Float.NaN

    fun reset() {
        heldLeft = Int.MAX_VALUE
        heldTop = Int.MAX_VALUE
        heldRight = Int.MIN_VALUE
        heldBottom = Int.MIN_VALUE
        lastBoxLeft = Int.MIN_VALUE
        lastBoxTop = Int.MIN_VALUE
        lastBoxW = -1
        lastBoxH = -1
        lastRelX = Float.NaN
        lastRelY = Float.NaN
        lastBakeVersion = -1L
        lastOutputLayer = null
        lastThickMix = Float.NaN
        thickBakedValid = false
        thickBakedBoxW = -1
        thickBakedBoxH = -1
        thickBakedDsW = -1
        thickBakedDsH = -1
        thickBakedRelX = Float.NaN
        thickBakedRelY = Float.NaN
        thickBakedVersion = -1L
        thickBakedOutputLayer = null
        thickBakedBlurPx = Float.NaN
        thickCachedBlurEffect = null
        thickCachedBlurRadiusPx = Float.NaN
        cachedEffect = null
        uViewW = Float.NaN; uViewH = Float.NaN
        uF0x = Float.NaN; uF0y = Float.NaN; uF0w = Float.NaN; uF0h = Float.NaN
        uR0x = Float.NaN; uR0y = Float.NaN
        uF1x = Float.NaN; uF1y = Float.NaN; uF1w = Float.NaN; uF1h = Float.NaN
        uR1x = Float.NaN; uR1y = Float.NaN
        uHasAnchor = Float.NaN; uUnionMode = Float.NaN; uBlend = Float.NaN
        uNeckX = Float.NaN; uNeckW = Float.NaN
        uLensH = Float.NaN; uLensA = Float.NaN
        uDensity = Float.NaN; uBevel = Float.NaN; uDepth = Float.NaN
        uSat = Float.NaN; uBright = Float.NaN; uDark = Float.NaN
        uDim = Float.NaN; uHi = Float.NaN
        uLx = Float.NaN; uLy = Float.NaN
        uPR = Float.NaN; uPG = Float.NaN; uPB = Float.NaN; uPA = Float.NaN
        uAR = Float.NaN; uAG = Float.NaN; uAB = Float.NaN; uAA = Float.NaN
        uRimGain = Float.NaN
        uShadR = Float.NaN; uShadO = Float.NaN; uShadOp = Float.NaN
        uPtrX = Float.NaN; uPtrY = Float.NaN; uPtrRad = Float.NaN; uPtrStr = Float.NaN
        uGlowCx = Float.NaN; uGlowCy = Float.NaN; uGlowRx = Float.NaN; uGlowRy = Float.NaN
        uGlowBig = Float.NaN; uGlowLit = Float.NaN; uGlowGain = Float.NaN; uGlowTarget = Float.NaN
        uAlpha = Float.NaN
        uExtraBlurPx = Float.NaN
    }
}

private fun popoverNearEq(a: Float, b: Float, eps: Float = 1e-4f): Boolean =
    !a.isNaN() && abs(a - b) <= eps

private const val POPOVER_SWEEP_STEP_PX = 32f

/**
 * Full-overlay Single-Pass True-Refraction Liquid Glass layer for both `Grow` (Video 1) and
 * `Stretch` (Video 2 liquid neck) popovers & morphing panels.
 *
 * Uses [SharedPreBlurredVitroBackdrop.outputLayer] with monotonic `32px`-snapped sweep-rect
 * recording so 144Hz springs NEVER re-record the backdrop or reallocate FBOs mid-flight!
 */
@Composable
internal fun SinglePassAgslPopoverGlassLayer(
    holder: SharedPreBlurredVitroBackdrop,
    snapshotProvider: () -> LiquidPopupFrameSnapshot?,
    dragPullProvider: () -> Offset,
    surfaceAlphaProvider: () -> Float,
    isDark: Boolean,
    blurLevel: Float,
    @Suppress("UNUSED_PARAMETER") isDockOrbAnchor: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isDockAnchorProvider: (() -> Boolean)? = null,
    panelTintOverride: Color = Color.Unspecified,
    anchorTintOverride: Color = Color.Unspecified,
    brightnessOverride: Float = Float.NaN,
    thickBlurScale: Float = 1f,
    pointerOverlayProvider: () -> Offset = { Offset.Unspecified },
    pointerPressedProvider: () -> Boolean = { false },
    reserveRectProvider: () -> Rect? = { null },
    openGlowProvider: (Density.(boxLeft: Float, boxTop: Float) -> DockAgslPressGlow)? = null,
    modifier: Modifier = Modifier,
) {
    val latestHolder by rememberUpdatedState(holder)
    val latestSnapshot by rememberUpdatedState(snapshotProvider)
    val latestDrag by rememberUpdatedState(dragPullProvider)
    val latestSurfaceAlpha by rememberUpdatedState(surfaceAlphaProvider)
    val latestIsDark by rememberUpdatedState(isDark)
    val latestBlur by rememberUpdatedState(blurLevel.coerceIn(0f, 1f))
    val latestPanelTintOverride by rememberUpdatedState(panelTintOverride)
    val latestAnchorTintOverride by rememberUpdatedState(anchorTintOverride)
    val latestBrightnessOverride by rememberUpdatedState(brightnessOverride)
    val latestThickBlurScale by rememberUpdatedState(thickBlurScale.coerceIn(0f, 1.5f))
    val latestPointer by rememberUpdatedState(pointerOverlayProvider)
    val latestPressed by rememberUpdatedState(pointerPressedProvider)
    val latestReserveRect by rememberUpdatedState(reserveRectProvider)
    val latestOpenGlowProvider by rememberUpdatedState(openGlowProvider)

    val popoverLayer = rememberGraphicsLayer()
    val thickDsLayer = rememberGraphicsLayer()
    val thickBakedLayer = rememberGraphicsLayer()
    val thickMixLayer = rememberGraphicsLayer()
    val drawCache = remember { PopoverAgslDrawCache() }
    val overlayCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val shader = remember { SharedPopoverAgslShaderPool.get() }
    val lightDir = remember {
        val rad = (-45f * PI / 180.0).toFloat()
        Offset(cos(rad), sin(rad))
    }

    DisposableEffect(popoverLayer) {
        onDispose {
            thickDsLayer.renderEffect = null
            thickBakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
            thickMixLayer.compositingStrategy = LayerCompositingStrategy.Auto
            drawCache.reset()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayCoordsRef[0] = coords
            }
            .drawBehind {
                val alphaNow = latestSurfaceAlpha().coerceIn(0f, 1f)
                if (alphaNow <= 0.002f) {
                    if (drawCache.thickBakedValid || drawCache.heldLeft != Int.MAX_VALUE) {
                        thickBakedLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        thickMixLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        drawCache.thickBakedValid = false
                        drawCache.heldLeft = Int.MAX_VALUE
                        drawCache.heldTop = Int.MAX_VALUE
                        drawCache.heldRight = Int.MIN_VALUE
                        drawCache.heldBottom = Int.MIN_VALUE
                    }
                    return@drawBehind
                }
                val snap = latestSnapshot() ?: return@drawBehind

                val h = latestHolder
                @Suppress("UNUSED_EXPRESSION")
                h.readyTickState.intValue

                val drag = latestDrag()
                val pRect = snap.panelRect.translate(drag.x, drag.y)
                if (pRect.width < 1f || pRect.height < 1f) return@drawBehind
                val aRect = if (snap.useOpposingGradientUnion) {
                    snap.anchorBodyRect.translate(drag.x, drag.y)
                } else {
                    snap.anchorBodyRect
                }

                val overlayW = ceil(size.width).toInt().coerceAtLeast(2)
                val overlayH = ceil(size.height).toInt().coerceAtLeast(2)
                val darkF = if (latestIsDark) 1f else 0f
                val lightF = 1f - darkF
                val blur = latestBlur
                val ease = 0.25f * blur + 0.75f * blur * blur

                // iOS 26 .regular thick Liquid Glass for expanded popovers & menus:
                // Small resting capsules remain crystal-clear (`defaultAnchorTint`), while expanded
                // cards gain restrained frosted depth + chained hardware Gaussian scattering so underlying
                // text and cover edges dissolve into soft ambient glow without turning into flat paint.
                val isStretchSnap = snap.opening == LiquidGlassPopupOpening.Stretch
                val defaultPanelTint = if (latestIsDark) {
                    Color(0xFF1C1D27).copy(alpha = (0.48f + ease * 0.14f).coerceIn(0.48f, 0.62f))
                } else {
                    Color(0xFFFCFDFF).copy(alpha = (0.40f + ease * 0.14f).coerceIn(0.40f, 0.54f))
                }
                val panelTint = if (latestPanelTintOverride.isSpecified) {
                    latestPanelTintOverride
                } else {
                    defaultPanelTint
                }
                // Match resting SinglePassAgslLiquidGlass (Chrome top capsule), FloatingBottomMiniDock, and
                // TRUE_REFRACTION_FUSED_DUAL_AGSL (Dock orb — unified with ios27ChromeTint in SinglePassAgslLiquidGlass)
                // 1:1 via shared `resolveChromeAnchorTint` so popover close handoff has 0 brightness jump.
                val defaultAnchorTint = resolveChromeAnchorTint(isDark = latestIsDark, blurLevel = blur)
                val anchorTint = if (latestAnchorTintOverride.isSpecified) {
                    latestAnchorTintOverride
                } else {
                    defaultAnchorTint
                }
                // In Glasmio dual-lobe morph mode, both lobes share ONE continuous liquid material
                // interpolating seamlessly from exact resting anchor tint (progress<=0.045) to menu tint (progress=1).
                // For large opaque-tinted Reader sheets (`panelTintOverride` specified), also keep sheet tint
                // anchored smoothly to geometric contraction so the shrinking panel never turns into a huge
                // see-through blurry window while still 3x-5x larger than the resting orb.
                val rawT = if (snap.useOpposingGradientUnion) snap.contentAlpha.coerceIn(0f, 1f) else snap.outFactor.coerceIn(0f, 1f)
                val baseTMat = if (snap.hasAnchorBody) {
                    ((rawT - 0.045f) / 0.955f).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val tMat = if (snap.useOpposingGradientUnion && snap.hasAnchorBody && latestPanelTintOverride.isSpecified) {
                    // For high-opacity Reader sheets (`panelTint.alpha > 0.72f`), let the opaque reading
                    // paint dissolve smoothly into crystal Liquid Glass as the sheet contracts into a
                    // round droplet orb (matching Discover Fig 2 -> Fig 3) instead of carrying flat opaque
                    // paint over the shrinking orb, while keeping thick-glass scattering alive via `thickGlassT`.
                    if (panelTint.alpha > 0.72f) {
                        (baseTMat * baseTMat).coerceIn(0f, 1f)
                    } else {
                        val anchorSpan = max(aRect.width, aRect.height).coerceAtLeast(1f)
                        val excessRatio = (max(pRect.width - aRect.width, pRect.height - aRect.height) / anchorSpan)
                            .coerceIn(0f, 2.6f)
                        val geomTintFloor = popupSmoothStep(0.65f, 2.50f, excessRatio) * 0.35f
                        max(baseTMat, geomTintFloor).coerceIn(0f, 1f)
                    }
                } else {
                    baseTMat
                }
                val panelContainedInAnchor = pRect.left >= aRect.left - 2.5f &&
                    pRect.top >= aRect.top - 2.5f &&
                    pRect.right <= aRect.right + 2.5f &&
                    pRect.bottom <= aRect.bottom + 2.5f
                val settledOnAnchor = snap.useOpposingGradientUnion &&
                    snap.hasAnchorBody &&
                    snap.contentAlpha <= 0.045f &&
                    panelContainedInAnchor
                val effectivePanelTint: Color
                val effectiveAnchorTint: Color
                if (snap.useOpposingGradientUnion) {
                    val unifiedTint = lerpColor(anchorTint, panelTint, tMat)
                    effectivePanelTint = unifiedTint
                    effectiveAnchorTint = unifiedTint
                } else if (isStretchSnap) {
                    // Keep the stretching liquid neck crystal-clear (matching anchor glass) and ramp smoothly
                    // to crisp legible frosted panel glass as the droplet expands past the hourglass waist.
                    val stretchPanelMix = popupSmoothStep(0.26f, 0.78f, snap.openProgress)
                    effectivePanelTint = lerpColor(anchorTint, panelTint, stretchPanelMix)
                    effectiveAnchorTint = anchorTint
                } else if (latestAnchorTintOverride.isSpecified) {
                    // Grow mode with explicit anchor tint (e.g. opaque Apple sheet blooming from Liquid Glass Mini-Dock):
                    // dissolve smoothly back to exact anchor glass tint well before landing to eliminate closing material pop.
                    val growPanelMix = popupSmoothStep(0.06f, 0.68f, snap.openProgress)
                    effectivePanelTint = lerpColor(anchorTint, panelTint, growPanelMix)
                    effectiveAnchorTint = anchorTint
                } else {
                    effectivePanelTint = panelTint
                    effectiveAnchorTint = anchorTint
                }

                val oCoords = overlayCoordsRef[0]?.takeIf { it.isAttached }
                val bCoords = h.sourceCoords?.takeIf { it.isAttached }
                val overlayRelInBackdrop = if (shader != null &&
                    h.hasBaked &&
                    oCoords != null &&
                    bCoords != null &&
                    drawContext.canvas.nativeCanvas.isHardwareAccelerated
                ) {
                    runCatching { bCoords.localPositionOf(oCoords, Offset.Zero) }.getOrNull()
                        ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                } else {
                    null
                }

                if (overlayRelInBackdrop != null && shader != null) {
                    val panelShadowSpreadPx = 15.dp.toPx()
                    val panelShadowOffYPx = 6.dp.toPx()
                    val panelShadowOp = if (latestIsDark) 0.34f else 0.15f
                    // Drive outer shadow by geometric size contraction (not fast contentAlpha fade-out)
                    // for Glasmio opposing-gradient sheets so the drop shadow tracks the shrinking glass
                    // continuously until landing with zero early collapse or last-frame pop.
                    val geomShadowFloor = if (snap.useOpposingGradientUnion && snap.hasAnchorBody) {
                        val anchorSpan = max(aRect.width, aRect.height).coerceAtLeast(1f)
                        val excessRatio = (max(pRect.width - aRect.width, pRect.height - aRect.height) / anchorSpan)
                            .coerceIn(0f, 2.6f)
                        popupSmoothStep(0.05f, 1.80f, excessRatio)
                    } else {
                        0f
                    }
                    val shadowT = when {
                        snap.useOpposingGradientUnion -> max(snap.openProgress.coerceIn(0f, 1f), geomShadowFloor)
                        snap.hasAnchorBody -> tMat
                        else -> snap.outFactor.coerceIn(0f, 1f)
                    }
                    val hasRestingLightShadow = snap.hasAnchorBody && !latestIsDark
                    val shadowSpreadPx: Float
                    val shadowOffYPx: Float
                    val shadowOp: Float
                    if (hasRestingLightShadow) {
                        val restSpreadPx = AppleFloatingGlassShadowSpec.lightBlurRadiusDp.toPx()
                        val restOffYPx = AppleFloatingGlassShadowSpec.lightOffsetYDp.toPx()
                        val restOp = AppleFloatingGlassShadowSpec.lightOpacity
                        shadowSpreadPx = restSpreadPx + (panelShadowSpreadPx - restSpreadPx) * shadowT
                        shadowOffYPx = restOffYPx + (panelShadowOffYPx - restOffYPx) * shadowT
                        shadowOp = restOp + (panelShadowOp - restOp) * shadowT
                    } else {
                        shadowSpreadPx = panelShadowSpreadPx
                        shadowOffYPx = panelShadowOffYPx
                        // Dark resting orbs/capsules have 0 outer shadow; taper dark popover drop shadow
                        // cleanly to 0 before landing handoff so no residual outer halo snaps away.
                        shadowOp = if (latestIsDark && snap.hasAnchorBody) {
                            panelShadowOp * (shadowT * popupSmoothStep(0.0f, 0.25f, tMat))
                        } else {
                            panelShadowOp * shadowT
                        }
                    }
                    val neckPadPx = if (snap.hasAnchorBody) ceil(snap.neckBlendPx * 0.5f) else 0f
                    val shadowPadPx = AppleFloatingGlassShadowSpec.padPx(
                        max(panelShadowSpreadPx, AppleFloatingGlassShadowSpec.lightBlurRadiusDp.toPx()),
                        max(panelShadowOffYPx, AppleFloatingGlassShadowSpec.lightOffsetYDp.toPx()),
                    ).toFloat()
                    val padPx = max(shadowPadPx + 4.dp.toPx(), neckPadPx + 14.dp.toPx())

                    var minX = pRect.left
                    var minY = pRect.top
                    var maxX = pRect.right
                    var maxY = pRect.bottom
                    if (snap.hasAnchorBody) {
                        minX = min(minX, aRect.left)
                        minY = min(minY, aRect.top)
                        maxX = max(maxX, aRect.right)
                        maxY = max(maxY, aRect.bottom)
                    }
                    // Capture exact live dirty bounds BEFORE monotonic reserveRect expansion so
                    // hardware scissor `clipRect` shrinks Skia's RenderEffect FBO & AGSL fragment
                    // work by 50-95% during small/mid morph frames (100% bit-for-bit identical!).
                    val liveMinX = minX
                    val liveMinY = minY
                    val liveMaxX = maxX
                    val liveMaxY = maxY
                    latestReserveRect()?.takeIf { !it.isEmpty }?.let { reserve ->
                        minX = min(minX, reserve.left)
                        minY = min(minY, reserve.top)
                        maxX = max(maxX, reserve.right)
                        maxY = max(maxY, reserve.bottom)
                    }

                    val reqLeft = (floor((minX - padPx) / POPOVER_SWEEP_STEP_PX) * POPOVER_SWEEP_STEP_PX)
                        .toInt().coerceIn(0, (overlayW - 2).coerceAtLeast(0))
                    val reqTop = (floor((minY - padPx) / POPOVER_SWEEP_STEP_PX) * POPOVER_SWEEP_STEP_PX)
                        .toInt().coerceIn(0, (overlayH - 2).coerceAtLeast(0))
                    val reqRight = (ceil((maxX + padPx) / POPOVER_SWEEP_STEP_PX) * POPOVER_SWEEP_STEP_PX)
                        .toInt().coerceIn(reqLeft + 2, overlayW)
                    val reqBottom = (ceil((maxY + padPx) / POPOVER_SWEEP_STEP_PX) * POPOVER_SWEEP_STEP_PX)
                        .toInt().coerceIn(reqTop + 2, overlayH)

                    // Monotonic sweep-rect expansion (mochi-compose pattern): never shrinks mid-flight!
                    if (drawCache.heldLeft == Int.MAX_VALUE) {
                        drawCache.heldLeft = reqLeft
                        drawCache.heldTop = reqTop
                        drawCache.heldRight = reqRight
                        drawCache.heldBottom = reqBottom
                    } else {
                        if (reqLeft < drawCache.heldLeft) drawCache.heldLeft = reqLeft
                        if (reqTop < drawCache.heldTop) drawCache.heldTop = reqTop
                        if (reqRight > drawCache.heldRight) drawCache.heldRight = reqRight
                        if (reqBottom > drawCache.heldBottom) drawCache.heldBottom = reqBottom
                    }

                    val boxLeft = drawCache.heldLeft.coerceIn(0, (overlayW - 2).coerceAtLeast(0))
                    val boxTop = drawCache.heldTop.coerceIn(0, (overlayH - 2).coerceAtLeast(0))
                    val boxRight = drawCache.heldRight.coerceIn(boxLeft + 2, overlayW)
                    val boxBottom = drawCache.heldBottom.coerceIn(boxTop + 2, overlayH)
                    val boxW = (boxRight - boxLeft).coerceAtLeast(2)
                    val boxH = (boxBottom - boxTop).coerceAtLeast(2)

                    val directSz = h.directImageSize
                    val backdropW = (if (directSz.width > 0) directSz.width else (bCoords?.size?.width ?: 0))
                        .toFloat().coerceAtLeast(boxW.toFloat())
                    val backdropH = (if (directSz.height > 0) directSz.height else (bCoords?.size?.height ?: 0))
                        .toFloat().coerceAtLeast(boxH.toFloat())
                    val clampedSample = computeClampedBackdropSampleOrigin(
                        rawSampleX = overlayRelInBackdrop.x + boxLeft.toFloat(),
                        rawSampleY = overlayRelInBackdrop.y + boxTop.toFloat(),
                        boxW = boxW,
                        boxH = boxH,
                        backdropW = backdropW,
                        backdropH = backdropH,
                    )

                    val thickGlassT = when {
                        snap.useOpposingGradientUnion -> max(tMat, geomShadowFloor * 0.85f).coerceIn(0f, 1f)
                        isStretchSnap -> popupSmoothStep(0.26f, 0.78f, snap.openProgress)
                        else -> snap.outFactor.coerceIn(0f, 1f)
                    }
                    val extraBlurPx = computePopoverThickGlassExtraBlurDp(
                        blurLevel = blur,
                        expandT = thickGlassT,
                    ).dp.toPx() * latestThickBlurScale
                    val useDownsampledThickBlur = USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR && extraBlurPx > 0.35f
                    val targetMaxThickBlurPx = if (useDownsampledThickBlur) {
                        computePopoverThickGlassExtraBlurDp(blurLevel = blur, expandT = 1f).dp.toPx()
                    } else {
                        0f
                    }
                    val thickMix = if (useDownsampledThickBlur && targetMaxThickBlurPx > 0.35f) {
                        (extraBlurPx / targetMaxThickBlurPx).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    val geoChanged = boxLeft != drawCache.lastBoxLeft ||
                        boxTop != drawCache.lastBoxTop ||
                        boxW != drawCache.lastBoxW ||
                        boxH != drawCache.lastBoxH ||
                        drawCache.lastOutputLayer !== h.outputLayer ||
                        drawCache.lastRelX.isNaN() ||
                        abs(clampedSample.x - drawCache.lastRelX) > 0.25f ||
                        abs(clampedSample.y - drawCache.lastRelY) > 0.25f
                    val bakeChanged = h.bakeVersion != drawCache.lastBakeVersion
                    val thickMixChanged = USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR && (
                        drawCache.lastThickMix.isNaN() ||
                            (thickMix <= 0.005f && drawCache.lastThickMix > 0.005f) ||
                            (thickMix >= 0.995f && drawCache.lastThickMix < 0.995f) ||
                            abs(thickMix - drawCache.lastThickMix) > 0.045f
                        )

                    if (useDownsampledThickBlur) {
                        val dsScale = POPOVER_THICK_GLASS_DOWNSAMPLE_SCALE
                        val dsW = (boxW * dsScale).roundToInt().coerceAtLeast(2)
                        val dsH = (boxH * dsScale).roundToInt().coerceAtLeast(2)
                        val dsBlurPx = (targetMaxThickBlurPx * dsScale).coerceAtLeast(0.5f)
                        val needRebakeThick = !drawCache.thickBakedValid ||
                            drawCache.thickBakedBoxW != boxW ||
                            drawCache.thickBakedBoxH != boxH ||
                            drawCache.thickBakedDsW != dsW ||
                            drawCache.thickBakedDsH != dsH ||
                            drawCache.thickBakedVersion != h.bakeVersion ||
                            drawCache.thickBakedOutputLayer !== h.outputLayer ||
                            drawCache.thickBakedRelX.isNaN() ||
                            abs(clampedSample.x - drawCache.thickBakedRelX) > 0.25f ||
                            abs(clampedSample.y - drawCache.thickBakedRelY) > 0.25f ||
                            drawCache.thickBakedBlurPx.isNaN() ||
                            abs(dsBlurPx - drawCache.thickBakedBlurPx) > 0.25f
                        if (needRebakeThick) {
                            val blurEff = if (drawCache.thickCachedBlurEffect != null &&
                                !drawCache.thickCachedBlurRadiusPx.isNaN() &&
                                abs(dsBlurPx - drawCache.thickCachedBlurRadiusPx) <= 0.25f
                            ) {
                                drawCache.thickCachedBlurEffect
                            } else {
                                AndroidRenderEffect.createBlurEffect(
                                    dsBlurPx,
                                    dsBlurPx,
                                    android.graphics.Shader.TileMode.CLAMP,
                                ).asComposeRenderEffect().also {
                                    drawCache.thickCachedBlurEffect = it
                                    drawCache.thickCachedBlurRadiusPx = dsBlurPx
                                }
                            }
                            val sx = dsW.toFloat() / boxW.toFloat()
                            val sy = dsH.toFloat() / boxH.toFloat()
                            thickDsLayer.clip = true
                            thickDsLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            thickDsLayer.renderEffect = blurEff
                            thickDsLayer.record(size = IntSize(dsW, dsH)) {
                                withTransform({
                                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                                    translate(left = -clampedSample.x, top = -clampedSample.y)
                                }) {
                                    val directBmp = h.directImageBitmap
                                    if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                        drawImage(
                                            image = directBmp,
                                            dstSize = directSz,
                                            filterQuality = FilterQuality.Low,
                                        )
                                    } else {
                                        drawLayer(h.outputLayer)
                                    }
                                }
                            }
                            if (thickBakedLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                                thickBakedLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            }
                            thickBakedLayer.clip = true
                            thickBakedLayer.renderEffect = null
                            thickBakedLayer.alpha = 1f
                            thickBakedLayer.record(size = IntSize(dsW, dsH)) {
                                drawLayer(thickDsLayer)
                            }
                            drawCache.thickBakedValid = true
                            drawCache.thickBakedBoxW = boxW
                            drawCache.thickBakedBoxH = boxH
                            drawCache.thickBakedDsW = dsW
                            drawCache.thickBakedDsH = dsH
                            drawCache.thickBakedRelX = clampedSample.x
                            drawCache.thickBakedRelY = clampedSample.y
                            drawCache.thickBakedVersion = h.bakeVersion
                            drawCache.thickBakedOutputLayer = h.outputLayer
                            drawCache.thickBakedBlurPx = dsBlurPx
                        }
                    }

                    if (popoverLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                        popoverLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    if (geoChanged || bakeChanged || thickMixChanged) {
                        val useLowResMix = useDownsampledThickBlur &&
                            drawCache.thickBakedValid &&
                            thickMix in 0.005f..0.995f
                        if (useLowResMix) {
                            // Crossfade base pre-blur + thick blur at 0.25x resolution (16x fewer
                            // pixels, zero full-res alpha saveLayer!) before upscaling once into
                            // native-res `popoverLayer` for crisp SDF refraction & specular rim.
                            val mixW = drawCache.thickBakedDsW.coerceAtLeast(2)
                            val mixH = drawCache.thickBakedDsH.coerceAtLeast(2)
                            val sx = mixW.toFloat() / boxW.toFloat()
                            val sy = mixH.toFloat() / boxH.toFloat()
                            if (thickMixLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                                thickMixLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            }
                            thickMixLayer.clip = true
                            thickMixLayer.renderEffect = null
                            thickMixLayer.alpha = 1f
                            thickMixLayer.record(size = IntSize(mixW, mixH)) {
                                withTransform({
                                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
                                    translate(left = -clampedSample.x, top = -clampedSample.y)
                                }) {
                                    val directBmp = h.directImageBitmap
                                    if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                        drawImage(
                                            image = directBmp,
                                            dstSize = directSz,
                                            filterQuality = FilterQuality.Low,
                                        )
                                    } else {
                                        drawLayer(h.outputLayer)
                                    }
                                }
                                thickBakedLayer.alpha = thickMix
                                drawLayer(thickBakedLayer)
                            }
                        } else if (thickMixLayer.compositingStrategy == LayerCompositingStrategy.Offscreen) {
                            thickMixLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        }
                        popoverLayer.clip = true
                        popoverLayer.record(size = IntSize(boxW, boxH)) {
                            when {
                                useLowResMix -> {
                                    val invSx = boxW.toFloat() / drawCache.thickBakedDsW.coerceAtLeast(1).toFloat()
                                    val invSy = boxH.toFloat() / drawCache.thickBakedDsH.coerceAtLeast(1).toFloat()
                                    withTransform({
                                        scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                                    }) {
                                        drawLayer(thickMixLayer)
                                    }
                                }
                                useDownsampledThickBlur && thickMix >= 0.995f && drawCache.thickBakedValid -> {
                                    val invSx = boxW.toFloat() / drawCache.thickBakedDsW.coerceAtLeast(1).toFloat()
                                    val invSy = boxH.toFloat() / drawCache.thickBakedDsH.coerceAtLeast(1).toFloat()
                                    thickBakedLayer.alpha = 1f
                                    withTransform({
                                        scale(scaleX = invSx, scaleY = invSy, pivot = Offset.Zero)
                                    }) {
                                        drawLayer(thickBakedLayer)
                                    }
                                }
                                else -> {
                                    translate(left = -clampedSample.x, top = -clampedSample.y) {
                                        val directBmp = h.directImageBitmap
                                        if (directBmp != null && directSz.width > 0 && directSz.height > 0) {
                                            drawImage(
                                                image = directBmp,
                                                dstSize = directSz,
                                                filterQuality = FilterQuality.Low,
                                            )
                                        } else {
                                            drawLayer(h.outputLayer)
                                        }
                                    }
                                }
                            }
                        }
                        drawCache.lastBoxLeft = boxLeft
                        drawCache.lastBoxTop = boxTop
                        drawCache.lastBoxW = boxW
                        drawCache.lastBoxH = boxH
                        drawCache.lastRelX = clampedSample.x
                        drawCache.lastRelY = clampedSample.y
                        drawCache.lastOutputLayer = h.outputLayer
                        drawCache.lastBakeVersion = h.bakeVersion
                        drawCache.lastThickMix = thickMix
                    }

                    val anchorDarkBright = 0.36f + blur * 0.28f
                    val panelDarkBright = 0.22f + blur * 0.16f
                    val effDarkBright = anchorDarkBright + (panelDarkBright - anchorDarkBright) * tMat
                    val lightBright = if (latestBrightnessOverride.isFinite()) {
                        latestBrightnessOverride
                    } else {
                        ios27LightGlassBrightness(blur)
                    }
                    val effBright = lightBright * lightF + effDarkBright * darkF

                    val anchorDarkSat = 1.12f
                    val panelDarkSat = 1.04f
                    val effDarkSat = anchorDarkSat + (panelDarkSat - anchorDarkSat) * tMat
                    val effSat = IOS27_LIGHT_GLASS_SATURATION * lightF + effDarkSat * darkF

                    val effDimming = 0f
                    val effHighlight = (0.98f + blur * 0.14f) * lightF + (0.94f + blur * 0.14f) * darkF

                    // Match resting Dark Chrome / ContactGroup / Dock AGSL rim (`0.09f`) bit-for-bit at
                    // tMat -> 0 while keeping expanded dark popover panels softly restrained (`0.06f`).
                    val effDarkRimGain = if (snap.hasAnchorBody) {
                        0.09f + (0.06f - 0.09f) * tMat
                    } else {
                        0.06f
                    }
                    // Match resting Chrome / Wash capsule outer rim brightness bit-for-bit at tMat -> 0:
                    // real resting capsules have specular rim `0.30 * defaultAnchorTint.alpha` (attenuated by
                    // `(1 - extraWashAlpha)` when a color-wash veil sits on top), while popover `uRimGain`
                    // multiplies `effectiveAnchorTint.alpha` in AGSL. Interpolating smoothly to `restGain`
                    // eliminates every bright-edge / dark-edge flash on both Light & Dark dismiss handoff.
                    val effLightRimGain = if (snap.hasAnchorBody && !latestIsDark) {
                        val denom = effectiveAnchorTint.alpha.coerceAtLeast(0.001f)
                        val extraWashAlpha = (anchorTint.alpha - defaultAnchorTint.alpha).coerceIn(0f, 0.65f)
                        val restRimProduct = 0.30f * defaultAnchorTint.alpha * (1f - extraWashAlpha)
                        val restGain = (restRimProduct / denom).coerceIn(0.01f, 0.30f)
                        restGain + (0.30f - restGain) * tMat
                    } else {
                        0.30f
                    }
                    val effRimGain = effLightRimGain * lightF + effDarkRimGain * darkF

                    val bevelPx = 12.dp.toPx()
                    val depthPx = 26.dp.toPx()

                    val ptr = latestPointer()
                    val ptrActive = latestPressed() && ptr != Offset.Unspecified
                    val ptrX = if (ptrActive) ptr.x - boxLeft else 0f
                    val ptrY = if (ptrActive) ptr.y - boxTop else 0f
                    val ptrRad = max(pRect.width, pRect.height) * 0.45f
                    val ptrStr = if (ptrActive) (if (latestIsDark) 0.14f else 0.18f) else 0f

                    val openGlow = latestOpenGlowProvider?.invoke(this, boxLeft.toFloat(), boxTop.toFloat())
                        ?: DockAgslPressGlow.None
                    val glowActive = openGlow.isActive
                    val glowCx = if (glowActive) openGlow.centerX else 0f
                    val glowCy = if (glowActive) openGlow.centerY else 0f
                    val glowRx = if (glowActive) openGlow.radiusX.coerceAtLeast(1f) else 1f
                    val glowRy = if (glowActive) openGlow.radiusY.coerceAtLeast(1f) else 1f
                    val glowBig = if (glowActive) openGlow.bigOpacity.coerceIn(0f, 1f) else 0f
                    val glowLit = if (glowActive) openGlow.littleOpacity.coerceIn(0f, 1f) else 0f
                    val glowGain = if (glowActive) openGlow.dodgeGain else 1.667f
                    val glowTarget = if (glowActive) openGlow.targetMask else 0f

                    val viewW = boxW.toFloat()
                    val viewH = boxH.toFloat()
                    val f0x: Float
                    val f0y: Float
                    val f0w: Float
                    val f0h: Float
                    val r0x: Float
                    val r0y: Float
                    val f1x = aRect.center.x - boxLeft
                    val f1y = aRect.center.y - boxTop
                    val f1w = aRect.width * 0.5f
                    val f1h = aRect.height * 0.5f
                    val r1x = snap.anchorRadiusXPx
                    val r1y = snap.anchorRadiusYPx
                    val hasAnchorF: Float
                    val unionModeF: Float
                    val blendPx: Float
                    val neckX: Float
                    val neckW: Float
                    val lensH: Float
                    val lensA: Float
                    if (settledOnAnchor) {
                        // Once fully retracted into the anchor capsule (contentAlpha <= 0.045f), evaluate
                        // pure single-lobe sdRoundBox matching SinglePassAgslLiquidGlass bit-for-bit so
                        // no buried inner circle perturbs bevel normals or rim brightness right before handoff.
                        f0x = f1x; f0y = f1y; f0w = f1w; f0h = f1h
                        r0x = r1x; r0y = r1y
                        hasAnchorF = 0f; unionModeF = 0f; blendPx = 0f
                        neckX = f1x; neckW = 0f
                        lensH = 0f; lensA = 0f
                    } else {
                        f0x = pRect.center.x - boxLeft
                        f0y = pRect.center.y - boxTop
                        f0w = pRect.width * 0.5f
                        f0h = pRect.height * 0.5f
                        r0x = snap.panelRadiusXPx
                        r0y = snap.panelRadiusYPx
                        hasAnchorF = if (snap.hasAnchorBody) 1f else 0f
                        unionModeF = if (snap.useOpposingGradientUnion) 1f else 0f
                        blendPx = snap.neckBlendPx
                        neckX = snap.neckCenterX - boxLeft
                        neckW = snap.neckWidthPx
                        lensH = snap.morphLensHeightPx
                        lensA = snap.morphLensAmountPx
                    }
                    val ptrRadSafe = ptrRad.coerceAtLeast(24f)
                    val chainExtraBlurPx = if (USE_DOWNSAMPLED_POPOVER_THICK_GLASS_BLUR) 0f else extraBlurPx

                    val uniformsChanged = drawCache.cachedEffect == null ||
                        !popoverNearEq(drawCache.uViewW, viewW, 0.25f) ||
                        !popoverNearEq(drawCache.uViewH, viewH, 0.25f) ||
                        !popoverNearEq(drawCache.uF0x, f0x, 0.25f) ||
                        !popoverNearEq(drawCache.uF0y, f0y, 0.25f) ||
                        !popoverNearEq(drawCache.uF0w, f0w, 0.25f) ||
                        !popoverNearEq(drawCache.uF0h, f0h, 0.25f) ||
                        !popoverNearEq(drawCache.uR0x, r0x, 0.25f) ||
                        !popoverNearEq(drawCache.uR0y, r0y, 0.25f) ||
                        !popoverNearEq(drawCache.uF1x, f1x, 0.25f) ||
                        !popoverNearEq(drawCache.uF1y, f1y, 0.25f) ||
                        !popoverNearEq(drawCache.uF1w, f1w, 0.25f) ||
                        !popoverNearEq(drawCache.uF1h, f1h, 0.25f) ||
                        !popoverNearEq(drawCache.uR1x, r1x, 0.25f) ||
                        !popoverNearEq(drawCache.uR1y, r1y, 0.25f) ||
                        !popoverNearEq(drawCache.uHasAnchor, hasAnchorF) ||
                        !popoverNearEq(drawCache.uUnionMode, unionModeF) ||
                        !popoverNearEq(drawCache.uBlend, blendPx, 0.1f) ||
                        !popoverNearEq(drawCache.uNeckX, neckX, 0.25f) ||
                        !popoverNearEq(drawCache.uNeckW, neckW, 0.25f) ||
                        !popoverNearEq(drawCache.uLensH, lensH, 0.25f) ||
                        !popoverNearEq(drawCache.uLensA, lensA, 0.25f) ||
                        !popoverNearEq(drawCache.uDensity, density) ||
                        !popoverNearEq(drawCache.uBevel, bevelPx, 0.1f) ||
                        !popoverNearEq(drawCache.uDepth, depthPx, 0.1f) ||
                        !popoverNearEq(drawCache.uSat, effSat) ||
                        !popoverNearEq(drawCache.uBright, effBright) ||
                        !popoverNearEq(drawCache.uDark, darkF) ||
                        !popoverNearEq(drawCache.uDim, effDimming) ||
                        !popoverNearEq(drawCache.uHi, effHighlight) ||
                        !popoverNearEq(drawCache.uLx, lightDir.x) ||
                        !popoverNearEq(drawCache.uLy, lightDir.y) ||
                        !popoverNearEq(drawCache.uPR, effectivePanelTint.red) ||
                        !popoverNearEq(drawCache.uPG, effectivePanelTint.green) ||
                        !popoverNearEq(drawCache.uPB, effectivePanelTint.blue) ||
                        !popoverNearEq(drawCache.uPA, effectivePanelTint.alpha) ||
                        !popoverNearEq(drawCache.uAR, effectiveAnchorTint.red) ||
                        !popoverNearEq(drawCache.uAG, effectiveAnchorTint.green) ||
                        !popoverNearEq(drawCache.uAB, effectiveAnchorTint.blue) ||
                        !popoverNearEq(drawCache.uAA, effectiveAnchorTint.alpha) ||
                        !popoverNearEq(drawCache.uRimGain, effRimGain) ||
                        !popoverNearEq(drawCache.uShadR, shadowSpreadPx, 0.1f) ||
                        !popoverNearEq(drawCache.uShadO, shadowOffYPx, 0.1f) ||
                        !popoverNearEq(drawCache.uShadOp, shadowOp) ||
                        !popoverNearEq(drawCache.uPtrX, ptrX, 0.25f) ||
                        !popoverNearEq(drawCache.uPtrY, ptrY, 0.25f) ||
                        !popoverNearEq(drawCache.uPtrRad, ptrRadSafe, 0.25f) ||
                        !popoverNearEq(drawCache.uPtrStr, ptrStr) ||
                        !popoverNearEq(drawCache.uGlowCx, glowCx, 0.25f) ||
                        !popoverNearEq(drawCache.uGlowCy, glowCy, 0.25f) ||
                        !popoverNearEq(drawCache.uGlowRx, glowRx, 0.25f) ||
                        !popoverNearEq(drawCache.uGlowRy, glowRy, 0.25f) ||
                        !popoverNearEq(drawCache.uGlowBig, glowBig) ||
                        !popoverNearEq(drawCache.uGlowLit, glowLit) ||
                        !popoverNearEq(drawCache.uGlowGain, glowGain) ||
                        !popoverNearEq(drawCache.uGlowTarget, glowTarget) ||
                        !popoverNearEq(drawCache.uAlpha, alphaNow) ||
                        !popoverNearEq(drawCache.uExtraBlurPx, chainExtraBlurPx, 0.25f)

                    if (uniformsChanged) {
                        shader.setFloatUniform("uViewSize", viewW, viewH)
                        shader.setFloatUniform("uFrame0", f0x, f0y, f0w, f0h)
                        shader.setFloatUniform("uRadius0", r0x, r0y)
                        shader.setFloatUniform("uFrame1", f1x, f1y, f1w, f1h)
                        shader.setFloatUniform("uRadius1", r1x, r1y)
                        shader.setFloatUniform("uHasAnchor", hasAnchorF)
                        shader.setFloatUniform("uUnionMode", unionModeF)
                        shader.setFloatUniform("uBlend", blendPx)
                        shader.setFloatUniform("uNeck", neckX, neckW)
                        shader.setFloatUniform("uMorphLens", lensH, lensA)
                        shader.setFloatUniform("uDensity", density)
                        shader.setFloatUniform("uBevel", bevelPx)
                        shader.setFloatUniform("uDepth", depthPx)
                        shader.setFloatUniform("uSaturation", effSat)
                        shader.setFloatUniform("uBrightness", effBright)
                        shader.setFloatUniform("uDark", darkF)
                        shader.setFloatUniform("uDimming", effDimming)
                        shader.setFloatUniform("uHighlight", effHighlight)
                        shader.setFloatUniform("uLight", lightDir.x, lightDir.y)
                        shader.setFloatUniform("uPanelTint", effectivePanelTint.red, effectivePanelTint.green, effectivePanelTint.blue, effectivePanelTint.alpha)
                        shader.setFloatUniform("uAnchorTint", effectiveAnchorTint.red, effectiveAnchorTint.green, effectiveAnchorTint.blue, effectiveAnchorTint.alpha)
                        shader.setFloatUniform("uRimGain", effRimGain)
                        shader.setFloatUniform("uShadow", shadowSpreadPx, shadowOffYPx, shadowOp)
                        shader.setFloatUniform("uPointer", ptrX, ptrY, ptrRadSafe, ptrStr)
                        shader.setFloatUniform("uGlowPosRad", glowCx, glowCy, glowRx, glowRy)
                        shader.setFloatUniform("uGlowParams", glowBig, glowLit, glowGain, glowTarget)
                        shader.setFloatUniform("uAlpha", alphaNow)

                        val shaderEff = AndroidRenderEffect.createRuntimeShaderEffect(shader, "backdrop")
                        val eff = (
                            if (chainExtraBlurPx > 0.35f) {
                                val blurEff = AndroidRenderEffect.createBlurEffect(
                                    chainExtraBlurPx,
                                    chainExtraBlurPx,
                                    android.graphics.Shader.TileMode.CLAMP,
                                )
                                AndroidRenderEffect.createChainEffect(shaderEff, blurEff)
                            } else {
                                shaderEff
                            }
                        ).asComposeRenderEffect()
                        drawCache.uViewW = viewW; drawCache.uViewH = viewH
                        drawCache.uF0x = f0x; drawCache.uF0y = f0y; drawCache.uF0w = f0w; drawCache.uF0h = f0h
                        drawCache.uR0x = r0x; drawCache.uR0y = r0y
                        drawCache.uF1x = f1x; drawCache.uF1y = f1y; drawCache.uF1w = f1w; drawCache.uF1h = f1h
                        drawCache.uR1x = r1x; drawCache.uR1y = r1y
                        drawCache.uHasAnchor = hasAnchorF; drawCache.uUnionMode = unionModeF; drawCache.uBlend = blendPx
                        drawCache.uNeckX = neckX; drawCache.uNeckW = neckW
                        drawCache.uLensH = lensH; drawCache.uLensA = lensA
                        drawCache.uDensity = density; drawCache.uBevel = bevelPx; drawCache.uDepth = depthPx
                        drawCache.uSat = effSat; drawCache.uBright = effBright; drawCache.uDark = darkF
                        drawCache.uDim = effDimming; drawCache.uHi = effHighlight
                        drawCache.uLx = lightDir.x; drawCache.uLy = lightDir.y
                        drawCache.uPR = effectivePanelTint.red; drawCache.uPG = effectivePanelTint.green
                        drawCache.uPB = effectivePanelTint.blue; drawCache.uPA = effectivePanelTint.alpha
                        drawCache.uAR = effectiveAnchorTint.red; drawCache.uAG = effectiveAnchorTint.green
                        drawCache.uAB = effectiveAnchorTint.blue; drawCache.uAA = effectiveAnchorTint.alpha
                        drawCache.uRimGain = effRimGain
                        drawCache.uShadR = shadowSpreadPx; drawCache.uShadO = shadowOffYPx; drawCache.uShadOp = shadowOp
                        drawCache.uPtrX = ptrX; drawCache.uPtrY = ptrY; drawCache.uPtrRad = ptrRadSafe; drawCache.uPtrStr = ptrStr
                        drawCache.uGlowCx = glowCx; drawCache.uGlowCy = glowCy; drawCache.uGlowRx = glowRx; drawCache.uGlowRy = glowRy
                        drawCache.uGlowBig = glowBig; drawCache.uGlowLit = glowLit; drawCache.uGlowGain = glowGain; drawCache.uGlowTarget = glowTarget
                        drawCache.uAlpha = alphaNow
                        drawCache.uExtraBlurPx = chainExtraBlurPx
                        drawCache.cachedEffect = eff
                        popoverLayer.renderEffect = eff
                    } else if (popoverLayer.renderEffect !== drawCache.cachedEffect) {
                        popoverLayer.renderEffect = drawCache.cachedEffect
                    }

                    val clipL = (floor(liveMinX - padPx) - boxLeft).coerceIn(0f, boxW.toFloat())
                    val clipT = (floor(liveMinY - padPx) - boxTop).coerceIn(0f, boxH.toFloat())
                    val clipR = (ceil(liveMaxX + padPx) - boxLeft).coerceIn(clipL, boxW.toFloat())
                    val clipB = (ceil(liveMaxY + padPx) - boxTop).coerceIn(clipT, boxH.toFloat())
                    if (clipR > clipL + 1f && clipB > clipT + 1f) {
                        translate(left = boxLeft.toFloat(), top = boxTop.toFloat()) {
                            clipRect(left = clipL, top = clipT, right = clipR, bottom = clipB) {
                                drawLayer(popoverLayer)
                            }
                        }
                    }
                } else {
                    // Clean translucent vector fallback when hardware AGSL / pre-blur is unavailable
                    val fbPanel = panelTint.copy(alpha = (panelTint.alpha.coerceAtLeast(0.88f) * alphaNow).coerceIn(0f, 1f))
                    val borderCol = (if (latestIsDark) Color.White else Color.Black).copy(alpha = (if (latestIsDark) 0.14f else 0.08f) * alphaNow)
                    val stroke = Stroke(width = 0.75.dp.toPx())
                    if (snap.hasAnchorBody) {
                        val fbAnchor = effectiveAnchorTint.copy(alpha = (effectiveAnchorTint.alpha.coerceAtLeast(0.86f) * alphaNow).coerceIn(0f, 1f))
                        drawRoundRect(
                            color = fbAnchor,
                            topLeft = aRect.topLeft,
                            size = Size(aRect.width, aRect.height),
                            cornerRadius = CornerRadius(snap.anchorRadiusXPx, snap.anchorRadiusYPx),
                        )
                        drawRoundRect(
                            color = borderCol,
                            topLeft = aRect.topLeft,
                            size = Size(aRect.width, aRect.height),
                            cornerRadius = CornerRadius(snap.anchorRadiusXPx, snap.anchorRadiusYPx),
                            style = stroke,
                        )
                    }
                    drawRoundRect(
                        color = fbPanel,
                        topLeft = pRect.topLeft,
                        size = Size(pRect.width, pRect.height),
                        cornerRadius = CornerRadius(snap.panelRadiusXPx, snap.panelRadiusYPx),
                    )
                    drawRoundRect(
                        color = borderCol,
                        topLeft = pRect.topLeft,
                        size = Size(pRect.width, pRect.height),
                        cornerRadius = CornerRadius(snap.panelRadiusXPx, snap.panelRadiusYPx),
                        style = stroke,
                    )
                }
            },
    )
}

/**
 * iOS 26 size-adaptive thick-glass optical diffusion for expanded popovers & floating cards:
 * - Strictly `0f` at resting anchor handoff (`expandT <= 0.008f`) so closing onto Chrome / Dock
 *   capsules stays bit-for-bit identical with zero blur pop.
 * - Smoothly ramps to `12..22.dp` hardware Gaussian scattering (scaled by the blur slider) when expanded, dissolving underlying
 *   text and cover contours into soft luminous clouds while keeping crisp SDF lensing edges.
 */
internal fun computePopoverThickGlassExtraBlurDp(
    blurLevel: Float,
    expandT: Float,
): Float {
    val t = expandT.coerceIn(0f, 1f)
    if (t <= 0.008f) return 0f
    val blur = blurLevel.coerceIn(0f, 1f)
    // 0% slider keeps crystal-clear glass; thickness grows monotonically with the blur slider.
    if (blur <= 0.001f) return 0f
    val targetDp = 12f + blur * 10f
    val smooth = popupSmoothStep(0.008f, 1f, t)
    return targetDp * smooth
}
