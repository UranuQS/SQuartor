package com.squartor.reader.ui.glass

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.PrebakedOuterShadow
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * iOS 26 / Flutter SpringSimulation 闭式解析解阻尼谐振子（Closed-Form Analytical Damped Harmonic Oscillator）：
 * - 直接对真实流逝时间求解二阶常微分方程的解析解（欠阻尼、临界阻尼、过阻尼），
 *   杜绝显式欧拉迭代的能量发散、高频抖动与不同刷新率（60Hz/120Hz/144Hz）下的步进漂移；
 * - 保持与现有调用点 100% 兼容的 springTo(newTarget, durationMs, bounce) API 签名；
 * - 动画停止条件收敛到亚像素阈值，并在静止时自动挂起，消除空转开销。
 */
internal class SimpleSpring(initial: Float) {
    var value by mutableFloatStateOf(initial)
        private set
    var target: Float = initial
        private set
    var velocity: Float = 0f
        private set
    var isActive: Boolean = false
        private set

    private var stiffness: Double = 400.0
    private var dampingRatio: Double = 0.82
    private var damping: Double = 28.0

    private var startOffset: Double = 0.0
    private var startVelocity: Double = 0.0
    private var elapsedSec: Double = 0.0

    fun springTo(
        newTarget: Float,
        durationMs: Int = 320,
        bounce: Double = 0.18,
        velocityOverride: Float? = null,
    ) {
        val effectiveVel = velocityOverride ?: velocity
        if (isActive &&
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
            isActive = false
            return
        }

        val durSec = (durationMs / 1000.0).coerceAtLeast(0.02)
        val wn = 2.0 * PI / durSec
        stiffness = wn * wn
        dampingRatio = if (bounce >= 0.0) (1.0 - bounce).coerceIn(0.05, 1.0) else 1.0
        damping = 2.0 * dampingRatio * wn

        startOffset = (value - newTarget).toDouble()
        startVelocity = effectiveVel.toDouble()
        velocity = effectiveVel
        target = newTarget
        elapsedSec = 0.0
        isActive = true
    }

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        startOffset = 0.0
        startVelocity = 0.0
        elapsedSec = 0.0
        isActive = false
    }

    fun step(dtSeconds: Float): Boolean {
        if (!isActive) return false
        val dt = dtSeconds.coerceIn(0.0005f, 0.12f).toDouble()
        elapsedSec += dt
        val t = elapsedSec

        val k = stiffness
        val zeta = dampingRatio
        val wn = sqrt(k)

        val x0 = startOffset
        val v0 = startVelocity

        val disp: Double
        val vel: Double

        if (zeta < 0.9999) {
            // 欠阻尼 (Underdamped): e^(-zeta * wn * t) * (c1 * cos(wd * t) + c2 * sin(wd * t))
            val wd = wn * sqrt(1.0 - zeta * zeta)
            val a = zeta * wn
            val c1 = x0
            val c2 = (v0 + a * x0) / wd
            val env = exp(-a * t)
            val cosWt = cos(wd * t)
            val sinWt = sin(wd * t)
            disp = env * (c1 * cosWt + c2 * sinWt)
            vel = env * ((c2 * wd - c1 * a) * cosWt - (c1 * wd + c2 * a) * sinWt)
        } else if (zeta <= 1.0001) {
            // 临界阻尼 (Critically Damped): (c1 + c2 * t) * e^(-wn * t)
            val r = -wn
            val c1 = x0
            val c2 = v0 - r * x0
            val env = exp(r * t)
            disp = (c1 + c2 * t) * env
            vel = (c2 + r * (c1 + c2 * t)) * env
        } else {
            // 过阻尼 (Overdamped): c1 * e^(r1 * t) + c2 * e^(r2 * t)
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
        value = x.toFloat()
        velocity = vel.toFloat()

        if (abs(disp) < 0.0008 && abs(vel) < 0.008) {
            value = target
            velocity = 0f
            isActive = false
            return false
        }
        return true
    }
}

internal const val RUBBER_BAND_RESISTANCE_FACTOR = 1.35f

internal fun rubberBand2D(overshoot: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val resistance = (limit * RUBBER_BAND_RESISTANCE_FACTOR).coerceAtLeast(1f)
    return limit * tanh((overshoot / resistance).toDouble()).toFloat()
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
internal fun Modifier.ios27FloatingCapsuleOuterShadow(
    shape: Shape,
    isLight: Boolean,
    suspended: Boolean = false,
): Modifier {
    val latestSuspended by rememberUpdatedState(suspended)
    val shadowTint = remember(isLight) {
        if (isLight) Color(0xFF000814) else Color.Black
    }
    val shadowAlpha = if (isLight) 0.24f else 0.72f
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val bounds = when (outline) {
            is Outline.Rounded -> outline.roundRect.let {
                Rect(it.left, it.top, it.right, it.bottom)
            }
            else -> Rect(0f, 0f, size.width, size.height)
        }
        val cornerRadiusPx = when (outline) {
            is Outline.Rounded -> minOf(
                outline.roundRect.topLeftCornerRadius.x,
                size.minDimension * 0.5f,
            )
            else -> size.minDimension * 0.5f
        }
        val spreadPx = 15.dp.toPx()
        onDrawWithContent {
            if (!latestSuspended && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = bounds.left,
                    top = bounds.top,
                    width = bounds.width,
                    height = bounds.height,
                    spreadPx = spreadPx,
                    tint = shadowTint,
                    alpha = shadowAlpha,
                    cornerRadiusPx = cornerRadiusPx,
                )
            }
            drawContent()
        }
    }
}

@Composable
internal fun Modifier.ios27FloatingCapsuleMilkyRim(
    shape: Shape,
    isLight: Boolean,
): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val fillBrush = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF).copy(alpha = 0.24f),
                Color(0xFFECEFF6).copy(alpha = 0.46f),
                Color(0xFFE3E7F2).copy(alpha = 0.38f),
            ),
            startY = 0f,
            endY = size.height,
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF42485B).copy(alpha = 0.26f),
                Color(0xFF282C38).copy(alpha = 0.34f),
            ),
            startY = 0f,
            endY = size.height,
        )
    }
    val outerContourColor = if (isLight) {
        Color(0xFF141D2E).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val rimBrush = if (isLight) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color(0xFFD2DBE9).copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.76f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.28f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    }
    val outerStroke = Stroke(width = 0.65.dp.toPx().coerceAtLeast(1f))
    val rimStroke = Stroke(width = 1.15.dp.toPx().coerceAtLeast(1.2f))
    onDrawWithContent {
        drawOutline(outline = outline, brush = fillBrush)
        drawOutline(outline = outline, color = outerContourColor, style = outerStroke)
        drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
        drawContent()
    }
}

/**
 * Calibrated diagonal grazing specular rim matching live Vitro `.glassEffect` when optical
 * refraction is temporarily suspended (`suspendVitroBlur = true`) during Hero flights.
 * Unlike [ios27FloatingCapsuleMilkyRim] (for non-refraction fallback modes), this adds NO extra
 * opaque fill wash and attenuates specular intensity by `(1 - tintAlpha)` so landing into live
 * Vitro produces zero brightness or rim pop.
 */
internal fun buildIos27SuspendedOpticalRimBrush(
    size: Size,
    isDark: Boolean,
    tintAlpha: Float,
): Brush {
    val attenuation = (1f - tintAlpha.coerceIn(0f, 0.85f)).coerceIn(0.22f, 1f)
    return if (isDark) {
        val tlAlpha = (0.24f * attenuation).coerceIn(0.05f, 0.28f)
        val midAlpha = (0.095f * attenuation).coerceIn(0.02f, 0.11f)
        val brAlpha = (0.19f * attenuation).coerceIn(0.04f, 0.22f)
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = tlAlpha),
                0.50f to Color.White.copy(alpha = midAlpha),
                1.0f to Color.White.copy(alpha = brAlpha),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    } else {
        val tlAlpha = (0.72f * attenuation + 0.18f).coerceIn(0.32f, 0.82f)
        val midAlpha = (0.14f * attenuation + 0.04f).coerceIn(0.06f, 0.18f)
        val brAlpha = (0.52f * attenuation + 0.12f).coerceIn(0.24f, 0.64f)
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = tlAlpha),
                0.50f to Color.White.copy(alpha = midAlpha),
                1.0f to Color.White.copy(alpha = brAlpha),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
    }
}

/**
 * Canonical tactile press tiers for [Modifier.glassPressable].
 */
enum class GlassPressTier {
    /** 44dp glass orb: 0.90 press (70ms) + Receive spring rebound (zeta=0.42, k=460, v0=1.35). */
    Orb,
    /** 40dp item inside FusedGlassCapsule or pill tab: 0.94 press + crisp spring rebound. */
    CapsuleItem,
    /** List / TOC / switch label row: 0.985 press + soft pressHalo (40ms in / 220ms out). */
    Row,
    /** Slider -/+ stepper bead: 0.88 press (60ms) -> overshoot ~1.04 -> 1.0 (zeta=0.45, k=520, v0=1.6). */
    Stepper,
}

/**
 * Unified zero-delay tactile press modifier for Liquid Glass controls and scroll-hosted items.
 *
 * Unlike `Modifier.clickable(indication = null)` inside `LazyColumn`/`verticalScroll`, this uses
 * `pointerInput(awaitEachGesture)` to bypass Compose's ~100ms scroll tap-indication delay:
 * - Press animation begins on Frame 0 of pointer down (zero delay) while yielding cleanly to parent
 *   scrolling as soon as pointer movement exceeds `touchSlop` or a parent consumes the event.
 * - Quick taps enforce a ~90ms minimum visual press hold so fast taps always animate clearly.
 * - Reads animation values strictly in `graphicsLayer` and `drawWithCache` (zero per-frame
 *   recomposition and zero per-frame `Path` allocations).
 * - Optionally supports accelerating long-press repeat (e.g. slider `-`/`+` steppers: 400ms delay,
 *   90ms -> 45ms repeat interval).
 */
@Composable
fun Modifier.glassPressable(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(12.dp),
    tier: GlassPressTier = GlassPressTier.Row,
    enabled: Boolean = true,
    haptic: HapticFeedbackType? = HapticFeedbackType.TextHandleMove,
    isDarkSurface: Boolean? = null,
    haloColor: Color = Color.Unspecified,
    haloInset: Dp = 0.dp,
    contentDescription: String? = null,
    onLongPressStart: (() -> Unit)? = null,
    onLongPressRepeat: (() -> Unit)? = null,
    longPressDelayMs: Long = 400L,
    repeatInitialIntervalMs: Long = 90L,
    repeatMinIntervalMs: Long = 45L,
    scaleOnPress: Boolean = true,
    onPressStateChanged: ((Boolean) -> Unit)? = null,
): Modifier {
    val powerSave = LocalPowerSaveMode.current
    val haptics = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()
    val envDark = LocalGlassDarkTheme.current ?: false
    val resolvedDark = isDarkSurface ?: envDark
    val resolvedHaloColor = if (haloColor.isSpecified) {
        haloColor
    } else if (resolvedDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }

    val latestOnClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestHaptic by rememberUpdatedState(haptic)
    val latestHaloColor by rememberUpdatedState(resolvedHaloColor)
    val latestOnLongPressStart by rememberUpdatedState(onLongPressStart)
    val latestOnLongPressRepeat by rememberUpdatedState(onLongPressRepeat)
    val latestOnPressChanged by rememberUpdatedState(onPressStateChanged)

    val scaleAnim = remember { Animatable(1f) }
    val haloAnim = remember { Animatable(0f) }

    val pressedScale = if (!scaleOnPress) {
        1f
    } else {
        when (tier) {
            GlassPressTier.Orb -> 0.90f
            GlassPressTier.CapsuleItem -> 0.94f
            GlassPressTier.Row -> 0.985f
            GlassPressTier.Stepper -> 0.88f
        }
    }
    val pressDownMs = when (tier) {
        GlassPressTier.Orb -> 70
        GlassPressTier.CapsuleItem -> 60
        GlassPressTier.Row -> 55
        GlassPressTier.Stepper -> 60
    }
    val haloInMs = 40
    val haloOutMs = when (tier) {
        GlassPressTier.Row -> 220
        GlassPressTier.Orb, GlassPressTier.Stepper -> 180
        GlassPressTier.CapsuleItem -> 160
    }
    val releaseDamping = when (tier) {
        GlassPressTier.Orb -> 0.42f
        GlassPressTier.CapsuleItem -> 0.56f
        GlassPressTier.Row -> 0.72f
        GlassPressTier.Stepper -> 0.45f
    }
    val releaseStiffness = when (tier) {
        GlassPressTier.Orb -> 460f
        GlassPressTier.CapsuleItem -> 500f
        GlassPressTier.Row -> 520f
        GlassPressTier.Stepper -> 520f
    }
    val releaseVelocity = when (tier) {
        GlassPressTier.Orb -> 1.35f
        GlassPressTier.CapsuleItem -> 0.65f
        GlassPressTier.Row -> 0f
        GlassPressTier.Stepper -> 1.60f
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            latestOnPressChanged?.invoke(false)
            scaleAnim.snapTo(1f)
            haloAnim.snapTo(0f)
        }
    }

    val semanticsModifier = Modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        if (contentDescription != null) {
            this.contentDescription = contentDescription
        }
        onClick(label = contentDescription) {
            if (!latestEnabled) return@onClick false
            latestHaptic?.let { haptics.performHapticFeedback(it) }
            latestOnClick()
            true
        }
    }

    val gestureModifier = Modifier.pointerInput(
        enabled,
        tier,
        touchSlop,
        longPressDelayMs,
        repeatInitialIntervalMs,
        repeatMinIntervalMs,
        powerSave,
    ) {
        if (!enabled) return@pointerInput
        var pressJob: Job? = null
        var releaseJob: Job? = null
        var repeatJob: Job? = null
        val cancelSlop = maxOf(touchSlop * 1.15f, 12.dp.toPx())
        val minVisualHoldMs = 90L

        fun startPressVisual() {
            releaseJob?.cancel()
            pressJob?.cancel()
            latestOnPressChanged?.invoke(true)
            pressJob = scope.launch {
                if (powerSave) {
                    scaleAnim.snapTo(pressedScale)
                    haloAnim.snapTo(1f)
                } else {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = pressedScale,
                            animationSpec = tween(durationMillis = pressDownMs),
                        )
                    }
                    launch {
                        haloAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = haloInMs),
                        )
                    }
                }
            }
        }

        fun startReleaseVisual(holdRemainingMs: Long, animateOvershoot: Boolean) {
            releaseJob?.cancel()
            releaseJob = scope.launch {
                if (holdRemainingMs > 0L && !powerSave) {
                    delay(holdRemainingMs)
                }
                pressJob?.cancel()
                latestOnPressChanged?.invoke(false)
                if (powerSave) {
                    scaleAnim.snapTo(1f)
                    haloAnim.snapTo(0f)
                } else {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = if (animateOvershoot) releaseDamping else 0.78f,
                                stiffness = releaseStiffness,
                                visibilityThreshold = 0.001f,
                            ),
                            initialVelocity = if (animateOvershoot) releaseVelocity else 0f,
                        )
                    }
                    launch {
                        haloAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = haloOutMs),
                        )
                    }
                }
            }
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (!latestEnabled) return@awaitEachGesture
            val downTimeMs = SystemClock.uptimeMillis()
            val startPos = down.position
            var pointerId = down.id
            var committed = false
            var cancelled = false
            var didLongPressRepeat = false

            startPressVisual()

            repeatJob?.cancel()
            if (latestOnLongPressStart != null || latestOnLongPressRepeat != null) {
                repeatJob = scope.launch {
                    delay(longPressDelayMs.coerceAtLeast(120L))
                    if (!isActive || !latestEnabled) return@launch
                    didLongPressRepeat = true
                    latestOnLongPressStart?.invoke()
                    val repeatFn = latestOnLongPressRepeat
                    if (repeatFn != null) {
                        var stepIdx = 0
                        val startInterval = repeatInitialIntervalMs.coerceAtLeast(30L)
                        val minInterval = repeatMinIntervalMs.coerceIn(25L, startInterval)
                        while (isActive && latestEnabled) {
                            repeatFn()
                            val frac = (stepIdx / 8f).coerceIn(0f, 1f)
                            val waitMs = (startInterval - (startInterval - minInterval) * frac)
                                .toLong()
                                .coerceAtLeast(minInterval)
                            stepIdx++
                            delay(waitMs)
                        }
                    }
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        if (change != null && !change.isConsumed) {
                            val upDist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                            val validRelease = upDist <= cancelSlop &&
                                !change.isOutOfBounds(size, extendedTouchPadding)
                            if (validRelease) {
                                committed = true
                                change.consume()
                            } else {
                                cancelled = true
                            }
                        } else {
                            cancelled = true
                        }
                        break
                    }
                    pointerId = change.id
                    if (change.isConsumed) {
                        cancelled = true
                        break
                    }
                    val dist = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                    if (dist > cancelSlop || change.isOutOfBounds(size, extendedTouchPadding)) {
                        cancelled = true
                        break
                    }
                    val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                    val finalChange = finalEvent.changes.firstOrNull { it.id == pointerId }
                        ?: finalEvent.changes.firstOrNull()
                    if (finalChange == null || !finalChange.pressed) {
                        if (finalChange != null && !finalChange.isConsumed) {
                            val upDist = hypot(finalChange.position.x - startPos.x, finalChange.position.y - startPos.y)
                            if (upDist <= cancelSlop &&
                                !finalChange.isOutOfBounds(size, extendedTouchPadding)
                            ) {
                                committed = true
                            } else {
                                cancelled = true
                            }
                        } else {
                            cancelled = true
                        }
                        break
                    }
                    if (finalChange.isConsumed) {
                        cancelled = true
                        break
                    }
                }
            } finally {
                repeatJob?.cancel()
                repeatJob = null
                val elapsed = SystemClock.uptimeMillis() - downTimeMs
                val holdRemaining = if (committed && !cancelled) {
                    (minVisualHoldMs - elapsed).coerceAtLeast(0L)
                } else {
                    0L
                }
                startReleaseVisual(
                    holdRemainingMs = holdRemaining,
                    animateOvershoot = committed && !cancelled,
                )
            }

            if (committed && !cancelled && !didLongPressRepeat && latestEnabled) {
                latestHaptic?.let { haptics.performHapticFeedback(it) }
                latestOnClick()
            }
        }
    }

    return this
        .then(semanticsModifier)
        .then(gestureModifier)
        .graphicsLayer {
            val s = scaleAnim.value
            scaleX = s
            scaleY = s
        }
        .drawWithCache {
            val insetPx = haloInset.toPx().coerceIn(0f, size.minDimension * 0.45f)
            val outlineSize = Size(
                width = (size.width - insetPx * 2f).coerceAtLeast(1f),
                height = (size.height - insetPx * 2f).coerceAtLeast(1f),
            )
            val cachedOutline = shape.createOutline(outlineSize, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                val h = haloAnim.value.coerceIn(0f, 1f)
                if (h > 0.004f) {
                    val c = latestHaloColor
                    val drawColor = c.copy(alpha = c.alpha * h)
                    if (insetPx > 0.5f) {
                        translate(left = insetPx, top = insetPx) {
                            drawOutline(outline = cachedOutline, color = drawColor)
                        }
                    } else {
                        drawOutline(outline = cachedOutline, color = drawColor)
                    }
                }
            }
        }
}

/**
 * Optically centered single-line text style for compact pill/capsule buttons & sheet header titles
 * (e.g. 保存 / 创建 / 合并 / 取消).
 * Overrides Material 3's inherited `bodyLarge` `lineHeight = 24.sp` + `Proportional` alignment +
 * Android CJK `includeFontPadding = true`, which otherwise shifts CJK glyphs visibly off vertical center.
 */
fun opticalCenteredButtonTextStyle(
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
): androidx.compose.ui.text.TextStyle = androidx.compose.ui.text.TextStyle(
    fontSize = fontSize,
    lineHeight = fontSize,
    fontWeight = fontWeight,
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
    ),
)
