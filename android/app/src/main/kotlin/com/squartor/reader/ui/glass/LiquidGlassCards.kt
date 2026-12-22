package com.squartor.reader.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.theme.SquartorSurfaces
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.tanh
import android.os.Build
import android.os.SystemClock
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlinx.coroutines.delay
import com.squartor.reader.PrebakedOuterShadow
import androidx.compose.runtime.mutableLongStateOf
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Glasmio iOS 26/27 hyperbolic endpoint stretch fraction in `(-1, 1)` when dragging past `[0, 1]`.
 */
internal fun glasmioSliderEndpointStretchAmount(excessPx: Float, extentPx: Float): Float {
    if (!excessPx.isFinite() || !extentPx.isFinite() || extentPx <= 0f || abs(excessPx) <= 0.5f) return 0f
    val band = (1f - 1f / (abs(excessPx) * 0.55f / extentPx + 1f)) * extentPx * sign(excessPx)
    return (band / extentPx).coerceIn(-1f, 1f)
}

/**
 * Glasmio `EndpointStretch.trackEdgeOffset`: shifts the stretched track end outward along the pull.
 */
internal fun glasmioSliderTrackEdgeOffset(amount: Float, trailing: Boolean, extentPx: Float): Float {
    if (!amount.isFinite() || !extentPx.isFinite() || amount == 0f || extentPx <= 0f) return 0f
    val trackShift = amount * extentPx * 0.77f
    return trackShift + (if (trailing) 0.365f else -0.365f) * abs(amount) * extentPx
}

/**
 * Glasmio `EndpointStretch.trackHeight`: subtly thins the stretched track under tension.
 */
internal fun glasmioSliderTrackHeight(baseHeightPx: Float, amount: Float, density: Float): Float {
    if (!baseHeightPx.isFinite() || baseHeightPx <= 0f) return 0f
    val mag = abs(amount).coerceIn(0f, 1f)
    val minimum = minOf(0.92f * baseHeightPx, baseHeightPx - 2f * density).coerceAtLeast(baseHeightPx * 0.62f)
    return baseHeightPx + (minimum - baseHeightPx) * mag
}

/**
 * Glasmio `sliderReleasePosition`: applies gentle momentum projection on discrete stepped release.
 */
internal fun glasmioSliderReleasePosition(
    positionPx: Float,
    velocityPxPerSec: Float,
    projectionThresholdPx: Float,
): Float {
    if (!positionPx.isFinite() || !velocityPxPerSec.isFinite()) return positionPx
    val projection = velocityPxPerSec * 0.099f
    return if (abs(projection) >= projectionThresholdPx) positionPx + projection else positionPx
}

/**
 * iOS 26/27 精密液态玻璃滑块（44dp 触控热区，由 Kyant0/AndroidLiquidGlass Backdrop 驱动）：
 * - 6dp 纤细半透明轨道，无 M3 断轨间隙与老式圆球，支持 Glasmio 端点双曲橡皮筋拉伸；
 * - 38x24dp 精致横向胶囊玻璃滑块，按下/拖拽时舒展为 56x34dp 清澈零色散光学折射水滴透镜，
 *   通过 `rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)` 同步折射底层书页文字、
 *   面板背景与下方彩色导轨，具备内阴影与菲涅尔镜面高光；
 * - 点水滴零瞬移保留抓握偏移（`grabOffset`）、横移锁定防抢滚动、离散步进支持松手惯性投影与震动。
 */
@Composable
fun Ios27PrecisionSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = Color.Unspecified,
    step: Float = 0f,
    hapticOnStep: Boolean = false,
    continuousWhileDragging: Boolean = false,
    onDragStart: (() -> Unit)? = null,
    isDarkOverride: Boolean? = null,
    pulseToken: Int = 0,
    endpointBounceToken: Int = 0,
    endpointBounceDirection: Int = 0,
    compactTrackPadding: Boolean = false,
    backdropOverride: GlassLayerBackdrop? = null,
    surfaceBackdropColor: Color = Color.Unspecified,
    sliderHeight: Dp = 52.dp,
    belowTrackTickCount: Int = 0,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val parentKyantBackdrop = backdropOverride ?: LocalKyantBackdrop.current
    val latestParentKyantBackdrop by rememberUpdatedState(parentKyantBackdrop)
    val isLight = isDarkOverride?.let { !it } ?: palette.isLight
    val isRobolectric = remember { isRobolectricRuntime() }
    val useKyantGlass = !isRobolectric
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentContinuousWhileDragging by rememberUpdatedState(continuousWhileDragging)
    val currentRange by rememberUpdatedState(valueRange)
    val currentStep by rememberUpdatedState(step)
    val currentHapticOnStep by rememberUpdatedState(hapticOnStep)
    val currentEndpointDir by rememberUpdatedState(endpointBounceDirection)

    var sliderWidthPx by remember { mutableFloatStateOf(0f) }
    var isActive by remember { mutableStateOf(false) }
    var tapHoldActive by remember { mutableStateOf(false) }
    var tapHoldJob by remember { mutableStateOf<Job?>(null) }
    var liveDragFraction by remember { mutableStateOf<Float?>(null) }
    var rawDragStretch by remember { mutableFloatStateOf(0f) }
    var endpointStretchAmount by remember { mutableFloatStateOf(0f) }

    val pulseAnim = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(pulseToken) {
        if (pulseToken > 0) {
            pulseAnim.animateTo(0.54f, animationSpec = tween(durationMillis = 75))
            pulseAnim.animateTo(0f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 360f))
        }
    }

    // Glasmio EndpointStretch elastic snapback on release
    androidx.compose.runtime.LaunchedEffect(isActive) {
        if (!isActive && abs(endpointStretchAmount) > 1e-4f) {
            animate(
                initialValue = endpointStretchAmount,
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 157.91367f),
            ) { next, _ ->
                if (!isActive) endpointStretchAmount = next
            }
            if (!isActive && abs(endpointStretchAmount) <= 1e-4f) {
                endpointStretchAmount = 0f
            }
        }
    }

    // 4.dp endpoint rubber-band squeeze against track boundary (sign = -1 min, +1 max)
    val endpointSqueezeAnim = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(endpointBounceToken) {
        if (endpointBounceToken > 0 && currentEndpointDir != 0) {
            val dir = if (currentEndpointDir < 0) -1f else 1f
            endpointSqueezeAnim.animateTo(
                targetValue = dir,
                animationSpec = tween(durationMillis = 68),
            )
            endpointSqueezeAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.46f, stiffness = 480f),
            )
        }
    }
    val endpointMaxShiftPx = with(density) { 4.dp.toPx() }

    val isSliderLifted = isActive || tapHoldActive
    val dragLiftState = animateFloatAsState(
        targetValue = if (isSliderLifted) 1f else 0f,
        animationSpec = if (isSliderLifted) {
            spring(dampingRatio = 0.625f, stiffness = 541.5f)
        } else {
            spring(dampingRatio = 0.70f, stiffness = 157.9f)
        },
        label = "ios27SliderLift",
    )
    val dragStretchState = animateFloatAsState(
        targetValue = if (isActive) rawDragStretch else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "ios27SliderStretch",
    )

    var lastHapticMs by remember { mutableLongStateOf(0L) }
    val span = (valueRange.endInclusive - valueRange.start).takeIf { abs(it) > 1e-6f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val visualFractionState = animateFloatAsState(
        targetValue = liveDragFraction ?: fraction,
        animationSpec = if (liveDragFraction != null) {
            spring(dampingRatio = 0.92f, stiffness = 1400f)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 480f)
        },
        label = "ios27SliderFraction",
    )
    val totalDiscreteSteps = if (step > 1e-5f) (span / step).roundToInt().coerceAtLeast(1) else 0
    val resolvedAccentColor = if (accentColor.isSpecified) {
        accentColor
    } else {
        resolveAppleSolidAccentFill(palette, !isLight)
    }
    val inactiveTrackColor = if (isLight) {
        Color(0xFF1C1C1E).copy(alpha = 0.13f)
    } else {
        Color.White.copy(alpha = 0.22f)
    }

    // Authentic iOS 26 / Vitro Liquid Glass pill slider:
    // - Resting: pure opaque crisp white 38×24dp capsule with soft diffuse shadow & zero outline border.
    // - Dragged: crystal-clear 56×34dp zero-blur neutral optical droplet lens (zero rainbow chromatic stain).
    val restThumbW = 38.dp
    val restThumbH = 24.dp
    val activeThumbW = 56.dp
    val activeThumbH = 34.dp
    val restThumbWPx = with(density) { restThumbW.toPx() }
    val activeThumbWPx = with(density) { activeThumbW.toPx() }
    val stretchExtentPx = with(density) { (if (compactTrackPadding) 14.dp else 22.dp).toPx() }
    val thumbPadPx = with(density) {
        (if (compactTrackPadding) restThumbW * 0.5f else activeThumbW * 0.5f + 2.dp).toPx()
    }
    val fallbackBackdropSurface = if (surfaceBackdropColor != Color.Unspecified) {
        surfaceBackdropColor
    } else if (isLight) {
        SquartorSurfaces.TonalCardLight
    } else {
        SquartorSurfaces.TonalCardDark
    }
    val latestFallbackBackdropSurface by rememberUpdatedState(fallbackBackdropSurface)
    val trackBackdrop = rememberLayerBackdrop {
        // When hosted inside a subpage or sheet where parentKyantBackdrop is null, paint the
        // opaque card surface inside the offscreen backdrop layer only so lens refraction never
        // samples transparent (0,0,0,0) pixels into muddy gray halos around the track.
        if (latestParentKyantBackdrop == null) {
            drawRect(latestFallbackBackdropSurface)
        }
        drawContent()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 140.dp)
            .height(sliderHeight)
            .onSizeChanged { sliderWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(valueRange, step, compactTrackPadding) {
                fun rawUnclampedFractionForX(x: Float): Float {
                    val trackStart = thumbPadPx
                    val trackEnd = (size.width.toFloat() - thumbPadPx).coerceAtLeast(trackStart + 1f)
                    val trackLen = (trackEnd - trackStart).coerceAtLeast(1f)
                    return (x - trackStart) / trackLen
                }

                fun rawFractionForX(x: Float): Float = rawUnclampedFractionForX(x).coerceIn(0f, 1f)

                fun rawValueForFraction(f: Float): Float {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    return (r.start + f * s).coerceIn(r.start, r.endInclusive)
                }

                fun stepIndexForValue(v: Float): Int {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    val st = currentStep
                    if (st <= 1e-5f) return -1
                    val totalSteps = (s / st).roundToInt().coerceAtLeast(1)
                    return ((v - r.start) / st).roundToInt().coerceIn(0, totalSteps)
                }

                fun valueForFraction(f: Float): Float {
                    val r = currentRange
                    val s = (r.endInclusive - r.start).takeIf { abs(it) > 1e-6f } ?: 1f
                    val raw = r.start + f * s
                    val st = currentStep
                    return if (st > 1e-5f) {
                        val totalSteps = (s / st).roundToInt().coerceAtLeast(1)
                        val idx = ((raw - r.start) / st).roundToInt().coerceIn(0, totalSteps)
                        (r.start + idx * st).coerceIn(r.start, r.endInclusive)
                    } else {
                        raw.coerceIn(r.start, r.endInclusive)
                    }
                }

                fun triggerDebouncedHaptic() {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastHapticMs >= 55L) {
                        lastHapticMs = now
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }

                fun emitValue(next: Float, last: Float, triggerHaptic: Boolean = true): Float {
                    if (abs(next - last) > 1e-5f) {
                        if (triggerHaptic && currentHapticOnStep) {
                            triggerDebouncedHaptic()
                        }
                        currentOnValueChange(next)
                        return next
                    }
                    return last
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    val downUptimeMs = down.uptimeMillis
                    var upUptimeMs = downUptimeMs
                    var lastPointerX = startX
                    var pointerId = down.id
                    var dragging = false
                    var aborted = false
                    var lastEmitted = currentValue
                    var lastHapticStepIdx = stepIndexForValue(currentValue)
                    val trackStart = thumbPadPx
                    val trackEnd = (size.width.toFloat() - thumbPadPx).coerceAtLeast(trackStart + 1f)
                    val trackLen = (trackEnd - trackStart).coerceAtLeast(1f)
                    val curLeftStretch = glasmioSliderTrackEdgeOffset(endpointStretchAmount, trailing = false, extentPx = stretchExtentPx)
                    val curRightStretch = glasmioSliderTrackEdgeOffset(endpointStretchAmount, trailing = true, extentPx = stretchExtentPx)
                    val drawnThumbStart = trackStart + curLeftStretch
                    val drawnThumbLen = ((trackEnd + curRightStretch) - drawnThumbStart).coerceAtLeast(1f)
                    val currentThumbCenter = drawnThumbStart + drawnThumbLen * visualFractionState.value.coerceIn(0f, 1f) +
                        endpointSqueezeAnim.value * endpointMaxShiftPx
                    val grabHitRadius = maxOf(restThumbWPx * 0.75f, 24.dp.toPx())
                    val grabbedThumb = abs(startX - currentThumbCenter) <= grabHitRadius
                    val grabOffset = if (grabbedThumb) startX - currentThumbCenter else 0f
                    val horizontalSlop = if (grabbedThumb) {
                        minOf(viewConfiguration.touchSlop, 1.dp.toPx())
                    } else {
                        viewConfiguration.touchSlop * 0.45f
                    }
                    val velocityTracker = VelocityTracker().apply {
                        addPosition(down.uptimeMillis, Offset(startX, 0f))
                    }
                    var lastUnclamped = rawUnclampedFractionForX(startX - grabOffset)
                    var hitEndpointEdge = when {
                        lastUnclamped <= 0f -> -1
                        lastUnclamped >= 1f -> 1
                        else -> 0
                    }

                    tapHoldJob?.cancel()
                    tapHoldJob = null
                    tapHoldActive = false
                    isActive = true

                    var completedNormally = false
                    try {
                        while (true) {
                            val pass = if (dragging) PointerEventPass.Initial else PointerEventPass.Main
                            val event = awaitPointerEvent(pass)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change != null) {
                                upUptimeMs = change.uptimeMillis
                            }
                            if (change == null || !change.pressed) {
                                aborted = change == null || (!dragging && change.isConsumed)
                                if (change != null && !aborted) {
                                    if (!dragging) {
                                        if (!grabbedThumb) {
                                            lastEmitted = emitValue(
                                                valueForFraction(rawFractionForX(change.position.x)),
                                                lastEmitted,
                                            )
                                        }
                                    } else if (currentStep > 1e-5f && !currentContinuousWhileDragging && lastUnclamped in 0f..1f) {
                                        velocityTracker.addPosition(change.uptimeMillis, Offset(change.position.x, 0f))
                                        val projectedX = glasmioSliderReleasePosition(
                                            positionPx = change.position.x - grabOffset,
                                            velocityPxPerSec = velocityTracker.calculateVelocity().x,
                                            projectionThresholdPx = 10.dp.toPx(),
                                        )
                                        lastEmitted = emitValue(
                                            valueForFraction(rawFractionForX(projectedX)),
                                            lastEmitted,
                                        )
                                    }
                                }
                                break
                            }
                            if (!dragging && change.isConsumed) {
                                aborted = true
                                break
                            }
                            pointerId = change.id
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging) {
                                if (abs(dy) > viewConfiguration.touchSlop * 0.65f && abs(dy) > abs(dx) * 0.85f) {
                                    aborted = true
                                    break
                                } else if (abs(dx) >= horizontalSlop && abs(dx) >= abs(dy) * 0.85f) {
                                    dragging = true
                                    currentOnDragStart?.invoke()
                                }
                            }
                            if (dragging) {
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, Offset(change.position.x, 0f))
                                val stepDx = abs(change.position.x - lastPointerX)
                                lastPointerX = change.position.x
                                rawDragStretch = (stepDx / 24.dp.toPx()).coerceIn(0f, 0.065f)
                                val unclamped = rawUnclampedFractionForX(change.position.x - grabOffset)
                                lastUnclamped = unclamped
                                val rawF = unclamped.coerceIn(0f, 1f)
                                val excessPx = (unclamped - rawF) * trackLen
                                endpointStretchAmount = glasmioSliderEndpointStretchAmount(excessPx, stretchExtentPx)
                                val edge = when {
                                    rawF <= 0f -> -1
                                    rawF >= 1f -> 1
                                    else -> 0
                                }
                                if (edge != 0 && edge != hitEndpointEdge) {
                                    hitEndpointEdge = edge
                                    triggerDebouncedHaptic()
                                } else if (rawF in 0.02f..0.98f) {
                                    hitEndpointEdge = 0
                                }
                                liveDragFraction = rawF
                                if (currentContinuousWhileDragging) {
                                    val rawVal = rawValueForFraction(rawF)
                                    val stepIdx = stepIndexForValue(rawVal)
                                    val steppedCrossed = stepIdx >= 0 && stepIdx != lastHapticStepIdx
                                    if (steppedCrossed) {
                                        lastHapticStepIdx = stepIdx
                                    }
                                    lastEmitted = emitValue(rawVal, lastEmitted, triggerHaptic = steppedCrossed)
                                } else {
                                    lastEmitted = emitValue(valueForFraction(rawF), lastEmitted)
                                }
                            }
                        }
                        completedNormally = true
                    } finally {
                        if (completedNormally && !aborted && !dragging) {
                            val heldMs = (upUptimeMs - downUptimeMs).coerceAtLeast(0L)
                            if (heldMs < 150L) {
                                val holdMs = (150L - heldMs).coerceIn(50L, 150L)
                                tapHoldActive = true
                                tapHoldJob?.cancel()
                                tapHoldJob = scope.launch {
                                    delay(holdMs)
                                    tapHoldActive = false
                                    tapHoldJob = null
                                }
                            }
                        }
                        isActive = false
                        liveDragFraction = null
                        rawDragStretch = 0f
                        if (dragging || (completedNormally && !aborted)) {
                            currentOnFinished?.invoke()
                        }
                    }
                }
            },
    ) {
        val isSliderLensActive by remember {
            androidx.compose.runtime.derivedStateOf {
                isActive || tapHoldActive || liveDragFraction != null ||
                    dragLiftState.value > 0.008f || pulseAnim.value > 0.008f ||
                    abs(endpointStretchAmount) > 0.002f
            }
        }
        val activeKyantGlass = useKyantGlass && isSliderLensActive

        // Layer 0: 轨道层（仅交互/弹性期挂入 trackBackdrop 供上层 Kyant 水滴实时采样折射，静止态零离屏 FBO）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (activeKyantGlass) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .drawBehind {
                    val rawLift = maxOf(dragLiftState.value, pulseAnim.value)
                    val lift = rawLift.coerceIn(0f, 1f)
                    val stretchAmt = endpointStretchAmount
                    val leftStretch = glasmioSliderTrackEdgeOffset(stretchAmt, trailing = false, extentPx = stretchExtentPx)
                    val rightStretch = glasmioSliderTrackEdgeOffset(stretchAmt, trailing = true, extentPx = stretchExtentPx)
                    val trackH = glasmioSliderTrackHeight(6.dp.toPx(), stretchAmt, density.density)
                    val trackStart = thumbPadPx
                    val trackEnd = (size.width - thumbPadPx).coerceAtLeast(trackStart + 1f)
                    val visualTrackStart = if (compactTrackPadding) 0f else trackStart
                    val visualTrackEnd = if (compactTrackPadding) size.width else trackEnd
                    val stretchedVisualStart = visualTrackStart + leftStretch
                    val stretchedVisualEnd = visualTrackEnd + rightStretch
                    val stretchedVisualLen = (stretchedVisualEnd - stretchedVisualStart).coerceAtLeast(1f)
                    val stretchedThumbStart = trackStart + leftStretch
                    val stretchedThumbEnd = trackEnd + rightStretch
                    val stretchedThumbLen = (stretchedThumbEnd - stretchedThumbStart).coerceAtLeast(1f)
                    val centerY = size.height * 0.5f
                    val trackTop = centerY - trackH * 0.5f
                    val trackCorner = CornerRadius(trackH * 0.5f, trackH * 0.5f)

                    drawRoundRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(stretchedVisualStart, trackTop),
                        size = Size(stretchedVisualLen, trackH),
                        cornerRadius = trackCorner,
                    )

                    if (totalDiscreteSteps in 2..12) {
                        val dotRadius = 1.35.dp.toPx()
                        val dotColor = if (isLight) {
                            Color(0xFF1C1C1E).copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = 0.26f)
                        }
                        for (idx in 0..totalDiscreteSteps) {
                            val tickX = stretchedThumbStart + stretchedThumbLen * (idx.toFloat() / totalDiscreteSteps)
                            drawCircle(
                                color = dotColor,
                                radius = dotRadius,
                                center = Offset(tickX, centerY),
                            )
                        }
                    }

                    if (belowTrackTickCount >= 2) {
                        val subDotRadius = 1.45.dp.toPx()
                        val subDotY = centerY + 11.dp.toPx()
                        val subDotColor = if (isLight) {
                            Color(0xFF1C1C1E).copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = 0.26f)
                        }
                        val intervals = (belowTrackTickCount - 1).coerceAtLeast(1)
                        for (idx in 0 until belowTrackTickCount) {
                            val tickX = stretchedThumbStart + stretchedThumbLen * (idx.toFloat() / intervals)
                            drawCircle(
                                color = subDotColor,
                                radius = subDotRadius,
                                center = Offset(tickX, subDotY),
                            )
                        }
                    }

                    val visualFraction = visualFractionState.value.coerceIn(0f, 1f)
                    val squeezeVal = endpointSqueezeAnim.value
                    val squeezeMag = abs(squeezeVal).coerceIn(0f, 1.25f)
                    val stretchMag = abs(stretchAmt).coerceIn(0f, 1f)
                    val thumbCenterX = stretchedThumbStart + stretchedThumbLen * visualFraction + squeezeVal * endpointMaxShiftPx
                    val activeEndX = if (compactTrackPadding) {
                        (stretchedVisualStart + stretchedVisualLen * visualFraction + squeezeVal * endpointMaxShiftPx)
                            .coerceIn(stretchedVisualStart, stretchedVisualEnd)
                    } else {
                        thumbCenterX.coerceIn(stretchedVisualStart, stretchedVisualEnd)
                    }
                    val activeWidth = (activeEndX - stretchedVisualStart).coerceAtLeast(0f)
                    if (activeWidth > 0.5f) {
                        drawRoundRect(
                            color = resolvedAccentColor,
                            topLeft = Offset(stretchedVisualStart, trackTop),
                            size = Size(activeWidth, trackH),
                            cornerRadius = trackCorner,
                        )
                    }

                    if (!activeKyantGlass) {
                        val restScaleX = restThumbW.toPx() / activeThumbW.toPx()
                        val restScaleY = restThumbH.toPx() / activeThumbH.toPx()
                        val thumbW = activeThumbW.toPx() * (lerpFloat(restScaleX, 1f, rawLift) + dragStretchState.value) *
                            (1f - 0.14f * squeezeMag) * (1f + 0.09f * stretchMag)
                        val thumbH = activeThumbH.toPx() * (lerpFloat(restScaleY, 1f, rawLift) - dragStretchState.value * 0.5f) *
                            (1f + 0.08f * squeezeMag) * (1f - 0.09f * stretchMag)
                        val thumbLeft = thumbCenterX - thumbW * 0.5f
                        val thumbTop = centerY - thumbH * 0.5f
                        val thumbCorner = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)

                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = thumbLeft,
                            top = thumbTop + (1.4f + 1.2f * lift).dp.toPx(),
                            width = thumbW,
                            height = thumbH,
                            spreadPx = (6.5f + 3.dp.value * lift).dp.toPx(),
                            tint = Color(0xFF0A0D16),
                            alpha = (if (isLight) 0.14f else 0.34f) + 0.04f * lift,
                            cornerRadiusPx = thumbH * 0.5f,
                        )
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(thumbLeft, thumbTop),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                    }
                },
        )

        // Layer 1: Kyant0/AndroidLiquidGlass 真实液泡水滴（仅按下/拖拽/弹性期激活，静止态零离屏 FBO）
        if (activeKyantGlass && sliderWidthPx > 1f) {
            val thumbBackdrop = if (parentKyantBackdrop != null) {
                rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)
            } else {
                trackBackdrop
            }
            val capsuleShape = CircleShape
            val trackStart = thumbPadPx
            val trackEnd = (sliderWidthPx - thumbPadPx).coerceAtLeast(trackStart + 1f)

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val stretchAmt = endpointStretchAmount
                        val leftStretch = glasmioSliderTrackEdgeOffset(stretchAmt, trailing = false, extentPx = stretchExtentPx)
                        val rightStretch = glasmioSliderTrackEdgeOffset(stretchAmt, trailing = true, extentPx = stretchExtentPx)
                        val stretchedStart = trackStart + leftStretch
                        val stretchedLen = ((trackEnd + rightStretch) - stretchedStart).coerceAtLeast(1f)
                        val thumbCenterX = stretchedStart + stretchedLen * visualFractionState.value.coerceIn(0f, 1f)
                        val shiftPx = endpointSqueezeAnim.value * endpointMaxShiftPx
                        IntOffset((thumbCenterX + shiftPx - activeThumbWPx * 0.5f).roundToInt(), 0)
                    }
                    .size(width = activeThumbW, height = activeThumbH)
                    .drawBackdrop(
                        backdrop = thumbBackdrop,
                        shape = { capsuleShape },
                        effects = {
                            val lift = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            // Crystal-clear zero-blur iOS 26 / Vitro optical droplet (zero rainbow chromatic stain)
                            lens(
                                refractionHeight = lerpFloat(1.5.dp.toPx(), 8.dp.toPx(), lift),
                                refractionAmount = lerpFloat(3.dp.toPx(), 18.dp.toPx(), lift),
                                depthEffect = true,
                                chromaticAberration = false,
                            )
                        },
                        highlight = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            Highlight.Default.copy(
                                width = 1.dp,
                                blurRadius = 0.8.dp,
                                alpha = lerpFloat(0f, if (isLight) 0.90f else 0.84f, l),
                            )
                        },
                        shadow = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            Shadow(
                                radius = (5f + 5f * l).dp,
                                offset = DpOffset(0.dp, (1.4f + 1.6f * l).dp),
                                color = Color.Black.copy(alpha = (if (isLight) 0.14f else 0.34f) + 0.04f * l),
                            )
                        },
                        innerShadow = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            InnerShadow(
                                radius = 3.dp,
                                alpha = (if (isLight) 0.08f else 0.18f) * l,
                            )
                        },
                        layerBlock = {
                            // Never coerce to 0..1 so spring overshoot creates organic liquid bubble swelling
                            val rawLift = maxOf(dragLiftState.value, pulseAnim.value)
                            val stretch = dragStretchState.value
                            val squeezeMag = abs(endpointSqueezeAnim.value).coerceIn(0f, 1.25f)
                            val endStretchMag = abs(endpointStretchAmount).coerceIn(0f, 1f)
                            scaleX = ((lerpFloat(restThumbW.value / activeThumbW.value, 1f, rawLift) + stretch) *
                                (1f - 0.12f * squeezeMag) * (1f + 0.09f * endStretchMag)).coerceAtLeast(0.4f)
                            scaleY = ((lerpFloat(restThumbH.value / activeThumbH.value, 1f, rawLift) - stretch * 0.5f) *
                                (1f + 0.07f * squeezeMag) * (1f - 0.09f * endStretchMag)).coerceAtLeast(0.4f)
                        },
                        onDrawSurface = {
                            val l = maxOf(dragLiftState.value, pulseAnim.value).coerceIn(0f, 1f)
                            // Fast quadratic dissolve from 100% solid white rest pill -> crystal-clear water droplet
                            val restFill = (1f - l) * (1f - l)
                            val activeVeil = if (isLight) 0.04f else 0.02f
                            drawRect(
                                Color.White.copy(
                                    alpha = lerpFloat(activeVeil, 1f, restFill),
                                ),
                            )
                        },
                    ),
            )
        }
    }
}

private fun inverseRubberBand(offset: Float, limit: Float): Float {
    if (limit <= 0f || abs(offset) < 0.01f) return 0f
    val resistance = (limit * RUBBER_BAND_RESISTANCE_FACTOR).coerceAtLeast(1f)
    val ratio = (offset / limit).coerceIn(-0.96f, 0.96f).toDouble()
    return (0.5 * resistance * ln((1.0 + ratio) / (1.0 - ratio))).toFloat()
}

/**
 * Vitro 兼容的 120Hz 液态玻璃可拖拽交互卡片修饰符：
 * - 默认（`useLayoutOffset = false`）：`gestureModifier` 置于 `.graphicsLayer { scaleX; scaleY; translationX; translationY }` 之前以保持指针坐标系恒定，
 *   配合 `.drawWithContent` 同步刷新折射采样并禁用 `isInteractive` 内部 `MotionStretch` / 指针回调，消除 `.offset` 引发的布局抖动与抽搐；
 * - 顶部融合药丸（`useLayoutOffset = true`）：`gestureModifier` 置于 `.offset { IntOffset(...) }` 之前且同样关闭 Vitro `isInteractive`，
 *   在不产生 `MotionStretch` 震荡的前提下同步更新布局边界以支持 `glassEffectContainer` 融合；
 * - 按压即触发弹性水滴微放大（大卡片 `1.028x`、小药丸 `1.06x`）与实时手指高光（`vitroFingerSpotlight`），采用 `tanh` 双曲弹性阻尼曲线与柔和弹簧回弹；
 * - 扣除 `touchSlop` 死区后再累加橡皮筋位移，并在任意 `change.isConsumed` 时立即让渡给父级滚动并回弹；
 * - 松手结合 `VelocityTracker` 释放速度与双轴 `Animatable` 弹簧平滑回弹，拖拽锁定后取消 `onClick`。
 */
@Composable
fun Modifier.vitroInteractiveCard(
    shape: CornerBasedShape = RoundedCornerShape(26.dp),
    variant: Ios27GlassVariant = Ios27GlassVariant.Card,
    palette: AppPalette,
    style: ReadingStyle? = null,
    backdrop: GlassBackdrop? = null,
    verticalOnly: Boolean = false,
    maxPullDp: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    useLayoutOffset: Boolean = false,
    pressScaleTarget: Float? = null,
    showFingerHighlight: Boolean = true,
    fingerHighlightIntensity: Float = 1f,
    showRim: Boolean = true,
    showFloatingCapsuleChrome: Boolean = false,
    showFloatingCapsuleShadow: Boolean = true,
    disableVitroBackdrop: Boolean = false,
    isHidden: Boolean = false,
    suspendVitroBlur: Boolean = false,
    disableAcrossBlur: Boolean = false,
    darkPaperOverride: Boolean? = null,
    tintOverride: Color = Color.Unspecified,
    porcelainShadowAlpha: Float = 0f,
    porcelainShadowSpreadDp: Dp = 14.dp,
    clipVisibleWidthPxProvider: (() -> Float)? = null,
    saturationOverride: Float = Float.NaN,
    brightnessOverride: Float = Float.NaN,
    glassOverride: Glass? = null,
): Modifier {
    val resolvedStyle = style ?: LocalReadingStyle.current
    val resolvedBackdrop = if (disableVitroBackdrop) null else (backdrop ?: LocalVitroBackdrop.current)
    val resolvedIsLight = darkPaperOverride?.let { !it } ?: palette.isLight
    val resolvedIsDark = darkPaperOverride ?: (LocalGlassDarkTheme.current ?: !palette.isLight)
    val cardSampling = rememberResolvedLiquidGlassSampling(
        backdrop = resolvedBackdrop,
        blurLevel = resolvedStyle.glassBlurLevel,
    )
    val useSinglePassAgslGlow = cardSampling.useSinglePassAgsl &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val cardInteractionSource = remember { MutableInteractionSource() }
    val clipWidthPath = remember(clipVisibleWidthPxProvider != null) {
        if (clipVisibleWidthPxProvider != null) Path() else null
    }
    val clipVisibleWidthModifier = if (clipVisibleWidthPxProvider != null && clipWidthPath != null) {
        val agslSurfaceActive =
            findPreBlurredBackdrop(resolvedBackdrop, LocalPreBlurredVitroBackdrops.current) != null ||
                (resolvedBackdrop != null && resolvedStyle.glassBlurLevel <= 0.001f)
        val preserveOuterAgslShadow = showFloatingCapsuleShadow &&
            agslSurfaceActive
        Modifier.drawWithContent {
            val maxW = size.width.coerceAtLeast(1f)
            val visW = clipVisibleWidthPxProvider().coerceIn(1f, maxW)
            if (!preserveOuterAgslShadow && maxW - visW > 0.75f && size.height > 2f) {
                val r = (minOf(visW, size.height) * 0.5f).coerceAtLeast(0.5f)
                clipWidthPath.rewind()
                clipWidthPath.addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = visW,
                        bottom = size.height,
                        cornerRadius = CornerRadius(r, r),
                    ),
                )
                clipPath(clipWidthPath) {
                    this@drawWithContent.drawContent()
                }
            } else {
                this@drawWithContent.drawContent()
            }
        }
    } else {
        Modifier
    }

    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val maxPullPx = with(density) { maxPullDp.toPx().coerceAtLeast(0f) }
    val clickThresholdPx = maxOf(touchSlop * 1.2f, with(density) { 18.dp.toPx() })
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { mutableFloatStateOf(0f) }
    val dragOffsetY = remember { mutableFloatStateOf(0f) }
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    var fingerPressed by remember { mutableStateOf(false) }
    var snapBackJob by remember { mutableStateOf<Job?>(null) }
    val glowDriver = rememberGlasmioPressGlowDriver()
    val puffAnim = remember { Animatable(0f) }
    val pressDownUptimeMsRef = remember { longArrayOf(0L) }
    var prevCardPressed by remember { mutableStateOf(false) }

    // Guard against stuck drag offsets if the card hides/suspends mid-drag (e.g., entering Reader or tab hide).
    LaunchedEffect(isHidden, suspendVitroBlur) {
        if (isHidden || suspendVitroBlur) {
            snapBackJob?.cancel()
            fingerPressed = false
            prevCardPressed = false
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            glowDriver.cancel(scope)
            puffAnim.snapTo(0f)
        }
    }

    LaunchedEffect(fingerPressed, isHidden, suspendVitroBlur) {
        if (isHidden || suspendVitroBlur) {
            prevCardPressed = false
            puffAnim.snapTo(0f)
            return@LaunchedEffect
        }
        val longDimDp = if (cardSizePx.width > 0 || cardSizePx.height > 0) {
            max(cardSizePx.width, cardSizePx.height) / density.density
        } else {
            160f
        }
        if (fingerPressed) {
            prevCardPressed = true
            puffAnim.animateTo(
                targetValue = 1f,
                animationSpec = glasmioControlPressSpring(longDimDp),
            )
        } else {
            val wasPressed = prevCardPressed
            prevCardPressed = false
            if (wasPressed) {
                val heldMs = (SystemClock.uptimeMillis() - pressDownUptimeMsRef[0]).coerceAtLeast(0L)
                if (heldMs < 100L) {
                    val holdDelayMs = (100L - heldMs).coerceIn(40L, 100L)
                    val holdJob = launch {
                        puffAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = glasmioControlPressSpring(longDimDp),
                        )
                    }
                    delay(holdDelayMs)
                    holdJob.cancel()
                }
            }
            puffAnim.animateTo(
                targetValue = 0f,
                animationSpec = glasmioControlReleaseSpring(longDimDp),
            )
        }
    }

    val fingerPointerProvider = remember(pressScaleTarget, density) {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val wPx = cardSizePx.width.toFloat().coerceAtLeast(1f)
                val hPx = cardSizePx.height.toFloat().coerceAtLeast(1f)
                val puff = puffAnim.value
                val s = (if (pressScaleTarget != null) {
                    (1f + (pressScaleTarget - 1f) * puff).coerceIn(0.92f, 1.30f)
                } else {
                    computeGlasmioControlPressScale(wPx / density.density, hPx / density.density, puff)
                }).coerceAtLeast(0.5f)
                val cx = wPx * 0.5f
                val cy = hPx * 0.5f
                Offset(
                    x = cx + (p.x - dragOffsetX.floatValue - cx) / s,
                    y = cy + (p.y - dragOffsetY.floatValue - cy) / s,
                )
            }
        }
    }

    fun triggerSnapBack(initialVelocityX: Float = 0f, initialVelocityY: Float = 0f) {
        val startX = dragOffsetX.floatValue
        val startY = dragOffsetY.floatValue
        if (abs(startX) < 0.25f && abs(startY) < 0.25f &&
            abs(initialVelocityX) < 20f && abs(initialVelocityY) < 20f
        ) {
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
            return
        }
        snapBackJob?.cancel()
        snapBackJob = scope.launch {
            val snapSpec = spring<Float>(
                dampingRatio = 0.68f,
                stiffness = 360f,
                visibilityThreshold = 0.25f,
            )
            val jobX = launch {
                Animatable(startX).animateTo(
                    targetValue = 0f,
                    animationSpec = snapSpec,
                    initialVelocity = initialVelocityX,
                ) {
                    dragOffsetX.floatValue = value
                }
            }
            val jobY = launch {
                Animatable(startY).animateTo(
                    targetValue = 0f,
                    animationSpec = snapSpec,
                    initialVelocity = initialVelocityY,
                ) {
                    dragOffsetY.floatValue = value
                }
            }
            jobX.join()
            jobY.join()
            dragOffsetX.floatValue = 0f
            dragOffsetY.floatValue = 0f
        }
    }

    val semanticsModifier = if (onClick != null) {
        Modifier.semantics(mergeDescendants = false) {
            role = Role.Button
            onClick {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentOnClick?.invoke()
                true
            }
        }
    } else {
        Modifier
    }

    val gestureModifier = Modifier.pointerInput(verticalOnly, maxPullPx, touchSlop) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            snapBackJob?.cancel()
            val velocityTracker = VelocityTracker().apply {
                addPosition(down.uptimeMillis, down.position)
            }
            val startPos = down.position
            var pointerId = down.id
            var maxMoved = 0f
            var handedOff = false
            var committed = true
            var dragLocked = false
            var slopAnchorX = 0f
            var slopAnchorY = 0f
            var pressClosed = false
            var glowReleased = false
            val baseDeltaX = inverseRubberBand(dragOffsetX.floatValue, maxPullPx)
            val baseDeltaY = inverseRubberBand(dragOffsetY.floatValue, maxPullPx)
            val press = PressInteraction.Press(startPos)
            cardInteractionSource.tryEmit(press)
            pressDownUptimeMsRef[0] = SystemClock.uptimeMillis()
            rawFingerPos = startPos
            fingerPressed = true
            glowDriver.onPressDown(
                scope,
                Offset(
                    startPos.x - dragOffsetX.floatValue,
                    startPos.y - dragOffsetY.floatValue,
                ),
            )

            fun handOffGesture() {
                handedOff = true
                fingerPressed = false
                if (!glowReleased) {
                    glowReleased = true
                    glowDriver.onPressUp(scope)
                }
                if (!pressClosed) {
                    cardInteractionSource.tryEmit(PressInteraction.Cancel(press))
                    pressClosed = true
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    // Multi-touch gesture (e.g. 3-finger screenshot swipe or pinch): release immediately so
                    // system gestures never pull and slice top-bar capsules.
                    if (event.changes.count { it.pressed } > 1) {
                        handOffGesture()
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        committed = change != null
                        break
                    }
                    pointerId = change.id
                    if (change.isConsumed) {
                        handOffGesture()
                        break
                    }

                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    val dist = hypot(dx, dy)
                    if (dist > maxMoved) maxMoved = dist

                    rawFingerPos = change.position
                    glowDriver.onPointerMove(
                        Offset(
                            change.position.x - dragOffsetX.floatValue,
                            change.position.y - dragOffsetY.floatValue,
                        ),
                    )

                    var consumedHere = false
                    if (verticalOnly) {
                        if (!dragLocked && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.05f) {
                            handOffGesture()
                            break
                        } else if (maxPullPx > 0f && (dragLocked || abs(dy) > touchSlop)) {
                            if (!dragLocked) {
                                dragLocked = true
                                slopAnchorY = sign(dy) * min(abs(dy), touchSlop)
                            }
                            val effectiveDy = dy - slopAnchorY
                            dragOffsetY.floatValue = rubberBand2D(baseDeltaY + effectiveDy, maxPullPx)
                            change.consume()
                            consumedHere = true
                        }
                    } else if (maxPullPx > 0f && (dragLocked || dist > touchSlop)) {
                        if (!dragLocked) {
                            dragLocked = true
                            val slopScale = if (dist > 0f) min(dist, touchSlop) / dist else 0f
                            slopAnchorX = dx * slopScale
                            slopAnchorY = dy * slopScale
                        }
                        val effectiveDx = dx - slopAnchorX
                        val effectiveDy = dy - slopAnchorY
                        dragOffsetX.floatValue = rubberBand2D(baseDeltaX + effectiveDx, maxPullPx)
                        dragOffsetY.floatValue = rubberBand2D(baseDeltaY + effectiveDy, maxPullPx)
                        change.consume()
                        consumedHere = true
                    }

                    if (!consumedHere) {
                        val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                        val finalChange = finalEvent.changes.firstOrNull { it.id == pointerId }
                            ?: finalEvent.changes.firstOrNull()
                        if (finalChange == null || !finalChange.pressed) {
                            committed = finalChange != null
                            break
                        }
                        if (finalChange.isConsumed) {
                            handOffGesture()
                            break
                        }
                    }
                }
            } finally {
                fingerPressed = false
                if (!glowReleased) {
                    glowReleased = true
                    glowDriver.onPressUp(scope)
                }
                if (!pressClosed) {
                    cardInteractionSource.tryEmit(
                        if (committed && !handedOff) PressInteraction.Release(press)
                        else PressInteraction.Cancel(press),
                    )
                    pressClosed = true
                }
                val releaseVelocity = if (committed && !handedOff && dragLocked) {
                    velocityTracker.calculateVelocity()
                } else {
                    Velocity.Zero
                }
                val snapVx = if (verticalOnly) 0f else (releaseVelocity.x * 0.30f).coerceIn(-1400f, 1400f)
                val snapVy = (releaseVelocity.y * 0.30f).coerceIn(-1400f, 1400f)
                triggerSnapBack(initialVelocityX = snapVx, initialVelocityY = snapVy)
            }

            if (committed && !handedOff && !dragLocked && maxMoved < clickThresholdPx) {
                currentOnClick?.let { click ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    click()
                }
            }
        }
    }

    val motionModifier = if (useLayoutOffset) {
        Modifier
            .offset {
                IntOffset(
                    dragOffsetX.floatValue.roundToInt(),
                    dragOffsetY.floatValue.roundToInt(),
                )
            }
            .graphicsLayer {
                val puff = puffAnim.value
                val wPx = size.width.coerceAtLeast(1f)
                val hPx = size.height.coerceAtLeast(1f)
                val s = if (pressScaleTarget != null) {
                    (1f + (pressScaleTarget - 1f) * puff).coerceIn(0.92f, 1.30f)
                } else {
                    computeGlasmioControlPressScale(
                        widthDp = wPx / this.density,
                        heightDp = hPx / this.density,
                        puff = puff,
                    )
                }
                val deform = computeGlasmioDragDeformExtra(
                    widthPx = wPx,
                    heightPx = hPx,
                    dragOffsetX = dragOffsetX.floatValue,
                    dragOffsetY = dragOffsetY.floatValue,
                    density = this.density,
                )
                scaleX = s + deform.x
                scaleY = s + deform.y
            }
    } else {
        Modifier
            .graphicsLayer {
                val puff = puffAnim.value
                val wPx = size.width.coerceAtLeast(1f)
                val hPx = size.height.coerceAtLeast(1f)
                val s = if (pressScaleTarget != null) {
                    (1f + (pressScaleTarget - 1f) * puff).coerceIn(0.92f, 1.30f)
                } else {
                    computeGlasmioControlPressScale(
                        widthDp = wPx / this.density,
                        heightDp = hPx / this.density,
                        puff = puff,
                    )
                }
                val deform = computeGlasmioDragDeformExtra(
                    widthPx = wPx,
                    heightPx = hPx,
                    dragOffsetX = dragOffsetX.floatValue,
                    dragOffsetY = dragOffsetY.floatValue,
                    density = this.density,
                )
                scaleX = s + deform.x
                scaleY = s + deform.y
                translationX = dragOffsetX.floatValue
                translationY = dragOffsetY.floatValue
            }
            .drawWithContent {
                val tx = dragOffsetX.floatValue
                val ty = dragOffsetY.floatValue
                val puff = puffAnim.value
                if (tx.isFinite() && ty.isFinite() && puff.isFinite()) {
                    drawContent()
                } else {
                    drawContent()
                }
            }
    }

    val latestHidePorcelainShadow by rememberUpdatedState(isHidden || suspendVitroBlur)
    val useNonRefractionCapsuleChrome = resolvedBackdrop == null

    return this
        .onSizeChanged { cardSizePx = it }
        .then(semanticsModifier)
        .then(gestureModifier)
        .then(motionModifier)
        .then(clipVisibleWidthModifier)
        .then(
            if (porcelainShadowAlpha > 0.004f) {
                Modifier.drawWithCache {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val cornerPx = when (outline) {
                        is androidx.compose.ui.graphics.Outline.Rounded -> minOf(
                            outline.roundRect.topLeftCornerRadius.x,
                            size.minDimension * 0.5f,
                        )
                        else -> size.minDimension * 0.5f
                    }
                    val spreadPx = porcelainShadowSpreadDp.toPx()
                    onDrawWithContent {
                        if (!latestHidePorcelainShadow && size.width > 2f && size.height > 2f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                            com.squartor.reader.PrebakedOuterShadow.draw(
                                scope = this,
                                left = 0f,
                                top = 0f,
                                width = size.width,
                                height = size.height,
                                spreadPx = spreadPx,
                                tint = Color.Black,
                                alpha = porcelainShadowAlpha,
                                cornerRadiusPx = cornerPx,
                            )
                        }
                        drawContent()
                    }
                }
            } else if (showFloatingCapsuleChrome && showFloatingCapsuleShadow && useNonRefractionCapsuleChrome) {
                Modifier.ios27FloatingCapsuleOuterShadow(
                    shape = shape,
                    isLight = resolvedIsLight,
                    suspended = suspendVitroBlur,
                )
            } else {
                Modifier
            },
        )
        .ios27GlassSurface(
            shape = shape,
            palette = palette,
            style = resolvedStyle,
            variant = variant,
            backdrop = resolvedBackdrop,
            tintOverride = tintOverride,
            // Always disable Vitro's internal MotionStretch & onPointerEvent here so
            // card drag displacement never oscillates against GlassNode local coordinates.
            isInteractive = false,
            state = null,
            interactionSource = cardInteractionSource,
            showContrastBorder = false,
            showRim = showRim,
            darkPaperOverride = darkPaperOverride,
            shadowScale = if (!showFloatingCapsuleShadow) 0f else 1f,
            isHidden = isHidden,
            suspendVitroBlur = suspendVitroBlur,
            disableAcrossBlur = disableAcrossBlur,
            showFingerHighlight = showFingerHighlight && !useSinglePassAgslGlow,
            fingerHighlightIntensity = fingerHighlightIntensity,
            fingerPressedOverride = fingerPressed,
            externalFingerControlled = true,
            fingerPointerProvider = fingerPointerProvider,
            glassOverride = glassOverride,
            saturationOverride = saturationOverride,
            brightnessOverride = brightnessOverride,
            visibleWidthPxProvider = clipVisibleWidthPxProvider,
            pressGlowProvider = if (showFingerHighlight && useSinglePassAgslGlow) {
                { wPx, hPx ->
                    glowDriver.buildPressGlow(
                        density = this.density,
                        wPx = maxOf(cardSizePx.width.toFloat(), wPx),
                        hPx = hPx,
                        isDark = resolvedIsDark,
                        visibleWidthPx = wPx,
                        alignRight = false,
                    )
                }
            } else {
                null
            },
        )
        .then(
            if (showFloatingCapsuleChrome && useNonRefractionCapsuleChrome) {
                Modifier.ios27FloatingCapsuleMilkyRim(
                    shape = shape,
                    isLight = resolvedIsLight,
                )
            } else {
                Modifier
            },
        )
}
