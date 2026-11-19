package com.squartor.reader.ui.glass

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
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import org.intellij.lang.annotations.Language

// 仅在滑动/按压抬升态作用于凸透镜内部选中图标/文字层（uTexture 为 Compose 离屏内容纹理）：
// 静止（uLift <= 0.005）100% 原样直通；抬升与拖动时以滑块中心为光学光轴做流畅 2D 凸面透镜放大与柔和边缘折射，
// 无 R/G/B 彩虹撕裂杂边，确保滑动经过汉字与图标时始终锐利通透。
@Language("AGSL")
internal const val AGSL_FLCLASH_LENS_CONTENT_SHADER = """
uniform shader uTexture;
uniform float2 uLensOrigin;
uniform float2 uLensSize;
uniform float uLift;
uniform float uIsDark;
uniform float uDensity;

float roundedBoxDistance(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

float2 roundedBoxNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 softQ = max(q, float2(0.0));
    float lenQ = length(softQ);
    float2 n;
    if (lenQ > 1e-3) {
        n = softQ / lenQ;
    } else {
        float diff = q.x - q.y;
        float w = smoothstep(-4.0, 4.0, diff);
        n = normalize(mix(float2(0.0, 1.0), float2(1.0, 0.0), w));
    }
    return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

half4 main(float2 fragCoord) {
    if (uLift <= 0.005) {
        return uTexture.eval(fragCoord);
    }
    float dpr = max(uDensity, 1.0);
    float2 halfSize = max(uLensSize * 0.5, float2(1.0));
    float halfMinor = min(halfSize.x, halfSize.y);
    float2 lensCenter = uLensOrigin + halfSize;
    float2 centered = fragCoord - lensCenter;
    float dist = roundedBoxDistance(centered, halfSize, halfMinor);
    float edgeMask = clamp(0.5 - dist, 0.0, 1.0);
    if (edgeMask <= 0.002) {
        return half4(0.0);
    }

    float inset = max(-dist, 0.0);
    float bevel = max(min(12.0 * dpr, halfMinor * 0.52), 1.0);
    float2 normal = roundedBoxNormal(centered, halfSize, max(halfMinor, bevel * 1.05));
    float slope = 1.0 - clamp(inset / bevel, 0.0, 1.0);

    float liftClamped = clamp(uLift, 0.0, 1.08);
    float zoom = mix(1.0, 1.0 / 1.14, liftClamped);
    float depth = min(4.2 * dpr * liftClamped, halfMinor * 0.22) * slope * slope * slope;
    float2 shift = -normal * depth;
    float2 sampleBase = lensCenter + (centered + shift) * zoom;

    return uTexture.eval(sampleBase) * edgeMask;
}
"""

// 仅在手指按下/拖拽抬升（uLift > 0.005）时叠加的 iOS 26/27 立体透明水滴液态玻璃壳体：
// 与 Vitro 顶部/主题球完全一致的柔和球冠厚玻璃通透感：柔滑渐变的弯月面体光、顶部拱面反光、
// 柔和的 -45°/+135° 双面定向高光缘与轻盈通透内腔（无死板细线框、无混浊灰雾、无彩虹色散杂斑）。
@Language("AGSL")
internal const val AGSL_DOCK_LIFTED_DROPLET_SHADER = """
uniform float2 uLensOrigin;
uniform float2 uLensSize;
uniform float uLift;
uniform float uBatchFade;
uniform float uIsDark;
uniform float2 uGlowAt;
uniform float uGlowStrength;
uniform float uGlowReach;
uniform float uDensity;
uniform float uShellScale;

float capsuleDist(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

float2 capsuleNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 softQ = max(q, float2(0.0));
    float lenQ = length(softQ);
    float2 n;
    if (lenQ > 1e-3) {
        n = softQ / lenQ;
    } else {
        float diff = q.x - q.y;
        float w = smoothstep(-4.0, 4.0, diff);
        n = normalize(mix(float2(0.0, 1.0), float2(1.0, 0.0), w));
    }
    return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

half4 main(float2 fragCoord) {
    float liftClamped = clamp(uLift, 0.0, 1.08);
    if (liftClamped <= 0.005) {
        return half4(0.0);
    }
    float2 halfSize = max(uLensSize * 0.5, float2(1.0));
    float radius = min(halfSize.x, halfSize.y);
    float2 centered = (fragCoord - uLensOrigin) - halfSize;
    float dist = capsuleDist(centered, halfSize, radius);
    float cov = clamp(0.5 - dist, 0.0, 1.0) * uBatchFade;
    if (cov <= 0.002) {
        return half4(0.0);
    }

    float dpr = max(uDensity, 1.0);
    float inset = max(-dist, 0.0);
    float bevel = max(min(13.5 * dpr, radius * 0.68), 1.0);
    float2 n = capsuleNormal(centered, halfSize, radius);
    float slope = 1.0 - clamp(inset / bevel, 0.0, 1.0);
    float domeZ = sqrt(max(1.0 - slope * slope, 0.0));
    float fresnel = pow(1.0 - domeZ, 1.65);

    // 柔顺玻璃厚边（2.4dp 柔滑过渡取代死板细线边框）与 -45°/+135° 双侧曲面光泽
    float2 lightDir = normalize(float2(-0.7071, -0.7071));
    float facing = abs(dot(n, lightDir));
    float dirWeight = 0.22 + 0.78 * facing;
    float softRim = 1.0 - smoothstep(0.6 * dpr, 2.4 * dpr, inset);

    // 穹顶柔光（顶部凸面主高光 + 底部轻盈反光回弹，内部保持完全通透水感）
    float yNorm = clamp(centered.y / max(halfSize.y, 1.0), -1.0, 1.0);
    float domeTopGlow = smoothstep(0.18, -0.96, yNorm) * (0.32 + 0.68 * domeZ);
    float bottomBounce = smoothstep(0.42, 0.96, yNorm) * (0.28 + 0.72 * fresnel);

    float3 rgb;
    float alpha;
    if (uIsDark > 0.5) {
        float3 glassTint = mix(float3(0.80, 0.87, 0.98), float3(1.0), clamp(softRim * 0.72 + domeTopGlow * 0.40, 0.0, 1.0));
        rgb = glassTint;
        float crystalBody = 0.010 + 0.072 * domeTopGlow + 0.030 * bottomBounce;
        float bevelGlow = fresnel * (0.14 + 0.20 * dirWeight);
        float edgeSpec = softRim * (0.14 + 0.36 * dirWeight);
        alpha = clamp((crystalBody + bevelGlow + edgeSpec) * uShellScale, 0.0, 0.62);
    } else {
        float3 glassTint = mix(float3(0.95, 0.97, 1.0), float3(1.0), clamp(softRim * 0.80 + domeTopGlow * 0.50, 0.0, 1.0));
        rgb = glassTint;
        float crystalBody = 0.025 + 0.115 * domeTopGlow + 0.045 * bottomBounce;
        float bevelGlow = fresnel * (0.13 + 0.19 * dirWeight);
        float edgeSpec = softRim * (0.18 + 0.42 * dirWeight);
        alpha = clamp((crystalBody + bevelGlow + edgeSpec) * uShellScale, 0.0, 0.68);
    }

    if (uGlowStrength > 0.002 && uGlowReach > 1.0) {
        float gDist = length(fragCoord - uGlowAt);
        float gAtten = clamp(1.0 - gDist / uGlowReach, 0.0, 1.0);
        float gSoft = gAtten * gAtten * uGlowStrength;
        rgb = mix(rgb, float3(1.0), clamp(gSoft * 0.55, 0.0, 0.85));
        alpha = clamp(alpha + gSoft * 0.16 * uShellScale, 0.0, 0.78);
    }

    float outAlpha = alpha * cov * liftClamped;
    return half4(half3(clamp(rgb, 0.0, 1.0) * outAlpha), half(outAlpha));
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

        if (abs(disp) < 0.0008 && abs(vel) < 0.008) {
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
internal val travelSpring = SpringSpec.withDurationAndBounce(360, bounce = 0.16)
internal val jellySpring = SpringSpec(mass = 1.0, stiffness = 220.0, dampingRatio = 0.62)
internal val glowInSpring = SpringSpec.withDurationAndBounce(100, bounce = 0.0)
internal val glowOutSpring = SpringSpec.withDurationAndBounce(420, bounce = 0.0)

internal const val BAR_HEIGHT_DP = 62f
internal const val ORB_SIZE_DP = 58f
internal const val LENS_OVERFLOW_PAD_DP = 14f
internal const val TOTAL_CONTAINER_HEIGHT_DP = BAR_HEIGHT_DP + LENS_OVERFLOW_PAD_DP * 2f
internal const val BAR_PADDING_DP = 4f
internal const val PRESS_GROWTH = 0.125f
internal const val MAX_PRESS_GROWTH_DP = 14f
internal const val LENS_GROWTH_DP = 12f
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
internal const val PULL_STRETCH = 0.45f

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
    val darkMinBrightness = 0.04f + clampedBlur * 0.34f
    return copy(
        brightness = if (isLight) brightness else brightness.coerceAtLeast(darkMinBrightness),
        saturation = 1.04f,
    )
}
