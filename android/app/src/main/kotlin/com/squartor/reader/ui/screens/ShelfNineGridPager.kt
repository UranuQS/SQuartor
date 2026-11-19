package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.layout.PrefetchScheduler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ios27GlassSurface
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun frostedSurfaceColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.68f)
    else Color(0xFF202026).copy(alpha = 0.52f)

internal fun frostedPillColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.76f)
    else Color(0xFF26262E).copy(alpha = 0.62f)

internal fun frostedModalColor(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFFF7F7FA).copy(alpha = 0.96f)
    else Color(0xFF1A1A20).copy(alpha = 0.95f)

internal enum class ShelfViewMode(val label: String) {
    Grid3("三列宫格"),
    ListView("列表视图"),
}

internal enum class ShelfSortMode(val label: String) {
    Recent("按最近阅读"),
    Title("按书名排序"),
    Imported("按导入时间"),
    Progress("按阅读进度"),
}

internal class SeriesModalLiveHolder {
    @Volatile
    var boundsT: Float = 0f

    @Volatile
    var contentAlpha: Float = 0f

    @Volatile
    var collapsedToGrid: Boolean = false

    @Volatile
    var lastSeriesKey: String? = null

    @Volatile
    var lastStackRect: Rect? = null

    val activeOverlayKeyState = mutableStateOf<String?>(null)

    val openTileRects = mutableMapOf<String, Rect>()
}

@Composable
internal fun IsolatedRecomposeScope(content: @Composable () -> Unit) {
    content()
}

internal class ShelfNineGridPagerHandle {
    var settledPage by mutableIntStateOf(0)
    var totalPages by mutableIntStateOf(0)
    var transitioningFromPage by mutableStateOf<Int?>(null)
    var isDraggingOrRebounding by mutableStateOf(false)
    val dragOffsetState = mutableFloatStateOf(0f)
    var onChevronFlipRequested: (() -> Unit)? = null

    fun resetToFirstPage() {
        settledPage = 0
        transitioningFromPage = null
        isDraggingOrRebounding = false
        dragOffsetState.floatValue = 0f
    }
}

@Composable
internal fun ShelfNineGridPager(
    blocks: List<ShelfBookBlock>,
    handle: ShelfNineGridPagerHandle,
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    shelfBoxTopInRootPx: Float,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    topInset: Dp,
    bottomInset: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onVisualStateChanged: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop

    val pages = remember(blocks) { blocks.chunked(9) }
    val totalPages = pages.size
    LaunchedEffect(totalPages, isActiveRenderTarget) {
        if (isActiveRenderTarget) {
            handle.totalPages = totalPages
        }
        if (totalPages == 0) {
            handle.settledPage = 0
        } else if (handle.settledPage >= totalPages) {
            handle.settledPage = totalPages - 1
        }
    }

    val gridBaseTopDp = topEdgeClearance + 4.dp
    val chevronTopDp = (containerHeightDp - (dockPillTopFromBottom + 2.dp) - 28.dp).coerceAtLeast(gridBaseTopDp + 240.dp)
    val sharedRecentBoundsState = LocalReadingNowRecentCoverBoundsPxState.current
    val sharedBoundsVal = sharedRecentBoundsState?.value ?: Offset.Unspecified
    val (recentCoverTopDp, recentCoverBottomDp) = if (sharedBoundsVal.isSpecified) {
        with(density) {
            (sharedBoundsVal.x - shelfBoxTopInRootPx).toDp() to
                (sharedBoundsVal.y - shelfBoxTopInRootPx).toDp()
        }
    } else {
        computeReadingNowFallbackRecentCoverBoundsDp(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            topInsetDp = topInset,
            bottomInsetDp = bottomInset,
        )
    }

    val restingGeometry = remember(
        containerWidthDp,
        containerHeightDp,
        gridBaseTopDp,
        chevronTopDp,
        recentCoverTopDp,
        recentCoverBottomDp,
    ) {
        computeAlignedShelfGridGeometry(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            gridBaseTopDp = gridBaseTopDp,
            searchShiftDp = 0.dp,
            chevronTopDp = chevronTopDp,
            recentCoverTopDp = recentCoverTopDp,
            recentCoverBottomDp = recentCoverBottomDp,
        )
    }
    val searchFrac = searchExpandFractionProvider().coerceIn(0f, 1f)
    val activeGeometry = if (searchFrac <= 0.001f) {
        restingGeometry
    } else {
        computeAlignedShelfGridGeometry(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            gridBaseTopDp = gridBaseTopDp,
            searchShiftDp = searchSlotHeightDp * searchFrac,
            chevronTopDp = chevronTopDp,
            recentCoverTopDp = recentCoverTopDp,
            recentCoverBottomDp = recentCoverBottomDp,
        )
    }

    var transitionDirection by remember { mutableIntStateOf(0) }
    var transitionStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var transitionInStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }
    var activeFlipJob by remember { mutableStateOf<Job?>(null) }
    var activeFlipToken by remember { mutableIntStateOf(0) }
    var catchBaseOffsetPx by remember { mutableFloatStateOf(0f) }
    var catchGapCorrectionPx by remember { mutableFloatStateOf(0f) }
    val flipProgress = remember { Animatable(1f) }
    val latestOnVisualStateChanged by rememberUpdatedState(onVisualStateChanged)

    val row1TopBasePx = with(density) { gridBaseTopDp.toPx() }
    val row3BottomRestPx = with(density) {
        (restingGeometry.row1TopDp + restingGeometry.rowHeightDp * 3f + restingGeometry.rowGapDp * 2f).toPx()
    }
    val containerHPx = with(density) { containerHeightDp.toPx() }
    val gridPagePitchPx = (row3BottomRestPx - row1TopBasePx + with(density) { 28.dp.toPx() })
        .coerceAtLeast(with(density) { 360.dp.toPx() })
    val travelOutPx = (row3BottomRestPx + with(density) { 24.dp.toPx() })
        .coerceAtLeast(with(density) { 480.dp.toPx() })
    val travelInPx = (containerHPx - row1TopBasePx + with(density) { 24.dp.toPx() })
        .coerceAtLeast(with(density) { 480.dp.toPx() })
    val previewBridgeUpPx = with(density) { VERTICAL_PAGE_PREVIEW_BRIDGE_UP_DP.dp.toPx().coerceAtLeast(1f) }
    val previewBridgeDownPx = with(density) { VERTICAL_PAGE_PREVIEW_BRIDGE_DOWN_DP.dp.toPx().coerceAtLeast(1f) }
    val previewEdgeMarginPx = with(density) { 4.dp.toPx() }

    val metricsRef = remember {
        floatArrayOf(gridPagePitchPx, travelOutPx, travelInPx, row3BottomRestPx)
    }
    metricsRef[0] = gridPagePitchPx
    metricsRef[1] = travelOutPx
    metricsRef[2] = travelInPx
    metricsRef[3] = row3BottomRestPx

    fun computePreviewOffsetPx(pullPx: Float, dir: Int): Float =
        computeVerticalPagePreviewOffsetPx(
            pullPx = pullPx,
            dir = dir,
            pitchPx = metricsRef[0],
            travelInPx = metricsRef[2],
            itemHeightPx = metricsRef[3],
            topBoundaryLocalPx = 0f,
            previewEdgeMarginPx = previewEdgeMarginPx,
            previewBridgeUpPx = previewBridgeUpPx,
            previewBridgeDownPx = previewBridgeDownPx,
        )

    fun computeAdjustedPreviewOffsetPx(pullPx: Float, dir: Int): Float {
        val raw = computePreviewOffsetPx(pullPx, dir)
        val correction = catchGapCorrectionPx
        if (abs(correction) <= 0.5f) return raw
        val decay = (1f - (abs(pullPx - catchBaseOffsetPx) / previewBridgeUpPx).coerceIn(0f, 1f))
        return raw + correction * decay
    }

    fun evalOutOffsetPx(): Float =
        evalVerticalPageOutOffsetPx(
            progress = flipProgress.value,
            direction = transitionDirection,
            startOffsetPx = transitionStartOffsetPx,
            inStartOffsetPx = transitionInStartOffsetPx,
            travelOutPx = metricsRef[1],
            travelInPx = metricsRef[2],
        )

    fun evalActiveOffsetPx(): Float {
        val from = handle.transitioningFromPage
        val curDir = transitionDirection
        return if (from != null && curDir != 0) {
            val flipEase = UnifiedVerticalPageFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
            transitionInStartOffsetPx * (1f - flipEase)
        } else {
            handle.dragOffsetState.floatValue
        }
    }

    fun triggerPageFlip(
        targetPage: Int,
        direction: Int,
        outStartOffsetPx: Float? = null,
        inStartOffsetPx: Float? = null,
    ) {
        if (totalPages <= 1) return
        val clampedTarget = targetPage.coerceIn(0, totalPages - 1)
        if (clampedTarget == handle.settledPage && handle.transitioningFromPage == null) return
        reboundJob?.cancel()
        reboundJob = null
        handle.isDraggingOrRebounding = false
        catchGapCorrectionPx = 0f

        val curFrom = handle.transitioningFromPage
        val curActive = handle.settledPage
        val wasFlipping = curFrom != null && transitionDirection != 0
        val snapActiveY = if (wasFlipping) evalActiveOffsetPx() else 0f
        val snapOutY = if (wasFlipping) evalOutOffsetPx() else 0f
        if (wasFlipping && clampedTarget == curActive && outStartOffsetPx == null) {
            return
        }

        val myToken = ++activeFlipToken
        activeFlipJob?.cancel()
        activeFlipJob = null

        val oldPage = curActive
        val unifiedSpanPx = maxOf(metricsRef[1], metricsRef[2]).coerceAtLeast(1f)
        val resolvedOutStart = outStartOffsetPx ?: if (wasFlipping) snapActiveY else 0f
        val resolvedInStart = inStartOffsetPx ?: if (wasFlipping && clampedTarget == curFrom) {
            snapOutY
        } else if (direction > 0) {
            unifiedSpanPx
        } else {
            -unifiedSpanPx
        }
        val remainingOut = if (direction > 0) {
            (metricsRef[1] + resolvedOutStart).coerceAtLeast(0f)
        } else {
            (metricsRef[2] - resolvedOutStart).coerceAtLeast(0f)
        }
        val maxDelta = maxOf(abs(resolvedInStart), remainingOut)
        val durationMs = (340f * (maxDelta / unifiedSpanPx).coerceIn(0.45f, 1f))
            .roundToInt()
            .coerceIn(160, 340)

        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        activeFlipJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                flipProgress.snapTo(0f)
                handle.transitioningFromPage = oldPage
                transitionDirection = direction
                transitionStartOffsetPx = resolvedOutStart
                transitionInStartOffsetPx = resolvedInStart
                handle.dragOffsetState.floatValue = 0f
                handle.settledPage = clampedTarget
                flipProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                )
            } finally {
                if (activeFlipToken == myToken) {
                    activeFlipJob = null
                    handle.transitioningFromPage = null
                    transitionDirection = 0
                    transitionStartOffsetPx = 0f
                    transitionInStartOffsetPx = 0f
                    latestOnVisualStateChanged()
                }
            }
        }
    }

    if (isActiveRenderTarget) {
        SideEffect {
            handle.totalPages = totalPages
            handle.onChevronFlipRequested = {
                val last = (totalPages - 1).coerceAtLeast(0)
                if (handle.settledPage >= last) {
                    triggerPageFlip(targetPage = 0, direction = -1)
                } else {
                    triggerPageFlip(targetPage = handle.settledPage + 1, direction = +1)
                }
            }
        }
    }

    val safePageIndex = handle.settledPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val dragPreviewDir by remember(totalPages, safePageIndex) {
        derivedStateOf {
            if (handle.transitioningFromPage != null || totalPages <= 1) {
                0
            } else {
                val d = handle.dragOffsetState.floatValue
                when {
                    d < -1.5f && safePageIndex < totalPages - 1 -> 1
                    d > 1.5f && safePageIndex > 0 -> -1
                    else -> 0
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(totalPages) {
                if (totalPages <= 1) return@pointerInput
                val triggerThresholdPx = with(density) { 28.dp.toPx() }
                val wallMaxPullPx = with(density) { 58.dp.toPx() }
                val velocityTracker = VelocityTracker()
                var baseOffsetPx = 0f
                var cumulativeDy = 0f

                fun startRebound(vy: Float) {
                    reboundJob?.cancel()
                    handle.isDraggingOrRebounding = true
                    reboundJob = scope.launch {
                        try {
                            animate(
                                initialValue = handle.dragOffsetState.floatValue,
                                targetValue = 0f,
                                initialVelocity = (vy * 0.45f).coerceIn(-2400f, 2400f),
                                animationSpec = spring(
                                    dampingRatio = 0.74f,
                                    stiffness = 420f,
                                ),
                            ) { value, _ ->
                                handle.dragOffsetState.floatValue = value
                            }
                            catchGapCorrectionPx = 0f
                        } finally {
                            handle.dragOffsetState.floatValue = 0f
                            handle.isDraggingOrRebounding = false
                        }
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = {
                        reboundJob?.cancel()
                        reboundJob = null
                        handle.isDraggingOrRebounding = true
                        val curFrom = handle.transitioningFromPage
                        if (curFrom != null && transitionDirection != 0) {
                            val curTo = handle.settledPage
                            val snapActiveY = evalActiveOffsetPx()
                            val snapOutY = evalOutOffsetPx()
                            activeFlipToken++
                            activeFlipJob?.cancel()
                            activeFlipJob = null
                            handle.transitioningFromPage = null
                            transitionDirection = 0
                            transitionStartOffsetPx = 0f
                            transitionInStartOffsetPx = 0f
                            if (curFrom in pages.indices && abs(snapOutY) <= abs(snapActiveY)) {
                                handle.settledPage = curFrom
                                val previewDir = if (curTo > curFrom) +1 else -1
                                baseOffsetPx = snapOutY
                                handle.dragOffsetState.floatValue = snapOutY
                                catchBaseOffsetPx = snapOutY
                                catchGapCorrectionPx = snapActiveY - computePreviewOffsetPx(snapOutY, previewDir)
                            } else {
                                val previewDir = if (curFrom > curTo) +1 else -1
                                baseOffsetPx = snapActiveY
                                handle.dragOffsetState.floatValue = snapActiveY
                                catchBaseOffsetPx = snapActiveY
                                catchGapCorrectionPx = if (curFrom in pages.indices) {
                                    snapOutY - computePreviewOffsetPx(snapActiveY, previewDir)
                                } else {
                                    0f
                                }
                            }
                        } else {
                            catchGapCorrectionPx = 0f
                            baseOffsetPx = handle.dragOffsetState.floatValue
                        }
                        cumulativeDy = 0f
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        cumulativeDy += dragAmount
                        if (abs(cumulativeDy) > touchSlop * 0.4f) {
                            change.consume()
                        }
                        val curPage = handle.settledPage
                        val rawOffset = baseOffsetPx + cumulativeDy
                        val atStart = curPage <= 0 && rawOffset > 0f
                        val atEnd = curPage >= totalPages - 1 && rawOffset < 0f
                        handle.dragOffsetState.floatValue = if (atStart || atEnd) {
                            val absRaw = abs(rawOffset)
                            val sign = if (rawOffset >= 0f) 1f else -1f
                            val rubber = (absRaw * 0.46f) / (1f + absRaw / (wallMaxPullPx * 1.55f))
                            sign * rubber.coerceAtMost(wallMaxPullPx)
                        } else {
                            val pullCap = maxOf(metricsRef[0] * 1.08f, wallMaxPullPx * 3.4f)
                            rawOffset.coerceIn(-pullCap, pullCap)
                        }
                    },
                    onDragEnd = {
                        val curPage = handle.settledPage
                        val vy = velocityTracker.calculateVelocity().y
                        val currentPull = handle.dragOffsetState.floatValue
                        val unifiedSpanPx = maxOf(metricsRef[1], metricsRef[2])
                        when {
                            (currentPull < -triggerThresholdPx || vy < -320f) && curPage < totalPages - 1 -> {
                                handle.isDraggingOrRebounding = false
                                val inStart = if (currentPull < -0.5f) {
                                    computeAdjustedPreviewOffsetPx(currentPull, +1)
                                } else {
                                    unifiedSpanPx
                                }
                                triggerPageFlip(
                                    targetPage = curPage + 1,
                                    direction = +1,
                                    outStartOffsetPx = currentPull,
                                    inStartOffsetPx = inStart,
                                )
                            }
                            (currentPull > triggerThresholdPx || vy > 320f) && curPage > 0 -> {
                                handle.isDraggingOrRebounding = false
                                val inStart = if (currentPull > 0.5f) {
                                    computeAdjustedPreviewOffsetPx(currentPull, -1)
                                } else {
                                    -unifiedSpanPx
                                }
                                triggerPageFlip(
                                    targetPage = curPage - 1,
                                    direction = -1,
                                    outStartOffsetPx = currentPull,
                                    inStartOffsetPx = inStart,
                                )
                            }
                            else -> startRebound(vy)
                        }
                    },
                    onDragCancel = {
                        startRebound(0f)
                    },
                )
            },
    ) {
        val previewPageIdx = safePageIndex + dragPreviewDir
        if (dragPreviewDir != 0 && previewPageIdx in pages.indices) {
            val previewDir = dragPreviewDir
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = computeAdjustedPreviewOffsetPx(handle.dragOffsetState.floatValue, previewDir)
                    },
            ) {
                ShelfNineBookPage(
                    pageBlocks = pages[previewPageIdx],
                    geometry = activeGeometry,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = false,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                )
            }
        }

        val fromIdx = handle.transitioningFromPage
        if (fromIdx != null && fromIdx in pages.indices && transitionDirection != 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = flipProgress.value.coerceIn(0f, 1f)
                        translationY = evalOutOffsetPx()
                        alpha = 1f - ((p - 0.86f) / 0.14f).coerceIn(0f, 1f)
                    },
            ) {
                ShelfNineBookPage(
                    pageBlocks = pages[fromIdx],
                    geometry = activeGeometry,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = false,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                )
            }
        }

        val activeBooks = pages.getOrNull(safePageIndex).orEmpty()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = evalActiveOffsetPx()
                },
        ) {
            ShelfNineBookPage(
                pageBlocks = activeBooks,
                geometry = activeGeometry,
                palette = palette,
                isSelectionMode = isSelectionMode,
                selectedBookIds = selectedBookIds,
                trackCoords = isActiveRenderTarget && handle.transitioningFromPage == null,
                activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                seriesSlotAlpha = seriesSlotAlpha,
                onBlockPlaced = onBlockPlaced,
                onBlockClick = onBlockClick,
                onBlockLongClick = onBlockLongClick,
            )
        }
    }
}

@Composable
internal fun ShelfNineBookPage(
    pageBlocks: List<ShelfBookBlock>,
    geometry: AlignedShelfGridGeometry,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    trackCoords: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
) {
    val coverDims = geometry.coverWidthDp to geometry.coverHeightDp
    val isLight = palette.isLight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = geometry.row1TopDp),
        verticalArrangement = Arrangement.spacedBy(geometry.rowGapDp),
    ) {
        for (rowIdx in 0 until 3) {
            val start = rowIdx * 3
            val rowBlocks = if (start < pageBlocks.size) {
                pageBlocks.subList(start, minOf(start + 3, pageBlocks.size))
            } else {
                emptyList()
            }
            if (rowIdx > 0 && rowBlocks.isEmpty()) {
                Spacer(modifier = Modifier.height(geometry.rowHeightDp))
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(geometry.rowHeightDp)
                        .drawBehind {
                            val ledgeInsetPx = 14.dp.toPx()
                            val ledgeWidthPx = (size.width - ledgeInsetPx * 2f).coerceAtLeast(1f)
                            val coverBaselineY = geometry.coverHeightDp.toPx()
                            val shadowTopY = (coverBaselineY - 0.5.dp.toPx()).coerceAtLeast(0f)
                            val shadowHeightPx = 6.dp.toPx()
                            val shadowPeakAlpha = if (isLight) 0.085f else 0.34f
                            // Soft edge-tapered contact shadow beneath cover baseline (coverH - 0.5.dp to coverH + 5.5.dp)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = shadowPeakAlpha * 0.45f),
                                    0.22f to Color.Black.copy(alpha = shadowPeakAlpha),
                                    0.65f to Color.Black.copy(alpha = shadowPeakAlpha * 0.38f),
                                    1.0f to Color.Transparent,
                                    startY = shadowTopY,
                                    endY = shadowTopY + shadowHeightPx,
                                ),
                                topLeft = Offset(ledgeInsetPx + 4.dp.toPx(), shadowTopY),
                                size = Size((ledgeWidthPx - 8.dp.toPx()).coerceAtLeast(1f), shadowHeightPx),
                            )
                            // Whisper-thin 1.dp horizontal shelf lip (top specular hairline + under-hairline, horizontally edge-faded)
                            val topLipPeak = Color.White.copy(alpha = if (isLight) 0.72f else 0.11f)
                            val underLipPeak = Color.Black.copy(alpha = if (isLight) 0.055f else 0.42f)
                            val halfLipPx = 0.5.dp.toPx().coerceAtLeast(0.5f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.08f to topLipPeak,
                                    0.92f to topLipPeak,
                                    1.0f to Color.Transparent,
                                    startX = ledgeInsetPx,
                                    endX = size.width - ledgeInsetPx,
                                ),
                                topLeft = Offset(ledgeInsetPx, coverBaselineY),
                                size = Size(ledgeWidthPx, halfLipPx),
                            )
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.08f to underLipPeak,
                                    0.92f to underLipPeak,
                                    1.0f to Color.Transparent,
                                    startX = ledgeInsetPx,
                                    endX = size.width - ledgeInsetPx,
                                ),
                                topLeft = Offset(ledgeInsetPx, coverBaselineY + halfLipPx),
                                size = Size(ledgeWidthPx, halfLipPx),
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        for (col in 0 until 3) {
                            val block = rowBlocks.getOrNull(col)
                            if (block != null) {
                                key(block.key) {
                                    val blockSelected = block.books.all { it.id in selectedBookIds }
                                    val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
                                    val onCoverPlacedItem = remember(block.key, trackCoords) {
                                        if (trackCoords) {
                                            { coords: LayoutCoordinates -> onBlockPlaced(block, coords) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onClickItem = remember(block) {
                                        { bounds: Rect? -> onBlockClick(block, bounds) }
                                    }
                                    val onLongClickItem = remember(block) {
                                        { onBlockLongClick(block) }
                                    }
                                    Box(modifier = Modifier.width(geometry.coverWidthDp)) {
                                        ShelfGrid3Item(
                                            block = block,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = blockSelected,
                                            isPartial = partiallySelected,
                                            activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                            seriesSlotAlpha = seriesSlotAlpha,
                                            overrideCoverDimensions = coverDims,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onClickItem,
                                            onLongClick = onLongClickItem,
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(geometry.coverWidthDp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LazyItemScope.ShelfPlacementListItemBox(
    suppressPlacementState: State<Boolean>,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.animateItem(
            placementSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 480f,
            ),
        ),
    ) {
        content()
    }
}

internal fun smoothstepSeries(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun lerpRectBounds(a: Rect, b: Rect, t: Float): Rect {
    val f = t.coerceIn(0f, 1f)
    return Rect(
        left = lerpSeriesFloat(a.left, b.left, f),
        top = lerpSeriesFloat(a.top, b.top, f),
        right = lerpSeriesFloat(a.right, b.right, f),
        bottom = lerpSeriesFloat(a.bottom, b.bottom, f),
    )
}

internal val SERIES_SUFFIX_PATTERNS = listOf(
    Regex("""[\s\-_:：·.]*[(（\[]?\s*(?:第|卷|vol(?:ume)?\.?\s*)\s*[\d一二三四五六七八九十百千万零〇两]+\s*(?:卷|册|集|话|章|部)?\s*[)）\]]?\s*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]*第?\s*[\d一二三四五六七八九十百千万零〇两]+\s*(?:卷|册|集)\s*(?:番外|外传|外傳|短篇|特典|if线|if線|bd|dvd).*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+(?:番外|外传|外傳|短篇|特典|if线|if線|后日谈|後日談).*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+[\d一二三四五六七八九十百千万零〇两]{1,4}\s*(?:[(（][^)）]*[)）])?\s*$""", RegexOption.IGNORE_CASE),
)

internal val VOLUME_EXTRACT_PATTERNS = listOf(
    Regex("""(?:第|卷|vol(?:ume)?\.?\s*)\s*([0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""([0-9]+)\s*(?:卷|册|集)\s*$""", RegexOption.IGNORE_CASE),
    Regex("""(?:第|卷)\s*([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)?"""),
    Regex("""([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)\s*$"""),
    Regex("""[\s\-_:：·.]([0-9]{1,3})\s*$"""),
)

internal fun chineseDigitValue(ch: Char): Int = when (ch) {
    '零', '〇' -> 0
    '一', '壹' -> 1
    '二', '两', '兩', '贰', '貳' -> 2
    '三', '叁', '參' -> 3
    '四', '肆' -> 4
    '五', '伍' -> 5
    '六', '陆', '陸' -> 6
    '七', '柒' -> 7
    '八', '捌' -> 8
    '九', '玖' -> 9
    else -> -1
}

internal fun chineseUnitValue(ch: Char): Int = when (ch) {
    '十', '拾' -> 10
    '百', '佰' -> 100
    '千', '仟' -> 1000
    '万', '萬' -> 10000
    else -> -1
}

internal fun parseChineseInt(raw: String): Int? {
    if (raw.isEmpty()) return null
    raw.toIntOrNull()?.let { return it }
    var total = 0
    var current = 0
    var hasMatched = false
    for (ch in raw) {
        if (ch == '廿') {
            hasMatched = true
            total += 20
            current = 0
            continue
        }
        val d = chineseDigitValue(ch)
        if (d >= 0) {
            current = d
            hasMatched = true
            continue
        }
        val u = chineseUnitValue(ch)
        if (u > 0) {
            hasMatched = true
            val mult = if (current == 0) 1 else current
            total += mult * u
            current = 0
        }
    }
    total += current
    return if (hasMatched && total > 0) total else null
}

internal fun extractVolumeNumber(title: String): Int? {
    val cleaned = cleanBookTitle(title)
    for (pattern in VOLUME_EXTRACT_PATTERNS) {
        val match = pattern.find(cleaned) ?: continue
        val group = match.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: continue
        parseChineseInt(group)?.let { return it }
    }
    return null
}

internal val MULTI_SPACE_REGEX = Regex("""\s+""")
internal val SERIES_KEY_STRIP_REGEX = Regex("""[\s\-_·・:：,，.。!！?？\[\]【】()（）]+""")

internal fun normalizeSeriesBaseTitle(rawTitle: String): String {
    val cleaned = cleanBookTitle(rawTitle).trim()
    var s = cleaned
    for (regex in SERIES_SUFFIX_PATTERNS) {
        s = s.replace(regex, "").trim()
    }
    s = s.replace(MULTI_SPACE_REGEX, " ").trim()
    return s.ifEmpty { cleaned }
}

internal fun normalizeSeriesKey(baseTitle: String): String =
    baseTitle.lowercase()
        .replace(SERIES_KEY_STRIP_REGEX, "")

fun buildShelfBookBlocks(books: List<BookEntry>): List<ShelfBookBlock> {
    if (books.isEmpty()) return emptyList()

    val groups = linkedMapOf<String, MutableList<BookEntry>>()
    val groupTitles = linkedMapOf<String, String>()
    val ungroupedBooks = mutableListOf<BookEntry>()
    val cleanTitleCache = HashMap<String, String>(books.size * 2)
    val volumeCache = HashMap<String, Int?>(books.size * 2)

    fun cachedCleanTitle(book: BookEntry): String =
        cleanTitleCache.getOrPut(book.id) { cleanBookTitle(book.title) }

    fun cachedVolume(book: BookEntry): Int? =
        if (volumeCache.containsKey(book.id)) volumeCache[book.id]
        else extractVolumeNumber(book.title).also { volumeCache[book.id] = it }

    for (book in books) {
        val rawOverride = book.seriesOverride?.trim()?.takeIf { it.isNotEmpty() }
        if (rawOverride == "__ungrouped__") {
            ungroupedBooks.add(book)
            continue
        }
        val baseTitle = if (rawOverride != null) {
            normalizeSeriesBaseTitle(rawOverride)
        } else {
            normalizeSeriesBaseTitle(book.title)
        }
        val normalizedKey = normalizeSeriesKey(baseTitle)
        val key = "series::$normalizedKey"
        groups.getOrPut(key) { mutableListOf() }.add(book)
        if (rawOverride != null && baseTitle == rawOverride) {
            groupTitles[key] = rawOverride
        } else {
            groupTitles.putIfAbsent(key, baseTitle)
        }
    }

    val comparator = Comparator<BookEntry> { a, b ->
        val ao = a.seriesOrder
        val bo = b.seriesOrder
        if (ao != null && bo != null && ao != bo) return@Comparator ao.compareTo(bo)
        if (ao != null || bo != null) return@Comparator if (ao != null) -1 else 1
        val av = cachedVolume(a)
        val bv = cachedVolume(b)
        if (av != null && bv != null && av != bv) return@Comparator av.compareTo(bv)
        if (av != null || bv != null) return@Comparator if (av != null) -1 else 1
        cachedCleanTitle(a).compareTo(cachedCleanTitle(b))
    }

    val blocks = mutableListOf<ShelfBookBlock>()

    for ((key, groupBooks) in groups) {
        if (groupBooks.size > 1 || groupBooks.first().seriesOverride != null) {
            val sorted = if (groupBooks.size > 1) groupBooks.sortedWith(comparator) else groupBooks
            val title = if (sorted.size > 1) {
                groupTitles[key] ?: normalizeSeriesBaseTitle(sorted.first().title)
            } else {
                cachedCleanTitle(sorted.first())
            }
            val author = sorted.firstOrNull { it.author.isNotBlank() }?.author ?: "未知作者"
            blocks.add(
                ShelfBookBlock(
                    key = key,
                    title = title,
                    author = author,
                    books = sorted,
                ),
            )
        } else {
            val single = groupBooks.first()
            blocks.add(
                ShelfBookBlock(
                    key = "single::${single.id}",
                    title = cachedCleanTitle(single),
                    author = single.author,
                    books = listOf(single),
                ),
            )
        }
    }

    for (single in ungroupedBooks) {
        blocks.add(
            ShelfBookBlock(
                key = "single::${single.id}",
                title = cachedCleanTitle(single),
                author = single.author,
                books = listOf(single),
            ),
        )
    }

    return blocks
}

internal fun refreshShelfBlocksIfStructureUnchanged(
    prevBooks: List<BookEntry>,
    newBooks: List<BookEntry>,
    prevBlocks: List<ShelfBookBlock>,
): List<ShelfBookBlock>? {
    if (prevBooks === newBooks) return prevBlocks
    if (prevBooks.size != newBooks.size) return null
    for (i in prevBooks.indices) {
        val a = prevBooks[i]
        val b = newBooks[i]
        if (a.id != b.id ||
            a.title != b.title ||
            a.author != b.author ||
            a.seriesOverride != b.seriesOverride ||
            a.seriesOrder != b.seriesOrder
        ) {
            return null
        }
    }
    if (newBooks.isEmpty()) return prevBlocks
    val byId = HashMap<String, BookEntry>(newBooks.size * 2)
    for (book in newBooks) {
        byId[book.id] = book
    }
    var anyBlockChanged = false
    val updated = ArrayList<ShelfBookBlock>(prevBlocks.size)
    for (block in prevBlocks) {
        var blockChanged = false
        for (oldBook in block.books) {
            if (byId[oldBook.id] != oldBook) {
                blockChanged = true
                break
            }
        }
        if (!blockChanged) {
            updated.add(block)
        } else {
            anyBlockChanged = true
            updated.add(
                block.copy(
                    books = block.books.map { oldBook -> byId[oldBook.id] ?: oldBook },
                ),
            )
        }
    }
    return if (anyBlockChanged) updated else prevBlocks
}

@Immutable
internal data class ShelfTabSwitchKey(
    val tabIndex: Int,
    val selectedTab: String,
    val viewMode: ShelfViewMode,
)

@Immutable
data class ShelfBatchActions(
    val onSelectAll: () -> Unit,
    val onMoveToShelf: () -> Unit,
    val onMergeSeries: () -> Unit,
    val onDelete: () -> Unit,
    val onExit: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
internal class TransitionGatedGridPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyGridPrefetchStrategy = LazyGridPrefetchStrategy(),
) : LazyGridPrefetchStrategy {
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

    override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyGridPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal class TransitionGatedListPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyListPrefetchStrategy = LazyListPrefetchStrategy(),
) : LazyListPrefetchStrategy {
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@Composable
internal fun EmptyShelfPlaceholder(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    isAllShelf: Boolean,
    hasSearchQuery: Boolean,
    onClearSearch: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val accentOnGlass = if (isLight) lerpColor(palette.accentText, Color.Black, 0.18f) else palette.accentText

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ios27GlassSurface(
                    shape = RoundedCornerShape(26.dp),
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Card,
                    backdrop = backdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                )
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.AccentPill,
                        backdrop = null,
                        isInteractive = false,
                        showContrastBorder = false,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasSearchQuery) Icons.Rounded.Search else Icons.Rounded.LibraryAdd,
                    contentDescription = null,
                    tint = accentOnGlass,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = when {
                    hasSearchQuery -> "未找到匹配的书籍"
                    isAllShelf -> "导入你的第一本书"
                    else -> "当前书架分类暂无书籍"
                },
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = when {
                    hasSearchQuery -> "试试切换其他书架标签，或调整书名与作者关键词。"
                    isAllShelf -> "支持 EPUB 与 TXT 本地直读，自动识别系列分卷并保留插画与原书排版。"
                    else -> "长按任意书籍即可将它移动到当前自定义书架分类。"
                },
                color = palette.text.copy(alpha = if (isLight) 0.64f else 0.70f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (hasSearchQuery) {
                ShelfDialogPillButton(
                    label = "清除搜索条件",
                    palette = palette,
                    isPrimary = true,
                    onClick = onClearSearch,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val primaryInteraction = remember { MutableInteractionSource() }
                    val primaryPressed by primaryInteraction.collectIsPressedAsState()
                    val primaryScale by animateFloatAsState(
                        targetValue = if (primaryPressed) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
                        label = "emptyImportFilesPress",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .graphicsLayer {
                                scaleX = primaryScale
                                scaleY = primaryScale
                            }
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.AccentPill,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                            )
                            .clickable(
                                interactionSource = primaryInteraction,
                                indication = null,
                                onClick = onImportFiles,
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = accentOnGlass, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入文件", color = accentOnGlass, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    val secondaryInteraction = remember { MutableInteractionSource() }
                    val secondaryPressed by secondaryInteraction.collectIsPressedAsState()
                    val secondaryScale by animateFloatAsState(
                        targetValue = if (secondaryPressed) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
                        label = "emptyImportFolderPress",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .graphicsLayer {
                                scaleX = secondaryScale
                                scaleY = secondaryScale
                            }
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.SubtlePill,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                            )
                            .clickable(
                                interactionSource = secondaryInteraction,
                                indication = null,
                                onClick = onImportFolder,
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("扫描文件夹", color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

internal class SeriesModalPanelGeometry {
    var overlayW by mutableFloatStateOf(1f)
    var overlayH by mutableFloatStateOf(1f)
    var startCx by mutableFloatStateOf(0.5f)
    var startCy by mutableFloatStateOf(0.5f)
    var startW by mutableFloatStateOf(1f)
    var startH by mutableFloatStateOf(1f)
    var endCx by mutableFloatStateOf(0.5f)
    var endCy by mutableFloatStateOf(0.5f)
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
}

internal class SeriesModalMorphCornerShape(
    private val radius: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clamped = radius.coerceAtMost(minOf(size.width, size.height) * 0.5f)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                cornerRadius = CornerRadius(clamped, clamped),
            ),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SeriesModalMorphCornerShape && other.radius == radius

    override fun hashCode(): Int = radius.hashCode()
}

internal fun lerpSeriesFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
