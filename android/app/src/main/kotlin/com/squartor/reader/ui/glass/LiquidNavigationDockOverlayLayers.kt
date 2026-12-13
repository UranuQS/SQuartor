package com.squartor.reader.ui.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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

internal class LiquidDockTouchState {
    var glowAt: Offset = Offset.Zero
    var pressedIndex: Int? = null
    var dropping: Boolean = false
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
    slideProgressState: State<Float>,
    animatedPillWidthState: State<Dp>,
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
    buoyancyReboundSpring: SpringSpec,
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
    powerSave: Boolean,
    lensContentShader: RuntimeShader?,
    onCenterDestinationCenterXChanged: ((Float) -> Unit)?,
    latestOnExpandFromCompact: State<(() -> Unit)?>,
    audiobookCompactState: AudiobookDockCompactState?,
) {
    val showExpandedTabs by remember {
        derivedStateOf { compactProgressState.value < 0.96f }
    }
    val showCompactOrbIcon by remember {
        derivedStateOf { compactProgressState.value > 0.20f }
    }
    val compactOrbInteractive by remember {
        derivedStateOf {
            !effectiveHiddenState.value &&
                isSlideVisible &&
                compactProgressState.value > 0.45f
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        if (showExpandedTabs) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = compactProgressState.value.coerceIn(0f, 1f)
                        if (t > 0.001f) {
                            val f = (1f - t * 2.2f).coerceIn(0f, 1f)
                            alpha = f
                            val s = 0.86f + 0.14f * f
                            scaleX = s
                            scaleY = s
                        } else {
                            alpha = 1f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    }
                    .pointerInput(destinations.size, effectiveHidden, batchMode) {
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

                            fun livePositionAt(xPx: Float): Float {
                                val pos = (xPx - liveTrackStartX) / livePitchPx - 0.5f
                                if (pos < 0f) return rubberBand(pos, OVERDRAG)
                                if (pos > lastIndex) return lastIndex + rubberBand(pos - lastIndex, OVERDRAG)
                                return pos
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
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var dragging = false
                            var abortedByVerticalGesture = false
                            var lastX = startX
                            var wasOverdragging = false
                            var wasLimitReached = false

                            val initialIdx = liveIndexAt(livePositionAt(startX))
                            touchState.pressedIndex = initialIdx
                            touchState.dropping = false
                            onDragScrubbingChanged(false)
                            touchState.glowAt = down.position
                            glowSpread.jumpTo(0f)
                            glow.springTo(1f, glowInSpring)
                            if (allowTapDropletLiftState.value) {
                                lift.springTo(1f, liftUpSpring)
                            }
                            buoyancy.springTo(1f, pressSpring)
                            lens.springTo(initialIdx.toFloat(), travelSpring)

                            var pointerId = down.id
                            var committed = true
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                                if (change == null) {
                                    committed = false
                                    break
                                }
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
                                            lift.springTo(1f, liftUpSpring)
                                        }
                                        swell.springTo(1f, pressSpring)
                                        buoyancy.springTo(0f, pressSpring)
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
                                    stretch.springTo(
                                        rubberBand(overshoot, maxPullPx),
                                        trackSpring,
                                    )

                                    val isAtLimit = abs(stretch.value) >= maxPullPx * 0.90f
                                    if (isAtLimit && !wasLimitReached) {
                                        wasLimitReached = true
                                        performLimitHaptic()
                                    } else if (!isAtLimit && wasLimitReached) {
                                        wasLimitReached = false
                                    }

                                    val pos = livePositionAt(dx)
                                    lens.springTo(pos, followSpring)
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
                                touchState.dropping = true
                                onDragScrubbingChanged(false)
                                lens.springTo(safeSelectedState.value.toFloat(), travelSpring)
                                lift.springTo(0f, liftDownSpring)
                                glow.springTo(0f, glowOutSpring)
                                glowSpread.springTo(1f, glowOutSpring)
                                stretch.springTo(0f, pressSpring)
                                swell.springTo(0f, pressSpring)
                                buoyancy.springTo(0f, pressSpring)
                                return@awaitEachGesture
                            }

                            val currentPressed = touchState.pressedIndex
                            var releaseVelocityOverride: Float? = null
                            if (dragging && currentPressed != null && committed) {
                                val vx = tracker.calculateVelocity().x
                                val velSlots = (vx / livePitchPx).coerceIn(-12f, 12f)
                                val endPos = livePositionAt(lastX)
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
                            lens.springTo(settleIdx.toFloat(), travelSpring, velocityOverride = releaseVelocityOverride)
                            if (lift.value >= LIFT_SNAP && abs(lens.target - lens.value) <= LIFT_RELEASE) {
                                touchState.dropping = false
                                lift.springTo(0f, liftDownSpring)
                            }
                            glow.springTo(0f, glowOutSpring)
                            glowSpread.springTo(1f, glowOutSpring)
                            stretch.springTo(0f, pressSpring)
                            swell.springTo(0f, pressSpring)
                            // iOS Dock Z 轴沉浮回弹：按下压入景深（~0.965x），松手向屏幕外弹性浮起过冲（~1.022x）后稳落 1.0x
                            buoyancy.springTo(
                                0f,
                                buoyancyReboundSpring,
                                velocityOverride = if (committed && !dragging) -2.8f else 0f,
                            )

                            if (committed && finalIdx != null) {
                                if (finalIdx != currentSelected) {
                                    performConfirmHaptic()
                                } else {
                                    performTickHaptic()
                                }
                                onSelected(finalIdx)
                            }
                        }
                    },
            ) {
                // 外部未选中图标文字层（静止时跳过 clipPath 离屏裁切，保留语义节点 count = 2）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            if (isLensSettledAtRestNow()) {
                                this@drawWithContent.drawContent()
                            } else {
                                val lensRectPx = computeLensRectPx(animatedPillWidthState.value.toPx())
                                val r = lensRectPx.height / 2f
                                cachedInactiveClipPath.reset()
                                cachedInactiveClipPath.addRoundRect(RoundRect(lensRectPx, CornerRadius(r, r)))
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
                                        if (useZeroLayoutOrbMorph) {
                                            val deltaW = animatedPillWidthState.value.toPx() - maxWidthState.value.toPx()
                                            translationX = ((idx + 0.5f) / destinations.size.coerceAtLeast(1)) * deltaW
                                        } else {
                                            translationX = 0f
                                        }
                                    }
                                    .drawWithContent {
                                        if (!(isLensSettledAtRestNow() && idx == safeSelectedState.value)) {
                                            this@drawWithContent.drawContent()
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                LiquidDockTabIcon(
                                    idx = idx,
                                    dest = dest,
                                    safeSelectedState = safeSelectedState,
                                    tintProvider = inactiveTintResolver,
                                    modifier = Modifier.size(23.dp),
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                BasicText(
                                    text = dest.label,
                                    style = inactiveLabelStyle,
                                    color = inactiveLabelColorProducer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
                                    // ramps 0 -> 1 on tap-lift and 1 -> 0 on tap-land: guarantees 100%
                                    // icon opacity with ZERO cross-sibling layer race and ZERO blink,
                                    // and skips completely during full drag (t >= 0.985) for 0ms cost.
                                    if (t < 0.985f) {
                                        val bridgeAlpha = ((1f - t) / 0.28f).coerceIn(0f, 1f)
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
                                if (isLensSettledAtRestNow()) {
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
                            .then(
                                if (!useKyantDockDroplet &&
                                    !powerSave &&
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    lensContentShader != null &&
                                    isDragScrubbing
                                ) {
                                    Modifier.graphicsLayer {
                                        val lifted = lift.value.coerceIn(0f, 1.08f)
                                        val lensRectPx = computeLensRectPx(size.width)
                                        if (lifted > 0.005f &&
                                            lensRectPx.width > 1f &&
                                            lensRectPx.height > 1f
                                        ) {
                                            lensContentShader.setFloatUniform("uLensOrigin", lensRectPx.left, lensRectPx.top)
                                            lensContentShader.setFloatUniform("uLensSize", lensRectPx.width, lensRectPx.height)
                                            lensContentShader.setFloatUniform("uLift", lifted)
                                            lensContentShader.setFloatUniform("uIsDark", darkSurfaceFracState.value.coerceIn(0f, 1f))
                                            lensContentShader.setFloatUniform("uDensity", this.density)
                                            renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                lensContentShader,
                                                "uTexture",
                                            ).asComposeRenderEffect()
                                        } else {
                                            renderEffect = null
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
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
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .drawWithContent {
                                            if (!isLensSettledAtRestNow() || idx == safeSelectedState.value) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                        .graphicsLayer {
                                            val useAgslZoom = !powerSave &&
                                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                (useKyantDockDroplet || (lensContentShader != null && isDragScrubbing))
                                            val magnifyScale = if (useAgslZoom) {
                                                1f
                                            } else {
                                                1f + LENS_MAGNIFY * lift.value.coerceIn(0f, 1.08f)
                                            }
                                            scaleX = magnifyScale
                                            scaleY = magnifyScale
                                            if (useZeroLayoutOrbMorph) {
                                                val deltaW = animatedPillWidthState.value.toPx() - maxWidthState.value.toPx()
                                                translationX = ((idx + 0.5f) / destinations.size.coerceAtLeast(1)) * deltaW
                                            } else {
                                                translationX = 0f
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
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showCompactOrbIcon) {
            val compactDest = destinations[safeSelectedState.value]
            val compactInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(BAR_HEIGHT_DP.dp)
                    .graphicsLayer {
                        val f = ((compactProgressState.value - 0.30f) / 0.55f).coerceIn(0f, 1f)
                        alpha = f
                        val s = 0.72f + 0.28f * f
                        scaleX = s
                        scaleY = s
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
                                buoyancyReboundSpring,
                                velocityOverride = -2.8f,
                            )
                            val expandAction = latestOnExpandFromCompact.value
                                ?: audiobookCompactState?.onExpandFromCompactOrb
                            expandAction?.invoke()
                        },
                    ),
            ) {
                LiquidDockVectorTintIcon(
                    imageVector = compactDest.filled,
                    contentDescription = null,
                    tintProvider = activeTintResolver,
                    modifier = Modifier.size(24.dp),
                )
            }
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
