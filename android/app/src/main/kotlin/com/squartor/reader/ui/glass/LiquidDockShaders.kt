package com.squartor.reader.ui.glass

import androidx.compose.animation.core.EaseOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.itshedimisawi.vitro.Glass
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import org.intellij.lang.annotations.Language

// =========================================================================
// Two-Layer iOS 26 Optical Liquid-Glass Droplet Shaders (Original AGSL):
//   Pass 1 (`AGSL_DOCK_BAR_RAISED_LENS_SHADER`):
//     Refracts ONLY the real underlying page + Dock capsule bar (no icons).
//     Uses an outward raised-lens displacement profile (zero at rim, peak at
//     bevel, easing to zero at center), mirrored-normal (`normal.yx`) spectral
//     RGB parting (zero split across flat top/bottom middle, crisp symmetrical
//     4-corner rainbow caustics, clean vertical glint on rounded ends), gentle
//     bevel-only edge softening, top/bottom specular highlight, and a subtle
//     0.67dp optical outer glass contour so the clear water droplet reads
//     crisply in both Light Mode (even over #FFFFFF) and Dark Mode.
//   Pass 2 (`AGSL_DOCK_ICON_CONVEX_LENS_SHADER`):
//     Refracts ONLY the active-tinted icons/labels drawn alone offscreen.
//     Keeps the icon center 100% razor-sharp with gentle optical magnification,
//     wraps outer edges organically along an inward circular bevel, applies
//     tighter mirrored-normal chromatic edge fringing (~half of Pass 1), and
//     fills alpha overhang with the Dock bar ground color (zero dark halos).
// =========================================================================
@Language("AGSL")
internal const val AGSL_DOCK_BAR_RAISED_LENS_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float density;
uniform float bevelPx;
uniform float refractionPx;
uniform float dispersionPx;
uniform float rimBlurPx;
uniform float rimHighlight;
uniform float hairlineStrength;
uniform float endShade;
uniform float brightness;
uniform float chromaBoost;
uniform float maxDisp;

float sdStadium(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float2 normalStadium(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    float2 n = (q.x > 0.0 && q.y > 0.0)
        ? normalize(q)
        : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    return float2(p.x < 0.0 ? -n.x : n.x, p.y < 0.0 ? -n.y : n.y);
}

half4 sampleBevelSoft(float2 pos, float frostPx) {
    if (frostPx <= 0.35) {
        return content.eval(pos);
    }
    float r = frostPx * 0.80;
    half4 c0 = content.eval(pos);
    half4 c1 = content.eval(pos + float2( r,  r));
    half4 c2 = content.eval(pos + float2(-r,  r));
    half4 c3 = content.eval(pos + float2( r, -r));
    half4 c4 = content.eval(pos + float2(-r, -r));
    return c0 * half(0.36) + (c1 + c2 + c3 + c4) * half(0.16);
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float2 p = (coord + offset) - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float sd = sdStadium(p, halfSize, radius);
    float inset = max(-sd, 0.0);
    float2 normal = normalStadium(p, halfSize, radius);

    float bevel = max(min(bevelPx, radius * 0.52), 1.0);
    float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);

    // Outward raised-lens optical displacement: 0 at outer rim, peaks at bevel, eases to 0 at center.
    float rampIn = smoothstep(0.0, bevel, inset);
    float rampOut = 1.0 - smoothstep(bevel, max(radius, bevel + 1.0), inset);
    float2 shift = normal * (refractionPx * rampIn * rampOut);

    float frost = rimBlurPx * rise * rise;
    float2 samplePos = coord + shift;
    half4 origBase = sampleBevelSoft(samplePos, frost);
    half4 base = origBase;

    float partHold = min(6.2 * density, radius * 0.21);
    float partReach = min(9.8 * density, radius * 0.32);

    if (dispersionPx > 0.05 && inset < partReach) {
        // Mirrored-normal (`normal.yx`) chromatic parting:
        // - Horizontal along flat top/bottom edges -> 0 split across flat bar rim;
        // - Perpendicular across the 4 curved shoulder corners -> crisp symmetrical rainbow arcs;
        // - Vertical along left/right rounded ends -> clean subtle edge glint.
        float2 mirrorNormal = float2(normal.y, normal.x);
        float topFocus = 0.6 + 0.4 * abs(normal.y) * max(1.0 - inset / max(partHold, 1.0), 0.0);
        float reachMask = 1.0 - smoothstep(partHold, partReach, inset);
        float2 part = mirrorNormal * (0.5 * dispersionPx * topFocus * reachMask);

        half4 redS = sampleBevelSoft(samplePos + part, frost);
        half4 blueS = sampleBevelSoft(samplePos - part, frost);
        float widestA = max(float(origBase.a), max(float(redS.a), float(blueS.a)));
        base = half4(redS.r, origBase.g, blueS.b, half(widestA));
    }

    float a = clamp(float(base.a), 0.0, 1.0);
    float3 rgb = a > 1e-4 ? float3(base.rgb) / a : float3(0.0);
    float origA = clamp(float(origBase.a), 0.0, 1.0);
    float3 origRgb = origA > 1e-4 ? float3(origBase.rgb) / origA : rgb;

    // Soft-knee chromatic compressor: lifts subtle low-contrast rim splits while softly capping
    // high-contrast boundaries (e.g. purple cover / white canvas) so edges never blow out to neon.
    float3 dispDelta = rgb - origRgb;
    float dMag = length(dispDelta);
    if (dMag > 1e-4 && maxDisp > 0.001) {
        float u = (dMag * max(chromaBoost, 0.2)) / maxDisp;
        float compressed = maxDisp * (u / sqrt(1.0 + u * u));
        rgb = clamp(origRgb + dispDelta * (compressed / dMag), 0.0, 1.0);
    }

    rgb *= brightness;
    rgb *= 1.0 - endShade * abs(normal.x) * exp(-inset / max(3.0 * density, 1.0));
    // Subtle clear-glass interior specular focus (Glasmio NativeControlLens RegularHighlight):
    // gleams clearest inside the droplet interior without washing out bright Light Mode surfaces.
    float innerFocus = smoothstep(0.0, max(bevel * 1.15, 1.0), inset);
    float focusLuma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float focusLift = 0.045 * innerFocus * (1.0 - 0.65 * focusLuma);
    rgb = clamp(rgb + float3(focusLift), 0.0, 1.0);

    float3 glass = rgb * a;
    float cov = a;

    // Top/bottom curved glass specular rim highlight (screen-blended, zero flat white ring).
    float lineW = 0.67 * density;
    float within = max(inset - lineW, 0.0);
    float facing = smoothstep(0.62, 0.94, abs(normal.y));
    float band = clamp(1.0 - within / max(1.15 * density, 1.0), 0.0, 1.0);
    float shine = min(rimHighlight * facing * band, 1.0);
    glass += (float3(cov) - glass) * shine;

    // Delicate 0.67dp optical outer glass contour so crystal-clear glass remains readable over #FFFFFF.
    float lineMask = clamp((lineW - inset) + 0.5, 0.0, 1.0);
    if (hairlineStrength > 0.001 && lineMask > 0.001) {
        half4 under = content.eval(coord);
        float3 darkEdge = max(float3(under.rgb) - 0.28 * float(under.a), 0.24 * float3(under.rgb));
        glass = mix(glass, mix(float3(under.rgb), darkEdge, hairlineStrength), lineMask);
        cov = mix(cov, float(under.a), lineMask);
    }

    return half4(half3(clamp(glass, 0.0, cov)), half(clamp(cov, 0.0, 1.0)));
}
"""

@Language("AGSL")
internal const val AGSL_DOCK_ICON_CONVEX_LENS_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float density;
uniform float bevelPx;
uniform float refractionPx;
uniform float dispersionPx;
uniform float rimBlurPx;
uniform float zoomFactor;
uniform float brightness;
uniform float3 groundColor;

float sdStadium(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float2 normalStadium(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    float2 n = (q.x > 0.0 && q.y > 0.0)
        ? normalize(q)
        : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    return float2(p.x < 0.0 ? -n.x : n.x, p.y < 0.0 ? -n.y : n.y);
}

half4 sampleBevelSoft(float2 pos, float frostPx) {
    if (frostPx <= 0.35) {
        return content.eval(pos);
    }
    float r = frostPx * 0.78;
    half4 c0 = content.eval(pos);
    half4 c1 = content.eval(pos + float2( r,  r));
    half4 c2 = content.eval(pos + float2(-r,  r));
    half4 c3 = content.eval(pos + float2( r, -r));
    half4 c4 = content.eval(pos + float2(-r, -r));
    return c0 * half(0.36) + (c1 + c2 + c3 + c4) * half(0.16);
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float2 p = (coord + offset) - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float sd = sdStadium(p, halfSize, radius);
    float inset = max(-sd, 0.0);
    float2 normal = normalStadium(p, halfSize, radius);

    // Gentle center-anchored optical magnification of active icons inside the lifted droplet.
    float2 centerPx = halfSize - offset;
    float2 zoomedCoord = centerPx + (coord - centerPx) / max(zoomFactor, 0.5);

    // Inward circular-bevel wrap: 100% sharp in the interior, organically curves along the outer rim.
    float bevel = max(min(bevelPx, radius * 0.52), 1.0);
    float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);
    float depth = min(refractionPx, radius) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
    float2 basePos = zoomedCoord - normal * depth;

    float frost = rimBlurPx * rise * rise;
    half4 base = sampleBevelSoft(basePos, frost);

    float partHold = min(6.4 * density, radius * 0.22);
    float partReach = min(9.6 * density, radius * 0.32);

    if (dispersionPx > 0.05 && inset < partReach) {
        float2 mirrorNormal = float2(normal.y, normal.x);
        float topFocus = 0.6 + 0.4 * abs(normal.y) * max(1.0 - inset / max(partHold, 1.0), 0.0);
        float reachMask = 1.0 - smoothstep(partHold, partReach, inset);
        float2 part = mirrorNormal * (0.5 * dispersionPx * topFocus * reachMask);

        half4 redS = sampleBevelSoft(basePos + part, frost);
        half4 blueS = sampleBevelSoft(basePos - part, frost);
        float3 covers = float3(float(redS.a), float(base.a), float(blueS.a));
        float widest = max(covers.y, max(covers.x, covers.z));
        if (widest <= 0.002) {
            return half4(0.0);
        }
        // Fill channel alpha overhang with Dock bar surface ground so icons never show dark halos.
        float3 rgbPre = float3(float(redS.r), float(base.g), float(blueS.b))
            + (widest - covers) * groundColor;
        rgbPre = clamp(rgbPre * brightness, 0.0, widest);
        return half4(half3(rgbPre), half(widest));
    }

    float a = float(base.a);
    if (a <= 0.002) {
        return half4(0.0);
    }
    float3 rgbPre = clamp(float3(base.rgb) * brightness, 0.0, a);
    return half4(half3(rgbPre), half(a));
}
"""

data class DockDestination(
    val outlined: ImageVector,
    val filled: ImageVector,
    val label: String,
)

/**
 * 底部 Dock 右侧上下文独立动作圆球描述。
 */
data class DockContextualAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val onAnchorBoundsChanged: ((Rect) -> Unit)? = null,
    val hideOrb: Boolean = false,
    val hideOrbProvider: (() -> Boolean)? = null,
    val orbVisibilityProvider: (() -> Float)? = null,
)

val defaultDockDestinations = listOf(
    DockDestination(Icons.Outlined.AutoStories, Icons.Filled.AutoStories, "在读"),
    DockDestination(Icons.AutoMirrored.Outlined.LibraryBooks, Icons.AutoMirrored.Filled.LibraryBooks, "书架"),
    DockDestination(Icons.Outlined.Insights, Icons.Filled.Insights, "统计"),
    DockDestination(Icons.Outlined.Settings, Icons.Filled.Settings, "设置"),
)

internal data class SpringSpec(
    val mass: Double = 1.0,
    val stiffness: Double,
    val dampingRatio: Double,
) {
    val damping: Double = 2.0 * dampingRatio * sqrt(stiffness * mass)

    companion object {
        fun withDurationAndBounce(durationMs: Int, bounce: Double = 0.0): SpringSpec {
            val durationSec = durationMs / 1000.0
            val stiffness = (2.0 * PI / durationSec) * (2.0 * PI / durationSec)
            val dampingRatio = if (bounce >= 0.0) (1.0 - bounce).coerceIn(0.05, 1.0) else 1.0
            return SpringSpec(mass = 1.0, stiffness = stiffness, dampingRatio = dampingRatio)
        }
    }
}

internal class DockSpring(initial: Float) {
    var value by mutableFloatStateOf(initial)
        private set
    var target: Float = initial
        private set
    var velocity: Float = 0f
        private set
    var acceleration: Float = 0f
        private set

    private var spec: SpringSpec? = null
    private var startOffset: Double = 0.0
    private var startVelocity: Double = 0.0
    private var elapsedSec: Double = 0.0

    var isActive: Boolean = false
        private set

    var onActive: (() -> Unit)? = null

    fun springTo(newTarget: Float, springSpec: SpringSpec, velocityOverride: Float? = null) {
        val effectiveVel = velocityOverride ?: velocity
        if (isActive &&
            spec == springSpec &&
            abs(newTarget - target) < 1e-5f &&
            velocityOverride == null
        ) {
            return
        }
        val dist = abs(newTarget - value)
        if (dist < 0.0005f && abs(effectiveVel) < 0.005f) {
            value = newTarget
            target = newTarget
            velocity = 0f
            acceleration = 0f
            isActive = false
            return
        }
        startOffset = (value - newTarget).toDouble()
        startVelocity = effectiveVel.toDouble()
        velocity = effectiveVel
        target = newTarget
        spec = springSpec
        elapsedSec = 0.0
        isActive = true
        onActive?.invoke()
    }

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        acceleration = 0f
        startOffset = 0.0
        startVelocity = 0.0
        elapsedSec = 0.0
        isActive = false
    }

    fun step(dtSeconds: Float): Boolean {
        if (!isActive) return false
        val s = spec ?: return false
        val dt = dtSeconds.coerceIn(0.0005f, 0.12f).toDouble()
        elapsedSec += dt
        val t = elapsedSec

        val m = s.mass
        val k = s.stiffness
        val c = s.damping
        val zeta = s.dampingRatio
        val wn = sqrt(k / m)

        val x0 = startOffset
        val v0 = startVelocity

        val disp: Double
        val vel: Double
        if (zeta < 1.0 - 1e-6) {
            val wd = wn * sqrt(1.0 - zeta * zeta)
            val decay = exp(-zeta * wn * t)
            val a = x0
            val b = (zeta * wn * x0 + v0) / wd
            val cosWt = cos(wd * t)
            val sinWt = sin(wd * t)
            disp = decay * (a * cosWt + b * sinWt)
            vel = decay * ((-zeta * wn * a + b * wd) * cosWt - (zeta * wn * b + a * wd) * sinWt)
        } else if (zeta <= 1.0 + 1e-6) {
            val r = -wn
            val c1 = x0
            val c2 = v0 - r * x0
            val env = exp(r * t)
            disp = (c1 + c2 * t) * env
            vel = (c2 + r * (c1 + c2 * t)) * env
        } else {
            val root = sqrt(zeta * zeta - 1.0)
            val r1 = -wn * (zeta - root)
            val r2 = -wn * (zeta + root)
            val c2 = (v0 - r1 * x0) / (r2 - r1)
            val c1 = x0 - c2
            val e1 = exp(r1 * t)
            val e2 = exp(r2 * t)
            disp = c1 * e1 + c2 * e2
            vel = c1 * r1 * e1 + c2 * r2 * e2
        }

        val x = target.toDouble() + disp
        val acc = (-k * disp - c * vel) / m

        value = x.toFloat()
        velocity = vel.toFloat()
        acceleration = acc.toFloat()

        if (abs(disp) < 0.0025 && abs(vel) < 0.025) {
            value = target
            velocity = 0f
            acceleration = 0f
            isActive = false
            return false
        }
        return true
    }
}

internal val trackSpring = SpringSpec.withDurationAndBounce(120, bounce = 0.0)
internal val pressSpring = SpringSpec(mass = 1.0, stiffness = 420.0, dampingRatio = 0.80)
internal val followSpring = SpringSpec(mass = 1.0, stiffness = 920.0, dampingRatio = 0.88)
internal val liftUpSpring = SpringSpec.withDurationAndBounce(160, bounce = 0.08)
internal val liftDownSpring = SpringSpec.withDurationAndBounce(240, bounce = 0.0)
internal val travelSpring = SpringSpec.withDurationAndBounce(340, bounce = 0.08)
internal val jellySpring = SpringSpec(mass = 1.0, stiffness = 220.0, dampingRatio = 0.62)
internal val glowInSpring = SpringSpec.withDurationAndBounce(100, bounce = 0.0)
internal val glowOutSpring = SpringSpec.withDurationAndBounce(420, bounce = 0.0)

/**
 * Exact Glasmio / Apple iOS 26/27 length-adaptive outward press-puff scale (`GlassBottomBar.kt:305-324`):
 * - Short controls (`longDim < 120dp`, e.g., 44dp/58dp orbs): fixed `+16dp` total lift (`+8dp` per side).
 * - Long bars (`longDim >= 120dp`): `16 - 12 * ((shortDim - 44) / 116).coerceIn(0, 1)` total lift
 *   (`62dp` Main Dock -> `14.138dp`, i.e., `+7.07dp` per side -> `~1.052x` on a `272dp` bar;
 *    `44dp` Mini-Dock -> `16.0dp`, i.e., `+8.0dp` per side -> `~1.075x` on a `212dp` bar).
 * - Sign convention: `puff = 0f` rest, `+1f` puffed outward, `< 0f` slight rebound undershoot.
 */
internal fun computeGlasmioPressScale(
    widthDp: Float,
    heightDp: Float,
    puff: Float,
): Float {
    if (abs(puff) <= 0.0005f) return 1f
    val longDim = max(widthDp, heightDp).coerceAtLeast(1f)
    val shortDim = min(widthDp, heightDp).coerceAtLeast(1f)
    val liftPoints = if (longDim < 120f) {
        16f
    } else {
        16f - 12f * ((shortDim - 44f) / 116f).coerceIn(0f, 1f)
    }
    return (1f + liftPoints * puff / longDim).coerceIn(0.92f, 1.38f)
}

internal fun glasmioPuffPressSpring(longDimDp: Float): SpringSpec {
    val flex = if (longDimDp < 120f) 0f else ((longDimDp - 44f) / 116f).coerceIn(0f, 1f)
    val response = 0.262 + (0.314 - 0.262) * flex
    val stiffness = (4.0 * PI * PI) / (response * response)
    return SpringSpec(mass = 1.0, stiffness = stiffness, dampingRatio = 0.625)
}

internal fun glasmioPuffReleaseSpring(longDimDp: Float): SpringSpec {
    val flex = if (longDimDp < 120f) 0f else ((longDimDp - 44f) / 116f).coerceIn(0f, 1f)
    val response = 0.40 + (0.36 - 0.40) * flex
    val stiffness = (4.0 * PI * PI) / (response * response)
    val rawDamping = 0.375 + (0.60 - 0.375) * flex
    val damping = min(rawDamping, 0.52)
    return SpringSpec(mass = 1.0, stiffness = stiffness, dampingRatio = damping)
}

/**
 * Exact quadratic smooth-min (`TRUE_REFRACTION_FUSED_DUAL_AGSL:220-222`) used by
 * `trueRefractionFusedDockGlass` to blend Main Dock and right Action Orb into a metaball neck.
 */
internal fun agslFusedDualSmin(d0: Float, d1: Float, blend: Float): Float {
    val b = max(blend, 0.0001f)
    val h = (0.5f + 0.5f * (d0 - d1) / b).coerceIn(0f, 1f)
    return d0 * (1f - h) + d1 * h - blend * h * (1f - h)
}

/**
 * Exact Glasmio platter drag parallax (`GlassBottomBar.kt:691-693`):
 * `maxParallaxPx * sign(fraction) * EaseOut.transform(abs(fraction))` where `maxParallaxPx = 4.dp`.
 */
internal fun computeGlasmioDragParallaxPx(
    displacementPx: Float,
    barWidthPx: Float,
    maxParallaxPx: Float,
): Float {
    if (abs(displacementPx) <= 0.01f || barWidthPx <= 1f) return 0f
    val fraction = (displacementPx / barWidthPx).coerceIn(-1f, 1f)
    val eased = EaseOut.transform(abs(fraction))
    return maxParallaxPx * sign(fraction) * eased
}

/** Glasmio `offsetAnimation` drag settle spring (`spring(1f, 300f)`). */
internal val GLASMIO_DRAG_SETTLE_SPRING = SpringSpec(mass = 1.0, stiffness = 300.0, dampingRatio = 1.0)

/** Glasmio press-glow attack spring (`response = 0.1s`, critical damping `1.0`). */
internal val GLASMIO_GLOW_IN_SPRING = SpringSpec(mass = 1.0, stiffness = 3947.84, dampingRatio = 1.0)

/** Glasmio press-glow release & dissipation spring (`response = 0.5s`, critical damping `1.0`). */
internal val GLASMIO_GLOW_OUT_SPRING = SpringSpec(mass = 1.0, stiffness = 157.91, dampingRatio = 1.0)

internal data class GlasmioPressGlowParams(
    val bigOpacity: Float,
    val littleOpacity: Float,
    val dodgeGain: Float,
    val radiusScale: Float,
)

/**
 * Exact Glasmio dual-layer backdrop-aware press-glow parameters (`PressHighlightRenderer.kt:128-166`):
 * - `bigOpacity`: full-body vibrant wash (`glow * (1 - t)`).
 * - `littleOpacity`: droplet-centered Gaussian focus (`0.55` on `<120dp` orbs, `0.30 -> 0.20` on bars).
 * - `dodgeGain`: `1/(1 - 0.40) = 1.667` in Light Mode -> `1/(1 - 0.75) = 4.0` in Dark Mode.
 * - `radiusScale`: expands `1x -> 4x` as `dissipation` runs `0 -> 1` on release.
 */
internal fun computeGlasmioPressGlowParams(
    widthDp: Float,
    heightDp: Float,
    glow: Float,
    dissipation: Float,
    darkFrac: Float,
): GlasmioPressGlowParams {
    val longDim = max(widthDp, heightDp).coerceAtLeast(1f)
    val shortDim = min(widthDp, heightDp).coerceAtLeast(1f)
    val compact = longDim < 120f
    val t = if (compact) 0f else ((shortDim - 44f) / 116f).coerceIn(0f, 1f)
    val g = glow.coerceIn(0f, 1f)
    val bigOpacity = g * (1f - t)
    val littleOpacity = g * if (compact) 0.55f else (0.30f - 0.10f * t)
    val dodgeGain = 1.667f + (4.0f - 1.667f) * darkFrac.coerceIn(0f, 1f)
    val radiusScale = 1f + 3f * dissipation.coerceIn(0f, 1f)
    return GlasmioPressGlowParams(
        bigOpacity = bigOpacity,
        littleOpacity = littleOpacity,
        dodgeGain = dodgeGain,
        radiusScale = radiusScale,
    )
}

/** Exact Glasmio / UIKit minimum lifted droplet dwell time (`NavigationTabMotion.kt:337`). */
internal const val GLASMIO_MIN_LIFT_SECONDS: Float = 0.22f

/** Exact Glasmio / UIKit arrival threshold before unlifting droplet (`NavigationTabMotion.kt:267`). */
internal const val GLASMIO_LIFT_ARRIVAL_DP: Float = 8.0f

/** Glasmio lens lift takeoff spring: crisp upward launch for instant quick-tap droplet visibility. */
internal val GLASMIO_LENS_LIFT_UP_SPRING = SpringSpec(mass = 1.0, stiffness = 1350.0, dampingRatio = 0.88)

/** Glasmio lens lift landing spring (`response = 0.25s`, critical damping `1.0`). */
internal val GLASMIO_LENS_LIFT_DOWN_SPRING = SpringSpec(mass = 1.0, stiffness = 631.6547, dampingRatio = 1.0)

/** Glasmio active drag tracking center spring (`response = 0.20s`, damping `0.85`). */
internal val GLASMIO_TRACKING_CENTER_SPRING = SpringSpec(mass = 1.0, stiffness = 986.9604, dampingRatio = 0.85)

/** Glasmio Main Dock resting settle center spring (`response = 0.40s`, damping `0.85`). */
internal val GLASMIO_MAIN_RESTING_CENTER_SPRING = SpringSpec(mass = 1.0, stiffness = 246.7401, dampingRatio = 0.85)

/** Glasmio Mini-Dock resting settle center spring (`response = 0.40s`, damping `0.90`). */
internal val GLASMIO_MINI_RESTING_CENTER_SPRING = SpringSpec(mass = 1.0, stiffness = 246.7401, dampingRatio = 0.90)

/**
 * Exact UIKit `0x1c553f980` soft hyperbolic clamp (`IosLoupeMotion.kt`):
 * identity inside `[lo, hi]`, smooth `tanh` asymptotic ceiling/floor outside so extreme
 * velocity spikes never snap or collapse the droplet.
 */
internal fun glasmioLoupeSoftClamp(v: Float, lo: Float, hi: Float): Float {
    val margin = (hi - lo) / 3f
    if (margin <= 1e-5f) return v.coerceIn(lo, hi)
    return when {
        v > hi -> hi + margin * tanh(((v - hi) / margin * 0.55f).toDouble()).toFloat()
        v < lo -> {
            val floor = lo - margin
            floor + margin * (tanh(((v - floor) / margin * 0.55f - 0.55f).toDouble()).toFloat() + 1f)
        }
        else -> v
    }
}

internal data class GlasmioLoupeFlexResult(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val driftDp: Float = 0f,
)

/**
 * Exact Glasmio size-adaptive acceleration squash/stretch & leading-edge drift (`NavigationTabMotion.kt:295-315`):
 * - Positive directionless acceleration -> horizontal stretch (`scaleX > 1`), vertical squeeze (`scaleY < 1`),
 *   trailing drift so the leading edge stays anchored.
 * - Negative braking acceleration -> horizontal narrow (`scaleX < 1`), vertical puff (`scaleY > 1`),
 *   forward drift as the tail catches up.
 */
internal fun computeGlasmioLoupeFlex(
    accelDpPerSec2: Float,
    velocityDpPerSec: Float,
    liveWidthDp: Float,
    liveHeightDp: Float,
): GlasmioLoupeFlexResult {
    val safeW = liveWidthDp.coerceAtLeast(1f)
    val safeH = liveHeightDp.coerceAtLeast(1f)
    val sizeFraction = ((min(safeW, safeH) - 37f) / 33f).coerceIn(0f, 1f)
    val minScaleX = 0.90f
    val maxScaleX = 1.10f + (1.15f - 1.10f) * sizeFraction
    val minScaleY = 0.94f
    val maxScaleY = 1.07f
    val scalePts = 10f + (100f - 10f) * sizeFraction
    val norm = 2000f + (2500f - 2000f) * sizeFraction
    val nx = accelDpPerSec2 / norm
    val wLo = max(minScaleX, (safeW - scalePts) / safeW)
    val wHi = min(maxScaleX, (safeW + scalePts) / safeW)
    val hLo = max(minScaleY, (safeH - scalePts) / safeH)
    val hHi = min(maxScaleY, (safeH + scalePts) / safeH)
    val stretch = glasmioLoupeSoftClamp(1f + nx * (wHi - 1f), wLo, wHi)
    val squeeze = glasmioLoupeSoftClamp(1f + nx * (hLo - 1f), hLo, hHi).coerceAtLeast(0.912f)
    val dirSign = when {
        velocityDpPerSec < -1e-3f -> -1f
        velocityDpPerSec > 1e-3f -> 1f
        else -> 0f
    }
    val driftDp = (1f - stretch) * 0.5f * safeW * dirSign
    return GlasmioLoupeFlexResult(
        scaleX = stretch,
        scaleY = squeeze,
        driftDp = driftDp,
    )
}

/**
 * Stateful Glasmio droplet flex controller (`NavigationTabMotion.kt:282-326`):
 * low-passes droplet center position, velocity, and directionless acceleration at 60Hz-invariant
 * smoothing (`alpha = 1 - 0.7^(dt*60)`), then drives coupled `scaleX`, `scaleY`, and `driftDp`
 * `DockSpring` oscillators that settle cleanly to `(1f, 1f, 0f)` at rest.
 */
internal class GlasmioDropletFlexController {
    val scaleXSpring: DockSpring = DockSpring(1f)
    val scaleYSpring: DockSpring = DockSpring(1f)
    val driftDpSpring: DockSpring = DockSpring(0f)

    private var filteredPosDp: Float = 0f
    private var filteredVelDp: Float = 0f
    private var filteredAccelDp: Float = 0f
    private var initialized: Boolean = false
    private var movementPending: Boolean = false
    private var cachedSizeFraction: Float = Float.NaN
    private var cachedTrackingSpring: SpringSpec = SpringSpec(mass = 1.0, stiffness = 440.0, dampingRatio = 0.75)
    private var cachedRestingSpring: SpringSpec = SpringSpec(mass = 1.0, stiffness = 440.0, dampingRatio = 0.85)

    var onActive: (() -> Unit)? = null
        set(value) {
            field = value
            scaleXSpring.onActive = value
            scaleYSpring.onActive = value
            driftDpSpring.onActive = value
        }

    val scaleX: Float get() = scaleXSpring.value
    val scaleY: Float get() = scaleYSpring.value
    val driftDp: Float get() = driftDpSpring.value
    val isActive: Boolean
        get() = movementPending || scaleXSpring.isActive || scaleYSpring.isActive || driftDpSpring.isActive

    fun step(
        dt: Float,
        centerDp: Float,
        liveWidthDp: Float,
        liveHeightDp: Float,
        isMoving: Boolean,
        isTracking: Boolean,
    ) {
        if (dt <= 0f) return
        val clampedDt = dt.coerceAtMost(0.1f)
        if (!initialized) {
            filteredPosDp = centerDp
            filteredVelDp = 0f
            filteredAccelDp = 0f
            initialized = true
        }
        if (isMoving || movementPending) {
            val alpha = (1.0 - 0.7.pow((clampedDt * 60f).toDouble())).toFloat().coerceIn(0f, 1f)
            val safeDt = clampedDt.coerceAtLeast(1e-4f)
            val nextPos = filteredPosDp + (centerDp - filteredPosDp) * alpha
            val nextVel = filteredVelDp + ((nextPos - filteredPosDp) / safeDt - filteredVelDp) * alpha
            val rawAccel = (abs(nextVel) - abs(filteredVelDp)) / safeDt
            filteredAccelDp += (rawAccel - filteredAccelDp) * alpha
            filteredPosDp = nextPos
            filteredVelDp = nextVel
            movementPending = isMoving ||
                abs(filteredPosDp - centerDp) > 0.01f ||
                abs(filteredVelDp) > 0.1f ||
                abs(filteredAccelDp) > 2f

            val sizeFraction = ((min(liveWidthDp, liveHeightDp).coerceAtLeast(1f) - 37f) / 33f).coerceIn(0f, 1f)
            if (cachedSizeFraction.isNaN() || abs(sizeFraction - cachedSizeFraction) > 1e-4f) {
                cachedSizeFraction = sizeFraction
                val response = 0.28 + (0.32 - 0.28) * sizeFraction
                val stiffness = (4.0 * PI * PI) / (response * response)
                cachedTrackingSpring = SpringSpec(
                    mass = 1.0,
                    stiffness = stiffness,
                    dampingRatio = 0.56 + (0.90 - 0.56) * sizeFraction,
                )
                cachedRestingSpring = SpringSpec(
                    mass = 1.0,
                    stiffness = stiffness,
                    dampingRatio = 0.56 + (1.00 - 0.56) * sizeFraction,
                )
            }
            val flexSpring = if (isTracking) cachedTrackingSpring else cachedRestingSpring
            val target = if (movementPending) {
                computeGlasmioLoupeFlex(
                    accelDpPerSec2 = filteredAccelDp,
                    velocityDpPerSec = filteredVelDp,
                    liveWidthDp = liveWidthDp,
                    liveHeightDp = liveHeightDp,
                )
            } else {
                GlasmioLoupeFlexResult()
            }
            if (!movementPending) {
                if (scaleXSpring.target != 1f || scaleXSpring.value != 1f) {
                    scaleXSpring.springTo(1f, flexSpring)
                }
                if (scaleYSpring.target != 1f || scaleYSpring.value != 1f) {
                    scaleYSpring.springTo(1f, flexSpring)
                }
                if (driftDpSpring.target != 0f || driftDpSpring.value != 0f) {
                    driftDpSpring.springTo(0f, flexSpring)
                }
            } else {
                if (abs(target.scaleX - scaleXSpring.target) > 0.0005f ||
                    (!scaleXSpring.isActive && abs(target.scaleX - scaleXSpring.value) > 0.0005f)
                ) {
                    scaleXSpring.springTo(target.scaleX, flexSpring)
                }
                if (abs(target.scaleY - scaleYSpring.target) > 0.0005f ||
                    (!scaleYSpring.isActive && abs(target.scaleY - scaleYSpring.value) > 0.0005f)
                ) {
                    scaleYSpring.springTo(target.scaleY, flexSpring)
                }
                if (abs(target.driftDp - driftDpSpring.target) > 0.0005f ||
                    (!driftDpSpring.isActive && abs(target.driftDp - driftDpSpring.value) > 0.0005f)
                ) {
                    driftDpSpring.springTo(target.driftDp, flexSpring)
                }
            }
        }
        scaleXSpring.step(clampedDt)
        scaleYSpring.step(clampedDt)
        driftDpSpring.step(clampedDt)
    }

    fun reset(centerDp: Float = 0f) {
        filteredPosDp = centerDp
        filteredVelDp = 0f
        filteredAccelDp = 0f
        initialized = false
        movementPending = false
        scaleXSpring.jumpTo(1f)
        scaleYSpring.jumpTo(1f)
        driftDpSpring.jumpTo(0f)
    }
}

internal const val BAR_HEIGHT_DP = 62f
internal const val ORB_SIZE_DP = 58f
internal const val LENS_OVERFLOW_PAD_DP = 14f
internal const val TOTAL_CONTAINER_HEIGHT_DP = BAR_HEIGHT_DP + LENS_OVERFLOW_PAD_DP * 2f
internal const val BAR_PADDING_DP = 4f
internal const val LENS_GROWTH_DP = 9.5f
internal const val LENS_GROWTH_X_DP = 9.5f
internal const val MIN_FOUR_TAB_LENS_BASE_DP = 72.0f
internal const val LENS_MAGNIFY = 0.20f
internal const val LIFT_SNAP = 0.96f
internal const val LIFT_RELEASE = 0.035f
internal const val JELLY_SPEED = 3.0f
internal const val JELLY_STRETCH = 0.18f
internal const val JELLY_BRAKE = 25.0f
internal const val JELLY_SQUASH = 0.13f
internal const val GLOW_REACH_DP = 44f
internal const val GLOW_GROWTH = 4f
internal const val GLOW_PEAK = 0.24f
internal const val OVERDRAG = 0.35f
internal const val PULL_LIMIT = 7f / 32f
internal fun rubberBand(overshoot: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val pull = 1f - 1f / (abs(overshoot) * 0.55f / limit + 1f)
    return limit * pull * sign(overshoot)
}

internal fun saturate(v: Float): Float = (1.0 - 2.0 / (exp(2.0 * v.toDouble()) + 1.0)).toFloat()

internal class DockSpringLoopState(
    var running: Boolean = false,
    var lastFrameNanos: Long = 0L,
)

internal enum class DockOrbIconMode {
    BATCH_CLOSE,
    IMPORT_COMPLETE,
    ACTION,
}

/**
 * Tunes Dock glass brightness and saturation uniformly for both main capsule and `+` orb according to Settings
 * blur/distortion levels while preserving resting frosted poise over dark backgrounds and scrolling book covers.
 */
internal fun Glass.withCleanDockFrostedLook(
    isLight: Boolean,
    blurLevel: Float,
): Glass {
    val clampedBlur = blurLevel.coerceIn(0f, 1f)
    val darkMinBrightness = 0.04f + clampedBlur * 0.14f
    return copy(
        brightness = if (isLight) brightness else brightness.coerceAtLeast(darkMinBrightness),
        saturation = if (isLight) saturation.coerceAtLeast(1.22f) else 1.04f,
    )
}
