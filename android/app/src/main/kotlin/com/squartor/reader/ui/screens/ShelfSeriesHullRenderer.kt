package com.squartor.reader.ui.screens

import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun SeriesMorphEffects(
    drawerBlock: ShelfBookBlock,
    isSeriesOpen: Boolean,
    seriesDrawerGridMode: Boolean,
    morphState: SeriesMorphState,
    seriesOriginRect: Rect?,
    sortedBlocks: List<ShelfBookBlock>,
    shelfBlockOriginCoords: Map<String, LayoutCoordinates>,
    seriesTileCoverCoords: MutableMap<String, LayoutCoordinates>,
    preparedThumbCache: LruCache<String, ImageBitmap>,
    activeSeriesBoundsT: MutableFloatState,
    activeSeriesSlotAlpha: MutableFloatState,
    seriesLiveState: SeriesModalLiveHolder,
    activeSeriesBlockKeyState: MutableState<String?>,
    retainedSeriesBlockState: MutableState<ShelfBookBlock?>,
    resolvedAccelerateSeriesCloseState: State<Boolean>,
    resolvedIsReaderOverlayActiveState: State<Boolean>,
    dismissedDuringReaderCloseState: MutableState<Boolean>,
    onClearSeriesOriginRect: () -> Unit,
) {
    LaunchedEffect(drawerBlock.key) {
        // Warm visible volume thumbnails 1-per-frame so texture uploads never spike mid-flight.
        val visibleBooks = drawerBlock.books.take(9)
        for (book in visibleBooks) {
            val thumb = CoverAssetCache.getThumb(book.id) ?: continue
            if (preparedThumbCache.get(book.id) === thumb) continue
            runCatching { thumb.prepareToDraw() }
            preparedThumbCache.put(book.id, thumb)
            withFrameNanos { }
        }
        delay(220L)
        val missingThumbs = drawerBlock.books.filter { CoverAssetCache.getThumb(it.id) == null }
        if (missingThumbs.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                books = missingThumbs,
                includeExtendedAssets = false,
                coalesceBatchUpdates = true,
                isHomeRelevant = false,
            )
        }
        val remainingThumbs = drawerBlock.books.drop(9).take(12)
        for (book in remainingThumbs) {
            val thumb = CoverAssetCache.getThumb(book.id) ?: continue
            if (preparedThumbCache.get(book.id) === thumb) continue
            runCatching { thumb.prepareToDraw() }
            preparedThumbCache.put(book.id, thumb)
            withFrameNanos { }
        }
    }

    LaunchedEffect(isSeriesOpen, drawerBlock.key, seriesOriginRect, sortedBlocks) {
        val liveOrigin = shelfBlockOriginCoords[drawerBlock.key]
            ?.takeIf { it.isAttached }
            ?.unclippedBoundsInRoot()
            ?: seriesOriginRect
        if (liveOrigin != null && liveOrigin.width >= 8f && liveOrigin.height >= 8f) {
            morphState.capturedOriginRect = liveOrigin
            seriesLiveState.lastStackRect = liveOrigin
        }
    }

    val latestAccelerateCloseState = rememberUpdatedState(resolvedAccelerateSeriesCloseState.value)

    // Drive coordinated 3-axis Q-bounce glass bloom + per-book staggered "跳出来" pop-out springs
    // + single-frame atomic settle handoff & teardown.
    // Keyed ONLY on (isSeriesOpen, drawerBlock.key) so updating dismissedDuringReaderClose never cancels mid-close.
    LaunchedEffect(isSeriesOpen, drawerBlock.key) {
        if (isSeriesOpen) {
            dismissedDuringReaderCloseState.value = false
            seriesLiveState.dismissedByDoubleBack = false
            activeSeriesSlotAlpha.floatValue = 0f
            val fromRest = maxOf(
                morphState.widthT.value,
                morphState.heightT.value,
                morphState.centerT.value,
            ) < 0.05f
            val activeLaunchCount = min(drawerBlock.books.size, if (seriesDrawerGridMode) 9 else 8)
                .coerceIn(1, MAX_SERIES_FLYING_ITEMS)
            if (fromRest) {
                morphState.popArcEnvelope.snapTo(1f)
            }
            coroutineScope {
                if (!fromRest) {
                    launch {
                        morphState.popArcEnvelope.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
                        )
                    }
                }
                // Lively Q-elastic Liquid Glass open springs with crisp overshoot & zero sluggish wobble
                launch {
                    morphState.centerT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.70f,
                            stiffness = 390f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.55f else morphState.centerT.velocity,
                    )
                }
                launch {
                    morphState.widthT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.67f,
                            stiffness = 410f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.68f else morphState.widthT.velocity,
                    )
                }
                launch {
                    morphState.heightT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.70f,
                            stiffness = 365f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.52f else morphState.heightT.velocity,
                    )
                }
                for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                    if (slotIdx >= activeLaunchCount) {
                        morphState.bookPopTs[slotIdx].snapTo(1f)
                        continue
                    }
                    launch {
                        if (fromRest && slotIdx > 0) {
                            delay((slotIdx * 10L).coerceAtMost(80L))
                        }
                        val isLead = slotIdx == 0
                        morphState.bookPopTs[slotIdx].animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = if (isLead) 0.72f else 0.66f,
                                stiffness = if (isLead) 385f else 415f,
                                visibilityThreshold = 0.002f,
                            ),
                            initialVelocity = if (fromRest) {
                                if (isLead) 0.65f else 0.92f
                            } else {
                                morphState.bookPopTs[slotIdx].velocity
                            },
                        )
                    }
                }
            }
            morphState.centerT.snapTo(1f)
            morphState.widthT.snapTo(1f)
            morphState.heightT.snapTo(1f)
            morphState.popArcEnvelope.snapTo(0f)
            for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                morphState.bookPopTs[slotIdx].snapTo(1f)
            }
            Snapshot.withMutableSnapshot {
                morphState.settledOpenState.value = true
                activeSeriesBoundsT.floatValue = 1f
                seriesLiveState.boundsT = 1f
                seriesLiveState.contentAlpha = 1f
                morphState.closeSnapshotRef[0] = null
                morphState.hullState.invalidate()
            }
        } else {
            morphState.settledOpenState.value = false
            if (resolvedIsReaderOverlayActiveState.value) {
                dismissedDuringReaderCloseState.value = true
                seriesLiveState.dismissedByDoubleBack = true
            }
            val fastClose = latestAccelerateCloseState.value ||
                dismissedDuringReaderCloseState.value ||
                resolvedIsReaderOverlayActiveState.value
            val closeDamping = 0.80f
            val nearSettledAtClose = maxOf(
                morphState.widthT.value,
                morphState.heightT.value,
                morphState.centerT.value,
            ) >= 0.96f
            if (nearSettledAtClose) {
                morphState.popArcEnvelope.snapTo(0f)
            }
            val closeOriginTop = shelfBlockOriginCoords[drawerBlock.key]
                ?.takeIf { it.isAttached }
                ?.unclippedBoundsInRoot()
                ?.top
            coroutineScope {
                val closeSpringsJob = launch {
                    if (!nearSettledAtClose && morphState.popArcEnvelope.value > 0.002f) {
                        launch {
                            morphState.popArcEnvelope.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                    val closeLaunchVel = if (nearSettledAtClose) -0.25f else 0f
                    // Brisk synchronized Q-elastic gather back into Shelf stack
                    launch {
                        morphState.centerT.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = closeDamping,
                                stiffness = if (fastClose) 660f else 430f,
                                visibilityThreshold = 0.006f,
                            ),
                            initialVelocity = if (nearSettledAtClose) closeLaunchVel else morphState.centerT.velocity,
                        )
                    }
                    launch {
                        morphState.widthT.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = closeDamping,
                                stiffness = if (fastClose) 650f else 440f,
                                visibilityThreshold = 0.006f,
                            ),
                            initialVelocity = if (nearSettledAtClose) closeLaunchVel else morphState.widthT.velocity,
                        )
                    }
                    launch {
                        morphState.heightT.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = closeDamping,
                                stiffness = if (fastClose) 630f else 410f,
                                visibilityThreshold = 0.006f,
                            ),
                            initialVelocity = if (nearSettledAtClose) closeLaunchVel else morphState.heightT.velocity,
                        )
                    }
                    for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                        if (morphState.bookPopTs[slotIdx].value > 0.001f) {
                            launch {
                                val isLead = slotIdx == 0
                                morphState.bookPopTs[slotIdx].animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.82f,
                                        stiffness = when {
                                            fastClose && isLead -> 660f
                                            fastClose -> 720f
                                            isLead -> 440f
                                            else -> 490f
                                        },
                                        visibilityThreshold = 0.006f,
                                    ),
                                    initialVelocity = if (nearSettledAtClose) -0.20f else morphState.bookPopTs[slotIdx].velocity,
                                )
                            }
                        } else {
                            morphState.bookPopTs[slotIdx].snapTo(0f)
                        }
                    }
                }
                val scrollHandoffWatcher = launch {
                    var sawLiveOrigin = closeOriginTop != null
                    while (closeSpringsJob.isActive) {
                        withFrameNanos { }
                        val liveOrigin = shelfBlockOriginCoords[drawerBlock.key]
                            ?.takeIf { it.isAttached }
                            ?.unclippedBoundsInRoot()
                        if (liveOrigin != null) {
                            sawLiveOrigin = true
                        }
                        val boundsT = maxOf(
                            morphState.widthT.value.coerceIn(0f, 1f),
                            morphState.heightT.value.coerceIn(0f, 1f),
                            morphState.centerT.value.coerceIn(0f, 1f),
                        )
                        val scrolled = closeOriginTop != null && liveOrigin != null &&
                            kotlin.math.abs(liveOrigin.top - closeOriginTop) > 4f
                        if ((sawLiveOrigin && liveOrigin == null) || (scrolled && boundsT <= 0.14f)) {
                            closeSpringsJob.cancel()
                            break
                        }
                    }
                }
                closeSpringsJob.join()
                scrollHandoffWatcher.cancel()
            }
            // Atomic settle teardown once all axes & books converge to rest:
            // restore shelf slot & unmount overlay on the exact same Snapshot frame.
            morphState.centerT.snapTo(0f)
            morphState.widthT.snapTo(0f)
            morphState.heightT.snapTo(0f)
            morphState.popArcEnvelope.snapTo(0f)
            for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                morphState.bookPopTs[slotIdx].snapTo(0f)
            }
            Snapshot.withMutableSnapshot {
                morphState.settledOpenState.value = false
                dismissedDuringReaderCloseState.value = false
                if (!resolvedIsReaderOverlayActiveState.value) {
                    seriesLiveState.dismissedByDoubleBack = false
                    seriesLiveState.activeLeadBook = null
                }
                activeSeriesBoundsT.floatValue = 0f
                activeSeriesSlotAlpha.floatValue = 1f
                seriesLiveState.boundsT = 0f
                seriesLiveState.contentAlpha = 0f
                seriesLiveState.collapsedToGrid = true
                seriesTileCoverCoords.clear()
                onClearSeriesOriginRect()
                retainedSeriesBlockState.value = null
            }
        }
    }

    // Only subscribe activeSeriesBoundsT per-frame when Reader/Hero overlay is active,
    // reading resolvedIsReaderOverlayActiveState inside snapshotFlow (NEVER in composition)
    // so tapping a book inside the Series modal triggers zero ShelfSeriesModalOverlay recomposition.
    LaunchedEffect(drawerBlock.key, resolvedIsReaderOverlayActiveState) {
        snapshotFlow {
            if (resolvedIsReaderOverlayActiveState.value) {
                maxOf(
                    morphState.widthT.value.coerceIn(0f, 1f),
                    morphState.heightT.value.coerceIn(0f, 1f),
                )
            } else {
                Float.NaN
            }
        }.collect { t ->
            if (!t.isNaN()) {
                activeSeriesBoundsT.floatValue = t
                seriesLiveState.boundsT = t
                seriesLiveState.contentAlpha = smoothstepSeries(((t - 0.44f) / 0.36f).coerceIn(0f, 1f))
            }
        }
    }

    DisposableEffect(drawerBlock.key) {
        onDispose {
            // Only restore shelf slot if no replacement series block took over activeSeriesBlockKeyState
            if (activeSeriesBlockKeyState.value == null && retainedSeriesBlockState.value == null) {
                activeSeriesBoundsT.floatValue = 0f
                activeSeriesSlotAlpha.floatValue = 1f
                seriesLiveState.boundsT = 0f
                seriesLiveState.contentAlpha = 0f
                if (!resolvedIsReaderOverlayActiveState.value) {
                    dismissedDuringReaderCloseState.value = false
                    seriesLiveState.dismissedByDoubleBack = false
                    seriesLiveState.activeLeadBook = null
                }
            }
        }
    }
}

@Stable
internal class SeriesDragSettleTracker {
    var hasPending: Boolean by mutableStateOf(false)
    var pendingX: Float = 0f
    var pendingY: Float = 0f
    var targetX: Float = 0f
    var targetY: Float = 0f
    var pendingScale: Float = 1f
    var generation: Int by mutableIntStateOf(0)
}

/**
 * State & physics host for drag-reordering volumes inside the Series modal (Grid and List modes),
 * slot hit-testing, hysteresis swapping, drop spring settle, and deferred ViewModel commit.
 */
@Stable
internal class SeriesDragReorderState(
    initialBooks: List<BookEntry>,
    private val workingBooksRef: Array<List<BookEntry>>,
    val modalGridState: LazyGridState,
    val modalListState: LazyListState,
    initialGridMode: Boolean,
    initialDensity: Density,
    initialPowerSave: Boolean,
    initialHaptics: HapticFeedback,
    initialOnReorderSeriesBooks: (List<String>) -> Unit,
) {
    private val _workingBooks: MutableState<List<BookEntry>> = mutableStateOf(initialBooks)
    var workingBooks: List<BookEntry>
        get() = _workingBooks.value
        set(value) {
            _workingBooks.value = value
            workingBooksRef[0] = value
        }

    var lastSyncedExternalIds: List<String> by mutableStateOf(initialBooks.map { it.id })
    var pendingCommittedOrder: List<String>? by mutableStateOf(null)
    var draggedBookId: String? by mutableStateOf(null)
    var dragFingerPos: Offset by mutableStateOf(Offset.Zero)
    var dragGrabOffset: Offset by mutableStateOf(Offset.Zero)
    var draggedItemSize: IntSize by mutableStateOf(IntSize.Zero)
    var draggedItemStartX: Float by mutableFloatStateOf(0f)
    val dragContainerCoordsHolder: Array<LayoutCoordinates?> = arrayOfNulls(1)
    val itemRectsInContainer: MutableMap<String, Rect> = mutableMapOf()
    val handleRectsInContainer: MutableMap<String, Rect> = mutableMapOf()
    var unsubmittedOrder: List<String>? by mutableStateOf(null)
    var settlingBookId: String? by mutableStateOf(null)
    val settleAnimX: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val settleAnimY: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val settleAnimScale: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val settleAnimHighlight: Animatable<Float, AnimationVector1D> = Animatable(1f)
    val settleTracker: SeriesDragSettleTracker = SeriesDragSettleTracker()

    var isGridMode: Boolean = initialGridMode
        private set
    var density: Density = initialDensity
        private set
    var powerSave: Boolean = initialPowerSave
        private set
    var haptics: HapticFeedback = initialHaptics
        private set
    var onReorderSeriesBooks: (List<String>) -> Unit = initialOnReorderSeriesBooks
        private set

    init {
        workingBooksRef[0] = initialBooks
    }

    fun syncInputs(
        isGridMode: Boolean,
        density: Density,
        powerSave: Boolean,
        haptics: HapticFeedback,
        onReorderSeriesBooks: (List<String>) -> Unit,
    ) {
        if (this.isGridMode != isGridMode) {
            this.isGridMode = isGridMode
            itemRectsInContainer.clear()
            handleRectsInContainer.clear()
        }
        this.density = density
        this.powerSave = powerSave
        this.haptics = haptics
        this.onReorderSeriesBooks = onReorderSeriesBooks
        workingBooksRef[0] = _workingBooks.value
    }

    fun recordItemBounds(bookId: String, coords: LayoutCoordinates) {
        val c = dragContainerCoordsHolder[0]
        if (c != null && c.isAttached && coords.isAttached) {
            itemRectsInContainer[bookId] = c.localBoundingBoxOf(coords, clipBounds = false)
        }
    }

    fun recordHandleBounds(bookId: String, coords: LayoutCoordinates) {
        val c = dragContainerCoordsHolder[0]
        if (c != null && c.isAttached && coords.isAttached) {
            handleRectsInContainer[bookId] = c.localBoundingBoxOf(coords, clipBounds = false)
        }
    }

    fun flushUnsubmittedOrder() {
        val pending = unsubmittedOrder ?: return
        unsubmittedOrder = null
        if (pending != lastSyncedExternalIds) {
            pendingCommittedOrder = pending
            onReorderSeriesBooks(pending)
        }
    }

    fun containerViewportHeightPx(): Float {
        return dragContainerCoordsHolder[0]?.takeIf { it.isAttached }?.size?.height?.toFloat()
            ?: if (isGridMode) {
                modalGridState.layoutInfo.viewportSize.height.toFloat()
            } else {
                modalListState.layoutInfo.viewportSize.height.toFloat()
            }
    }

    fun computeFloatingCardTopLeft(containerHeightPx: Float): Offset {
        val wPx = draggedItemSize.width.toFloat().coerceAtLeast(1f)
        val hPx = draggedItemSize.height.toFloat().coerceAtLeast(1f)
        val rawTopLeft = dragFingerPos - dragGrabOffset
        // Allow floating card center to reach all the way to top=0 and bottom=containerHeightPx
        // so grabbing a tall Grid tile by its top-right handle never freezes the card away from the finger.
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
            val info = modalGridState.layoutInfo
            val startY = info.viewportStartOffset.toFloat()
            val minRawX = info.visibleItemsInfo.minOfOrNull { it.offset.x } ?: 0
            val xOrigin = if (minRawX < (hPadPx * 0.5f).roundToInt()) hPadPx else 0f
            buildMap(info.visibleItemsInfo.size) {
                for (item in info.visibleItemsInfo) {
                    val key = item.key as? String ?: continue
                    val left = item.offset.x.toFloat() + xOrigin
                    val top = item.offset.y.toFloat() - startY
                    put(key, Rect(left, top, left + item.size.width, top + item.size.height))
                }
            }
        } else {
            val info = modalListState.layoutInfo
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
                    val top = item.offset.toFloat() - startY
                    put(key, Rect(hPadPx, top, rightEdge, top + item.size))
                }
            }
        }
    }

    fun beginDrag(bookId: String, itemRect: Rect, startFingerPos: Offset) {
        settlingBookId = null
        settleTracker.hasPending = false
        draggedItemSize = IntSize(
            itemRect.width.roundToInt().coerceAtLeast(1),
            itemRect.height.roundToInt().coerceAtLeast(1),
        )
        draggedItemStartX = itemRect.left
        dragGrabOffset = startFingerPos - itemRect.topLeft
        dragFingerPos = startFingerPos
        draggedBookId = bookId
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun trySwapDraggedItemAt(cardCenterInContainer: Offset) {
        val activeId = draggedBookId ?: return
        val fromIdx = workingBooks.indexOfFirst { it.id == activeId }
        if (fromIdx < 0) return

        if (isGridMode) {
            val draggedInfo = modalGridState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == activeId }
            // Guard against multi-event same-frame stale layoutInfo on high-refresh touch
            if (draggedInfo != null && draggedInfo.index != fromIdx) return
        } else {
            val draggedInfo = modalListState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key == activeId }
            if (draggedInfo != null && draggedInfo.index != fromIdx) return
        }

        val slotRects = resolveLogicalSlotRects()
        if (slotRects.isEmpty()) return
        val draggedRect = slotRects[activeId]

        // Direct hit on any sibling visible slot (6% inset provides clean hysteresis)
        var targetKey: String? = null
        for ((key, rect) in slotRects) {
            if (key == activeId) continue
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
        // Use distance comparison against own slot center to avoid 60-120Hz ping-pong vibration at top/bottom bounds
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
                    if (key == activeId) continue
                    val candidateIdx = workingBooks.indexOfFirst { it.id == key }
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

        val resolvedTargetKey = targetKey ?: return
        val toIdx = workingBooks.indexOfFirst { it.id == resolvedTargetKey }
        if (toIdx < 0 || fromIdx == toIdx) return

        if (isGridMode) {
            val anchorIdx = modalGridState.firstVisibleItemIndex
            val anchorOff = modalGridState.firstVisibleItemScrollOffset
            val nextList = workingBooks.toMutableList()
            val moved = nextList.removeAt(fromIdx)
            nextList.add(toIdx, moved)
            workingBooks = nextList
            if (fromIdx == anchorIdx || toIdx == anchorIdx ||
                (fromIdx < anchorIdx) != (toIdx < anchorIdx)
            ) {
                modalGridState.requestScrollToItem(anchorIdx, anchorOff)
            }
        } else {
            val anchorIdx = modalListState.firstVisibleItemIndex
            val anchorOff = modalListState.firstVisibleItemScrollOffset
            val nextList = workingBooks.toMutableList()
            val moved = nextList.removeAt(fromIdx)
            nextList.add(toIdx, moved)
            workingBooks = nextList
            if (fromIdx == anchorIdx || toIdx == anchorIdx ||
                (fromIdx < anchorIdx) != (toIdx < anchorIdx)
            ) {
                modalListState.requestScrollToItem(anchorIdx, anchorOff)
            }
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun finishSeriesDrag(bookId: String, elevatedScale: Float) {
        if (draggedBookId != bookId) return
        val ordered = workingBooks.map { it.id }
        val curTopLeft = computeFloatingCardTopLeft(containerViewportHeightPx())
        val targetSlotTopLeft = resolveLogicalSlotRects()[bookId]?.topLeft
            ?: itemRectsInContainer[bookId]?.topLeft
        val residual = if (targetSlotTopLeft != null) {
            curTopLeft - targetSlotTopLeft
        } else {
            Offset.Zero
        }
        val needsSettle = !powerSave && targetSlotTopLeft != null && (
            abs(residual.x) > 0.5f ||
                abs(residual.y) > 0.5f ||
                elevatedScale > 1.001f
            )
        if (needsSettle) {
            // Keep floating overlay continuously from drop -> spring settle, deferring ViewModel
            // commit until after landing so backdrop/shelf recomposition never hitches mid-flight.
            settleTracker.pendingX = curTopLeft.x
            settleTracker.pendingY = curTopLeft.y
            settleTracker.targetX = targetSlotTopLeft.x
            settleTracker.targetY = targetSlotTopLeft.y
            settleTracker.pendingScale = elevatedScale
            settleTracker.hasPending = true
            settleTracker.generation++
            settlingBookId = bookId
            if (ordered != lastSyncedExternalIds) {
                unsubmittedOrder = ordered
            }
        } else {
            settleTracker.hasPending = false
            settlingBookId = null
            if (ordered != lastSyncedExternalIds) {
                pendingCommittedOrder = ordered
            }
        }
        draggedBookId = null
        dragGrabOffset = Offset.Zero
        if (!needsSettle && ordered != lastSyncedExternalIds) {
            onReorderSeriesBooks(ordered)
        }
    }

    fun resetOnExitReorderMode() {
        handleRectsInContainer.clear()
        if (draggedBookId != null) {
            draggedBookId = null
            dragGrabOffset = Offset.Zero
        }
        if (settlingBookId != null) {
            settleTracker.hasPending = false
            settlingBookId = null
        }
        flushUnsubmittedOrder()
    }
}

@Composable
internal fun rememberSeriesDragReorderState(
    drawerBlockKey: String,
    initialBooks: List<BookEntry>,
    workingBooksRef: Array<List<BookEntry>>,
    modalGridState: LazyGridState,
    modalListState: LazyListState,
    isGridMode: Boolean,
    powerSave: Boolean,
    onReorderSeriesBooks: (List<String>) -> Unit,
): SeriesDragReorderState {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val state = remember(drawerBlockKey) {
        SeriesDragReorderState(
            initialBooks = initialBooks,
            workingBooksRef = workingBooksRef,
            modalGridState = modalGridState,
            modalListState = modalListState,
            initialGridMode = isGridMode,
            initialDensity = density,
            initialPowerSave = powerSave,
            initialHaptics = haptics,
            initialOnReorderSeriesBooks = onReorderSeriesBooks,
        )
    }
    state.syncInputs(
        isGridMode = isGridMode,
        density = density,
        powerSave = powerSave,
        haptics = haptics,
        onReorderSeriesBooks = onReorderSeriesBooks,
    )
    return state
}

@Composable
internal fun SeriesDragReorderEffects(
    drawerBlockKey: String,
    drawerBlockBooks: List<BookEntry>,
    reorderState: SeriesDragReorderState,
    seriesReorderModeState: MutableState<Boolean>,
    isGridMode: Boolean,
    floatingTopClearanceDp: Dp,
) {
    val modalDensity = LocalDensity.current
    val isReorderMode = seriesReorderModeState.value

    LaunchedEffect(reorderState.settlingBookId, reorderState.settleTracker.generation) {
        val targetId = reorderState.settlingBookId ?: return@LaunchedEffect
        val startX = reorderState.settleTracker.pendingX
        val startY = reorderState.settleTracker.pendingY
        val endX = reorderState.settleTracker.targetX
        val endY = reorderState.settleTracker.targetY
        val startScale = reorderState.settleTracker.pendingScale
        reorderState.settleAnimX.snapTo(startX)
        reorderState.settleAnimY.snapTo(startY)
        reorderState.settleAnimScale.snapTo(startScale)
        reorderState.settleAnimHighlight.snapTo(1f)
        reorderState.settleTracker.hasPending = false
        // Allow 1 frame for final lazy item placement if a swap occurred on drop
        withFrameNanos { }
        val liveSlotTopLeft = reorderState.resolveLogicalSlotRects()[targetId]?.topLeft
            ?: reorderState.itemRectsInContainer[targetId]?.topLeft
        val finalEndX = liveSlotTopLeft?.x ?: endX
        val finalEndY = liveSlotTopLeft?.y ?: endY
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
            if (reorderState.settlingBookId == targetId) {
                reorderState.settlingBookId = null
            }
            reorderState.flushUnsubmittedOrder()
        }
    }

    LaunchedEffect(
        drawerBlockBooks,
        reorderState.draggedBookId,
        reorderState.settlingBookId,
        reorderState.pendingCommittedOrder,
        reorderState.unsubmittedOrder,
    ) {
        if (reorderState.draggedBookId != null ||
            reorderState.settlingBookId != null ||
            reorderState.unsubmittedOrder != null
        ) {
            return@LaunchedEffect
        }
        val incoming = drawerBlockBooks
        val incomingIds = incoming.map { it.id }
        val pending = reorderState.pendingCommittedOrder
        if (pending != null) {
            when {
                incomingIds == pending -> {
                    reorderState.pendingCommittedOrder = null
                    reorderState.lastSyncedExternalIds = incomingIds
                    reorderState.workingBooks = incoming
                }
                incomingIds == reorderState.lastSyncedExternalIds -> {
                    // Ignore stale pre-commit snapshot while ViewModel state catches up.
                    // Safety timeout ensures UI recovers if caller does not persist order.
                    delay(700L)
                    if (reorderState.pendingCommittedOrder == pending &&
                        reorderState.draggedBookId == null &&
                        reorderState.settlingBookId == null
                    ) {
                        reorderState.pendingCommittedOrder = null
                        reorderState.lastSyncedExternalIds = incomingIds
                        reorderState.workingBooks = incoming
                    }
                }
                else -> {
                    // External change (e.g. volume added/removed): accept immediately.
                    reorderState.pendingCommittedOrder = null
                    reorderState.lastSyncedExternalIds = incomingIds
                    reorderState.workingBooks = incoming
                }
            }
        } else {
            reorderState.lastSyncedExternalIds = incomingIds
            reorderState.workingBooks = incoming
        }
    }

    LaunchedEffect(isReorderMode) {
        if (!isReorderMode) {
            reorderState.resetOnExitReorderMode()
        }
    }

    DisposableEffect(drawerBlockKey) {
        onDispose {
            reorderState.flushUnsubmittedOrder()
        }
    }

    LaunchedEffect(reorderState.draggedBookId, isGridMode) {
        val activeId = reorderState.draggedBookId ?: return@LaunchedEffect
        var lastFrameNanos = 0L
        val minSpeedPxPerSec = with(modalDensity) { 220.dp.toPx() }
        val maxSpeedPxPerSec = with(modalDensity) { 920.dp.toPx() }
        val rampSpanPx = with(modalDensity) { 96.dp.toPx() }.coerceAtLeast(1f)
        val topClearancePx = with(modalDensity) { floatingTopClearanceDp.toPx() }
        val topHotZoneInsetPx = topClearancePx + with(modalDensity) { 58.dp.toPx() }
        val bottomHotZoneInsetPx = with(modalDensity) { 84.dp.toPx() }
        val bottomCardMarginPx = with(modalDensity) { 12.dp.toPx() }
        while (reorderState.draggedBookId == activeId) {
            val dtSec = withFrameNanos { frameNanos ->
                val dt = if (lastFrameNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.004f, 0.033f)
                }
                lastFrameNanos = frameNanos
                dt
            }
            if (reorderState.draggedBookId != activeId) break
            val containerH = reorderState.containerViewportHeightPx()
            val fingerY = reorderState.dragFingerPos.y
            val rawTop = fingerY - reorderState.dragGrabOffset.y
            val rawBottom = rawTop + reorderState.draggedItemSize.height.toFloat()
            val topTriggerY = topHotZoneInsetPx.coerceAtMost(containerH * 0.42f)
            val bottomTriggerY = (containerH - bottomHotZoneInsetPx).coerceAtLeast(topTriggerY + 1f)
            val topEdgeLimit = topClearancePx - with(modalDensity) { 4.dp.toPx() }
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
                val scrolled = if (isGridMode) {
                    reorderState.modalGridState.scrollBy(scrollDelta)
                } else {
                    reorderState.modalListState.scrollBy(scrollDelta)
                }
                if (abs(scrolled) > 0.01f) {
                    reorderState.trySwapDraggedItemAt(reorderState.currentFloatingCardCenter())
                }
            }
        }
    }
}
