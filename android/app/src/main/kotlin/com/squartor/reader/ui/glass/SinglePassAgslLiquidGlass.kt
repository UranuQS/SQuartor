package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.roundToInt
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
        float spread = max(uShadow.x, 1.0);
        float below = signedDistance(p - float2(0.0, uShadow.y), uFrame.zw, uCorners);
        shadowA = uShadow.z * (1.0 - smoothstep(-spread, spread, below)) * (1.0 - cover);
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
        pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.34 * luma);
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
    deep += max(deepVivid * (1.0 + edge * (0.35 + 0.12 / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, uDark);
    color = mix(color, uTint.rgb, uTint.a);
    // Preserve crisp grazing optical glass specular rim even on tinted modal/reader sheets.
    float rimRestore = edge * (uDark > 0.5 ? 0.24 : 0.30) * uTint.a;
    color += float3(rimRestore);
    color *= 1.0 - uDimming;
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
    float sd = d0;
    float2 dir = outwardCapsule(p0, uFrame0.zw, uRadius0);

    if (uHasSecond > 0.5) {
        float2 p1 = coord - uFrame1.xy;
        float d1 = sdCapsule(p1, uFrame1.zw, uRadius1);
        float2 n1 = outwardCapsule(p1, uFrame1.zw, uRadius1);
        float b = max(uBlend, 0.0001);
        float h = clamp(0.5 + 0.5 * (d0 - d1) / b, 0.0, 1.0);
        sd = mix(d0, d1, h) - uBlend * h * (1.0 - h);
        dir = mix(dir, n1, h);
    }

    float cover = clamp(0.5 - sd, 0.0, 1.0);
    float shadowA = 0.0;
    if (uShadow.z > 0.001 && cover < 0.999) {
        float spread = max(uShadow.x, 1.0);
        float below = sdCapsule(coord - float2(0.0, uShadow.y) - uFrame0.xy, uFrame0.zw, uRadius0);
        if (uHasSecond > 0.5) {
            float below1 = sdCapsule(coord - float2(0.0, uShadow.y) - uFrame1.xy, uFrame1.zw, uRadius1);
            float b = max(uBlend, 0.0001);
            float hs = clamp(0.5 + 0.5 * (below - below1) / b, 0.0, 1.0);
            below = mix(below, below1, hs) - uBlend * hs * (1.0 - hs);
        }
        shadowA = uShadow.z * (1.0 - smoothstep(-spread, spread, below)) * (1.0 - cover);
    }
    if (cover <= 0.001) {
        return shadowA > 0.001 ? half4(0.0, 0.0, 0.0, half(shadowA)) : half4(0.0);
    }

    float inset = max(-sd, 0.0);
    dir = dir / max(length(dir), 0.0001);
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
        pale = mix(color, float3(luma), 0.58 * veil) + veil * (1.32 - 1.34 * luma);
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
    deep += max(deepVivid * (1.0 + edge * (0.35 + 0.12 / deepLit)) - deepSeen, 0.0);

    color = mix(pale, deep, uDark);
    color = mix(color, uTint.rgb, uTint.a);
    // Match TRUE_REFRACTION_SINGLE_AGSL grazing optical specular rim 1:1 (before uDimming).
    float rimGain = mix(0.30, 0.24, uDark);
    color += float3(edge * rimGain * uTint.a);
    color *= 1.0 - uDimming;
    // Adaptive contrast guard veil (deepens seamlessly over bright Manga B&W panels in both Light & Dark!)
    if (uAdaptiveVeil.a > 0.002) {
        color = mix(color, uAdaptiveVeil.rgb, uAdaptiveVeil.a);
        color += float3(edge * rimGain * uAdaptiveVeil.a);
    }
    color = clamp(color, 0.0, 1.0);

    return half4(half3(color * cover), half(cover + shadowA));
}
"""

private object SharedAgslRuntimeShaderPool {
    private var singleShader: RuntimeShader? = null
    private var fusedDualShader: RuntimeShader? = null

    fun single(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return singleShader ?: runCatching { RuntimeShader(TRUE_REFRACTION_SINGLE_AGSL) }
            .getOrNull()
            ?.also { singleShader = it }
    }

    fun fusedDual(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return fusedDualShader ?: runCatching { RuntimeShader(TRUE_REFRACTION_FUSED_DUAL_AGSL) }
            .getOrNull()
            ?.also { fusedDualShader = it }
    }
}

private fun computeLightDirection(angleDegrees: Float): Pair<Float, Float> {
    val rad = Math.toRadians(angleDegrees.toDouble())
    return cos(rad).toFloat() to sin(rad).toFloat()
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
        cachedEffect = null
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
    }
}

private inline fun nearEq(a: Float, b: Float, eps: Float = 1e-4f): Boolean =
    !a.isNaN() && abs(a - b) <= eps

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
    backdropSampleRectProvider: ((LayoutCoordinates) -> Rect)? = null,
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
    val latestSampleRectProvider by rememberUpdatedState(backdropSampleRectProvider)
    val flipCoordCtx = LocalDualFaceFlipCoordContext.current

    val refractLayer = rememberGraphicsLayer()
    val bakedPostLayer = rememberGraphicsLayer()
    val drawCache = remember { SingleAgslGlassDrawCache() }
    val outlineCache = remember(shape) {
        object {
            var size: Size = Size.Unspecified
            var layoutDirection: LayoutDirection? = null
            var density: Float = -1f
            var cornerPx: Float = -1f
            var outline: Outline? = null
            val path: Path = Path()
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
    DisposableEffect(refractLayer, bakedPostLayer) {
        onDispose {
            // Reset Kotlin-side draw cache only; do NOT mutate `refractLayer.renderEffect = null`
            // here because a parent `subPageFrozenLayer` (e.g. AboutSubPage closing over the hero
            // canopy) may still hold a native RenderNode ref to `refractLayer` during the close
            // animation—clearing `renderEffect` strips the AGSL circular mask into a dark square!
            // `rememberGraphicsLayer()` releases the layer cleanly once all parent refs drop.
            drawCache.reset()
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
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !latestSuspended &&
                sourceReady &&
                sourceLayer != null &&
                bCoords != null &&
                bCoords.isAttached &&
                (customRectProvider != null || (pCoords != null && pCoords.isAttached)) &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            val sampleRect = if (canRefract && bCoords != null) {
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
                        Rect(left = p0.x, top = p0.y, right = p0.x + size.width, bottom = p0.y + size.height)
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

            if (sampledRel != null && sourceLayer != null && shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val g = latestGlass
                val sScale = latestShadowScale
                val shadowOp = (g.shadowOpacity * sScale).coerceIn(0f, 1f)
                val shadowRadPx = if (shadowOp > 0.001f) g.shadowRadius.toPx() * sScale else 0f
                val shadowOffPx = if (shadowOp > 0.001f) g.shadowOffset.toPx() * sScale else 0f
                val padPx = if (shadowOp > 0.001f && shadowRadPx > 0.1f) {
                    ceil(shadowRadPx + abs(shadowOffPx) + 2f).toInt().coerceAtLeast(1)
                } else {
                    0
                }
                val layerW = (ceil(size.width).toInt() + padPx * 2).coerceAtLeast(2)
                val layerH = (ceil(visH).toInt() + padPx * 2).coerceAtLeast(2)
                val tintColor = g.tint
                val tintAlpha = if (tintColor != Color.Unspecified) (tintColor.alpha * 0.85f).coerceIn(0f, 1f) else 0f
                val tintR = if (tintColor != Color.Unspecified) tintColor.red else 0f
                val tintG = if (tintColor != Color.Unspecified) tintColor.green else 0f
                val tintB = if (tintColor != Color.Unspecified) tintColor.blue else 0f
                val bright = g.brightness.coerceIn(-1f, 1f)
                val darkF = if (latestIsDark) 1f else 0f

                if (flipCoordCtx?.isRotated() == true) {
                    // Android 16 Skia/HWUI truncates RenderEffect.createRuntimeShaderEffect's
                    // "backdrop" input texture under a 3D perspective rotationY matrix, leaving a
                    // right-edge dark charcoal band.
                    // 1) Preferred path (100% pixel-identical, 0.0 RGB / 0 bevel-snap on landing):
                    //    reuse `bakedPostLayer` (Offscreen, renderEffect = null) already rasterized
                    //    while flat at t=0 / t=1, preserving full 12dp curved refraction & -45deg rim
                    //    with ZERO RuntimeShader execution during 3D rotationY flight!
                    val canReuseFlatBakedPost = h != null &&
                        latestVisibleWidthProvider == null &&
                        drawCache.bakedPostValid &&
                        drawCache.lastLayerW == layerW &&
                        drawCache.lastLayerH == layerH &&
                        drawCache.lastPadPx == padPx &&
                        nearEq(drawCache.uDark, darkF) &&
                        nearEq(drawCache.uBright, bright) &&
                        nearEq(drawCache.uTintA, tintAlpha) &&
                        nearEq(drawCache.uTintR, tintR) &&
                        nearEq(drawCache.uTintG, tintG) &&
                        nearEq(drawCache.uTintB, tintB)
                    if (canReuseFlatBakedPost) {
                        if (padPx > 0) {
                            translate(left = -padPx.toFloat(), top = -padPx.toFloat()) {
                                drawLayer(bakedPostLayer)
                            }
                        } else {
                            drawLayer(bakedPostLayer)
                        }
                        return@drawBehind
                    }
                    // 2) Cold first-flip / cross-theme fallback (before flat bake exists for this
                    //    appearance): blit the pre-blurred backdrop directly with calibrated tone & rim.
                    if (outlineCache.outline == null ||
                        outlineCache.size != effSize ||
                        outlineCache.layoutDirection != layoutDirection ||
                        outlineCache.density != density ||
                        abs(outlineCache.cornerPx - rTL) > 0.25f
                    ) {
                        val created = shape.createOutline(effSize, layoutDirection, this)
                        outlineCache.outline = created
                        outlineCache.path.rewind()
                        outlineCache.path.addOutline(created)
                        outlineCache.size = effSize
                        outlineCache.layoutDirection = layoutDirection
                        outlineCache.density = density
                        outlineCache.cornerPx = rTL
                    }
                    val clipOutlinePath = outlineCache.path
                    val outline = outlineCache.outline
                    clipPath(clipOutlinePath) {
                        withTransform({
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
                        val brightVal = g.brightness.coerceIn(0f, 1f)
                        if (!latestIsDark && brightVal > 0.005f) {
                            // Calibrated against TRUE_REFRACTION_SINGLE_AGSL `pale` tone curve:
                            // `mix(color, luma, 0.58 * veil) + veil * (1.32 - 1.34 * luma)`
                            // Combining SrcOver white (1.00 * veil) + additive white (0.25 * veil)
                            // eliminates the ~19 RGB brightness snap when handing off back to AGSL at t=0.
                            drawPath(
                                path = clipOutlinePath,
                                color = Color.White.copy(alpha = (brightVal * 1.00f).coerceIn(0f, 0.72f)),
                            )
                            drawPath(
                                path = clipOutlinePath,
                                color = Color.White.copy(alpha = (brightVal * 0.25f).coerceIn(0f, 0.22f)),
                                blendMode = BlendMode.Plus,
                            )
                        } else if (latestIsDark && brightVal > 0.005f) {
                            // Match TRUE_REFRACTION_SINGLE_AGSL `deep` low-luma shadow lift in Dark Mode.
                            drawPath(
                                path = clipOutlinePath,
                                color = Color.White.copy(alpha = (brightVal * 0.04f).coerceIn(0f, 0.04f)),
                                blendMode = BlendMode.Plus,
                            )
                        }
                        if (tintColor != Color.Unspecified && tintAlpha > 0.002f) {
                            drawPath(
                                path = clipOutlinePath,
                                color = tintColor.copy(alpha = tintAlpha),
                            )
                        }
                        val dimVal = g.dimming.coerceIn(0f, 1f)
                        if (dimVal > 0.002f) {
                            drawPath(
                                path = clipOutlinePath,
                                color = Color.Black.copy(alpha = dimVal),
                            )
                        }
                    }
                    if (outline != null && g.highlightIntensity > 0.01f) {
                        if (outlineCache.rimBrush == null ||
                            outlineCache.rimSize != effSize ||
                            outlineCache.rimDark != latestIsDark ||
                            abs(outlineCache.rimTintAlpha - tintAlpha) > 0.005f
                        ) {
                            // Match TRUE_REFRACTION_SINGLE_AGSL lightAngle = -45 deg diagonal grazing rim
                            // (bright top-left & bottom-right highlights, subtle opposing corners) so
                            // landing at t=0 hands off to full AGSL refraction with zero border flash.
                            val peakA = if (latestIsDark) {
                                (0.38f + tintAlpha * 0.18f).coerceIn(0.32f, 0.56f)
                            } else {
                                (0.64f + tintAlpha * 0.20f).coerceIn(0.56f, 0.84f)
                            }
                            val midA = if (latestIsDark) 0.09f else 0.14f
                            outlineCache.rimBrush = Brush.linearGradient(
                                0.00f to Color.White.copy(alpha = peakA),
                                0.26f to Color.White.copy(alpha = peakA * 0.34f),
                                0.50f to Color.White.copy(alpha = midA),
                                0.74f to Color.White.copy(alpha = peakA * 0.30f),
                                1.00f to Color.White.copy(alpha = peakA * 0.88f),
                                start = Offset.Zero,
                                end = Offset(effSize.width, effSize.height),
                            )
                            outlineCache.rimSize = effSize
                            outlineCache.rimDark = latestIsDark
                            outlineCache.rimTintAlpha = tintAlpha
                        }
                        val rimPx = 0.85.dp.toPx().coerceAtLeast(1f)
                        val rimStroke = outlineCache.rimStroke?.takeIf { abs(outlineCache.rimStrokePx - rimPx) < 0.05f }
                            ?: Stroke(width = rimPx).also {
                                outlineCache.rimStroke = it
                                outlineCache.rimStrokePx = rimPx
                            }
                        outlineCache.rimBrush?.let { rimBrush ->
                            drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
                        }
                    }
                    return@drawBehind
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
                    !nearEq(drawCache.uShadOp, shadowOp)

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

                // Persistent post-AGSL Offscreen texture cache:
                // - Inside 3D dual-face flip hosts (`flipCoordCtx != null`): always keep `bakedPostLayer`
                //   freshly rasterized while flat (rotationY == 0), so the instant a 3D flip starts we
                //   blit the exact flat-baked curved-refraction GPU texture with ZERO RuntimeShader
                //   during rotationY (0 dark bar AND 0.0 RGB / 0 bevel-snap on landing!).
                // - Outside 3D flip hosts: bake once static for 4+ frames (`stableFrames >= 4`) to skip
                //   AGSL completely on idle surfaces while avoiding FBO churn during active scroll.
                val useBakedPost = h != null &&
                    latestVisibleWidthProvider == null &&
                    (
                        flipCoordCtx != null || (
                            !geoChanged &&
                                !uniformsChanged &&
                                !bakeChanged &&
                                drawCache.stableFrames >= 4
                            )
                        )
                if (refractLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                    refractLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }

                if (geoChanged || bakeChanged) {
                    refractLayer.clip = true
                    refractLayer.record(size = IntSize(layerW, layerH)) {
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
                    val eff = AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "backdrop")
                        .asComposeRenderEffect()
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
                    refractLayer.renderEffect = eff
                }

                val drawnLayer = if (useBakedPost) {
                    if (geoChanged || uniformsChanged || bakeChanged || !drawCache.bakedPostValid) {
                        if (bakedPostLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                            bakedPostLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        }
                        bakedPostLayer.clip = true
                        bakedPostLayer.renderEffect = null
                        bakedPostLayer.record(size = IntSize(layerW, layerH)) {
                            drawLayer(refractLayer)
                        }
                        drawCache.bakedPostValid = true
                    }
                    bakedPostLayer
                } else {
                    if (drawCache.bakedPostValid || bakedPostLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                        drawCache.bakedPostValid = false
                        bakedPostLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    refractLayer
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
    var zeroLayoutStretchPxProvider: (() -> Float)? = null
    var zeroLayoutOrbRevealProvider: (() -> Float)? = null
    var zeroLayoutOrbGapPxProvider: (() -> Float)? = null
    var zeroLayoutOrbDragProvider: (() -> Offset)? = null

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
): Modifier {
    val latestHolder by rememberUpdatedState(holder)
    val latestBlurLevel by rememberUpdatedState(blurLevel.coerceIn(0f, 1f))
    val latestDarkFrac by rememberUpdatedState(darkSurfaceFracProvider)
    val latestBuoyancy by rememberUpdatedState(buoyancyProvider)
    val latestShadowScaleProvider by rememberUpdatedState(shadowScaleProvider)
    val latestAdaptiveVeil by rememberUpdatedState(adaptiveVeilProvider)
    val latestFallback by rememberUpdatedState(fallbackColorProvider)
    val latestFallbackBorder by rememberUpdatedState(fallbackBorderColor)
    val latestSuspended by rememberUpdatedState(suspended)

    val dockLayer = rememberGraphicsLayer()
    val dockBakedPostLayer = rememberGraphicsLayer()
    val drawCache = remember { DockFusedAgslDrawCache() }
    val shader = remember { SharedAgslRuntimeShaderPool.fusedDual() }
    DisposableEffect(dockLayer, dockBakedPostLayer) {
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
            val rCoords = geometry.rowCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pCoords = geometry.pillCoords?.takeIf { it.isAttached } ?: return@drawBehind
            val pillSize = pCoords.size
            if (pillSize.width <= 1 || pillSize.height <= 1) return@drawBehind
            val pillPos = runCatching { rCoords.localPositionOf(pCoords, Offset.Zero) }.getOrNull()
                ?.takeIf { it.x.isFinite() && it.y.isFinite() } ?: return@drawBehind

            val bVal = latestBuoyancy()
            val zScale = if (abs(bVal) > 0.002f) (1f - bVal * 0.035f).coerceIn(0.94f, 1.045f) else 1f
            val zeroLayoutPillWProvider = geometry.zeroLayoutPillWidthPxProvider
            val livePillWidthPx = if (zeroLayoutPillWProvider != null) {
                zeroLayoutPillWProvider().coerceIn(2f, pillSize.width.toFloat())
            } else {
                pillSize.width.toFloat()
            }
            val pillHalfW = livePillWidthPx * 0.5f * zScale
            val pillHalfH = pillSize.height * 0.5f * zScale
            val pillCx = pillPos.x + livePillWidthPx * 0.5f
            val pillCy = pillPos.y + pillSize.height * 0.5f
            val pillR = pillHalfH

            val orbVisibleNow = geometry.orbVisibleProvider?.invoke() ?: false
            var hasOrb = false
            var orbCx = 0f
            var orbCy = 0f
            var orbHalf = 0f
            val zeroLayoutOrbRevealProvider = geometry.zeroLayoutOrbRevealProvider
            if (zeroLayoutPillWProvider != null && zeroLayoutOrbRevealProvider != null) {
                if (orbVisibleNow) {
                    val orbReveal = zeroLayoutOrbRevealProvider().coerceIn(0f, 1f)
                    val oScale = (geometry.orbScaleProvider?.invoke() ?: 1f).coerceIn(0.6f, 1.35f)
                    val fullOrbHalfPx = 29.dp.toPx()
                    val minOrbHalfPx = 11.dp.toPx()
                    orbHalf = fullOrbHalfPx * orbReveal * oScale
                    if (orbHalf >= minOrbHalfPx) {
                        val stretchPx = geometry.zeroLayoutStretchPxProvider?.invoke() ?: 0f
                        val gapPx = (geometry.zeroLayoutOrbGapPxProvider?.invoke() ?: 10.dp.toPx()) * orbReveal
                        val baseGapPx = 10.dp.toPx() * orbReveal
                        val drag = geometry.zeroLayoutOrbDragProvider?.invoke() ?: Offset.Zero
                        val dockLeftX = pillPos.x - stretchPx
                        val gapDeltaPx = gapPx - baseGapPx
                        orbCx = dockLeftX + pillSize.width.toFloat() - fullOrbHalfPx * orbReveal + gapDeltaPx + drag.x
                        orbCy = pillCy + drag.y
                        hasOrb = true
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

            val darkFrac = latestDarkFrac().coerceIn(0f, 1f)
            val lightFrac = 1f - darkFrac
            val h = latestHolder
            val bCoords = h.sourceCoords
            val canRefract = shader != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !latestSuspended &&
                h.hasBaked &&
                bCoords != null &&
                bCoords.isAttached &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            val rowRelInBackdrop = if (canRefract && bCoords != null) {
                runCatching { bCoords.localPositionOf(rCoords, Offset.Zero) }.getOrNull()
                    ?.takeIf { it.x.isFinite() && it.y.isFinite() }
            } else {
                null
            }

            if (rowRelInBackdrop != null && shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val blur = latestBlurLevel
                val orbFullHalfPx = 31.dp.toPx().coerceAtLeast(1f)
                val orbSizeFrac = if (hasOrb) ((orbHalf / orbFullHalfPx) - 0.32f).coerceIn(0f, 0.68f) / 0.68f else 0f
                val blendPx = fusionSpacing.toPx().coerceAtLeast(0f) * orbSizeFrac
                // Match `rememberIos27Glass(Chrome)` + `withCleanDockFrostedLook` 1:1 across continuous darkFrac!
                val lightBright = 0.06f + blur * 0.52f
                val darkBright = maxOf(0.36f + blur * 0.28f, 0.04f + blur * 0.14f)
                val effBright = lightBright * lightFrac + darkBright * darkFrac
                val lightSat = (1.24f + blur * 0.14f).coerceAtLeast(1.22f)
                val darkSat = 1.04f
                val effSat = lightSat * lightFrac + darkSat * darkFrac
                val effDimming = (0.014f + blur * 0.010f) * lightFrac
                val lightHi = 0.98f + blur * 0.14f
                val darkHi = 0.94f + blur * 0.14f
                val effHighlight = lightHi * lightFrac + darkHi * darkFrac

                val ease = 0.25f * blur + 0.75f * blur * blur
                val lightTint = Color(0xFFFAFAFC).copy(alpha = (ease * 0.24f).coerceIn(0f, 0.26f))
                val darkTint = Color.Black.copy(alpha = (ease * 0.26f).coerceIn(0f, 0.28f))
                val baseTint = lerpColor(lightTint, darkTint, darkFrac)
                val adaptiveVeil = latestAdaptiveVeil()

                // Optional razor-tight 2.4dp Fresnel contact edge matching Ios27GlassVariant.Chrome
                // when enabled via shadowScaleProvider (e.g. Online Browse face A/B comparison vs Shelf).
                val sScale = latestShadowScaleProvider().coerceIn(0f, 1.5f)
                val shadowOp = if (appIsLight && sScale > 0.001f) (0.095f * sScale * lightFrac).coerceIn(0f, 0.25f) else 0f
                val shadowRadPx = if (shadowOp > 0.001f) 2.4.dp.toPx() * sScale else 0f
                val shadowOffPx = if (shadowOp > 0.001f) 0.6.dp.toPx() * sScale else 0f
                val shadowReservePx = ceil(2.4.dp.toPx() + 0.6.dp.toPx() + 2f)
                val padPx = maxOf(
                    2f + if (hasOrb) ceil(blendPx * 0.5f) else 0f,
                    shadowReservePx,
                ).toInt()

                var minX = pillCx - pillHalfW
                var minY = pillCy - pillHalfH
                var maxX = pillCx + pillHalfW
                var maxY = pillCy + pillHalfH
                if (hasOrb) {
                    minX = minOf(minX, orbCx - orbHalf)
                    minY = minOf(minY, orbCy - orbHalf)
                    maxX = maxOf(maxX, orbCx + orbHalf)
                    maxY = maxOf(maxY, orbCy + orbHalf)
                }
                // Anchor dockLayer to the Row's constant outer bounds (expanding only on extreme overdrag)
                // so orb collapse/expand (0/1/2 <-> 3), buoyancy, and swell NEVER change boxW/boxH or
                // reallocate HWUI offscreen FBOs on intermediate animation frames!
                val rowW = ceil(size.width).toInt().coerceAtLeast(2)
                val rowH = ceil(size.height).toInt().coerceAtLeast(2)
                val boxLeft = minOf(0, kotlin.math.floor(minX - padPx).toInt())
                val boxTop = minOf(0, kotlin.math.floor(minY - padPx).toInt())
                val boxRight = maxOf(rowW, ceil(maxX + padPx).toInt())
                val boxBottom = maxOf(rowH, ceil(maxY + padPx).toInt())
                val boxW = (boxRight - boxLeft).coerceAtLeast(2)
                val boxH = (boxBottom - boxTop).coerceAtLeast(2)

                val f0x = pillCx - boxLeft
                val f0y = pillCy - boxTop
                val f1x = orbCx - boxLeft
                val f1y = orbCy - boxTop
                val hasSecondF = if (hasOrb) 1f else 0f
                val bevelPx = 12.dp.toPx()
                val depthPx = 26.dp.toPx()
                val tintA = baseTint.alpha * 0.85f
                val veilA = adaptiveVeil.alpha.coerceIn(0f, 0.92f)

                val backdropW = (bCoords?.size?.width ?: 0).toFloat().coerceAtLeast(boxW.toFloat())
                val backdropH = (bCoords?.size?.height ?: 0).toFloat().coerceAtLeast(boxH.toFloat())
                val clampedSample = computeClampedBackdropSampleOrigin(
                    rawSampleX = rowRelInBackdrop.x + boxLeft.toFloat(),
                    rawSampleY = rowRelInBackdrop.y + boxTop.toFloat(),
                    boxW = boxW,
                    boxH = boxH,
                    backdropW = backdropW,
                    backdropH = backdropH,
                )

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
                    !nearEq(drawCache.uF0w, pillHalfW, 0.2f) ||
                    !nearEq(drawCache.uF0h, pillHalfH, 0.2f) ||
                    !nearEq(drawCache.uR0, pillR, 0.2f) ||
                    !nearEq(drawCache.uHasSecond, hasSecondF) ||
                    (hasOrb && (
                        !nearEq(drawCache.uF1x, f1x, 0.2f) ||
                            !nearEq(drawCache.uF1y, f1y, 0.2f) ||
                            !nearEq(drawCache.uF1w, orbHalf, 0.2f) ||
                            !nearEq(drawCache.uF1h, orbHalf, 0.2f) ||
                            !nearEq(drawCache.uR1, orbHalf, 0.2f)
                        )) ||
                    !nearEq(drawCache.uBlend, blendPx, 0.1f) ||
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
                    !nearEq(drawCache.uShadOp, shadowOp)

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

                val useBakedPost = !geoChanged && !uniformsChanged && !bakeChanged && drawCache.stableFrames >= 4
                if (dockLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                    dockLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }

                if (geoChanged || bakeChanged) {
                    dockLayer.clip = true
                    dockLayer.record(size = IntSize(boxW, boxH)) {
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
                    shader.setFloatUniform("uFrame0", f0x, f0y, pillHalfW, pillHalfH)
                    shader.setFloatUniform("uRadius0", pillR)
                    shader.setFloatUniform("uFrame1", f1x, f1y, orbHalf, orbHalf)
                    shader.setFloatUniform("uRadius1", orbHalf)
                    shader.setFloatUniform("uHasSecond", hasSecondF)
                    shader.setFloatUniform("uBlend", blendPx)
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
                    val eff = AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "backdrop")
                        .asComposeRenderEffect()
                    drawCache.cachedEffect = eff
                    drawCache.uF0x = f0x
                    drawCache.uF0y = f0y
                    drawCache.uF0w = pillHalfW
                    drawCache.uF0h = pillHalfH
                    drawCache.uR0 = pillR
                    drawCache.uF1x = f1x
                    drawCache.uF1y = f1y
                    drawCache.uF1w = orbHalf
                    drawCache.uF1h = orbHalf
                    drawCache.uR1 = orbHalf
                    drawCache.uHasSecond = hasSecondF
                    drawCache.uBlend = blendPx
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
                    dockLayer.renderEffect = eff
                }

                val drawnDockLayer = if (useBakedPost) {
                    if (geoChanged || uniformsChanged || bakeChanged || !drawCache.bakedPostValid) {
                        if (dockBakedPostLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                            dockBakedPostLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        }
                        dockBakedPostLayer.clip = true
                        dockBakedPostLayer.renderEffect = null
                        dockBakedPostLayer.record(size = IntSize(boxW, boxH)) {
                            drawLayer(dockLayer)
                        }
                        drawCache.bakedPostValid = true
                    }
                    dockBakedPostLayer
                } else {
                    if (drawCache.bakedPostValid || dockBakedPostLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                        drawCache.bakedPostValid = false
                        dockBakedPostLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                    dockLayer
                }

                translate(left = boxLeft.toFloat(), top = boxTop.toFloat()) {
                    drawLayer(drawnDockLayer)
                }
            } else {
                // Suspended / fallback crisp vector pill + orb
                val fb = latestFallback()
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5.dp.toPx())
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
                if (hasOrb) {
                    drawCircle(color = fb, radius = orbHalf, center = Offset(orbCx, orbCy))
                    drawCircle(color = latestFallbackBorder, radius = orbHalf, center = Offset(orbCx, orbCy), style = stroke)
                }
            }
        }
}
