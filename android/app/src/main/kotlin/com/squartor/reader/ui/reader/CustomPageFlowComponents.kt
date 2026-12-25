package com.squartor.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun rememberCustomCoverShadowBrushes(): Pair<Brush, Brush> {
    val ltr = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.26f),
                Color.Black.copy(alpha = 0.09f),
                Color.Transparent,
            ),
            startX = 0f,
            endX = 1f,
        )
    }
    val rtl = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.09f),
                Color.Black.copy(alpha = 0.26f),
            ),
            startX = 0f,
            endX = 1f,
        )
    }
    return ltr to rtl
}

/**
 * Shared 1:1 Cover-mode page transform for Fixed-Layout EPUB & PDF HorizontalPagers:
 * keeps the next page stationary underneath while the outgoing page slides off cleanly
 * with zero per-frame recomposition.
 */
internal fun Modifier.customPagedCoverPageTurn(
    readingFlow: ReadingFlowMode,
    pagerState: PagerState,
    pageIndex: Int,
    isRtl: Boolean,
    backgroundColor: Color,
): Modifier {
    if (readingFlow != ReadingFlowMode.cover) {
        return this.background(backgroundColor)
    }
    val coverSign = if (isRtl) -1f else 1f
    val staticPageZ = (10000 - pageIndex).toFloat()
    return this
        .zIndex(staticPageZ)
        .graphicsLayer {
            val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                .coerceIn(-1f, 1f)
            translationX = if (pageOffset < 0f) pageOffset * size.width * coverSign else 0f
            scaleX = 1f
            scaleY = 1f
        }
        .background(backgroundColor)
}

/**
 * Shared 1:1 Cover-mode directional cast shadow + page edge hairline drawn over the
 * stationary lower page in Fixed-Layout EPUB & PDF HorizontalPagers.
 */
internal fun Modifier.customPagedCoverOverlay(
    readingFlow: ReadingFlowMode,
    pagerState: PagerState,
    pageIndex: Int,
    isRtl: Boolean,
    density: Float,
    edgeTextColor: Color,
    coverShadowBrush: Brush,
    coverShadowBrushRtl: Brush,
): Modifier {
    if (readingFlow != ReadingFlowMode.cover) return this
    return this.drawWithContent {
        drawContent()
        val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1f, 1f)
        if (pageOffset < -0.002f && pageOffset > -0.998f) {
            val turnProgress = (1f + pageOffset).coerceIn(0f, 1f)
            val fadeFactor = (1f - turnProgress * 0.25f).coerceIn(0.2f, 1f)
            val shadowW = (34f * density).coerceAtLeast(16f)
            drawRect(color = Color.Black.copy(alpha = 0.13f * (-pageOffset)))
            if (!isRtl) {
                val upperRightX = (size.width * (-pageOffset)).coerceIn(0f, size.width)
                val shadowEnd = (upperRightX + shadowW).coerceAtMost(size.width)
                if (shadowEnd > upperRightX) {
                    val visibleRatio = ((shadowEnd - upperRightX) / shadowW).coerceIn(0f, 1f)
                    withTransform({
                        translate(left = upperRightX, top = 0f)
                        scale(scaleX = shadowW, scaleY = 1f, pivot = Offset.Zero)
                    }) {
                        drawRect(
                            brush = coverShadowBrush,
                            topLeft = Offset.Zero,
                            size = Size(visibleRatio, size.height),
                            alpha = fadeFactor,
                        )
                    }
                }
            } else {
                val upperLeftEdgeX = (size.width * (1f + pageOffset)).coerceIn(0f, size.width)
                val shadowStart = (upperLeftEdgeX - shadowW).coerceAtLeast(0f)
                if (upperLeftEdgeX > shadowStart) {
                    val visibleRatio = ((upperLeftEdgeX - shadowStart) / shadowW).coerceIn(0f, 1f)
                    withTransform({
                        translate(left = shadowStart, top = 0f)
                        scale(scaleX = shadowW, scaleY = 1f, pivot = Offset.Zero)
                    }) {
                        drawRect(
                            brush = coverShadowBrushRtl,
                            topLeft = Offset(1f - visibleRatio, 0f),
                            size = Size(visibleRatio, size.height),
                            alpha = fadeFactor,
                        )
                    }
                }
            }
        } else if (pageOffset > 0.002f && pageOffset < 0.998f) {
            val edgeW = (1.2f * density).coerceAtLeast(1f)
            drawRect(
                color = edgeTextColor.copy(alpha = 0.12f),
                topLeft = Offset(if (isRtl) 0f else (size.width - edgeW).coerceAtLeast(0f), 0f),
                size = Size(edgeW, size.height),
            )
        }
    }
}

/**
 * Shared 144Hz 2D Bezier Curl Stage for bitmap-backed custom page readers (Fixed-Layout EPUB & PDF).
 * Reuses [ReaderCurlController] and [CurlPageGeometry] 1:1 with the reflowable reader so corner-drag,
 * horizontal roll, backface reflection, cylindrical lighting, and directional cast shadows match exactly.
 */
@Composable
internal fun CustomBitmapCurlPageStage(
    curlController: ReaderCurlController,
    totalPages: Int,
    overlayActive: Boolean,
    isRtl: Boolean,
    readerPaper: ReaderPalette,
    contentVersion: Int,
    modifier: Modifier = Modifier,
    pageContent: @Composable (pageIndex: Int) -> Unit,
) {
    val currentOverlayActive by rememberUpdatedState(overlayActive)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val safeTotal = totalPages.coerceAtLeast(1)
    curlController.totalSlots = safeTotal
    curlController.isAtBookStart = true
    curlController.isAtBookEnd = true

    val currentSlotIdx = curlController.currentSlot.coerceIn(0, safeTotal - 1)
    val activeFrontSlotIdx: Int
    val activeUnderSlotIdx: Int?
    if (curlController.isCurling) {
        val base = curlController.curlBaseSlot.coerceIn(0, safeTotal - 1)
        if (curlController.isForwardCurl) {
            activeFrontSlotIdx = base
            activeUnderSlotIdx = (base + 1).takeIf { it in 0 until safeTotal }
        } else {
            activeFrontSlotIdx = (base - 1).coerceAtLeast(0)
            activeUnderSlotIdx = base
        }
    } else {
        activeFrontSlotIdx = currentSlotIdx
        activeUnderSlotIdx = null
    }

    val frontLayer = rememberGraphicsLayer()
    val underLayer = rememberGraphicsLayer()
    val layerCache = remember {
        object {
            var frontSlot = -1
            var underSlot = -1
            var frontSize = IntSize.Zero
            var underSize = IntSize.Zero
            var frontVersion = -1
            var underVersion = -1
            var frontBgValue = 0UL
            var underBgValue = 0UL
        }
    }

    LaunchedEffect(curlController.isCurling) {
        if (!curlController.isCurling) {
            layerCache.frontSlot = -1
            layerCache.underSlot = -1
            delay(1500L)
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }
    DisposableEffect(frontLayer, underLayer) {
        onDispose {
            frontLayer.compositingStrategy = LayerCompositingStrategy.Auto
            underLayer.compositingStrategy = LayerCompositingStrategy.Auto
        }
    }

    val isDarkPaper = readerPaper.background.luminance() < 0.5f
    val curlRegionPath = remember { Path() }
    val backfacePath = remember { Path() }
    val reflectionMatrix = remember { Matrix() }
    val backfaceTint = remember(readerPaper.background, isDarkPaper) {
        if (isDarkPaper) {
            lerp(readerPaper.background, Color(0xFF23252C), 0.62f)
        } else {
            lerp(readerPaper.background, Color(0xFFE6E1D6), 0.30f)
        }
    }
    val bookEdgeBackdropColor = remember(readerPaper.background, isDarkPaper) {
        lerp(
            readerPaper.background,
            if (isDarkPaper) Color(0xFF0A0B0D) else Color(0xFFDAD5CB),
            0.65f,
        )
    }
    val underCastShadowBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.55f),
                0.30f to Color.Black.copy(alpha = 0.24f),
                0.70f to Color.Black.copy(alpha = 0.06f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.32f),
                0.30f to Color.Black.copy(alpha = 0.14f),
                0.70f to Color.Black.copy(alpha = 0.03f),
                1.0f to Color.Transparent,
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val backfaceRollBrush = remember(isDarkPaper) {
        if (isDarkPaper) {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.14f),
                0.38f to Color.Transparent,
                0.72f to Color.White.copy(alpha = 0.035f),
                0.90f to Color.Black.copy(alpha = 0.16f),
                1.0f to Color.Black.copy(alpha = 0.42f),
                startX = 0f,
                endX = 1f,
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.Black.copy(alpha = 0.08f),
                0.42f to Color.Transparent,
                0.74f to Color.White.copy(alpha = 0.22f),
                0.90f to Color.Black.copy(alpha = 0.10f),
                1.0f to Color.Black.copy(alpha = 0.28f),
                startX = 0f,
                endX = 1f,
            )
        }
    }
    val foldEdgeShadowBrush = remember(isDarkPaper) {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = if (isDarkPaper) 0.16f else 0.12f),
            startX = 0f,
            endX = 1f,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                curlController.viewportWidth = sz.width.toFloat()
                curlController.viewportHeight = sz.height.toFloat()
            }
            .drawBehind {
                val overscroll = curlController.boundaryOverscrollX
                if (!curlController.isCurling && overscroll > 0.5f) {
                    if (isRtl) {
                        val edgeLeft = (size.width - overscroll - 4f).coerceAtLeast(0f)
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset(edgeLeft, 0f),
                            size = Size(overscroll + 4f, size.height),
                        )
                    } else {
                        drawRect(
                            color = bookEdgeBackdropColor,
                            topLeft = Offset.Zero,
                            size = Size(overscroll + 4f, size.height),
                        )
                        drawRect(
                            brush = foldEdgeShadowBrush,
                            topLeft = Offset((overscroll - 14.dp.toPx()).coerceAtLeast(0f), 0f),
                            size = Size(14.dp.toPx().coerceAtMost(overscroll), size.height),
                        )
                    }
                }
            }
            .pointerInput(curlController) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (currentOverlayActive) return@awaitEachGesture
                    val startPos = down.position
                    val rtlOnDown = currentIsRtl
                    fun mapPoint(p: Offset): Offset =
                        if (rtlOnDown) Offset(size.width.toFloat() - p.x, p.y) else p
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, startPos)
                    var dragging = false
                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) {
                            if (dragging) curlController.finishInteractiveDrag(0f)
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null) {
                            if (dragging) curlController.finishInteractiveDrag(0f)
                            break
                        }
                        if (!dragging && change.isConsumed) break
                        pointerId = change.id
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        if (!change.pressed) {
                            if (dragging) {
                                change.consume()
                                val rawVel = tracker.calculateVelocity().x
                                curlController.finishInteractiveDrag(if (rtlOnDown) -rawVel else rawVel)
                            }
                            break
                        }
                        if (!dragging) {
                            val dist = hypot(dx, dy)
                            if (dist > touchSlop * 0.75f) {
                                if (abs(dx) >= abs(dy) * 0.35f) {
                                    val forward = if (abs(dx) >= 4f) {
                                        if (rtlOnDown) dx > 0f else dx < 0f
                                    } else {
                                        if (rtlOnDown) startPos.x < size.width * 0.5f else startPos.x >= size.width * 0.5f
                                    }
                                    val started = curlController.startInteractiveDrag(
                                        forward = forward,
                                        startOffset = mapPoint(startPos),
                                        initialTouch = mapPoint(change.position),
                                    )
                                    if (started) {
                                        dragging = true
                                        change.consume()
                                    }
                                } else if (abs(dy) > touchSlop * 1.8f && abs(dy) > abs(dx) * 3f) {
                                    break
                                }
                            }
                        } else {
                            change.consume()
                            curlController.updateInteractiveDrag(mapPoint(change.position))
                        }
                    }
                }
            },
    ) {
        if (activeUnderSlotIdx != null && curlController.isCurling) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0f)
                    .drawWithContent {
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx > 0 && hPx > 0) {
                            val sz = IntSize(wPx, hPx)
                            val bgVal = readerPaper.background.value
                            if (
                                layerCache.underSlot != activeUnderSlotIdx ||
                                layerCache.underSize != sz ||
                                layerCache.underVersion != contentVersion ||
                                layerCache.underBgValue != bgVal
                            ) {
                                underLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                underLayer.record(size = sz) {
                                    drawRect(color = readerPaper.background)
                                    this@drawWithContent.drawContent()
                                }
                                layerCache.underSlot = activeUnderSlotIdx
                                layerCache.underSize = sz
                                layerCache.underVersion = contentVersion
                                layerCache.underBgValue = bgVal
                            }
                        }
                    },
            ) {
                key(activeUnderSlotIdx) {
                    pageContent(activeUnderSlotIdx)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .graphicsLayer {
                    translationX = if (!curlController.isCurling) {
                        if (isRtl) -curlController.boundaryOverscrollX else curlController.boundaryOverscrollX
                    } else {
                        0f
                    }
                }
                .drawWithContent {
                    if (!curlController.isCurling) {
                        layerCache.frontSlot = -1
                        layerCache.underSlot = -1
                        drawRect(color = readerPaper.background)
                        this@drawWithContent.drawContent()
                        return@drawWithContent
                    }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 0 && hPx > 0) {
                        val sz = IntSize(wPx, hPx)
                        val bgVal = readerPaper.background.value
                        if (
                            layerCache.frontSlot != activeFrontSlotIdx ||
                            layerCache.frontSize != sz ||
                            layerCache.frontVersion != contentVersion ||
                            layerCache.frontBgValue != bgVal
                        ) {
                            frontLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            frontLayer.record(size = sz) {
                                drawRect(color = readerPaper.background)
                                this@drawWithContent.drawContent()
                            }
                            layerCache.frontSlot = activeFrontSlotIdx
                            layerCache.frontSize = sz
                            layerCache.frontVersion = contentVersion
                            layerCache.frontBgValue = bgVal
                        }
                    }
                },
        ) {
            key(activeFrontSlotIdx) {
                pageContent(activeFrontSlotIdx)
            }
        }

        if (curlController.isCurling) {
            val densityVal = LocalDensity.current.density
            val rimColor = if (isDarkPaper) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .drawBehind {
                        val pts = CurlPageGeometry.compute(
                            width = size.width,
                            height = size.height,
                            touchX = curlController.touchX,
                            touchY = curlController.touchY,
                            cornerY = curlController.activeCornerY,
                            spineReleaseFraction = curlController.spineReleaseFraction,
                        )
                        if (pts == null) {
                            drawLayer(frontLayer)
                            return@drawBehind
                        }
                        CurlPageGeometry.writePaths(
                            pts = pts,
                            curlRegionPath = curlRegionPath,
                            backfacePath = backfacePath,
                        )
                        val vecFx = pts.f.x - pts.a.x
                        val vecFy = pts.f.y - pts.a.y
                        val distAF = hypot(vecFx, vecFy).coerceAtLeast(1f)
                        val ux = vecFx / distAF
                        val uy = vecFy / distAF
                        val centerX = size.width * 0.5f
                        val centerY = size.height * 0.5f
                        val distCenterToCrease = (pts.d.x - centerX) * ux + (pts.d.y - centerY) * uy
                        val creaseAnchorX = centerX + distCenterToCrease * ux
                        val creaseAnchorY = centerY + distCenterToCrease * uy
                        val backfaceDepth = ((pts.d.x - pts.a.x) * ux + (pts.d.y - pts.a.y) * uy)
                            .coerceAtLeast(16f * densityVal)
                        val foldAngleDeg = Math.toDegrees(atan2(vecFy.toDouble(), vecFx.toDouble())).toFloat()
                        val pullStrength = (distAF / (size.width * 0.35f)).coerceIn(0f, 1f)
                        val spanH = hypot(size.width, size.height) * 2.2f
                        val mirrorPivot = Offset(size.width * 0.5f, 0f)

                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPageLayerCorrectly(layer: GraphicsLayer) {
                            if (isRtl) {
                                withTransform({
                                    scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                                }) {
                                    drawLayer(layer)
                                }
                            } else {
                                drawLayer(layer)
                            }
                        }

                        fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCompositeInternal() {
                            clipPath(curlRegionPath, clipOp = ClipOp.Difference) {
                                drawPageLayerCorrectly(frontLayer)
                                val frontShadowW = (14f * densityVal * pullStrength).coerceAtLeast(3f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -frontShadowW, top = -spanH * 0.5f)
                                    scale(scaleX = frontShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = foldEdgeShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            clipPath(curlRegionPath) {
                                if (activeUnderSlotIdx != null) {
                                    drawPageLayerCorrectly(underLayer)
                                } else {
                                    drawRect(color = bookEdgeBackdropColor)
                                }
                                val underShadowW = (36f * densityVal * pullStrength).coerceAtLeast(8f * densityVal)
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -2f * densityVal, top = -spanH * 0.5f)
                                    scale(scaleX = underShadowW, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = underCastShadowBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            clipPath(backfacePath) {
                                drawRect(color = backfaceTint)
                                pts.writeReflectionMatrix(reflectionMatrix.values)
                                withTransform({
                                    transform(reflectionMatrix)
                                }) {
                                    drawPageLayerCorrectly(frontLayer)
                                }
                                drawRect(color = backfaceTint.copy(alpha = if (isDarkPaper) 0.68f else 0.72f))
                                withTransform({
                                    translate(left = creaseAnchorX, top = creaseAnchorY)
                                    rotate(degrees = foldAngleDeg, pivot = Offset.Zero)
                                    translate(left = -backfaceDepth, top = -spanH * 0.5f)
                                    scale(scaleX = backfaceDepth, scaleY = spanH, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = backfaceRollBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, 1f),
                                        alpha = pullStrength,
                                    )
                                }
                            }

                            val rimAlpha = 0.09f * pullStrength
                            if (rimAlpha > 0.005f) {
                                val rimStroke = 1f * densityVal
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.b,
                                    end = pts.a,
                                    strokeWidth = rimStroke,
                                )
                                drawLine(
                                    color = rimColor.copy(alpha = rimAlpha),
                                    start = pts.a,
                                    end = pts.k,
                                    strokeWidth = rimStroke,
                                )
                            }
                        }

                        if (isRtl) {
                            withTransform({
                                scale(scaleX = -1f, scaleY = 1f, pivot = mirrorPivot)
                            }) {
                                drawCompositeInternal()
                            }
                        } else {
                            drawCompositeInternal()
                        }
                    },
            )
        }
    }
}
