package com.squartor.reader.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorSurfaces
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.min
import android.view.Choreographer
import com.squartor.reader.PrebakedOuterShadow
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 1:1 复刻图 6、图 7 的 iOS 液态玻璃可拖拽跟手圆形按钮（用于右上角日夜切换按钮）
 */
@Composable
fun LiquidGlassDraggableCircleButton(
    palette: AppPalette,
    size: Dp,
    @Suppress("UNUSED_PARAMETER") backdropBook: BookEntry? = null,
    revealProgress: Float = 1f,
    onClickWithCenterInRoot: (Offset) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    pressScaleTarget: Float = 1.13f,
    showFingerHighlight: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isLight = palette.isLight
    val vitroBackdrop = backdrop
    val readingStyle = LocalReadingStyle.current
    val currentOnClick by rememberUpdatedState(onClickWithCenterInRoot)

    var baseCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    val offsetX = remember { SimpleSpring(0f) }
    val offsetY = remember { SimpleSpring(0f) }
    val lift = remember { SimpleSpring(0f) }
    var isPressed by remember { mutableStateOf(false) }
    var rawFingerPos by remember { mutableStateOf(Offset.Unspecified) }
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) pressScaleTarget else 1f,
        animationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 950f,
        ),
        label = "themeOrbPressScale",
    )

    val choreographer = remember { Choreographer.getInstance() }
    var loopRunning by remember { mutableStateOf(false) }
    var lastNanos by remember { mutableStateOf(0L) }

    val frameCallback = remember {
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val dt = if (lastNanos == 0L) 0.008f else ((frameTimeNanos - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = frameTimeNanos
                offsetX.step(dt)
                offsetY.step(dt)
                lift.step(dt)
                if (offsetX.isActive || offsetY.isActive || lift.isActive) {
                    choreographer.postFrameCallback(this)
                } else {
                    loopRunning = false
                    lastNanos = 0L
                }
            }
        }
    }

    fun ensureSpringLoop() {
        if (!loopRunning) {
            loopRunning = true
            lastNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    DisposableEffect(frameCallback) {
        onDispose {
            loopRunning = false
            choreographer.removeFrameCallback(frameCallback)
        }
    }

    val maxPullPx = with(density) { 46.dp.toPx() }
    val cancelThresholdPx = with(density) { 80.dp.toPx() }
    val baseSizePx = with(density) { size.toPx().coerceAtLeast(1f) }
    val lightOrbRimBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.62f),
            0.38f to Color.Black.copy(alpha = 0.045f),
            1.0f to Color.Black.copy(alpha = 0.075f),
        )
    }

    val clampedReveal = revealProgress.coerceIn(0f, 1f)
    val dragInteractionSource = remember { MutableInteractionSource() }
    val pointerInOrbProvider = remember(baseSizePx) {
        {
            val p = rawFingerPos
            if (p == Offset.Unspecified) {
                Offset.Unspecified
            } else {
                val scaledPx = baseSizePx * pressScaleState.value
                val insetShift = (baseSizePx - scaledPx) * 0.5f
                Offset(
                    x = p.x - offsetX.value - insetShift,
                    y = p.y - offsetY.value - insetShift,
                )
            }
        }
    }

    val vitroModifier = Modifier.ios27GlassSurface(
        shape = CircleShape,
        palette = palette,
        style = readingStyle,
        variant = Ios27GlassVariant.Chrome,
        backdrop = vitroBackdrop,
        // Keep MotionStretch off while dragging layout .offset/.layout bounds so ThemeOrb
        // enlarges like a smooth droplet and fuses cleanly with zero +/-14% jelly twitch.
        isInteractive = false,
        state = null,
        interactionSource = dragInteractionSource,
        showContrastBorder = false,
        showFingerHighlight = showFingerHighlight,
        fingerPressedOverride = isPressed,
        externalFingerControlled = true,
        fingerPointerProvider = pointerInOrbProvider,
    )

    // Outer container keeps fixed layout footprint while inner glass node expands smoothly via .layout
    // centered on the orb and translates via .offset for clean glassEffectContainer fusion.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                baseCenterInRoot = Offset(
                    x = pos.x + coords.size.width * 0.5f,
                    y = pos.y + coords.size.height * 0.5f,
                )
            }
            .pointerInput(dragInteractionSource, maxPullPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val pressInteraction = PressInteraction.Press(startPos)
                    dragInteractionSource.tryEmit(pressInteraction)
                    var pointerId = down.id
                    var lastRawDx = 0f
                    var lastRawDy = 0f
                    var committed = false

                    rawFingerPos = startPos
                    isPressed = true

                    try {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lift.springTo(1f, durationMs = 190, bounce = 0.12)
                        ensureSpringLoop()

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                committed = change != null
                                break
                            }
                            pointerId = change.id
                            rawFingerPos = change.position
                            lastRawDx = change.position.x - startPos.x
                            lastRawDy = change.position.y - startPos.y

                            val pulledX = rubberBand2D(lastRawDx, maxPullPx)
                            val pulledY = rubberBand2D(lastRawDy, maxPullPx)
                            offsetX.springTo(pulledX, durationMs = 60, bounce = 0.0)
                            offsetY.springTo(pulledY, durationMs = 60, bounce = 0.0)
                            ensureSpringLoop()
                            change.consume()
                        }
                    } finally {
                        isPressed = false
                        dragInteractionSource.tryEmit(
                            if (committed) PressInteraction.Release(pressInteraction)
                            else PressInteraction.Cancel(pressInteraction),
                        )
                    }

                    val releaseCenter = Offset(
                        x = baseCenterInRoot.x + offsetX.value,
                        y = baseCenterInRoot.y + offsetY.value,
                    )
                    val rawDist = hypot(lastRawDx, lastRawDy)

                    offsetX.springTo(0f, durationMs = 360, bounce = 0.30)
                    offsetY.springTo(0f, durationMs = 360, bounce = 0.30)
                    lift.springTo(0f, durationMs = 300, bounce = 0.10)
                    ensureSpringLoop()

                    if (committed && rawDist < cancelThresholdPx) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnClick(releaseCenter)
                    }
                }
            }
            .graphicsLayer {
                alpha = clampedReveal
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt())
                }
                .layout { measurable, _ ->
                    val basePx = size.roundToPx().coerceAtLeast(1)
                    val scaledPx = (basePx * pressScaleState.value).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(scaledPx, scaledPx))
                    layout(basePx, basePx) {
                        val inset = ((basePx - scaledPx) * 0.5f).roundToInt()
                        placeable.placeRelative(inset, inset)
                    }
                }
                .drawBehind {
                    if (clampedReveal <= 0.01f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        return@drawBehind
                    }
                    val w = this.size.width
                    val h = this.size.height
                    if (w <= 1f || h <= 1f) return@drawBehind
                    val r = min(w, h) * 0.5f
                    val liftT = lift.value.coerceIn(0f, 1f)
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = 0f,
                        top = 0f,
                        width = w,
                        height = h,
                        spreadPx = 12.dp.toPx() + 5.dp.toPx() * liftT,
                        tint = Color.Black,
                        alpha = if (isLight) (0.20f + 0.15f * liftT) else (0.56f + 0.32f * liftT),
                        cornerRadiusPx = r,
                    )
                }
                .then(if (clampedReveal > 0.01f) vitroModifier else Modifier)
                .drawWithContent {
                    drawContent()
                    if (isLight && clampedReveal > 0.01f && vitroBackdrop != null) {
                        val strokePx = 0.6.dp.toPx()
                        val r = (this.size.minDimension - strokePx) * 0.5f
                        if (r > 1f) {
                            drawCircle(
                                brush = lightOrbRimBrush,
                                radius = r,
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val revealScale = 0.55f + 0.45f * clampedReveal
                        val dx = offsetX.value
                        val dy = offsetY.value
                        val pullFraction = (hypot(dx, dy) / maxPullPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val stretchX = 1f + abs(dx) / maxPullPx.coerceAtLeast(1f) * 0.08f - abs(dy) / maxPullPx.coerceAtLeast(1f) * 0.03f
                        val stretchY = 1f + abs(dy) / maxPullPx.coerceAtLeast(1f) * 0.08f - abs(dx) / maxPullPx.coerceAtLeast(1f) * 0.03f
                        val baseS = pressScaleState.value * revealScale * (1f + pullFraction * 0.03f)
                        scaleX = baseS * stretchX
                        scaleY = baseS * stretchY
                    },
                content = content,
            )
        }
    }
}

/**
 * Unified app-wide top status-bar atmospheric fade scrim (Light & Dark calibrated).
 * Delegates directly to [StatusBarEdgeVeil] in `ScrollChrome.kt` so all call sites share one curve.
 */
@Composable
fun Ios27UnifiedTopStatusScrim(
    topInset: Dp,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    extraFadeDp: Dp = 10.dp,
) {
    StatusBarEdgeVeil(
        topInset = topInset,
        palette = palette,
        modifier = modifier,
        alpha = alpha,
        extraFadeDp = extraFadeDp,
    )
}

/**
 * iOS 26/27 Liquid Glass 开关（由 Kyant0/AndroidLiquidGlass Backdrop 驱动）：
 * - 椭圆胶囊玻璃滑块（静止 30x26dp 莹润白玻璃 -> 按压/拖拽 38x30dp 清澈光学折射水滴）；
 * - Android 13+ 通过 `rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)` + `drawBackdrop`
 *   实时折射底层页面内容、书页文字与彩色胶囊轨道，并带有真实色散、内阴影与菲涅尔高光；
 * - 非硬件加速或测试环境自动平滑降级为轻量 Canvas 绘制。
 */
/**
 * Glasmio symmetric liquid velocity squash-and-stretch `(scaleX, scaleY)` for switch thumbs.
 */
internal fun glasmioToggleVelocityStretch(velocityFractionPerSec: Float): Pair<Float, Float> {
    if (!velocityFractionPerSec.isFinite()) return 1f to 1f
    val mag = (abs(velocityFractionPerSec) / 6.5f).coerceIn(0f, 0.22f)
    val sx = 1f / (1f - mag * 0.65f)
    val sy = 1f - mag * 0.22f
    return sx to sy
}

@Composable
fun Ios27GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDarkOverride: Boolean? = null,
    surfaceBackdropColor: Color = Color.Unspecified,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val parentKyantBackdrop = LocalKyantBackdrop.current
    val latestParentKyantBackdrop by rememberUpdatedState(parentKyantBackdrop)
    val isLight = isDarkOverride?.let { !it } ?: palette.isLight
    val isRobolectric = remember { isRobolectricRuntime() }
    val useKyantGlass = !isRobolectric
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)

    var isPressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var releaseVelocity by remember { mutableFloatStateOf(0f) }
    var lastReleasedFraction by remember { mutableFloatStateOf(Float.NaN) }
    var tapHoldActive by remember { mutableStateOf(false) }
    var tapHoldJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            tapHoldJob?.cancel()
            tapHoldJob = null
            tapHoldActive = false
        }
    }

    val thumbProgressAnim = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, dragFraction) {
        val dragged = dragFraction
        if (dragged != null) {
            thumbProgressAnim.snapTo(dragged.coerceIn(0f, 1f))
        } else {
            val released = lastReleasedFraction
            if (!released.isNaN()) {
                lastReleasedFraction = Float.NaN
                thumbProgressAnim.snapTo(released.coerceIn(0f, 1f))
            }
            val target = if (checked) 1f else 0f
            val initVel = releaseVelocity
            releaseVelocity = 0f
            thumbProgressAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                initialVelocity = initVel,
            )
        }
    }
    val isStretched = isPressed || dragFraction != null || tapHoldActive
    val stretchFactorState = animateFloatAsState(
        targetValue = if (isStretched) 1f else 0f,
        animationSpec = if (isStretched) {
            spring(dampingRatio = 0.625f, stiffness = 541.5f)
        } else {
            spring(dampingRatio = 0.70f, stiffness = 157.9f)
        },
        label = "ios27ToggleStretch",
    )

    val onTrackColor = resolveAppleSolidAccentFill(palette, !isLight).copy(
        alpha = if (enabled) 1f else 0.45f,
    )
    val offTrackColor = (if (isLight) Color(0xFFC5C5C7) else Color(0xFF59595E)).copy(
        alpha = if (enabled) 1f else 0.45f,
    )
    val animatedTrackColorState = animateColorAsState(
        targetValue = if (checked) onTrackColor else offTrackColor,
        animationSpec = tween(durationMillis = 180),
        label = "ios27ToggleTrackColor",
    )

    // Exact iOS 26/27 & Glasmio switch proportions:
    // 63×28dp sleek pill track + 37×24dp horizontal capsule thumb (22dp travel),
    // lifting into a 58×38dp crystal-clear optical droplet while active.
    val trackWidth = 63.dp
    val trackHeight = 28.dp
    val padX = 2.dp
    val padY = 5.dp
    val outerWidth = trackWidth + padX * 2
    val outerHeight = trackHeight + padY * 2
    val restThumbW = 37.dp
    val activeThumbW = 58.dp
    val restThumbH = 24.dp
    val activeThumbH = 38.dp

    val trackWidthPx = with(density) { trackWidth.toPx() }
    val padXPx = with(density) { padX.toPx() }
    val innerInsetPx = with(density) { 2.dp.toPx() }
    val restThumbWPx = with(density) { restThumbW.toPx() }
    val activeThumbWPx = with(density) { activeThumbW.toPx() }
    val thumbTravelPx = (trackWidthPx - innerInsetPx * 2f - restThumbWPx).coerceAtLeast(1f)

    val fallbackBackdropSurface = if (surfaceBackdropColor != Color.Unspecified) {
        surfaceBackdropColor
    } else if (isLight) {
        SquartorSurfaces.TonalCardLight
    } else {
        SquartorSurfaces.TonalCardDark
    }
    val latestFallbackBackdropSurface by rememberUpdatedState(fallbackBackdropSurface)
    val trackBackdrop = rememberLayerBackdrop {
        if (latestParentKyantBackdrop == null) {
            drawRect(latestFallbackBackdropSurface)
        }
        drawContent()
    }

    Box(
        modifier = modifier
            .size(width = outerWidth, height = outerHeight)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    val downUptimeMs = down.uptimeMillis
                    var upUptimeMs = downUptimeMs
                    var lastDragMs = downUptimeMs
                    var lastDragFraction = if (currentChecked) 1f else 0f
                    var pointerId = down.id
                    var dragging = false
                    var aborted = false
                    tapHoldJob?.cancel()
                    tapHoldJob = null
                    tapHoldActive = false
                    dragVelocity = 0f
                    isPressed = true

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
                                val horizontalSlop = minOf(viewConfiguration.touchSlop * 0.45f, 3.dp.toPx())
                                if (abs(dx) >= horizontalSlop && abs(dx) >= abs(dy)) {
                                    dragging = true
                                } else if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx) * 1.2f) {
                                    aborted = true
                                    break
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val base = if (currentChecked) 1f else 0f
                                val nextFraction = (base + dx / thumbTravelPx).coerceIn(0f, 1f)
                                val dtSec = ((change.uptimeMillis - lastDragMs).coerceAtLeast(1L)) / 1000f
                                val instVel = ((nextFraction - lastDragFraction) / dtSec).coerceIn(-8f, 8f)
                                dragVelocity = dragVelocity * 0.45f + instVel * 0.55f
                                lastDragFraction = nextFraction
                                lastDragMs = change.uptimeMillis
                                dragFraction = nextFraction
                            }
                        }
                    } finally {
                        val finalDrag = dragFraction
                        releaseVelocity = if (dragging) dragVelocity else 0f
                        lastReleasedFraction = if (dragging && finalDrag != null) finalDrag else Float.NaN
                        dragVelocity = 0f
                        dragFraction = null
                        if (!aborted && !dragging) {
                            val heldMs = (upUptimeMs - downUptimeMs).coerceAtLeast(0L)
                            if (heldMs < 180L) {
                                val holdMs = (180L - heldMs).coerceIn(50L, 180L)
                                tapHoldActive = true
                                tapHoldJob?.cancel()
                                tapHoldJob = scope.launch {
                                    delay(holdMs)
                                    tapHoldActive = false
                                    tapHoldJob = null
                                }
                            }
                        }
                        isPressed = false

                        if (!aborted) {
                            val nextChecked = if (dragging && finalDrag != null) {
                                finalDrag >= 0.5f
                            } else {
                                !currentChecked
                            }
                            if (nextChecked != currentChecked) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnCheckedChange(nextChecked)
                            }
                        }
                    }
                }
            },
    ) {
        // 静止态滑块被纯白前景覆盖，此时零 FBO 零 AGSL 直接由 Canvas 绘制等价白丸+软阴影；
        // 手指按下/拖拽/弹性形变期间即时激活完整 Kyant0 layerBackdrop + 零色散纯净水滴透镜。
        val isLensActive by remember {
            androidx.compose.runtime.derivedStateOf {
                isPressed || dragFraction != null || tapHoldActive || stretchFactorState.value > 0.008f
            }
        }
        val activeKyantGlass = useKyantGlass && isLensActive

        // Layer 0: 轨道背景（仅交互期挂入 trackBackdrop 供上层液态玻璃水滴实时采样折射）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (activeKyantGlass) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .drawBehind {
                    val trackW = trackWidth.toPx().coerceAtMost((size.width - 2.dp.toPx()).coerceAtLeast(1f))
                    val trackH = trackHeight.toPx().coerceAtMost((size.height - 2.dp.toPx()).coerceAtLeast(1f))
                    val trackLeft = ((size.width - trackW) * 0.5f).coerceAtLeast(0f)
                    val trackTop = ((size.height - trackH) * 0.5f).coerceAtLeast(0f)
                    val trackCorner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                    val drawnTrackColor = dragFraction?.let {
                        lerpColor(offTrackColor, onTrackColor, it.coerceIn(0f, 1f))
                    } ?: animatedTrackColorState.value

                    drawRoundRect(
                        color = drawnTrackColor,
                        topLeft = Offset(trackLeft, trackTop),
                        size = Size(trackW, trackH),
                        cornerRadius = trackCorner,
                    )

                    if (!activeKyantGlass) {
                        val stretch = stretchFactorState.value.coerceIn(0f, 1f)
                        val progress = (dragFraction ?: thumbProgressAnim.value).coerceIn(0f, 1f)
                        val activeVel = if (dragFraction != null) dragVelocity else thumbProgressAnim.velocity
                        val (velSx, velSy) = glasmioToggleVelocityStretch(activeVel)
                        val thumbW = lerpFloat(restThumbW.toPx(), activeThumbW.toPx(), stretch) * velSx
                        val thumbH = lerpFloat(restThumbH.toPx(), activeThumbH.toPx(), stretch) * velSy
                        val restTravel = (trackW - innerInsetPx * 2f - restThumbWPx).coerceAtLeast(0f)
                        val minCx = trackLeft + innerInsetPx + restThumbWPx * 0.5f
                        val thumbCx = (minCx + restTravel * progress)
                            .coerceIn(thumbW * 0.5f + 1.dp.toPx(), size.width - thumbW * 0.5f - 1.dp.toPx())
                        val thumbLeft = thumbCx - thumbW * 0.5f
                        val thumbTop = size.height * 0.5f - thumbH * 0.5f
                        val thumbCorner = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)

                        PrebakedOuterShadow.draw(
                            scope = this,
                            left = thumbLeft,
                            top = thumbTop + (1.0f + 1.2f * stretch).dp.toPx(),
                            width = thumbW,
                            height = thumbH,
                            spreadPx = (4.5f + 2.5f * stretch).dp.toPx(),
                            tint = Color(0xFF0A0D16),
                            alpha = (if (isLight) 0.12f else 0.24f) + 0.04f * stretch,
                            cornerRadiusPx = thumbH * 0.5f,
                        )
                        drawRoundRect(
                            color = Color.White.copy(
                                alpha = if (enabled) lerpFloat(1f, if (isLight) 0.34f else 0.24f, stretch) else 0.72f,
                            ),
                            topLeft = Offset(thumbLeft, thumbTop),
                            size = Size(thumbW, thumbH),
                            cornerRadius = thumbCorner,
                        )
                    }
                },
        )

        // Layer 1: Kyant0/AndroidLiquidGlass 实时纯净零色散水滴滑块（仅按下/拖拽/弹性期激活）
        if (activeKyantGlass) {
            val thumbBackdrop = if (parentKyantBackdrop != null) {
                rememberCombinedBackdrop(parentKyantBackdrop, trackBackdrop)
            } else {
                trackBackdrop
            }
            val capsuleShape = CircleShape
            val minCx = padXPx + innerInsetPx + restThumbWPx * 0.5f

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        val progress = (dragFraction ?: thumbProgressAnim.value).coerceIn(0f, 1f)
                        val cx = minCx + thumbTravelPx * progress
                        IntOffset((cx - activeThumbWPx * 0.5f).roundToInt(), 0)
                    }
                    .requiredSize(width = activeThumbW, height = activeThumbH)
                    .drawBackdrop(
                        backdrop = thumbBackdrop,
                        shape = { capsuleShape },
                        effects = {
                            val lift = stretchFactorState.value.coerceIn(0f, 1f)
                            val blurPx = lerpFloat(2.dp.toPx(), 0f, lift)
                            if (blurPx > 0.25f) {
                                blur(radius = blurPx)
                            }
                            // Glasmio NativeControlLens small-control parity: zero chromatic aberration
                            lens(
                                refractionHeight = lerpFloat(2.dp.toPx(), 10.dp.toPx(), lift),
                                refractionAmount = lerpFloat(3.dp.toPx(), 22.dp.toPx(), lift),
                                depthEffect = true,
                                chromaticAberration = false,
                            )
                        },
                        highlight = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            Highlight.Default.copy(
                                width = 1.dp,
                                blurRadius = 0.8.dp,
                                alpha = lerpFloat(0f, if (isLight) 0.90f else 0.84f, l),
                            )
                        },
                        shadow = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            Shadow(
                                radius = (4f + 4f * l).dp,
                                color = Color.Black.copy(alpha = (if (isLight) 0.14f else 0.30f) + 0.04f * l),
                            )
                        },
                        innerShadow = null,
                        layerBlock = {
                            val rawLift = stretchFactorState.value
                            val activeVel = if (dragFraction != null) dragVelocity else thumbProgressAnim.velocity
                            val (velSx, velSy) = glasmioToggleVelocityStretch(activeVel)
                            scaleX = (lerpFloat(restThumbW.value / activeThumbW.value, 1f, rawLift) * velSx).coerceAtLeast(0.4f)
                            scaleY = (lerpFloat(restThumbH.value / activeThumbH.value, 1f, rawLift) * velSy).coerceAtLeast(0.4f)
                        },
                        onDrawBackdrop = { drawBg ->
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            val sx = 1f - 0.12f * l
                            val sy = 1f - 0.20f * l
                            scale(scaleX = sx, scaleY = sy) {
                                drawBg()
                            }
                        },
                        onDrawSurface = {
                            val l = stretchFactorState.value.coerceIn(0f, 1f)
                            val restFill = (1f - l) * (1f - l)
                            val activeVeil = if (isLight) 0.06f else 0.03f
                            val surfaceA = lerpFloat(
                                activeVeil,
                                if (enabled) 1f else 0.72f,
                                restFill,
                            )
                            drawRect(Color.White.copy(alpha = surfaceA))
                        },
                    ),
            )
        }
    }
}

/**
 * Native iOS 26/27 & Glasmio merged capsule stepper (`[ - | + ]`):
 * - Standard (`compact = false`): `92×32.dp` capsule (`2×46.dp`), `1.dp×24.dp` rounded center divider, `17.dp` icons;
 * - Compact (`compact = true`, e.g. Reader typography sheets): `84×28.dp` capsule (`2×42.dp`), `1.dp×18.dp` divider, `15.dp` icons;
 * - Independent left/right press wash + accelerating long-press autorepeat matching UIKit `UIStepper`.
 */
@Composable
fun Ios27CapsuleStepper(
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    canDecrease: Boolean = true,
    canIncrease: Boolean = true,
    isDarkOverride: Boolean? = null,
    compact: Boolean = false,
    decreaseContentDescription: String = "减少",
    increaseContentDescription: String = "增加",
    autorepeat: Boolean = true,
    onRepeatStart: (() -> Unit)? = null,
    onDecreaseRepeat: (() -> Unit)? = null,
    onIncreaseRepeat: (() -> Unit)? = null,
) {
    val isDark = isDarkOverride ?: !palette.isLight
    val fill = if (isDark) Color.White.copy(alpha = 0.12f) else Color(0x14747480)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
    val pressHighlight = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    val activeInk = if (isDark) Color.White.copy(alpha = 0.92f) else Color(0xFF1C1C1E)
    val mutedInk = if (isDark) Color.White.copy(alpha = 0.34f) else Color(0xFF1C1C1E).copy(alpha = 0.30f)

    val halfWidth = if (compact) 42.dp else 46.dp
    val pillHeight = if (compact) 28.dp else 32.dp
    val dividerInset = if (compact) 5.dp else 4.dp
    val iconSize = if (compact) 15.dp else 17.dp

    Row(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .height(pillHeight)
            .clip(CircleShape)
            .background(fill, CircleShape)
            .drawWithContent {
                drawContent()
                val lineWidth = 1.dp.toPx()
                val insetPx = dividerInset.toPx()
                val lineH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                drawRoundRect(
                    color = dividerColor,
                    topLeft = Offset((size.width - lineWidth) * 0.5f, insetPx),
                    size = Size(lineWidth, lineH),
                    cornerRadius = CornerRadius(lineWidth * 0.5f, lineWidth * 0.5f),
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (increase in listOf(false, true)) {
            val sideCanStep = if (increase) canIncrease else canDecrease
            val source = remember { MutableInteractionSource() }
            val isPressed by source.collectIsPressedAsState()
            val pressAlpha by animateFloatAsState(
                targetValue = if (enabled && isPressed) 1f else 0f,
                animationSpec = tween(durationMillis = if (isPressed) 55 else 130),
                label = if (increase) "stepperPlusPress" else "stepperMinusPress",
            )
            var repeated by remember { mutableStateOf(false) }
            val latestOnTap by rememberUpdatedState(if (increase) onIncrease else onDecrease)
            val latestOnRepeatStart by rememberUpdatedState(onRepeatStart)
            val latestOnRepeatStep by rememberUpdatedState(
                if (increase) (onIncreaseRepeat ?: onIncrease) else (onDecreaseRepeat ?: onDecrease),
            )
            val latestEnabled by rememberUpdatedState(enabled)

            LaunchedEffect(source, enabled, autorepeat) {
                repeated = false
                if (enabled && autorepeat) {
                    source.interactions.collectLatest { interaction ->
                        if (interaction is PressInteraction.Cancel || interaction is PressInteraction.Release) {
                            repeated = false
                        } else if (interaction is PressInteraction.Press) {
                            repeated = false
                            delay(420L)
                            if (!latestEnabled) return@collectLatest
                            repeated = true
                            latestOnRepeatStart?.invoke()
                            var count = 0
                            while (latestEnabled) {
                                latestOnRepeatStep()
                                val waitMs = when {
                                    count > 14 -> 50L
                                    count > 3 -> 95L
                                    else -> 140L
                                }
                                count++
                                delay(waitMs)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(width = halfWidth, height = pillHeight)
                    .drawBehind {
                        if (pressAlpha > 0.005f) {
                            drawRect(pressHighlight.copy(alpha = pressHighlight.alpha * pressAlpha))
                        }
                    }
                    .semantics {
                        contentDescription = if (increase) increaseContentDescription else decreaseContentDescription
                    }
                    .clickable(
                        interactionSource = source,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                    ) {
                        if (!repeated) {
                            latestOnTap()
                        }
                        repeated = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (increase) SquartorIcons.Add else SquartorIcons.Remove,
                    contentDescription = null,
                    tint = if (sideCanStep || !enabled) activeInk else mutedInk,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/**
 * Computes the clockwise spoke opacity `[0.24f, 1.0f]` for spoke [spokeIndex] given the active
 * leading [headIndex] in an 8-spoke iOS 26/27 discrete activity indicator (Glasmio cadence:
 * 8 spokes × 45°, 125ms discrete tick).
 */
private val CircularActivityEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/**
 * Computes `(startOffsetDeg, sweepDeg)` within one 1332ms cycle (`cycleFraction in 0f..1f`)
 * matching the classic smooth sweeping circular arc indicator (290deg expansion/contraction with
 * 15deg minimum arc so the rounded cap never collapses to a dot).
 */
internal fun computeCircularActivityIndicatorArc(cycleFraction: Float): Pair<Float, Float> {
    val f = ((cycleFraction % 1f) + 1f) % 1f
    val headDeg = if (f < 0.5f) {
        290f * CircularActivityEasing.transform(f * 2f)
    } else {
        290f
    }
    val tailDeg = if (f < 0.5f) {
        0f
    } else {
        290f * CircularActivityEasing.transform((f - 0.5f) * 2f)
    }
    val sweepDeg = maxOf(abs(headDeg - tailDeg), 15f)
    return tailDeg to sweepDeg
}

/**
 * Smooth sweeping circular arc activity indicator (classic rounded-cap progress ring with subtle
 * 22% track, rendered in pure Canvas `drawBehind` with zero `Offscreen`/`DstIn` layers so it stays
 * 100% safe inside Android 16 HWUI Liquid Glass surfaces and zero-recomposition per frame).
 */
@Composable
fun Ios27ActivityIndicator(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: Dp = 24.dp,
) {
    val resolvedColor = if (color.isSpecified) color else LocalContentColor.current
    val transition = rememberInfiniteTransition(label = "circularActivityIndicator")
    // 5 cycles × 1332ms = 6660ms full phase loop matching classic circular progress kinematics.
    val loopProgressState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6660, easing = LinearEasing),
        ),
        label = "circularActivityIndicatorPhase",
    )
    Box(
        modifier = modifier
            .size(size)
            .progressSemantics()
            .drawBehind {
                val diameter = minOf(this.size.width, this.size.height)
                if (diameter <= 0.5f) return@drawBehind
                val strokeW = (diameter * 0.115f).coerceIn(1.75.dp.toPx(), 3.2.dp.toPx())
                val arcDiameter = (diameter - strokeW).coerceAtLeast(1f)
                val arcTopLeft = Offset(
                    x = (this.size.width - arcDiameter) * 0.5f,
                    y = (this.size.height - arcDiameter) * 0.5f,
                )
                val arcSize = Size(arcDiameter, arcDiameter)
                val stroke = Stroke(width = strokeW, cap = StrokeCap.Round)

                val p = loopProgressState.value
                val cycleIdx = p.toInt().coerceIn(0, 4)
                val cycleFrac = (p - cycleIdx).coerceIn(0f, 1f)
                val (tailDeg, sweepDeg) = computeCircularActivityIndicatorArc(cycleFrac)
                val rotationOffsetDeg = (cycleIdx * 216f) % 360f
                val baseRotationDeg = cycleFrac * 286f
                val startAngle = -90f + rotationOffsetDeg + baseRotationDeg + tailDeg

                val trackColor = resolvedColor.copy(alpha = resolvedColor.alpha * 0.22f)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = stroke,
                )
                drawArc(
                    color = resolvedColor,
                    startAngle = startAngle,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = stroke,
                )
            },
    )
}
