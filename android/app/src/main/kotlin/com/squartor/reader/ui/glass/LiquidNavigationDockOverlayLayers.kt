package com.squartor.reader.ui.glass

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.reader.AudiobookDockCompactState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun smoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

internal class LiquidDockTouchState {
    var glowAt: Offset = Offset.Zero
    var pressedIndex: Int? = null
    var dropping: Boolean = false
    var liftRequested: Boolean = false
    var liftedForSec: Float = 0f
    var pillSpotlightPos: Offset = Offset.Unspecified
}

internal class LiquidDockActiveIconsRecordCache {
    var recorded = false
    var size = IntSize.Zero
    var selectedIdx = -1
    var darkBucket = -1
    var tintArgb = 0
    var appIsLight = false
}

@Composable
internal fun LiquidDockExpandedTabsOverlay(
    destinations: List<DockDestination>,
    effectiveHidden: Boolean,
    effectiveHiddenState: State<Boolean>,
    batchMode: Boolean,
    currentBatchMode: Boolean,
    isSlideVisible: Boolean,
    compactProgressState: State<Float>,
    feedCompactShrinkState: State<Float>? = null,
    slideProgressState: State<Float>,
    animatedPillWidthState: State<Dp>,
    expandedPillWidthState: State<Dp>,
    maxWidthState: State<Dp>,
    orbRevealState: State<Float>,
    safeSelectedState: State<Int>,
    lastIndex: Int,
    padPx: Float,
    barTopPx: Float,
    barBottomPx: Float,
    barHeightPx: Float,
    touchState: LiquidDockTouchState,
    isDragScrubbing: Boolean,
    onDragScrubbingChanged: (Boolean) -> Unit,
    allowTapDropletLiftState: State<Boolean>,
    allowDragDropletLiftState: State<Boolean>,
    lens: DockSpring,
    lift: DockSpring,
    swell: DockSpring,
    buoyancy: DockSpring,
    stretch: DockSpring,
    glow: DockSpring,
    glowSpread: DockSpring,
    performTickHaptic: () -> Unit,
    performConfirmHaptic: () -> Unit,
    performEdgeHaptic: () -> Unit,
    performLimitHaptic: () -> Unit,
    onSelected: (Int) -> Unit,
    isLensSettledAtRestNow: () -> Boolean,
    computeLensRectPx: (Float) -> Rect,
    cachedInactiveClipPath: Path,
    cachedActiveClipPath: Path,
    useZeroLayoutOrbMorph: Boolean,
    inactiveTintResolver: () -> Color,
    activeTintResolver: () -> Color,
    inactiveLabelStyle: TextStyle,
    activeLabelStyle: TextStyle,
    inactiveLabelColorProducer: ColorProducer,
    activeLabelColorProducer: ColorProducer,
    activeIconsCoordsState: MutableState<LayoutCoordinates?>,
    useKyantDockDroplet: Boolean,
    isDockGlassSuspended: Boolean,
    isLensLiftedState: State<Boolean>,
    darkSurfaceFracState: State<Float>,
    settingsAccentFracState: State<Float>,
    palette: AppPalette,
    appIsLight: Boolean,
    activeIconsRecordCache: LiquidDockActiveIconsRecordCache,
    activeIconsLayer: GraphicsLayer,
    onCenterDestinationCenterXChanged: ((Float) -> Unit)?,
    latestOnExpandFromCompact: State<(() -> Unit)?>,
    audiobookCompactState: AudiobookDockCompactState?,
) {
    val density = LocalDensity.current
    val compactBlurSteps = remember(density) {
        Array<RenderEffect?>(17) { step ->
            if (step == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                null
            } else {
                val px = (step * 0.5f * density.density).coerceAtLeast(0.5f)
                BlurEffect(px, px, TileMode.Decal)
            }
        }
    }
    val compactExpandPuffSpring = remember {
        SpringSpec(mass = 1.0, stiffness = 260.0, dampingRatio = 0.42)
    }
    val puffCoroutineScope = rememberCoroutineScope()
    val puffReleaseJobRef = remember { arrayOfNulls<Job>(1) }
    DisposableEffect(Unit) {
        onDispose {
            puffReleaseJobRef[0]?.cancel()
            puffReleaseJobRef[0] = null
        }
    }
    val expandedTabsTouchEnabled by remember {
        derivedStateOf { compactProgressState.value <= 0.35f }
    }
    LaunchedEffect(batchMode, effectiveHidden, expandedTabsTouchEnabled) {
        if (batchMode || effectiveHidden || !expandedTabsTouchEnabled) {
            puffReleaseJobRef[0]?.cancel()
            puffReleaseJobRef[0] = null
        }
    }
    val compactOrbInteractive by remember {
        derivedStateOf {
            !effectiveHiddenState.value &&
                isSlideVisible &&
                compactProgressState.value > 0.45f
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        // Keep the 4-Tab icon row mounted continuously across compactT in [0, 1]:
        // - Non-selected tabs dynamically glide leftward in a compressed train inside the
        //   shrinking glass capsule as they fade (exact iOS 26 suction, never frozen & hard-chopped!);
        // - The selected tab icon is a SINGLE continuous entity that glides smoothly from its
        //   expanded slot straight into dead-center of the 44dp/62dp left orb (zero crossfade dip!).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (expandedTabsTouchEnabled) {
                        Modifier.pointerInput(destinations.size, effectiveHidden, batchMode) {
                        if (effectiveHidden || currentBatchMode) return@pointerInput
                        val bottomGestureGuardPx = 1.5.dp.toPx()
                        val topHitMarginPx = 3.dp.toPx()
                        val upSwipeAbortThresholdPx = 22.dp.toPx()
                        val horizontalDragSlopPx = viewConfiguration.touchSlop * 0.45f
                        val edgeThresholdPx = 3.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            if (slideProgressState.value > 0.05f || compactProgressState.value > 0.35f) {
                                return@awaitEachGesture
                            }

                            val liveBarWidthPx = max(1f, animatedPillWidthState.value.toPx())
                            val liveInnerSpan = max(1f, liveBarWidthPx - padPx * 4f)
                            val livePitchPx = liveInnerSpan / max(1, destinations.size)
                            val liveTrackStartX = padPx * 2f

                            fun rawPositionAt(xPx: Float): Float = (xPx - liveTrackStartX) / livePitchPx - 0.5f

                            fun clampedPosition(rawPos: Float): Float {
                                if (rawPos < 0f) return rubberBand(rawPos, OVERDRAG)
                                if (rawPos > lastIndex) return lastIndex + rubberBand(rawPos - lastIndex, OVERDRAG)
                                return rawPos
                            }

                            fun liveIndexAt(pos: Float): Int = pos.roundToInt().coerceIn(0, lastIndex)

                            val startX = down.position.x
                            val startY = down.position.y

                            if (startX < 0f ||
                                startX > liveBarWidthPx ||
                                startY < barTopPx - topHitMarginPx ||
                                startY > barBottomPx - bottomGestureGuardPx
                            ) {
                                return@awaitEachGesture
                            }

                            val tracker = VelocityTracker()
                            val downUptimeMs = down.uptimeMillis
                            var upUptimeMs = downUptimeMs
                            tracker.addPosition(downUptimeMs, down.position)
                            var dragging = false
                            var abortedByVerticalGesture = false
                            var lastX = startX
                            var wasOverdragging = false
                            var wasLimitReached = false

                            val dockLongDimDp = max(animatedPillWidthState.value.value, BAR_HEIGHT_DP)
                            val startRawPos = rawPositionAt(startX)
                            val initialIdx = liveIndexAt(clampedPosition(startRawPos))
                            val touchAnchorSlots = (startRawPos - initialIdx.toFloat()).coerceIn(-0.45f, 0.45f)
                            touchState.pressedIndex = initialIdx
                            touchState.dropping = false
                            onDragScrubbingChanged(false)
                            touchState.glowAt = down.position
                            glowSpread.jumpTo(0f)
                            glow.springTo(1f, GLASMIO_GLOW_IN_SPRING)
                            if (allowTapDropletLiftState.value) {
                                if (!touchState.liftRequested || lift.value <= 0.01f) {
                                    touchState.liftedForSec = 0f
                                }
                                touchState.liftRequested = true
                                lift.springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING)
                            }
                            puffReleaseJobRef[0]?.cancel()
                            puffReleaseJobRef[0] = null
                            buoyancy.springTo(1f, glasmioPuffPressSpring(dockLongDimDp))
                            lens.springTo(initialIdx.toFloat(), GLASMIO_MAIN_RESTING_CENTER_SPRING)

                            var pointerId = down.id
                            var committed = true
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                                if (change == null) {
                                    committed = false
                                    break
                                }
                                upUptimeMs = change.uptimeMillis
                                if (change.isConsumed && !dragging) {
                                    abortedByVerticalGesture = true
                                    committed = false
                                    break
                                }
                                val dx = change.position.x
                                val dy = change.position.y
                                lastX = dx
                                val rawDx = dx - startX
                                val rawDy = dy - startY

                                tracker.addPosition(change.uptimeMillis, change.position)

                                if (!dragging) {
                                    if (abs(rawDx) > horizontalDragSlopPx && abs(rawDx) >= abs(rawDy) * 0.75f) {
                                        dragging = true
                                        onDragScrubbingChanged(true)
                                        if (allowDragDropletLiftState.value) {
                                            if (!touchState.liftRequested || lift.value <= 0.01f) {
                                                touchState.liftedForSec = 0f
                                            }
                                            touchState.liftRequested = true
                                            lift.springTo(1f, GLASMIO_LENS_LIFT_UP_SPRING)
                                        }
                                        swell.springTo(1f, pressSpring)
                                    } else if (rawDy < -upSwipeAbortThresholdPx && abs(rawDy) > abs(rawDx) * 1.6f) {
                                        abortedByVerticalGesture = true
                                        committed = false
                                        break
                                    }
                                }

                                if (!change.pressed) {
                                    committed = true
                                    break
                                }
                                pointerId = change.id
                                touchState.glowAt = change.position
                                if (dragging) {
                                    val overshoot = dx - dx.coerceIn(0f, liveBarWidthPx)
                                    val isOverdrag = abs(overshoot) > edgeThresholdPx
                                    if (isOverdrag && !wasOverdragging) {
                                        wasOverdragging = true
                                        performEdgeHaptic()
                                    } else if (!isOverdrag && wasOverdragging) {
                                        wasOverdragging = false
                                    }

                                    val maxPullPx = barHeightPx * PULL_LIMIT
                                    val parallaxPx = computeGlasmioDragParallaxPx(
                                        displacementPx = dx - startX,
                                        barWidthPx = liveBarWidthPx,
                                        maxParallaxPx = 4.dp.toPx(),
                                    )
                                    val overdragPx = if (overshoot != 0f) rubberBand(overshoot, maxPullPx) else 0f
                                    stretch.springTo(
                                        parallaxPx + overdragPx,
                                        trackSpring,
                                    )

                                    val isAtLimit = abs(stretch.value) >= maxPullPx * 0.90f
                                    if (isAtLimit && !wasLimitReached) {
                                        wasLimitReached = true
                                        performLimitHaptic()
                                    } else if (!isAtLimit && wasLimitReached) {
                                        wasLimitReached = false
                                    }

                                    val pos = clampedPosition(rawPositionAt(dx) - touchAnchorSlots)
                                    lens.springTo(pos, GLASMIO_TRACKING_CENTER_SPRING)
                                    val idx = liveIndexAt(pos)
                                    if (idx != touchState.pressedIndex) {
                                        performTickHaptic()
                                        touchState.pressedIndex = idx
                                    }
                                    change.consume()
                                }
                            }

                            if (abortedByVerticalGesture) {
                                touchState.pressedIndex = null
                                touchState.dropping = false
                                touchState.liftRequested = false
                                touchState.liftedForSec = 0f
                                onDragScrubbingChanged(false)
                                lens.springTo(safeSelectedState.value.toFloat(), GLASMIO_MAIN_RESTING_CENTER_SPRING)
                                lift.springTo(0f, GLASMIO_LENS_LIFT_DOWN_SPRING)
                                glow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
                                glowSpread.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
                                stretch.springTo(0f, GLASMIO_DRAG_SETTLE_SPRING)
                                swell.springTo(0f, pressSpring)
                                puffReleaseJobRef[0]?.cancel()
                                puffReleaseJobRef[0] = null
                                buoyancy.springTo(0f, glasmioPuffReleaseSpring(dockLongDimDp))
                                return@awaitEachGesture
                            }

                            val currentPressed = touchState.pressedIndex
                            var releaseVelocityOverride: Float? = null
                            if (dragging && currentPressed != null && committed) {
                                val vx = tracker.calculateVelocity().x
                                val velSlots = (vx / livePitchPx).coerceIn(-12f, 12f)
                                val endPos = clampedPosition(rawPositionAt(lastX) - touchAnchorSlots)
                                val deltaFromStart = endPos - initialIdx.toFloat()
                                val lead = (vx / livePitchPx * 0.16f).coerceIn(-1.25f, 1.25f)
                                var flingIdx = (endPos + lead).roundToInt().coerceIn(0, lastIndex)

                                if (flingIdx == initialIdx) {
                                    if (abs(deltaFromStart) >= 0.22f && velSlots * deltaFromStart >= -0.4f) {
                                        flingIdx = (initialIdx + sign(deltaFromStart).toInt()).coerceIn(0, lastIndex)
                                    } else if (abs(velSlots) >= 1.35f && velSlots * deltaFromStart >= -0.05f) {
                                        flingIdx = (initialIdx + sign(velSlots).toInt()).coerceIn(0, lastIndex)
                                    }
                                }

                                if (flingIdx != currentPressed) {
                                    performTickHaptic()
                                    touchState.pressedIndex = flingIdx
                                }
                                releaseVelocityOverride = (velSlots * 0.65f + lens.velocity * 0.35f).coerceIn(-10f, 10f)
                            }

                            val finalIdx = touchState.pressedIndex
                            touchState.pressedIndex = null
                            touchState.dropping = true
                            onDragScrubbingChanged(false)
                            val currentSelected = safeSelectedState.value
                            val settleIdx = if (committed && finalIdx != null) finalIdx else currentSelected
                            lens.springTo(
                                settleIdx.toFloat(),
                                GLASMIO_MAIN_RESTING_CENTER_SPRING,
                                velocityOverride = releaseVelocityOverride,
                            )
                            glow.springTo(0f, GLASMIO_GLOW_OUT_SPRING)
                            glowSpread.springTo(1f, GLASMIO_GLOW_OUT_SPRING)
                            stretch.springTo(0f, GLASMIO_DRAG_SETTLE_SPRING)
                            swell.springTo(0f, pressSpring)
                            // Glasmio iOS 26/27 outward press-puff: quick taps complete a crisp ~130ms
                            // outward pulse before springing home; held presses / drags release immediately.
                            val releaseLongDp = max(animatedPillWidthState.value.value, BAR_HEIGHT_DP)
                            val releaseSpring = glasmioPuffReleaseSpring(releaseLongDp)
                            if (committed && !dragging) {
                                val heldMs = (upUptimeMs - downUptimeMs).coerceAtLeast(0L)
                                if (heldMs < 130L) {
                                    if (buoyancy.value < 0.85f) {
                                        buoyancy.springTo(
                                            1f,
                                            glasmioPuffPressSpring(releaseLongDp),
                                            velocityOverride = max(buoyancy.velocity, 3.0f),
                                        )
                                    }
                                    val holdDelayMs = (130L - heldMs).coerceIn(45L, 130L)
                                    puffReleaseJobRef[0]?.cancel()
                                    puffReleaseJobRef[0] = puffCoroutineScope.launch {
                                        delay(holdDelayMs)
                                        buoyancy.springTo(0f, releaseSpring)
                                        puffReleaseJobRef[0] = null
                                    }
                                } else {
                                    buoyancy.springTo(0f, releaseSpring)
                                }
                            } else {
                                buoyancy.springTo(0f, releaseSpring)
                            }

                            if (committed && finalIdx != null) {
                                if (finalIdx != currentSelected) {
                                    performConfirmHaptic()
                                } else {
                                    performTickHaptic()
                                }
                                onSelected(finalIdx)
                            }
                        }
                    }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                // 外部未选中图标文字层（静止时跳过 clipPath 离屏裁切，保留语义节点 count = 2）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            if (isLensSettledAtRestNow() || compactProgressState.value > 0.005f) {
                                this@drawWithContent.drawContent()
                            } else {
                                val rawLensRect = computeLensRectPx(expandedPillWidthState.value.toPx())
                                val liftVal = lift.value.coerceIn(0f, 1f)
                                val padX = if (liftVal > 0.05f) 1.5.dp.toPx() * liftVal else 0f
                                val punchRect = if (padX > 0.1f) {
                                    Rect(
                                        left = rawLensRect.left - padX,
                                        top = rawLensRect.top,
                                        right = rawLensRect.right + padX,
                                        bottom = rawLensRect.bottom,
                                    )
                                } else {
                                    rawLensRect
                                }
                                val r = punchRect.height / 2f
                                cachedInactiveClipPath.reset()
                                cachedInactiveClipPath.addRoundRect(RoundRect(punchRect, CornerRadius(r, r)))
                                clipPath(cachedInactiveClipPath, clipOp = ClipOp.Difference) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        }
                        .padding(
                            horizontal = (BAR_PADDING_DP * 2f).dp,
                            vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        destinations.forEachIndexed { idx, dest ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val rawT = compactProgressState.value
                                        val t = rawT.coerceIn(0f, 1f)
                                        val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                                        val count = destinations.size.coerceAtLeast(1)
                                        val rowW = if (useZeroLayoutOrbMorph) {
                                            maxWidthState.value.toPx()
                                        } else {
                                            expandedPillWidthState.value.toPx()
                                        }
                                        val expandedW = expandedPillWidthState.value.toPx()
                                        val layoutCenterX = padPx * 2f + ((idx + 0.5f) / count) * (rowW - padPx * 4f)
                                        val expandedCenterX = padPx * 2f + ((idx + 0.5f) / count) * (expandedW - padPx * 4f)
                                        if (t <= 0.0005f) {
                                            renderEffect = null
                                            val bloomW = if (rawT < -0.0005f) animatedPillWidthState.value.toPx() else expandedW
                                            val bloomCenterX = padPx * 2f + ((idx + 0.5f) / count) * (bloomW - padPx * 4f)
                                            translationX = bloomCenterX - layoutCenterX
                                            translationY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                            scaleX = 1f
                                            scaleY = 1f
                                            alpha = 1f
                                        } else {
                                            val livePillW = animatedPillWidthState.value.toPx()
                                            val orbW = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw.coerceIn(-0.10f, 1.10f)).dp.toPx()
                                            val orbCenterX = orbW * 0.5f
                                            val u = smoothstep01(0f, 0.85f, t)
                                            val maxInsideX = (livePillW - 14.dp.toPx()).coerceAtLeast(orbCenterX)
                                            val compressedCenterX = (orbCenterX + (expandedCenterX - orbCenterX) * (1f - 0.58f * u))
                                                .coerceAtMost(maxInsideX)
                                            translationX = compressedCenterX - layoutCenterX
                                            translationY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                            val s = 1f - 0.26f * u
                                            scaleX = s
                                            scaleY = s
                                            val blurT = smoothstep01(0.05f, 0.66f, t)
                                            val blurIdx = (blurT * 11f).roundToInt().coerceIn(0, 16)
                                            renderEffect = if (t >= 0.72f) null else compactBlurSteps[blurIdx]
                                            alpha = (1f - smoothstep01(0.08f, 0.72f, t)).coerceIn(0f, 1f)
                                        }
                                    }
                                    .drawWithContent {
                                        val t = compactProgressState.value.coerceIn(0f, 1f)
                                        val isSettledOrCompact = isLensSettledAtRestNow() || t > 0.005f
                                        if (t > 0.74f || (isSettledOrCompact && idx == safeSelectedState.value)) {
                                            return@drawWithContent
                                        }
                                        this@drawWithContent.drawContent()
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                val baseSlotTintProvider: () -> Color = {
                                    if (idx == safeSelectedState.value) {
                                        val lt = lift.value.coerceIn(0f, 1f)
                                        if (lt >= 0.995f) {
                                            inactiveTintResolver()
                                        } else {
                                            lerpColor(activeTintResolver(), inactiveTintResolver(), lt)
                                        }
                                    } else {
                                        inactiveTintResolver()
                                    }
                                }
                                val baseSlotLabelColor = remember(idx, activeTintResolver, inactiveLabelColorProducer) {
                                    ColorProducer {
                                        if (idx == safeSelectedState.value) {
                                            val lt = lift.value.coerceIn(0f, 1f)
                                            if (lt >= 0.995f) {
                                                inactiveLabelColorProducer()
                                            } else {
                                                lerpColor(activeTintResolver(), inactiveLabelColorProducer(), lt)
                                            }
                                        } else {
                                            inactiveLabelColorProducer()
                                        }
                                    }
                                }
                                LiquidDockTabIcon(
                                    idx = idx,
                                    dest = dest,
                                    safeSelectedState = safeSelectedState,
                                    tintProvider = baseSlotTintProvider,
                                    modifier = Modifier.size(23.dp),
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                BasicText(
                                    text = dest.label,
                                    style = inactiveLabelStyle,
                                    color = baseSlotLabelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer {
                                        val t = compactProgressState.value.coerceIn(0f, 1f)
                                        if (t > 0.0005f) {
                                            alpha = (1f - smoothstep01(0.02f, 0.68f, t)).coerceIn(0f, 1f)
                                            translationY = 2.5.dp.toPx() * t
                                        } else {
                                            alpha = 1f
                                            translationY = 0f
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // 内部聚焦选中层：
                // - 静止态零离屏直绘当前高亮项；
                // - 抬升态（Kyant0 路径）将全行活跃主题色图标与文字无裁切录制进 activeIconsLayer，
                //   交由上方 LiquidDockDropletOverlay 的单次 Kyant0 7 波段凸透镜统一折射、放大与色散，
                //   同时在抬升/回落过渡区间（t < 0.985）直接同层补绘未折射高亮图标，彻底消除帧间闪烁与首帧空层！
                val cachedBridgeLayerPaint = remember { androidx.compose.ui.graphics.Paint() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            activeIconsCoordsState.value = coords
                        }
                        .drawWithContent {
                            val t = lift.value.coerceIn(0f, 1f)
                            val liftedKyant = useKyantDockDroplet &&
                                !isDockGlassSuspended &&
                                isLensLiftedState.value &&
                                t > 0.005f
                            if (liftedKyant) {
                                val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                if (sz.width > 0 && sz.height > 0) {
                                    val sel = safeSelectedState.value
                                    val darkB = (darkSurfaceFracState.value.coerceIn(0f, 1f) * 20f).roundToInt()
                                    val accentB = (settingsAccentFracState.value.coerceIn(0f, 1f) * 16f).roundToInt()
                                    val tintA = (palette.accentText.toArgb() * 31) + accentB
                                    if (!activeIconsRecordCache.recorded ||
                                        activeIconsRecordCache.size != sz ||
                                        activeIconsRecordCache.selectedIdx != sel ||
                                        activeIconsRecordCache.darkBucket != darkB ||
                                        activeIconsRecordCache.tintArgb != tintA ||
                                        activeIconsRecordCache.appIsLight != appIsLight
                                    ) {
                                        activeIconsLayer.record(size = sz) {
                                            this@drawWithContent.drawContent()
                                        }
                                        activeIconsRecordCache.recorded = true
                                        activeIconsRecordCache.size = sz
                                        activeIconsRecordCache.selectedIdx = sel
                                        activeIconsRecordCache.darkBucket = darkB
                                        activeIconsRecordCache.tintArgb = tintA
                                        activeIconsRecordCache.appIsLight = appIsLight
                                    }
                                    // In-place seamless unrefracted bridge while Kyant0 droplet alpha
                                    // ramps 0 -> 1 on tap-lift and 1 -> 0 on tap-land (0..0.25 fast optical handoff):
                                    // guarantees 100% icon opacity with ZERO blink and skips completely for t >= 0.25.
                                    if (t < 0.25f) {
                                        val bridgeAlpha = (1f - t / 0.25f).coerceIn(0f, 1f)
                                        val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                        if (lensRectPx.width > 1f && lensRectPx.height > 1f && bridgeAlpha > 0.005f) {
                                            val r = lensRectPx.height * 0.5f
                                            cachedActiveClipPath.reset()
                                            cachedActiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                            clipPath(cachedActiveClipPath, clipOp = ClipOp.Intersect) {
                                                if (bridgeAlpha >= 0.99f) {
                                                    drawLayer(activeIconsLayer)
                                                } else {
                                                    cachedBridgeLayerPaint.alpha = bridgeAlpha
                                                    drawContext.canvas.saveLayer(lensRectPx, cachedBridgeLayerPaint)
                                                    drawLayer(activeIconsLayer)
                                                    drawContext.canvas.restore()
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                activeIconsRecordCache.recorded = false
                                if (isLensSettledAtRestNow() || compactProgressState.value > 0.005f) {
                                    this@drawWithContent.drawContent()
                                } else {
                                    val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                    val r = lensRectPx.height / 2f
                                    cachedActiveClipPath.reset()
                                    cachedActiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
                                    clipPath(cachedActiveClipPath, clipOp = ClipOp.Intersect) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = (BAR_PADDING_DP * 2f).dp,
                                vertical = (LENS_OVERFLOW_PAD_DP + BAR_PADDING_DP).dp,
                            ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            destinations.forEachIndexed { idx, dest ->
                                val isCenterAnchorDest = idx == if (destinations.size >= 4) 2 else destinations.size / 2
                                val labelHeightPxState = remember(idx) { mutableFloatStateOf(0f) }
                                val columnCenterXPxState = remember(idx) { mutableFloatStateOf(0f) }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .onPlaced { coords ->
                                            columnCenterXPxState.floatValue =
                                                coords.positionInParent().x + coords.size.width * 0.5f
                                        }
                                        .drawWithContent {
                                            val isSettledOrCompact = isLensSettledAtRestNow() ||
                                                compactProgressState.value > 0.005f
                                            if (!isSettledOrCompact || idx == safeSelectedState.value) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                        .graphicsLayer {
                                            val rawT = compactProgressState.value
                                            val t = rawT.coerceIn(0f, 1f)
                                            val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                                            val useAgslZoom = useKyantDockDroplet
                                            val magnifyScale = if (useAgslZoom || t > 0.005f) {
                                                1f
                                            } else {
                                                1f + LENS_MAGNIFY * lift.value.coerceIn(0f, 1.08f)
                                            }
                                            renderEffect = null
                                            alpha = 1f
                                            scaleX = magnifyScale
                                            scaleY = magnifyScale
                                            val count = destinations.size.coerceAtLeast(1)
                                            val rowW = if (useZeroLayoutOrbMorph) {
                                                maxWidthState.value.toPx()
                                            } else {
                                                expandedPillWidthState.value.toPx()
                                            }
                                            val expandedW = expandedPillWidthState.value.toPx()
                                            val padIntPx = (BAR_PADDING_DP * 2f).dp.roundToPx().toFloat()
                                            val measuredColCenter = columnCenterXPxState.floatValue
                                            val layoutCenterX = if (measuredColCenter > 0.5f) {
                                                padIntPx + measuredColCenter
                                            } else {
                                                padPx * 2f + ((idx + 0.5f) / count) * (rowW - padPx * 4f)
                                            }
                                            val expandedCenterX = padPx * 2f + ((idx + 0.5f) / count) * (expandedW - padPx * 4f)
                                            if (t <= 0.0005f) {
                                                val bloomW = if (rawT < -0.0005f) animatedPillWidthState.value.toPx() else expandedW
                                                val bloomCenterX = padPx * 2f + ((idx + 0.5f) / count) * (bloomW - padPx * 4f)
                                                translationX = bloomCenterX - layoutCenterX
                                                translationY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                            } else {
                                                val livePillW = animatedPillWidthState.value.toPx()
                                                val orbW = (BAR_HEIGHT_DP + (MINI_DOCK_HEIGHT.value - BAR_HEIGHT_DP) * shrinkRaw).dp.toPx()
                                                val orbCenterX = minOf(orbW * 0.5f, livePillW * 0.5f)
                                                val desiredCenterX = expandedCenterX * (1f - t) + orbCenterX * t
                                                translationX = desiredCenterX - layoutCenterX
                                                translationY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f * shrinkRaw).dp.toPx()
                                            }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    LiquidDockTabIcon(
                                        idx = idx,
                                        dest = dest,
                                        safeSelectedState = safeSelectedState,
                                        tintProvider = activeTintResolver,
                                        modifier = Modifier
                                            .size(23.dp)
                                            .graphicsLayer {
                                                val t = compactProgressState.value.coerceIn(0f, 1f)
                                                if (t > 0.0005f) {
                                                    val shrinkRaw = (feedCompactShrinkState?.value ?: 0f).coerceIn(-0.10f, 1.10f)
                                                    val centerU = smoothstep01(0.04f, 0.76f, t)
                                                    val iconScale = (1f - 0.13f * shrinkRaw).coerceIn(0.80f, 1.06f)
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                    // Exact geometric vertical centering from actual measured BasicText height
                                                    // (accounts for CJK includeFontPadding & system fontScale) while preserving
                                                    // Material's optical 24x24 visual-mass grid alignment:
                                                    val measuredLabelPx = labelHeightPxState.floatValue.takeIf { it > 1f }
                                                        ?: 12.dp.toPx()
                                                    translationX = 0f
                                                    translationY = (2.dp.toPx() + measuredLabelPx) * 0.5f * centerU
                                                } else {
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                    translationX = 0f
                                                    translationY = 0f
                                                }
                                            }
                                            .then(
                                                if (isCenterAnchorDest && onCenterDestinationCenterXChanged != null) {
                                                    Modifier.onGloballyPositioned { coords ->
                                                        val orbSettled = orbRevealState.value <= 0.01f || orbRevealState.value >= 0.99f
                                                        if (orbSettled &&
                                                            abs(stretch.value) <= 0.5f &&
                                                            slideProgressState.value <= 0.01f &&
                                                            compactProgressState.value <= 0.01f &&
                                                            !currentBatchMode
                                                        ) {
                                                            onCenterDestinationCenterXChanged(coords.boundsInRoot().center.x)
                                                        }
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    BasicText(
                                        text = dest.label,
                                        style = activeLabelStyle,
                                        color = activeLabelColorProducer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .onSizeChanged { labelHeightPxState.floatValue = it.height.toFloat() }
                                            .graphicsLayer {
                                                val t = compactProgressState.value.coerceIn(0f, 1f)
                                                if (t > 0.0005f) {
                                                    val labelFade = 1f - smoothstep01(0.02f, 0.68f, t)
                                                    alpha = labelFade
                                                    val ls = 1f - 0.16f * smoothstep01(0f, 0.70f, t)
                                                    scaleX = ls
                                                    scaleY = ls
                                                    translationY = 2.5.dp.toPx() * t
                                                    val lblBlurIdx = (smoothstep01(0.04f, 0.64f, t) * 6f).roundToInt().coerceIn(0, 16)
                                                    renderEffect = if (labelFade <= 0.005f) null else compactBlurSteps[lblBlurIdx]
                                                } else {
                                                    alpha = 1f
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                    translationY = 0f
                                                    renderEffect = null
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        // Transparent clickable hit target over the compacted left orb (zero duplicate icon drawn!).
        if (compactOrbInteractive) {
            val compactInteraction = remember { MutableInteractionSource() }
            val compactOrbSizeDp = androidx.compose.ui.unit.lerp(
                BAR_HEIGHT_DP.dp,
                MINI_DOCK_HEIGHT,
                feedCompactShrinkState?.value?.coerceIn(0f, 1f) ?: 0f,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = compactOrbSizeDp, height = BAR_HEIGHT_DP.dp)
                    .graphicsLayer {
                        val shrinkT = feedCompactShrinkState?.value?.coerceIn(0f, 1f) ?: 0f
                        translationY = ((BAR_HEIGHT_DP - MINI_DOCK_HEIGHT.value) * 0.5f).dp.toPx() * shrinkT
                    }
                    .semantics {
                        contentDescription = "展开导航栏"
                        role = Role.Button
                    }
                    .clickable(
                        interactionSource = compactInteraction,
                        indication = null,
                        enabled = compactOrbInteractive,
                        onClick = {
                            performConfirmHaptic()
                            buoyancy.springTo(
                                0f,
                                compactExpandPuffSpring,
                                velocityOverride = 3.4f,
                            )
                            val expandAction = latestOnExpandFromCompact.value
                                ?: audiobookCompactState?.onExpandFromCompactOrb
                            expandAction?.invoke()
                        },
                    ),
            )
        }
    }
}

@Composable
internal fun LiquidDockTabIcon(
    idx: Int,
    dest: DockDestination,
    safeSelectedState: State<Int>,
    tintProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    val isSelected = idx == safeSelectedState.value
    LiquidDockVectorTintIcon(
        imageVector = if (isSelected) dest.filled else dest.outlined,
        contentDescription = dest.label,
        tintProvider = tintProvider,
        modifier = modifier,
    )
}
