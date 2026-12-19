package com.squartor.reader.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec as ComposeSpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Reusable Glasmio / Apple iOS 26/27 size-adaptive outward press-puff scale for all non-Dock
 * Liquid Glass controls (`LiquidGlassOrb`, `LiquidGlassCapsule`, `MainSharedTopBar`, `LiquidGlassCard`).
 *
 * Caps per-unit positive lift at `maxOrbScale - 1f` (`0.24f` default) so compact `44dp` orbs reach
 * an unmistakable yet collision-safe `~1.24x` while longer capsules scale smoothly along Glasmio's
 * exact `16 - 12 * ((shortDim - 44) / 116)` curve (`132×44dp -> ~1.121x`, `180×44dp -> ~1.089x`,
 * `210×52dp -> ~1.072x`, `340×52dp -> ~1.045x`), preserving natural underdamped overshoot & rebound.
 */
fun computeGlasmioControlPressScale(
    widthDp: Float,
    heightDp: Float,
    puff: Float,
    maxOrbScale: Float = 1.24f,
): Float {
    if (abs(puff) <= 0.0005f) return 1f
    val longDim = maxOf(widthDp, heightDp).coerceAtLeast(1f)
    val shortDim = minOf(widthDp, heightDp).coerceAtLeast(1f)
    val liftPoints = if (longDim < 120f) {
        16f
    } else {
        16f - 12f * ((shortDim - 44f) / 116f).coerceIn(0f, 1f)
    }
    val unitLift = (liftPoints / longDim).coerceAtMost((maxOrbScale - 1f).coerceAtLeast(0f))
    return (1f + unitLift * puff).coerceIn(0.92f, maxOrbScale + 0.06f)
}

/**
 * Length-adaptive Glasmio press-puff attack spring (`response = 0.262s..0.314s`, `dampingRatio = 0.625f`).
 */
fun glasmioControlPressSpring(longDimDp: Float): ComposeSpringSpec<Float> {
    val flex = if (longDimDp < 120f) 0f else ((longDimDp - 44f) / 116f).coerceIn(0f, 1f)
    val response = 0.262 + (0.314 - 0.262) * flex
    val stiffness = (4.0 * PI * PI / (response * response)).toFloat()
    return spring(
        dampingRatio = 0.625f,
        stiffness = stiffness,
        visibilityThreshold = 0.001f,
    )
}

/**
 * Length-adaptive Glasmio press-puff release spring (`response = 0.40s..0.36s`, `dampingRatio = 0.375..0.56f`).
 */
fun glasmioControlReleaseSpring(longDimDp: Float): ComposeSpringSpec<Float> {
    val flex = if (longDimDp < 120f) 0f else ((longDimDp - 44f) / 116f).coerceIn(0f, 1f)
    val response = 0.40 + (0.36 - 0.40) * flex
    val stiffness = (4.0 * PI * PI / (response * response)).toFloat()
    val damping = (0.375 + (0.56 - 0.375) * flex).toFloat()
    return spring(
        dampingRatio = damping,
        stiffness = stiffness,
        visibilityThreshold = 0.001f,
    )
}

/**
 * Exact Glasmio directional drag-stretch extra scale (`GlassSurface.kt:189-196`):
 * adds subtle liquid elongation along the drag axis (`<= 0.075f`) while keeping rest strictly `Offset.Zero`.
 */
fun computeGlasmioDragDeformExtra(
    widthPx: Float,
    heightPx: Float,
    dragOffsetX: Float,
    dragOffsetY: Float,
    density: Float,
): Offset {
    if (abs(dragOffsetX) <= 0.1f && abs(dragOffsetY) <= 0.1f) return Offset.Zero
    val h = heightPx.coerceAtLeast(1f)
    val w = widthPx.coerceAtLeast(1f)
    val maxDim = maxOf(w, h)
    val maxDragScale = 4f * density / h
    val angle = atan2(dragOffsetY.toDouble(), dragOffsetX.toDouble())
    val extraX = (maxDragScale * abs(cos(angle).toFloat() * dragOffsetX / maxDim) * (w / h).coerceAtMost(1f))
        .coerceIn(0f, 0.075f)
    val extraY = (maxDragScale * abs(sin(angle).toFloat() * dragOffsetY / maxDim) * (h / w).coerceAtMost(1f))
        .coerceIn(0f, 0.075f)
    return Offset(extraX, extraY)
}

/**
 * Stateful Compose driver for Glasmio dual-layer Single-Pass AGSL `BigGlow + LittleGlow` press
 * illumination (`0.1s` critical attack, `0.5s` critical fade + `1x -> 4x` dissipation ripple).
 */
class GlasmioPressGlowDriver {
    val glowAnim: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val dissipationAnim: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val pointerPosState: MutableState<Offset> = mutableStateOf(Offset.Unspecified)
    private var activeJob: Job? = null

    fun onPressDown(scope: CoroutineScope, pos: Offset) {
        pointerPosState.value = pos
        activeJob?.cancel()
        activeJob = scope.launch {
            dissipationAnim.snapTo(0f)
            glowAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = 3947.84f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    fun onPointerMove(pos: Offset) {
        pointerPosState.value = pos
    }

    fun onPressUp(scope: CoroutineScope) {
        activeJob?.cancel()
        activeJob = scope.launch {
            val releaseSpec = spring<Float>(
                dampingRatio = 1f,
                stiffness = 157.91f,
                visibilityThreshold = 0.001f,
            )
            launch {
                glowAnim.animateTo(targetValue = 0f, animationSpec = releaseSpec)
            }
            launch {
                dissipationAnim.animateTo(targetValue = 1f, animationSpec = releaseSpec)
            }
        }
    }

    fun cancel(scope: CoroutineScope) {
        activeJob?.cancel()
        activeJob = scope.launch {
            glowAnim.snapTo(0f)
            dissipationAnim.snapTo(0f)
        }
    }

    /**
     * Triggers an opening tap-glow pulse when a Popover / Sheet takes over from a quick-tapped
     * resting capsule (`0.55 -> 1.0` over `0.06s` critical attack, then `1.0 -> 0` + `1x -> 4x`
     * dissipation ripple over `0.42s` critical release).
     */
    fun triggerOpeningPulse(scope: CoroutineScope, pos: Offset = Offset.Unspecified) {
        pointerPosState.value = pos
        activeJob?.cancel()
        activeJob = scope.launch {
            dissipationAnim.snapTo(0f)
            glowAnim.snapTo(0.55f)
            glowAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = (4.0 * PI * PI / (0.06 * 0.06)).toFloat(),
                    visibilityThreshold = 0.005f,
                ),
            )
            val releaseSpec = spring<Float>(
                dampingRatio = 1f,
                stiffness = (4.0 * PI * PI / (0.42 * 0.42)).toFloat(),
                visibilityThreshold = 0.001f,
            )
            launch {
                glowAnim.animateTo(targetValue = 0f, animationSpec = releaseSpec)
            }
            launch {
                dissipationAnim.animateTo(targetValue = 1f, animationSpec = releaseSpec)
            }
        }
    }

    fun buildOverlayPressGlow(
        density: Float,
        boxLeft: Float,
        boxTop: Float,
        anchorRect: Rect?,
        isDark: Boolean,
        overlayTapPos: Offset = pointerPosState.value,
    ): DockAgslPressGlow {
        val g = glowAnim.value.coerceIn(0f, 1f)
        if (g <= 0.002f || anchorRect == null || anchorRect.isEmpty) return DockAgslPressGlow.None
        val safeDensity = density.coerceAtLeast(0.5f)
        val wPx = anchorRect.width.coerceAtLeast(1f)
        val hPx = anchorRect.height.coerceAtLeast(1f)
        val gp = computeGlasmioPressGlowParams(
            widthDp = wPx / safeDensity,
            heightDp = hPx / safeDensity,
            glow = g,
            dissipation = dissipationAnim.value,
            darkFrac = if (isDark) 1f else 0f,
        )
        val overlayX = if (overlayTapPos != Offset.Unspecified) {
            overlayTapPos.x.coerceIn(anchorRect.left, anchorRect.right)
        } else {
            anchorRect.center.x
        }
        val overlayY = if (overlayTapPos != Offset.Unspecified) {
            overlayTapPos.y.coerceIn(anchorRect.top, anchorRect.bottom)
        } else {
            anchorRect.center.y
        }
        val baseRad = minOf(minOf(wPx, hPx) * 0.75f, 80f * safeDensity)
        val r = baseRad * gp.radiusScale
        return DockAgslPressGlow(
            centerX = overlayX - boxLeft,
            centerY = overlayY - boxTop,
            radiusX = r,
            radiusY = r,
            bigOpacity = gp.bigOpacity,
            littleOpacity = gp.littleOpacity,
            dodgeGain = gp.dodgeGain,
            targetMask = 0f,
        )
    }

    fun buildPressGlow(
        density: Float,
        wPx: Float,
        hPx: Float,
        isDark: Boolean,
        visibleWidthPx: Float = wPx,
        alignRight: Boolean = false,
        pointerShiftX: Float = 0f,
    ): DockAgslPressGlow {
        val g = glowAnim.value.coerceIn(0f, 1f)
        if (g <= 0.002f || wPx <= 1f || hPx <= 1f) return DockAgslPressGlow.None
        val safeDensity = density.coerceAtLeast(0.5f)
        val visW = visibleWidthPx.coerceIn(1f, wPx)
        val gp = computeGlasmioPressGlowParams(
            widthDp = visW / safeDensity,
            heightDp = hPx / safeDensity,
            glow = g,
            dissipation = dissipationAnim.value,
            darkFrac = if (isDark) 1f else 0f,
        )
        val leftOffset = if (alignRight) (wPx - visW).coerceAtLeast(0f) else 0f
        val rawPos = pointerPosState.value
        val cx = if (rawPos != Offset.Unspecified) {
            (rawPos.x + pointerShiftX).coerceIn(leftOffset, leftOffset + visW)
        } else {
            leftOffset + visW * 0.5f
        }
        val cy = if (rawPos != Offset.Unspecified) {
            rawPos.y.coerceIn(0f, hPx)
        } else {
            hPx * 0.5f
        }
        val baseRad = minOf(minOf(visW, hPx) * 0.75f, 80f * safeDensity)
        val r = baseRad * gp.radiusScale
        return DockAgslPressGlow(
            centerX = cx,
            centerY = cy,
            radiusX = r,
            radiusY = r,
            bigOpacity = gp.bigOpacity,
            littleOpacity = gp.littleOpacity,
            dodgeGain = gp.dodgeGain,
            targetMask = 0f,
        )
    }
}

@Composable
fun rememberGlasmioPressGlowDriver(): GlasmioPressGlowDriver = remember { GlasmioPressGlowDriver() }
