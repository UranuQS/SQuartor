package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.PrebakedOuterShadow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val SHELF_HEADER_SPACER_ITEM_KEY = "__shelf_header_spacer__"
internal const val SHELF_MANUAL_DRAG_GRID_SCALE = 1.04f
internal const val SHELF_MANUAL_DRAG_LIST_SCALE = 1.025f
internal const val SHELF_MANUAL_DRAG_BODY_HOLD_MS = 130L

@Stable
internal class ShelfDragSettleTracker {
    var hasPending: Boolean by mutableStateOf(false)
    var pendingX: Float = 0f
    var pendingY: Float = 0f
    var targetX: Float = 0f
    var targetY: Float = 0f
    var pendingScale: Float = 1f
    var pendingHighlight: Float = 1f
    var generation: Int by mutableIntStateOf(0)
}

/**
 * Pure slot hit-testing & hysteresis swap target resolution shared with Series drag-reorder physics:
 * - 6% inset hysteresis prevents 144Hz boundary ping-pong oscillation;
 * - Edge/incomplete-row distance fallback (0.64x own distance squared guard) keeps tail slots reachable.
 */
internal fun resolveShelfDragSwapTargetKey(
    activeKey: String,
    fromIdx: Int,
    orderedKeys: List<String>,
    slotRects: Map<String, Rect>,
    cardCenterInContainer: Offset,
    isGridMode: Boolean,
): String? {
    if (slotRects.isEmpty() || fromIdx !in orderedKeys.indices) return null
    val draggedRect = slotRects[activeKey]

    // Direct hit on any sibling visible slot (6% inset provides clean hysteresis)
    var targetKey: String? = null
    for ((key, rect) in slotRects) {
        if (key == activeKey) continue
        val padX = rect.width * 0.06f
        val padY = rect.height * 0.06f
        if (cardCenterInContainer.x >= rect.left + padX &&
            cardCenterInContainer.x <= rect.right - padX &&
            cardCenterInContainer.y >= rect.top + padY &&
            cardCenterInContainer.y <= rect.bottom - padY
        ) {
            targetKey = key
            break
        }
    }

    // Edge/gap clamping fallback so dragging to top/bottom edges or incomplete grid row never strands
    if (targetKey == null) {
        val minLeft = slotRects.values.minOf { it.left }
        val maxRight = slotRects.values.maxOf { it.right }
        val minTop = slotRects.values.minOf { it.top }
        val maxBottom = slotRects.values.maxOf { it.bottom }
        val isOutsideOwnSlot = draggedRect == null ||
            !draggedRect.inflate(4f).contains(cardCenterInContainer)
        if (isOutsideOwnSlot) {
            val isNearBottomEdge = cardCenterInContainer.y >= maxBottom - 18f
            val isNearTopEdge = cardCenterInContainer.y <= minTop + 18f
            val probe = Offset(
                x = cardCenterInContainer.x.coerceIn(minLeft + 1f, (maxRight - 1f).coerceAtLeast(minLeft + 1f)),
                y = cardCenterInContainer.y.coerceIn(minTop + 1f, (maxBottom - 1f).coerceAtLeast(minTop + 1f)),
            )
            val ownDistSq = if (draggedRect == null) {
                Float.MAX_VALUE
            } else if (isGridMode) {
                val dx = probe.x - draggedRect.center.x
                val dy = probe.y - draggedRect.center.y
                dx * dx + dy * dy
            } else {
                val dy = probe.y - draggedRect.center.y
                dy * dy
            }
            var bestDistSq = Float.MAX_VALUE
            for ((key, rect) in slotRects) {
                if (key == activeKey) continue
                val candidateIdx = orderedKeys.indexOf(key)
                if (candidateIdx < 0) continue
                if (!isGridMode && (isNearBottomEdge || isNearTopEdge)) {
                    if (isNearBottomEdge && candidateIdx <= fromIdx) continue
                    if (isNearTopEdge && candidateIdx >= fromIdx) continue
                }
                if (isGridMode && draggedRect != null && (isNearBottomEdge || isNearTopEdge)) {
                    val sameRow = abs(rect.center.y - draggedRect.center.y) < draggedRect.height * 0.4f
                    if (sameRow) {
                        val innerMinX = rect.left + rect.width * 0.14f
                        val innerMaxX = rect.right - rect.width * 0.14f
                        if (probe.x !in innerMinX..innerMaxX) continue
                    }
                }
                if (rect.contains(probe) || isNearBottomEdge || isNearTopEdge || draggedRect == null) {
                    val dSq = if (isGridMode) {
                        val dx = probe.x - rect.center.x
                        val dy = probe.y - rect.center.y
                        dx * dx + dy * dy
                    } else {
                        val dy = probe.y - rect.center.y
                        dy * dy
                    }
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq
                        targetKey = key
                    }
                }
            }
            if (targetKey != null && draggedRect != null && bestDistSq >= ownDistSq * 0.64f) {
                targetKey = null
            }
        }
    }
    return targetKey
}

/**
 * Unified state & physics host for Bookshelf manual drag-reordering (Grid3 and ListView),
 * matching [SeriesDragReorderState] 1:1:
 * - Dedicated floating drag overlay (`zIndex = 20f`) with smooth pickup spring & drop settle spring;
 * - 6% hysteresis + stale-frame layoutInfo guard + edge/incomplete-row fallback + scroll anchor lock;
 * - Deferred ViewModel commit & anti-flicker sync until after landing settle finishes.
 */
@Stable
internal class ShelfManualDragReorderState(
    initialBlocks: List<ShelfBookBlock>,
    val isGridMode: Boolean,
    val gridState: LazyGridState?,
    val listState: LazyListState?,
    initialHeaderItemCount: Int,
    initialDensity: Density,
    initialHaptics: HapticFeedback,
    initialOnCommitManualOrder: ((List<String>) -> Unit)?,
    initialOnVisualStateChanged: (() -> Unit)?,
) {
    private val _workingBlocks: MutableState<List<ShelfBookBlock>> = mutableStateOf(initialBlocks)
    var workingBlocks: List<ShelfBookBlock>
        get() = _workingBlocks.value
        set(value) {
            _workingBlocks.value = value
        }

    var lastSyncedExternalKeys: List<String> by mutableStateOf(initialBlocks.map { it.key })
    var pendingCommittedOrder: List<String>? by mutableStateOf(null)
    var deferredCommitKeys: List<String>? by mutableStateOf(null)

    var draggedKey: String? by mutableStateOf(null)
    var dragFingerPos: Offset by mutableStateOf(Offset.Zero)
    var dragGrabOffset: Offset by mutableStateOf(Offset.Zero)
    var draggedItemSize: IntSize by mutableStateOf(IntSize.Zero)
    var draggedItemStartX: Float by mutableFloatStateOf(0f)

    val dragContainerCoordsHolder: Array<LayoutCoordinates?> = arrayOfNulls(1)
    val itemRectsInContainer: MutableMap<String, Rect> = mutableMapOf()

    var settlingKey: String? by mutableStateOf(null)
    val liftAnimScale: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val liftAnimHighlight: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val settleAnimX: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val settleAnimY: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val settleAnimScale: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val settleAnimHighlight: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val settleTracker: ShelfDragSettleTracker = ShelfDragSettleTracker()

    var headerItemCount: Int = initialHeaderItemCount
        private set
    var density: Density = initialDensity
        private set
    var haptics: HapticFeedback = initialHaptics
        private set
    var onCommitManualOrder: ((List<String>) -> Unit)? = initialOnCommitManualOrder
        private set
    var onVisualStateChanged: (() -> Unit)? = initialOnVisualStateChanged
        private set

    fun elevatedScaleTarget(): Float =
        if (isGridMode) SHELF_MANUAL_DRAG_GRID_SCALE else SHELF_MANUAL_DRAG_LIST_SCALE

    fun syncInputs(
        externalBlocks: List<ShelfBookBlock>,
        headerItemCount: Int,
        density: Density,
        haptics: HapticFeedback,
        onCommitManualOrder: ((List<String>) -> Unit)?,
        onVisualStateChanged: (() -> Unit)?,
    ) {
        this.headerItemCount = headerItemCount
        this.density = density
        this.haptics = haptics
        this.onCommitManualOrder = onCommitManualOrder
        this.onVisualStateChanged = onVisualStateChanged
        if (draggedKey == null &&
            settlingKey == null &&
            deferredCommitKeys == null &&
            pendingCommittedOrder == null
        ) {
            val externalKeys = externalBlocks.map { it.key }
            if (lastSyncedExternalKeys != externalKeys || workingBlocks != externalBlocks) {
                lastSyncedExternalKeys = externalKeys
                workingBlocks = externalBlocks
            }
        }
    }

    fun recordItemBounds(blockKey: String, coords: LayoutCoordinates) {
        val c = dragContainerCoordsHolder[0]
        if (c != null && c.isAttached && coords.isAttached) {
            itemRectsInContainer[blockKey] = c.localBoundingBoxOf(coords, clipBounds = false)
        }
    }

    fun flushDeferredCommit() {
        val toCommit = deferredCommitKeys ?: return
        deferredCommitKeys = null
        if (toCommit != lastSyncedExternalKeys) {
            pendingCommittedOrder = toCommit
            onCommitManualOrder?.invoke(toCommit)
        }
    }

    fun containerViewportHeightPx(): Float {
        return dragContainerCoordsHolder[0]?.takeIf { it.isAttached }?.size?.height?.toFloat()
            ?: if (isGridMode) {
                gridState?.layoutInfo?.viewportSize?.height?.toFloat() ?: 0f
            } else {
                listState?.layoutInfo?.viewportSize?.height?.toFloat() ?: 0f
            }
    }

    fun computeFloatingCardTopLeft(containerHeightPx: Float): Offset {
        val wPx = draggedItemSize.width.toFloat().coerceAtLeast(1f)
        val hPx = draggedItemSize.height.toFloat().coerceAtLeast(1f)
        val rawTopLeft = dragFingerPos - dragGrabOffset
        val minTop = -hPx * 0.48f
        val maxTop = (containerHeightPx - hPx * 0.52f).coerceAtLeast(minTop)
        val clampedY = rawTopLeft.y.coerceIn(minTop, maxTop)
        val clampedX = if (isGridMode) {
            val containerW = dragContainerCoordsHolder[0]
                ?.takeIf { it.isAttached }
                ?.size
                ?.width
                ?.toFloat()
                ?: Float.MAX_VALUE
            rawTopLeft.x.coerceIn(-wPx * 0.2f, (containerW - wPx * 0.8f).coerceAtLeast(0f))
        } else {
            draggedItemStartX
        }
        return Offset(clampedX, clampedY)
    }

    fun currentFloatingCardCenter(): Offset {
        val topLeft = computeFloatingCardTopLeft(containerViewportHeightPx())
        return Offset(
            topLeft.x + draggedItemSize.width * 0.5f,
            topLeft.y + draggedItemSize.height * 0.5f,
        )
    }

    fun resolveLogicalSlotRects(): Map<String, Rect> {
        val hPadPx = with(density) { 16.dp.toPx() }
        return if (isGridMode) {
            val info = gridState?.layoutInfo ?: return emptyMap()
            val startY = info.viewportStartOffset.toFloat()
            val minRawX = info.visibleItemsInfo
                .asSequence()
                .filter { it.key != SHELF_HEADER_SPACER_ITEM_KEY }
                .minOfOrNull { it.offset.x }
                ?: 0
            val xOrigin = if (minRawX < (hPadPx * 0.5f).roundToInt()) hPadPx else 0f
            buildMap(info.visibleItemsInfo.size) {
                for (item in info.visibleItemsInfo) {
                    val key = item.key as? String ?: continue
                    if (key == SHELF_HEADER_SPACER_ITEM_KEY) continue
                    val left = item.offset.x.toFloat() + xOrigin
                    val top = item.offset.y.toFloat() - startY
                    put(key, Rect(left, top, left + item.size.width, top + item.size.height))
                }
            }
        } else {
            val info = listState?.layoutInfo ?: return emptyMap()
            val startY = info.viewportStartOffset.toFloat()
            val containerW = dragContainerCoordsHolder[0]
                ?.takeIf { it.isAttached }
                ?.size
                ?.width
                ?.toFloat()
                ?: info.viewportSize.width.toFloat()
            val rightEdge = (containerW - hPadPx).coerceAtLeast(hPadPx + 1f)
            buildMap(info.visibleItemsInfo.size) {
                for (item in info.visibleItemsInfo) {
                    val key = item.key as? String ?: continue
                    if (key == SHELF_HEADER_SPACER_ITEM_KEY) continue
                    val top = item.offset.toFloat() - startY
                    put(key, Rect(hPadPx, top, rightEdge, top + item.size))
                }
            }
        }
    }

    fun beginDrag(blockKey: String, itemRect: Rect, startFingerPos: Offset) {
        // Cancel any in-flight settle so rapid consecutive drags feel instant and uninterrupted.
        settlingKey = null
        settleTracker.hasPending = false
        draggedItemSize = IntSize(
            itemRect.width.roundToInt().coerceAtLeast(1),
            itemRect.height.roundToInt().coerceAtLeast(1),
        )
        draggedItemStartX = itemRect.left
        dragGrabOffset = startFingerPos - itemRect.topLeft
        dragFingerPos = startFingerPos
        draggedKey = blockKey
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun trySwapDraggedItemAt(cardCenterInContainer: Offset) {
        val activeKey = draggedKey ?: return
        val fromIdx = workingBlocks.indexOfFirst { it.key == activeKey }
        if (fromIdx < 0) return

        val expectedLazyIdx = fromIdx + headerItemCount
        if (isGridMode) {
            val draggedInfo = gridState?.layoutInfo?.visibleItemsInfo
                ?.firstOrNull { it.key == activeKey }
            // Guard against multi-event same-frame stale layoutInfo on high-refresh touch
            if (draggedInfo != null && draggedInfo.index != expectedLazyIdx) return
        } else {
            val draggedInfo = listState?.layoutInfo?.visibleItemsInfo
                ?.firstOrNull { it.key == activeKey }
            if (draggedInfo != null && draggedInfo.index != expectedLazyIdx) return
        }

        val slotRects = resolveLogicalSlotRects()
        if (slotRects.isEmpty()) return
        val orderedKeys = workingBlocks.map { it.key }
        val resolvedTargetKey = resolveShelfDragSwapTargetKey(
            activeKey = activeKey,
            fromIdx = fromIdx,
            orderedKeys = orderedKeys,
            slotRects = slotRects,
            cardCenterInContainer = cardCenterInContainer,
            isGridMode = isGridMode,
        ) ?: return

        val toIdx = workingBlocks.indexOfFirst { it.key == resolvedTargetKey }
        if (toIdx < 0 || fromIdx == toIdx) return

        val fromLazyIdx = fromIdx + headerItemCount
        val toLazyIdx = toIdx + headerItemCount
        if (isGridMode) {
            val gs = gridState ?: return
            val anchorIdx = gs.firstVisibleItemIndex
            val anchorOff = gs.firstVisibleItemScrollOffset
            val nextList = workingBlocks.toMutableList()
            val moved = nextList.removeAt(fromIdx)
            nextList.add(toIdx, moved)
            workingBlocks = nextList
            if (fromLazyIdx == anchorIdx || toLazyIdx == anchorIdx ||
                (fromLazyIdx < anchorIdx) != (toLazyIdx < anchorIdx)
            ) {
                gs.requestScrollToItem(anchorIdx, anchorOff)
            }
        } else {
            val ls = listState ?: return
            val anchorIdx = ls.firstVisibleItemIndex
            val anchorOff = ls.firstVisibleItemScrollOffset
            val nextList = workingBlocks.toMutableList()
            val moved = nextList.removeAt(fromIdx)
            nextList.add(toIdx, moved)
            workingBlocks = nextList
            if (fromLazyIdx == anchorIdx || toLazyIdx == anchorIdx ||
                (fromLazyIdx < anchorIdx) != (toLazyIdx < anchorIdx)
            ) {
                ls.requestScrollToItem(anchorIdx, anchorOff)
            }
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun finishDrag(blockKey: String, commitOrder: Boolean) {
        if (draggedKey != blockKey) return
        val orderedKeys = workingBlocks.map { it.key }
        val curTopLeft = computeFloatingCardTopLeft(containerViewportHeightPx())
        val targetSlotRect = resolveLogicalSlotRects()[blockKey]
            ?: itemRectsInContainer[blockKey]
        val targetSlotTopLeft = targetSlotRect?.topLeft
        val liveScale = liftAnimScale.value.coerceAtLeast(1f)
        val liveHighlight = liftAnimHighlight.value.coerceIn(0f, 1f)
        val residual = if (targetSlotTopLeft != null) {
            curTopLeft - targetSlotTopLeft
        } else {
            Offset.Zero
        }
        val needsSettle = targetSlotTopLeft != null && (
            abs(residual.x) > 0.5f ||
                abs(residual.y) > 0.5f ||
                liveScale > 1.001f ||
                liveHighlight > 0.01f
            )
        if (commitOrder && orderedKeys != lastSyncedExternalKeys) {
            if (needsSettle) {
                deferredCommitKeys = orderedKeys
            } else {
                deferredCommitKeys = null
                pendingCommittedOrder = orderedKeys
                onCommitManualOrder?.invoke(orderedKeys)
            }
        } else if (!commitOrder) {
            deferredCommitKeys = null
        }

        if (needsSettle) {
            settleTracker.pendingX = curTopLeft.x
            settleTracker.pendingY = curTopLeft.y
            settleTracker.targetX = targetSlotTopLeft.x
            settleTracker.targetY = targetSlotTopLeft.y
            settleTracker.pendingScale = liveScale
            settleTracker.pendingHighlight = liveHighlight
            settleTracker.hasPending = true
            settleTracker.generation++
            settlingKey = blockKey
        } else {
            settleTracker.hasPending = false
            settlingKey = null
        }
        draggedKey = null
        dragGrabOffset = Offset.Zero
    }

    fun resetOnExit() {
        flushDeferredCommit()
        if (draggedKey != null) {
            draggedKey = null
            dragGrabOffset = Offset.Zero
        }
        if (settlingKey != null) {
            settleTracker.hasPending = false
            settlingKey = null
        }
    }
}

@Composable
internal fun rememberShelfManualDragReorderState(
    initialBlocks: List<ShelfBookBlock>,
    isGridMode: Boolean,
    gridState: LazyGridState? = null,
    listState: LazyListState? = null,
    headerItemCount: Int,
    onCommitManualOrder: ((List<String>) -> Unit)?,
    onVisualStateChanged: (() -> Unit)?,
): ShelfManualDragReorderState {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val state = remember(isGridMode, gridState, listState) {
        ShelfManualDragReorderState(
            initialBlocks = initialBlocks,
            isGridMode = isGridMode,
            gridState = gridState,
            listState = listState,
            initialHeaderItemCount = headerItemCount,
            initialDensity = density,
            initialHaptics = haptics,
            initialOnCommitManualOrder = onCommitManualOrder,
            initialOnVisualStateChanged = onVisualStateChanged,
        )
    }
    state.syncInputs(
        externalBlocks = initialBlocks,
        headerItemCount = headerItemCount,
        density = density,
        haptics = haptics,
        onCommitManualOrder = onCommitManualOrder,
        onVisualStateChanged = onVisualStateChanged,
    )
    return state
}

@Composable
internal fun ShelfManualDragReorderEffects(
    externalBlocks: List<ShelfBookBlock>,
    isManualReorderEnabled: Boolean,
    reorderState: ShelfManualDragReorderState,
    topClearanceDp: Dp,
    bottomClearanceDp: Dp,
) {
    val density = LocalDensity.current

    // 1. Tactile lift spring & highlight fade-in on pickup
    LaunchedEffect(reorderState.draggedKey) {
        if (reorderState.draggedKey != null) {
            reorderState.liftAnimScale.snapTo(1f)
            reorderState.liftAnimHighlight.snapTo(0f)
            coroutineScope {
                launch {
                    reorderState.liftAnimScale.animateTo(
                        targetValue = reorderState.elevatedScaleTarget(),
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = 460f,
                            visibilityThreshold = 0.002f,
                        ),
                    )
                }
                launch {
                    reorderState.liftAnimHighlight.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    )
                }
            }
        } else {
            reorderState.liftAnimScale.snapTo(1f)
            reorderState.liftAnimHighlight.snapTo(0f)
        }
    }

    // 2. Seamless drop spring settle into live target slot (matches SeriesDragReorderEffects 1:1)
    LaunchedEffect(reorderState.settlingKey, reorderState.settleTracker.generation) {
        val targetKey = reorderState.settlingKey ?: return@LaunchedEffect
        val startX = reorderState.settleTracker.pendingX
        val startY = reorderState.settleTracker.pendingY
        val endX = reorderState.settleTracker.targetX
        val endY = reorderState.settleTracker.targetY
        val startScale = reorderState.settleTracker.pendingScale
        val startHighlight = reorderState.settleTracker.pendingHighlight
        reorderState.settleAnimX.snapTo(startX)
        reorderState.settleAnimY.snapTo(startY)
        reorderState.settleAnimScale.snapTo(startScale)
        reorderState.settleAnimHighlight.snapTo(startHighlight)
        reorderState.settleTracker.hasPending = false
        // Allow 1 frame for final lazy item placement if a swap occurred right on release
        withFrameNanos { }
        val liveSlotRect = reorderState.resolveLogicalSlotRects()[targetKey]
            ?: reorderState.itemRectsInContainer[targetKey]
        val finalEndX = liveSlotRect?.left ?: endX
        val finalEndY = liveSlotRect?.top ?: endY
        val settleSpec = spring<Float>(
            dampingRatio = 0.84f,
            stiffness = 420f,
            visibilityThreshold = 0.5f,
        )
        val scaleSpec = spring<Float>(
            dampingRatio = 0.84f,
            stiffness = 420f,
            visibilityThreshold = 0.002f,
        )
        try {
            coroutineScope {
                launch { reorderState.settleAnimX.animateTo(finalEndX, animationSpec = settleSpec) }
                launch { reorderState.settleAnimY.animateTo(finalEndY, animationSpec = settleSpec) }
                launch { reorderState.settleAnimScale.animateTo(1f, animationSpec = scaleSpec) }
                launch {
                    reorderState.settleAnimHighlight.animateTo(
                        0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    )
                }
            }
        } finally {
            if (reorderState.settlingKey == targetKey) {
                reorderState.settlingKey = null
            }
            reorderState.flushDeferredCommit()
            reorderState.onVisualStateChanged?.invoke()
        }
    }

    // 3. Anti-flicker external sync (ignores pre-commit stale snapshot while ViewModel persists)
    LaunchedEffect(
        externalBlocks,
        isManualReorderEnabled,
        reorderState.draggedKey,
        reorderState.settlingKey,
        reorderState.pendingCommittedOrder,
        reorderState.deferredCommitKeys,
    ) {
        if (reorderState.draggedKey != null ||
            reorderState.settlingKey != null ||
            reorderState.deferredCommitKeys != null
        ) {
            return@LaunchedEffect
        }
        val incomingKeys = externalBlocks.map { it.key }
        val pending = reorderState.pendingCommittedOrder
        if (pending != null) {
            when {
                incomingKeys == pending -> {
                    reorderState.pendingCommittedOrder = null
                    reorderState.lastSyncedExternalKeys = incomingKeys
                    reorderState.workingBlocks = externalBlocks
                }
                incomingKeys == reorderState.lastSyncedExternalKeys -> {
                    delay(700L)
                    if (reorderState.pendingCommittedOrder == pending &&
                        reorderState.draggedKey == null &&
                        reorderState.settlingKey == null
                    ) {
                        reorderState.pendingCommittedOrder = null
                        reorderState.lastSyncedExternalKeys = incomingKeys
                        reorderState.workingBlocks = externalBlocks
                    }
                }
                else -> {
                    reorderState.pendingCommittedOrder = null
                    reorderState.lastSyncedExternalKeys = incomingKeys
                    reorderState.workingBlocks = externalBlocks
                }
            }
        } else {
            reorderState.lastSyncedExternalKeys = incomingKeys
            reorderState.workingBlocks = externalBlocks
        }
    }

    LaunchedEffect(isManualReorderEnabled) {
        if (!isManualReorderEnabled) {
            reorderState.resetOnExit()
        }
    }

    DisposableEffect(reorderState) {
        onDispose {
            reorderState.resetOnExit()
        }
    }

    // 4. Frame-accurate withFrameNanos auto-scroll with quadratic speed ramp & live swap
    LaunchedEffect(reorderState.draggedKey) {
        val activeKey = reorderState.draggedKey ?: return@LaunchedEffect
        var lastFrameNanos = 0L
        val minSpeedPxPerSec = with(density) { 220.dp.toPx() }
        val maxSpeedPxPerSec = with(density) { 920.dp.toPx() }
        val rampSpanPx = with(density) { 96.dp.toPx() }.coerceAtLeast(1f)
        val topClearancePx = with(density) { topClearanceDp.toPx() }
        val topHotZoneInsetPx = topClearancePx + with(density) { 58.dp.toPx() }
        val bottomHotZoneInsetPx = with(density) { bottomClearanceDp.toPx() } + with(density) { 48.dp.toPx() }
        val bottomCardMarginPx = with(density) { 12.dp.toPx() }
        while (reorderState.draggedKey == activeKey) {
            val dtSec = withFrameNanos { frameNanos ->
                val dt = if (lastFrameNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.004f, 0.033f)
                }
                lastFrameNanos = frameNanos
                dt
            }
            if (reorderState.draggedKey != activeKey) break
            val containerH = reorderState.containerViewportHeightPx()
            val fingerY = reorderState.dragFingerPos.y
            val rawTop = fingerY - reorderState.dragGrabOffset.y
            val rawBottom = rawTop + reorderState.draggedItemSize.height.toFloat()
            val topTriggerY = topHotZoneInsetPx.coerceAtMost(containerH * 0.42f)
            val bottomTriggerY = (containerH - bottomHotZoneInsetPx).coerceAtLeast(topTriggerY + 1f)
            val topEdgeLimit = topClearancePx - with(density) { 4.dp.toPx() }
            val bottomEdgeLimit = containerH - bottomCardMarginPx
            val scrollDelta = when {
                fingerY < topTriggerY || rawTop < topEdgeLimit -> {
                    val norm = maxOf(
                        (topTriggerY - fingerY) / rampSpanPx,
                        (topEdgeLimit - rawTop) / rampSpanPx,
                    ).coerceIn(0f, 1f)
                    val speed = minSpeedPxPerSec + (maxSpeedPxPerSec - minSpeedPxPerSec) * norm * (0.4f + 0.6f * norm)
                    -speed * dtSec
                }
                fingerY > bottomTriggerY || rawBottom > bottomEdgeLimit -> {
                    val norm = maxOf(
                        (fingerY - bottomTriggerY) / rampSpanPx,
                        (rawBottom - bottomEdgeLimit) / rampSpanPx,
                    ).coerceIn(0f, 1f)
                    val speed = minSpeedPxPerSec + (maxSpeedPxPerSec - minSpeedPxPerSec) * norm * (0.4f + 0.6f * norm)
                    speed * dtSec
                }
                else -> 0f
            }
            if (scrollDelta != 0f) {
                val scrolled = if (reorderState.isGridMode) {
                    reorderState.gridState?.scrollBy(scrollDelta) ?: 0f
                } else {
                    reorderState.listState?.scrollBy(scrollDelta) ?: 0f
                }
                if (abs(scrolled) > 0.01f) {
                    reorderState.trySwapDraggedItemAt(reorderState.currentFloatingCardCenter())
                }
            }
        }
    }
}

/**
 * Container-level pointer input matching [seriesDragReorderPointerInput] 1:1:
 * - Grid top-right drag handle (`46.dp` zone + `6.dp` inflate) & List right drag handle
 *   (`54.dp` zone + `6.dp` inflate) lift immediately (`0ms`);
 * - Grid tile body and List row body lift after [SHELF_MANUAL_DRAG_BODY_HOLD_MS] (`130ms`)
 *   without stealing vertical scroll swipes.
 */
internal fun Modifier.shelfManualDragReorderPointerInput(
    enabled: Boolean,
    isGridMode: Boolean,
    reorderState: ShelfManualDragReorderState,
): Modifier {
    if (!enabled) return this
    return pointerInput(enabled, isGridMode, reorderState) {
        val handleInflatePx = 6.dp.toPx()
        val gridHandleZonePx = 46.dp.toPx()
        val listHandleZonePx = 54.dp.toPx()
        val touchSlopPx = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial,
            )
            if (reorderState.draggedKey != null) return@awaitEachGesture
            val slotRects = reorderState.resolveLogicalSlotRects()
            if (slotRects.isEmpty()) return@awaitEachGesture

            var hitKey: String? = null
            var hitDistSq = Float.MAX_VALUE
            for ((key, slot) in slotRects) {
                val hRect = if (isGridMode) {
                    Rect(
                        left = (slot.right - gridHandleZonePx).coerceAtLeast(slot.left),
                        top = slot.top,
                        right = slot.right,
                        bottom = (slot.top + gridHandleZonePx).coerceAtMost(slot.bottom),
                    )
                } else {
                    Rect(
                        left = (slot.right - listHandleZonePx).coerceAtLeast(slot.left),
                        top = slot.top,
                        right = slot.right,
                        bottom = slot.bottom,
                    )
                }
                if (hRect.inflate(handleInflatePx).contains(down.position)) {
                    val dx = down.position.x - hRect.center.x
                    val dy = down.position.y - hRect.center.y
                    val dSq = dx * dx + dy * dy
                    if (dSq < hitDistSq) {
                        hitDistSq = dSq
                        hitKey = key
                    }
                }
            }

            var startFingerPos = down.position
            if (hitKey == null) {
                val bodyCandidateKey = slotRects.entries.firstOrNull { (_, slot) ->
                    slot.contains(down.position)
                }?.key ?: return@awaitEachGesture

                var cancelled = false
                val timedOut = withTimeoutOrNull(SHELF_MANUAL_DRAG_BODY_HOLD_MS) {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Main)
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                            ?: ev.changes.firstOrNull()
                        if (ch == null || !ch.pressed) {
                            cancelled = true
                            break
                        }
                        startFingerPos = ch.position
                        if ((ch.position - down.position).getDistance() > touchSlopPx) {
                            cancelled = true
                            break
                        }
                    }
                }
                if (cancelled || timedOut != null) return@awaitEachGesture
                hitKey = bodyCandidateKey
            }

            val grabbedKey = hitKey
            val itemRect = reorderState.resolveLogicalSlotRects()[grabbedKey]
                ?: reorderState.itemRectsInContainer[grabbedKey]
                ?: return@awaitEachGesture

            down.consume()
            reorderState.beginDrag(
                blockKey = grabbedKey,
                itemRect = itemRect,
                startFingerPos = startFingerPos,
            )

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        change?.consume()
                        break
                    }
                    change.consume()
                    reorderState.dragFingerPos = change.position
                    reorderState.trySwapDraggedItemAt(reorderState.currentFloatingCardCenter())
                }
            } finally {
                reorderState.finishDrag(
                    blockKey = grabbedKey,
                    commitOrder = true,
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.ShelfFloatingDraggedGridTile(
    overlayBlock: ShelfBookBlock,
    reorderState: ShelfManualDragReorderState,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
) {
    val density = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val floatW = with(density) { draggedItemSize.width.coerceAtLeast(1).toDp() }
    val floatH = with(density) { draggedItemSize.height.coerceAtLeast(1).toDp() }
    val overlayHighlight = when {
        reorderState.draggedKey != null -> reorderState.liftAnimHighlight.value.coerceIn(0f, 1f)
        reorderState.settleTracker.hasPending -> reorderState.settleTracker.pendingHighlight.coerceIn(0f, 1f)
        else -> reorderState.settleAnimHighlight.value.coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(width = floatW, height = floatH)
            .zIndex(20f)
            .graphicsLayer {
                if (reorderState.draggedKey != null) {
                    val topLeft = reorderState.computeFloatingCardTopLeft(reorderState.containerViewportHeightPx())
                    val s = reorderState.liftAnimScale.value
                    translationX = topLeft.x
                    translationY = topLeft.y
                    scaleX = s
                    scaleY = s
                } else {
                    val pending = reorderState.settleTracker.hasPending
                    translationX = if (pending) reorderState.settleTracker.pendingX else reorderState.settleAnimX.value
                    translationY = if (pending) reorderState.settleTracker.pendingY else reorderState.settleAnimY.value
                    val s = if (pending) reorderState.settleTracker.pendingScale else reorderState.settleAnimScale.value
                    scaleX = s
                    scaleY = s
                }
                clip = false
            },
    ) {
        ShelfUnifiedTrayBookCell(
            block = overlayBlock,
            palette = palette,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            isPartial = isPartial,
            activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
            seriesSlotAlpha = seriesSlotAlpha,
            onCoverPlaced = null,
            onClick = { _ -> },
            onLongClick = {},
            interactive = false,
            isReorderMode = true,
            dragHighlightProgress = overlayHighlight,
            modifier = Modifier.size(width = floatW, height = floatH),
        )
    }
}

@Composable
internal fun BoxScope.ShelfFloatingDraggedListRow(
    overlayBlock: ShelfBookBlock,
    listMetrics: ShelfListRowMetrics,
    reorderState: ShelfManualDragReorderState,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
) {
    val density = LocalDensity.current
    val draggedItemSize = reorderState.draggedItemSize
    val cardInsetPadDp = 10.dp
    val rowVerticalPadDp = listMetrics.rowVerticalPadDp
    val coverHeightDp = listMetrics.coverHeightDp
    val floatW = with(density) { draggedItemSize.width.coerceAtLeast(1).toDp() } + cardInsetPadDp * 2
    val floatH = coverHeightDp + cardInsetPadDp * 2
    val padXPx = with(density) { cardInsetPadDp.toPx() }
    val padYDeltaPx = with(density) { (rowVerticalPadDp - cardInsetPadDp).toPx() }
    val overlayHighlight = when {
        reorderState.draggedKey != null -> reorderState.liftAnimHighlight.value.coerceIn(0f, 1f)
        reorderState.settleTracker.hasPending -> reorderState.settleTracker.pendingHighlight.coerceIn(0f, 1f)
        else -> reorderState.settleAnimHighlight.value.coerceIn(0f, 1f)
    }
    val listFloatCornerPx = with(density) { 18.dp.toPx() }
    val listFloatBlurPx = with(density) { 12.dp.toPx() }
    val listFloatShadowDyPx = with(density) { 3.dp.toPx() }
    val isLight = palette.isLight

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(width = floatW, height = floatH)
            .zIndex(20f)
            .graphicsLayer {
                if (reorderState.draggedKey != null) {
                    val topLeft = reorderState.computeFloatingCardTopLeft(reorderState.containerViewportHeightPx())
                    val s = reorderState.liftAnimScale.value
                    translationX = topLeft.x - padXPx
                    translationY = topLeft.y + padYDeltaPx
                    scaleX = s
                    scaleY = s
                } else {
                    val pending = reorderState.settleTracker.hasPending
                    translationX = (if (pending) reorderState.settleTracker.pendingX else reorderState.settleAnimX.value) - padXPx
                    translationY = (if (pending) reorderState.settleTracker.pendingY else reorderState.settleAnimY.value) + padYDeltaPx
                    val s = if (pending) reorderState.settleTracker.pendingScale else reorderState.settleAnimScale.value
                    scaleX = s
                    scaleY = s
                }
                clip = false
            }
            .drawBehind {
                val sAlpha = (overlayHighlight * overlayHighlight) *
                    (if (isLight) 0.14f else 0.36f)
                if (sAlpha <= 0.004f || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    return@drawBehind
                }
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = listFloatShadowDyPx,
                    width = size.width,
                    height = size.height,
                    spreadPx = listFloatBlurPx,
                    tint = Color(0xFF060810),
                    alpha = sAlpha,
                    cornerRadiusPx = listFloatCornerPx,
                )
            },
    ) {
        ShelfListRowItem(
            block = overlayBlock,
            cardHeight = floatH,
            rowVerticalPad = cardInsetPadDp,
            palette = palette,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            isPartial = isPartial,
            activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
            seriesSlotAlpha = seriesSlotAlpha,
            onCoverPlaced = null,
            onClick = { _ -> },
            onLongClick = {},
            onEditMeta = null,
            dragHandleModifier = null,
            interactive = false,
            showDragHandle = true,
            dragHighlightProgress = overlayHighlight,
            horizontalContentPad = cardInsetPadDp,
        )
    }
}
