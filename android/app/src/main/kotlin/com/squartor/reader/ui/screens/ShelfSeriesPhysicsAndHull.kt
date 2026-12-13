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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val MAX_SERIES_FLYING_ITEMS = 12

internal data class SeriesFlyingEntry(
    val book: BookEntry,
    val slotIndex: Int,
    val capturedTargetRect: Rect?,
    val targetCornerPx: Float,
    val isOffscreenLead: Boolean = false,
)

/**
 * Single-source per-frame geometry cache updated once per frame in draw/graphicsLayer phase and shared
 * zero-allocation across Shadow, Live Glass Container, Analytic Rim, Single-Canvas Flying Covers, and Panel Clip.
 */
internal class SeriesHullSnapshot {
    var overlayW: Float = 1f
    var overlayH: Float = 1f

    // Fixed panel rect in overlay-local coordinates
    var panelLeft: Float = 0f
    var panelTop: Float = 0f
    var panelW: Float = 1f
    var panelH: Float = 1f

    // Origin stack lead rect in overlay-local coordinates
    var originLeft: Float = 0f
    var originTop: Float = 0f
    var originW: Float = 1f
    var originH: Float = 1f
    var topClearancePx: Float = 0f

    // Current Q-bounce glass container rect in overlay-local coordinates
    var left: Float = 0f
    var top: Float = 0f
    var right: Float = 1f
    var bottom: Float = 1f
    var cornerPx: Float = 0f

    // GPU-only graphicsLayer translation & overshoot scale for fixed-size (panelW x panelH) glass/panel Placeables
    var glassTranslationX: Float = 0f
    var glassTranslationY: Float = 0f
    var overshootScaleX: Float = 1f
    var overshootScaleY: Float = 1f

    // Reusable per-flying-item frame geometry (zero heap allocations during flight)
    var computedCount: Int = 0
    var activeNonLeadCount: Int = 0
    var lastComputedW: Float = Float.NaN
    var lastComputedH: Float = Float.NaN
    var lastComputedC: Float = Float.NaN
    var lastComputedPopSig: Float = Float.NaN
    var lastComputedArc: Float = Float.NaN
    val itemActive = BooleanArray(MAX_SERIES_FLYING_ITEMS)
    val itemCrossesEdge = BooleanArray(MAX_SERIES_FLYING_ITEMS)
    val itemLefts = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemTops = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemRights = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemBottoms = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemPis = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemCorners = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemRotations = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemAlphas = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val itemStackRanks = IntArray(MAX_SERIES_FLYING_ITEMS)

    // Reusable temporary target rect buffers to avoid double coordinate lookup
    val tmpTargetLefts = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val tmpTargetTops = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val tmpTargetRights = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val tmpTargetBottoms = FloatArray(MAX_SERIES_FLYING_ITEMS)

    // Zero-allocation active flying book lookup for SeriesVolumeGridTile / SeriesVolumeRow
    val activeBookIds = arrayOfNulls<String>(MAX_SERIES_FLYING_ITEMS)
    val activeBookPis = FloatArray(MAX_SERIES_FLYING_ITEMS)
    val activeBookSlotIndices = IntArray(MAX_SERIES_FLYING_ITEMS)

    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)

    fun needsUpdate(w: Float, h: Float, c: Float, popSig: Float, arc: Float): Boolean =
        w != lastComputedW ||
            h != lastComputedH ||
            c != lastComputedC ||
            popSig != lastComputedPopSig ||
            arc != lastComputedArc

    fun invalidate() {
        lastComputedW = Float.NaN
        lastComputedH = Float.NaN
        lastComputedC = Float.NaN
        lastComputedPopSig = Float.NaN
        lastComputedArc = Float.NaN
    }

    fun activePiOf(bookId: String): Float {
        val count = activeNonLeadCount
        for (i in 0 until count) {
            if (activeBookIds[i] == bookId) return activeBookPis[i]
        }
        return -1f
    }

    fun activeSlotIndexOf(bookId: String): Int {
        val count = activeNonLeadCount
        for (i in 0 until count) {
            if (activeBookIds[i] == bookId) return activeBookSlotIndices[i]
        }
        return -1
    }
}

/**
 * Immutable value-typed rounded rect clip shape so Compose's ReusableGraphicsLayerScope
 * reliably invalidates RenderNode Outline on every animated frame (with constant clip = true).
 */
internal data class HullClipRectShape(
    val localLeft: Float,
    val localTop: Float,
    val localRight: Float,
    val localBottom: Float,
    val cornerPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val l = localLeft.coerceIn(0f, size.width)
        val t = localTop.coerceIn(0f, size.height)
        val r = localRight.coerceIn(l + 1f, size.width.coerceAtLeast(l + 1f))
        val b = localBottom.coerceIn(t + 1f, size.height.coerceAtLeast(t + 1f))
        val maxR = minOf(r - l, b - t) * 0.5f
        val cr = cornerPx.coerceIn(0f, maxR.coerceAtLeast(0f))
        return Outline.Rounded(
            RoundRect(
                left = l,
                top = t,
                right = r,
                bottom = b,
                cornerRadius = CornerRadius(cr, cr),
            ),
        )
    }
}

/**
 * Origin / landing rect for every flying volume:
 * - Lead volume (`index == 0`): 1:1 exact resting lead cover rect on Shelf.
 * - Non-lead volumes (`index >= 1`): strictly tucked inside the lead cover (inset >= 2.5dp, 0.72x scale)
 *   so real Vol 2 / Vol 3 artwork NEVER peeks past Book 0 at T=0, eliminating Fig 7 -> Fig 8 stack mutation.
 */
internal fun computeSeriesOriginSlotRect(
    index: Int,
    originLeft: Float,
    originTop: Float,
    originW: Float,
    originH: Float,
    density: Density,
): Rect = with(density) {
    if (index == 0) {
        Rect(originLeft, originTop, originLeft + originW, originTop + originH)
    } else {
        val insetPx = 2.5.dp.toPx()
        val maxInnerW = (originW - insetPx * 2f).coerceAtLeast(8f)
        val maxInnerH = (originH - insetPx * 2f).coerceAtLeast(8f)
        val startW = minOf(maxInnerW, originW * 0.72f).coerceAtLeast(8f)
        val startH = minOf(maxInnerH, originH * 0.72f).coerceAtLeast(8f)
        val cx = originLeft + originW * 0.5f
        val cy = originTop + originH * 0.5f
        Rect(
            left = cx - startW * 0.5f,
            top = cy - startH * 0.5f,
            right = cx + startW * 0.5f,
            bottom = cy + startH * 0.5f,
        )
    }
}

internal fun computeSeriesOriginCornerPx(
    index: Int,
    isFromCompactList: Boolean,
    density: Density,
): Float = with(density) {
    if (isFromCompactList) {
        if (index == 0) 12.dp.toPx() else 9.dp.toPx()
    } else {
        if (index == 0) 10.dp.toPx() else 8.dp.toPx()
    }
}

internal fun isSeriesEntryRectVisibleInPanel(
    rect: Rect,
    panelTop: Float,
    panelBottom: Float,
    minVisibleFraction: Float = 0.40f,
): Boolean {
    val overlapTop = maxOf(rect.top, panelTop)
    val overlapBottom = minOf(rect.bottom, panelBottom)
    val visibleH = (overlapBottom - overlapTop).coerceAtLeast(0f)
    val visibleFrac = visibleH / rect.height.coerceAtLeast(1f)
    return visibleFrac >= minVisibleFraction &&
        rect.top < panelBottom - 2f &&
        rect.bottom > panelTop + 2f
}

internal fun buildSeriesCloseFlyingEntries(
    leadBook: BookEntry?,
    resolvedVisible: List<Triple<Int, BookEntry, Rect>>,
    panelTop: Float,
    panelH: Float,
    targetCornerPx: Float,
    fallbackLeadTargetRect: Rect,
    maxItems: Int = MAX_SERIES_FLYING_ITEMS,
): List<SeriesFlyingEntry> {
    val panelBottom = panelTop + panelH
    val hasPanelBounds = panelH > 1f
    val leadResolved = leadBook?.let { lead ->
        resolvedVisible.firstOrNull { it.second.id == lead.id }
    }
    val leadMeaningfullyVisible = leadResolved != null && (
        !hasPanelBounds ||
            isSeriesEntryRectVisibleInPanel(
                rect = leadResolved.third,
                panelTop = panelTop,
                panelBottom = panelBottom,
                minVisibleFraction = 0.42f,
            )
        )
    val captured = ArrayList<SeriesFlyingEntry>(maxItems)
    if (leadBook != null) {
        if (leadMeaningfullyVisible && leadResolved != null) {
            captured.add(
                SeriesFlyingEntry(
                    book = leadBook,
                    slotIndex = leadResolved.first,
                    capturedTargetRect = leadResolved.third,
                    targetCornerPx = targetCornerPx,
                    isOffscreenLead = false,
                ),
            )
        } else {
            // Modal was scrolled past volume #0 (or volume #0 is barely peeking under the top edge):
            // insert leadBook as synthetic front cover so stack top ALWAYS matches the shelf lead
            // cover at T=0 while scrolled visible volumes gather behind it with zero exit flash.
            captured.add(
                SeriesFlyingEntry(
                    book = leadBook,
                    slotIndex = 0,
                    capturedTargetRect = fallbackLeadTargetRect,
                    targetCornerPx = targetCornerPx,
                    isOffscreenLead = true,
                ),
            )
        }
    }
    for ((idx, book, localRect) in resolvedVisible) {
        if (captured.size >= maxItems) break
        if (leadBook != null && book.id == leadBook.id) continue
        if (hasPanelBounds && !isSeriesEntryRectVisibleInPanel(localRect, panelTop, panelBottom)) {
            continue
        }
        captured.add(
            SeriesFlyingEntry(
                book = book,
                slotIndex = idx,
                capturedTargetRect = localRect,
                targetCornerPx = targetCornerPx,
                isOffscreenLead = false,
            ),
        )
    }
    return captured
}

internal fun computeSeriesDeterministicTargetRect(
    slotIndex: Int,
    isGridMode: Boolean,
    panelLeft: Float,
    panelTop: Float,
    panelW: Float,
    topClearancePx: Float,
    density: Density,
): Rect = with(density) {
    val hPad = 16.dp.toPx()
    if (isGridMode) {
        val gap = 10.dp.toPx()
        val colW = ((panelW - hPad * 2f - gap * 2f) / 3f).coerceAtLeast(16f)
        val coverH = colW / 0.71f
        val rowStep = coverH + 49.dp.toPx() + gap
        val col = slotIndex % 3
        val row = slotIndex / 3
        val l = panelLeft + hPad + col * (colW + gap)
        val t = panelTop + topClearancePx + row * rowStep
        Rect(l, t, l + colW, t + coverH)
    } else {
        val rowPadH = 4.dp.toPx()
        val rowPadV = 9.dp.toPx()
        val coverW = 38.dp.toPx()
        val coverH = 52.dp.toPx()
        val rowStep = 72.5.dp.toPx()
        val l = panelLeft + hPad + rowPadH
        val t = panelTop + topClearancePx + slotIndex * rowStep + rowPadV
        Rect(l, t, l + coverW, t + coverH)
    }
}

/**
 * State host for the Series modal's reversible 3-axis Q-bounce hull springs, per-book staggered pop-out
 * trajectories, and draw-phase zero-allocation geometry updates.
 */
@Stable
internal class SeriesMorphState(
    initialOriginRect: Rect?,
    initialIsSeriesOpen: Boolean,
    initialBooks: List<BookEntry>,
    initialDensity: Density,
    private val seriesTileCoverCoords: MutableMap<String, LayoutCoordinates>,
    private val seriesLiveState: SeriesModalLiveHolder,
) {
    var overlayOriginInRoot: Offset by mutableStateOf(Offset.Zero)
    var capturedOriginRect: Rect? by mutableStateOf(initialOriginRect)
    val hullState: SeriesHullSnapshot = SeriesHullSnapshot()

    // Coordinated 3-axis Q-bounce glass springs + per-book staggered pop-out springs ("跳出来摆开"),
    // seamlessly reversible at any mid-flight instant with zero discontinuity.
    val centerT: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val widthT: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val heightT: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val bookPopTs: Array<Animatable<Float, AnimationVector1D>> = Array(MAX_SERIES_FLYING_ITEMS) { Animatable(0f) }

    // Envelope for jump-out parabolic arc lift & subtle fan tilt (1f on open, smoothly decays to 0f on close
    // so interrupting mid-open curves cleanly home with zero vertical discontinuity).
    val popArcEnvelope: Animatable<Float, AnimationVector1D> = Animatable(0f)

    // Read only in draw/graphicsLayer phase for atomic post-bounce handoff (zero premature bounce flicker)
    val settledOpenState: MutableState<Boolean> = mutableStateOf(false)
    val panelContentCoordsRef: Array<LayoutCoordinates?> = arrayOfNulls(1)
    val workingBooksRef: Array<List<BookEntry>> = arrayOf(initialBooks)
    val closeSnapshotRef: Array<List<SeriesFlyingEntry>?> = arrayOfNulls(1)
    val lastOpenStateRef: BooleanArray = booleanArrayOf(initialIsSeriesOpen)

    // Non-State live frame inputs synchronized synchronously during composition before Measure/Draw.
    var isSeriesOpen: Boolean = initialIsSeriesOpen
    var isGridMode: Boolean = true
    var isFromCompactList: Boolean = false
    var density: Density = initialDensity
    var flyingEntries: List<SeriesFlyingEntry> = emptyList()

    fun resolveRestingLocalRect(coords: LayoutCoordinates): Rect? {
        if (!coords.isAttached) return null
        val panelCoords = panelContentCoordsRef[0]?.takeIf { it.isAttached }
        if (panelCoords != null) {
            val localInPanel = panelCoords.localBoundingBoxOf(coords, clipBounds = false)
            if (localInPanel.width >= 8f && localInPanel.height >= 8f) {
                return Rect(
                    left = hullState.panelLeft + localInPanel.left,
                    top = hullState.panelTop + localInPanel.top,
                    right = hullState.panelLeft + localInPanel.right,
                    bottom = hullState.panelTop + localInPanel.bottom,
                )
            }
        }
        if (!settledOpenState.value) return null
        val r = coords.unclippedBoundsInRoot()
            .translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
        return r.takeIf { it.width >= 8f && it.height >= 8f }
    }

    fun recordCoverTileCoords(
        bookId: String,
        coords: LayoutCoordinates,
        activeSeriesBlockKeyState: State<String?>,
    ) {
        seriesTileCoverCoords[bookId] = coords
        if (activeSeriesBlockKeyState.value != null) {
            val restingLocal = resolveRestingLocalRect(coords)
            val rect = restingLocal?.translate(
                overlayOriginInRoot.x,
                overlayOriginInRoot.y,
            ) ?: coords.unclippedBoundsInRoot()
            if (rect.width >= 8f && rect.height >= 8f) {
                seriesLiveState.openTileRects[bookId] = rect
            }
        }
    }

    /**
     * Synchronously captures live visible on-screen cover rects ONLY when closing from settled/near-settled state
     * inside Snapshot.withoutReadObservation (zero spring/layoutInfo composition subscriptions, zero extra recompose).
     * On quick abort mid-open (T < 0.85f, e.g. 80~250ms), NEVER re-snapshot or reset flying entries so every book
     * smoothly reverses from its exact live position & velocity with zero discontinuity.
     */
    fun syncCloseSnapshotOnOpenTransition(
        drawerBooks: List<BookEntry>,
        isSeriesOpen: Boolean,
        isGridMode: Boolean,
        modalGridState: LazyGridState,
        modalListState: LazyListState,
        gridTileCornerPx: Float,
        listRowCornerPx: Float,
        density: Density,
    ) {
        Snapshot.withoutReadObservation {
            if (lastOpenStateRef[0] && !isSeriesOpen) {
                lastOpenStateRef[0] = false
                val expectedCount = min(drawerBooks.size, if (isGridMode) 9 else 8)
                    .coerceIn(1, MAX_SERIES_FLYING_ITEMS)
                var allBooksNearSettled = true
                for (idx in 0 until expectedCount) {
                    if (bookPopTs[idx].value < 0.90f) {
                        allBooksNearSettled = false
                        break
                    }
                }
                val wasEffectivelySettled = settledOpenState.value || (
                    widthT.value >= 0.90f &&
                        heightT.value >= 0.90f &&
                        centerT.value >= 0.90f &&
                        allBooksNearSettled
                    )
                settledOpenState.value = false
                hullState.invalidate()
                if (wasEffectivelySettled) {
                    val liveBooks = workingBooksRef[0].ifEmpty { drawerBooks }
                    val booksById = liveBooks.associateBy { it.id }
                    val visibleIds = if (isGridMode) {
                        modalGridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
                    } else {
                        modalListState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
                    }
                    val targetCorner = if (isGridMode) gridTileCornerPx else listRowCornerPx
                    val orderedVisible = visibleIds.mapNotNull { booksById[it] }
                    val resolvedVisible = orderedVisible.mapIndexed { idx, book ->
                        val liveLocalRect = seriesTileCoverCoords[book.id]
                            ?.let { resolveRestingLocalRect(it) }
                            ?: seriesLiveState.openTileRects[book.id]
                                ?.takeIf { it.width >= 8f && it.height >= 8f }
                                ?.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
                        val localRect = liveLocalRect
                            ?: computeSeriesDeterministicTargetRect(
                                slotIndex = idx,
                                isGridMode = isGridMode,
                                panelLeft = hullState.panelLeft,
                                panelTop = hullState.panelTop,
                                panelW = hullState.panelW,
                                topClearancePx = hullState.topClearancePx,
                                density = density,
                            )
                        Triple(idx, book, localRect)
                    }
                    val leadBook = liveBooks.firstOrNull()
                    val fallbackLeadTarget = computeSeriesDeterministicTargetRect(
                        slotIndex = 0,
                        isGridMode = isGridMode,
                        panelLeft = hullState.panelLeft,
                        panelTop = hullState.panelTop,
                        panelW = hullState.panelW,
                        topClearancePx = hullState.topClearancePx,
                        density = density,
                    )
                    val captured = buildSeriesCloseFlyingEntries(
                        leadBook = leadBook,
                        resolvedVisible = resolvedVisible,
                        panelTop = hullState.panelTop,
                        panelH = hullState.panelH,
                        targetCornerPx = targetCorner,
                        fallbackLeadTargetRect = fallbackLeadTarget,
                    )
                    if (captured.isNotEmpty()) {
                        closeSnapshotRef[0] = captured
                        hullState.invalidate()
                    }
                }
            } else if (!lastOpenStateRef[0] && isSeriesOpen) {
                lastOpenStateRef[0] = true
                if (maxOf(widthT.value, heightT.value, centerT.value) <= 0.05f) {
                    closeSnapshotRef[0] = null
                    hullState.invalidate()
                }
            }
        }
    }

    fun readBookPopSignature(): Float {
        var sig = 0f
        for (k in 0 until MAX_SERIES_FLYING_ITEMS) {
            sig += bookPopTs[k].value * (k + 1)
        }
        return sig
    }

    fun resolveFlyingEntryTargetRect(entry: SeriesFlyingEntry): Rect {
        entry.capturedTargetRect?.let { return it }
        val liveCoords = seriesTileCoverCoords[entry.book.id]?.takeIf { it.isAttached }
        if (liveCoords != null) {
            val r = resolveRestingLocalRect(liveCoords)
            if (r != null &&
                r.left >= hullState.panelLeft - 12f &&
                r.right <= hullState.panelLeft + hullState.panelW + 12f
            ) {
                return r
            }
        }
        return computeSeriesDeterministicTargetRect(
            slotIndex = entry.slotIndex,
            isGridMode = isGridMode,
            panelLeft = hullState.panelLeft,
            panelTop = hullState.panelTop,
            panelW = hullState.panelW,
            topClearancePx = hullState.topClearancePx,
            density = density,
        )
    }

    /**
     * Ensures [hullState] is freshly computed for the current animation frame.
     * Safe to invoke from drawBehind / graphicsLayer on every child layer (recomputes at most once per frame).
     */
    fun ensureHullUpdatedForCurrentFrame(): Float {
        val rawW = widthT.value
        val rawH = heightT.value
        val rawC = centerT.value
        val popSig = readBookPopSignature()
        val arcEnv = popArcEnvelope.value
        if (hullState.needsUpdate(rawW, rawH, rawC, popSig, arcEnv)) {
            updateHullForFrame(rawW, rawH, rawC, popSig, arcEnv)
        }
        return maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
    }

    fun updateHullForFrame(
        rawW: Float,
        rawH: Float,
        rawC: Float,
        popSig: Float,
        arcEnvRaw: Float,
    ) {
        val curDensity = density
        val originCornerPx = with(curDensity) { (if (isFromCompactList) 12.dp else 10.dp).toPx() }
        val targetCornerPx = with(curDensity) { 28.dp.toPx() }
        val leadArcLiftPx = with(curDensity) { 7.dp.toPx() }
        val popArcBaseLiftPx = with(curDensity) { 12.dp.toPx() }
        val popArcColStepPx = with(curDensity) { 2.dp.toPx() }

        val safeW = rawW.coerceAtLeast(0f)
        val safeH = rawH.coerceAtLeast(0f)
        val safeC = rawC.coerceAtLeast(0f)
        val arcEnv = arcEnvRaw.coerceIn(0f, 1f)
        val boundsT = maxOf(safeW.coerceIn(0f, 1f), safeH.coerceIn(0f, 1f))
        val panelBottom = hullState.panelTop + hullState.panelH

        // 1. Glasmio-unified Liquid Glass container bloom (~2.4% crisp liquid overshoot, zero wobble)
        val shapedW = if (safeW > 1f) 1f + (safeW - 1f) * 0.62f else safeW
        val shapedH = if (safeH > 1f) 1f + (safeH - 1f) * 0.62f else safeH
        val shapedC = if (safeC > 1f) 1f + (safeC - 1f) * 0.62f else safeC
        val panelCx = hullState.panelLeft + hullState.panelW * 0.5f
        val panelCy = hullState.panelTop + hullState.panelH * 0.5f
        val originCx = hullState.originLeft + hullState.originW * 0.5f
        val originCy = hullState.originTop + hullState.originH * 0.5f

        val maxOverlayW = (hullState.overlayW - 8f).coerceAtLeast(16f)
        val maxOverlayH = (hullState.overlayH - 8f).coerceAtLeast(16f)
        val curW = lerpSeriesFloat(hullState.originW, hullState.panelW, shapedW).coerceIn(16f, maxOverlayW)
        val curH = lerpSeriesFloat(hullState.originH, hullState.panelH, shapedH).coerceIn(16f, maxOverlayH)
        val rawCx = lerpSeriesFloat(originCx, panelCx, shapedC)
        val rawCy = lerpSeriesFloat(originCy, panelCy, shapedC)
        val curCx = rawCx.coerceIn(
            4f + curW * 0.5f,
            (hullState.overlayW - 4f - curW * 0.5f).coerceAtLeast(4f + curW * 0.5f),
        )
        val curCy = rawCy.coerceIn(
            4f + curH * 0.5f,
            (hullState.overlayH - 4f - curH * 0.5f).coerceAtLeast(4f + curH * 0.5f),
        )

        hullState.left = curCx - curW * 0.5f
        hullState.top = curCy - curH * 0.5f
        hullState.right = curCx + curW * 0.5f
        hullState.bottom = curCy + curH * 0.5f
        hullState.cornerPx = lerpSeriesFloat(
            originCornerPx,
            targetCornerPx,
            smoothstepSeries((boundsT / 0.65f).coerceIn(0f, 1f)),
        )
        hullState.glassTranslationX = curCx - panelCx
        hullState.glassTranslationY = curCy - panelCy
        hullState.overshootScaleX = (curW / hullState.panelW.coerceAtLeast(1f)).coerceAtLeast(1f)
        hullState.overshootScaleY = (curH / hullState.panelH.coerceAtLeast(1f)).coerceAtLeast(1f)

        // 2. Pass 1: resolve resting target rects & strictly filter to items meaningfully visible
        // inside the modal viewport (>= 40% cover overlap) so offscreen/barely-peeking rows never pop.
        val entries = flyingEntries
        val totalEntries = entries.size.coerceAtMost(MAX_SERIES_FLYING_ITEMS)
        val hasOffscreenLead = totalEntries > 0 && entries[0].isOffscreenLead
        var activeNonLeadCount = 0
        var firstNonLeadIdx = -1
        for (i in 0 until totalEntries) {
            val entry = entries[i]
            val targetR = resolveFlyingEntryTargetRect(entry)
            hullState.tmpTargetLefts[i] = targetR.left
            hullState.tmpTargetTops[i] = targetR.top
            hullState.tmpTargetRights[i] = targetR.right
            hullState.tmpTargetBottoms[i] = targetR.bottom
            if (entry.isOffscreenLead) {
                hullState.itemActive[i] = true
                hullState.itemCrossesEdge[i] = false
            } else {
                if (firstNonLeadIdx < 0) firstNonLeadIdx = i
                // Never evict designated lead entry at index 0 (preventing a non-lead volume from stealing
                // stackIdx = 0 and causing a cover snap/flash when the overlay hands off to the shelf tile).
                val isVisible = (i == 0 && !hasOffscreenLead) ||
                    isSeriesEntryRectVisibleInPanel(targetR, hullState.panelTop, panelBottom)
                hullState.itemActive[i] = isVisible
                hullState.itemCrossesEdge[i] = isVisible &&
                    (targetR.top < hullState.panelTop + 1f || targetR.bottom > panelBottom - 1f)
                if (isVisible) activeNonLeadCount++
            }
        }
        if (activeNonLeadCount == 0 && firstNonLeadIdx >= 0) {
            hullState.itemActive[firstNonLeadIdx] = true
            activeNonLeadCount = 1
        }

        // 3. Pass 2: true per-book staggered "跳出来" spring pop-out trajectories:
        //    - Book 0 glides smoothly with a subtle lift out of the resting Shelf slot into (0, 0)
        //    - Books 1..N burst out from strictly behind Book 0 (0.72x -> ~1.055x pop overshoot -> 1.0x)
        //      with an upward parabolic hop + subtle fan tilt, and tuck cleanly behind Book 0 on close.
        var activeIdx = 0
        for (i in 0 until totalEntries) {
            if (!hullState.itemActive[i]) {
                hullState.itemPis[i] = 0f
                hullState.itemAlphas[i] = 0f
                hullState.itemRotations[i] = 0f
                continue
            }
            val entry = entries[i]
            val stackIdx = when {
                entry.isOffscreenLead -> 0
                hasOffscreenLead -> activeIdx + 1
                else -> activeIdx
            }
            val popSlotIdx = stackIdx.coerceIn(0, MAX_SERIES_FLYING_ITEMS - 1)
            val rawP = bookPopTs[popSlotIdx].value.coerceAtLeast(0f)
            val u = rawP.coerceIn(0f, 1f)
            val overshoot = (rawP - 1f).coerceAtLeast(0f)
            val sinArc = sin(PI.toFloat() * u)

            val originR = computeSeriesOriginSlotRect(
                index = stackIdx,
                originLeft = hullState.originLeft,
                originTop = hullState.originTop,
                originW = hullState.originW,
                originH = hullState.originH,
                density = curDensity,
            )
            val targetL = hullState.tmpTargetLefts[i]
            val targetT = hullState.tmpTargetTops[i]
            val targetR = hullState.tmpTargetRights[i]
            val targetB = hullState.tmpTargetBottoms[i]
            val targetCx = (targetL + targetR) * 0.5f
            val targetCy = (targetT + targetB) * 0.5f
            val targetW = (targetR - targetL).coerceAtLeast(1f)
            val targetH = (targetB - targetT).coerceAtLeast(1f)

            val posP = if (rawP > 1f) 1f + overshoot * 0.45f else rawP
            val baseCx = lerpSeriesFloat(originR.center.x, targetCx, posP)
            val baseCy = lerpSeriesFloat(originR.center.y, targetCy, posP)
            val liftPx = if (stackIdx == 0) {
                leadArcLiftPx
            } else {
                popArcBaseLiftPx + (stackIdx % 3) * popArcColStepPx
            }
            val cx = baseCx
            val cy = baseCy - liftPx * sinArc * arcEnv

            val baseW = lerpSeriesFloat(originR.width, targetW, u)
            val baseH = lerpSeriesFloat(originR.height, targetH, u)
            val popScaleMul = if (stackIdx == 0) {
                1f + overshoot * 0.22f + 0.014f * sinArc * arcEnv
            } else {
                1f + overshoot * 0.28f + 0.020f * sinArc * u * arcEnv
            }
            val w = (baseW * popScaleMul).coerceAtLeast(4f)
            val h = (baseH * popScaleMul).coerceAtLeast(4f)
            val origCorner = computeSeriesOriginCornerPx(stackIdx, isFromCompactList, curDensity)

            val tiltBias = when {
                stackIdx == 0 -> -0.35f
                !isGridMode -> 0f
                else -> {
                    val col = (entry.slotIndex % 3) - 1
                    if (col != 0) col.toFloat() else if ((entry.slotIndex / 3) % 2 == 0) 0.32f else -0.32f
                }
            }
            val itemAlpha = when {
                entry.isOffscreenLead -> smoothstepSeries(((0.45f - boundsT) / 0.30f).coerceIn(0f, 1f))
                stackIdx == 0 -> 1f
                isSeriesOpen -> smoothstepSeries(((u - 0.04f) / 0.12f).coerceIn(0f, 1f))
                else -> smoothstepSeries(((u - 0.06f) / 0.18f).coerceIn(0f, 1f))
            }

            hullState.itemLefts[i] = cx - w * 0.5f
            hullState.itemTops[i] = cy - h * 0.5f
            hullState.itemRights[i] = cx + w * 0.5f
            hullState.itemBottoms[i] = cy + h * 0.5f
            hullState.itemPis[i] = u
            hullState.itemCorners[i] = lerpSeriesFloat(origCorner, entry.targetCornerPx, u)
            hullState.itemRotations[i] = tiltBias * 1.8f * sinArc * arcEnv
            hullState.itemAlphas[i] = itemAlpha
            hullState.itemStackRanks[i] = stackIdx

            if (!entry.isOffscreenLead) {
                hullState.activeBookIds[activeIdx] = entry.book.id
                hullState.activeBookPis[activeIdx] = u
                hullState.activeBookSlotIndices[activeIdx] = popSlotIdx
                activeIdx++
            }
        }
        hullState.computedCount = totalEntries
        hullState.activeNonLeadCount = activeIdx

        seriesLiveState.boundsT = boundsT
        seriesLiveState.contentAlpha = smoothstepSeries(((boundsT - 0.44f) / 0.36f).coerceIn(0f, 1f))
        hullState.lastComputedW = rawW
        hullState.lastComputedH = rawH
        hullState.lastComputedC = rawC
        hullState.lastComputedPopSig = popSig
        hullState.lastComputedArc = arcEnvRaw
    }

    fun coverAlphaForBook(bookId: String): Float {
        return if (settledOpenState.value) {
            1f
        } else if (hullState.activePiOf(bookId) >= 0f) {
            0f
        } else {
            // Barely-peeking edge item excluded from flying:
            // strictly 0f below boundsT = 0.68f, smoothly fades inside glass clip.
            val boundsT = maxOf(
                widthT.value.coerceIn(0f, 1f),
                heightT.value.coerceIn(0f, 1f),
            )
            smoothstepSeries(((boundsT - 0.68f) / 0.26f).coerceIn(0f, 1f))
        }
    }

    fun chromeAlphaForBook(bookId: String): Float {
        return if (settledOpenState.value) {
            1f
        } else {
            val boundsT = maxOf(
                widthT.value.coerceIn(0f, 1f),
                heightT.value.coerceIn(0f, 1f),
            )
            val slotIdx = hullState.activeSlotIndexOf(bookId)
            val pi = if (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                bookPopTs[slotIdx].value.coerceIn(0f, 1f)
            } else {
                hullState.activePiOf(bookId)
            }
            val p = if (pi >= 0f) minOf(boundsT, pi) else boundsT
            // Strictly 0f below 0.48f so [child 3]'s 0.44f draw gate is 100% seamless
            smoothstepSeries(((p - 0.48f) / 0.34f).coerceIn(0f, 1f))
        }
    }
}

@Composable
internal fun rememberSeriesMorphState(
    drawerBlockKey: String,
    initialOriginRect: Rect?,
    initialIsSeriesOpen: Boolean,
    initialBooks: List<BookEntry>,
    density: Density,
    seriesTileCoverCoords: MutableMap<String, LayoutCoordinates>,
    seriesLiveState: SeriesModalLiveHolder,
): SeriesMorphState {
    return remember(drawerBlockKey) {
        SeriesMorphState(
            initialOriginRect = initialOriginRect,
            initialIsSeriesOpen = initialIsSeriesOpen,
            initialBooks = initialBooks,
            initialDensity = density,
            seriesTileCoverCoords = seriesTileCoverCoords,
            seriesLiveState = seriesLiveState,
        )
    }
}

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
                // Unified Glasmio V2 Liquid Glass open springs (matches EjectSpring 0.75 / 0.35s crisp bloom)
                launch {
                    morphState.centerT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = 335f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.32f else morphState.centerT.velocity,
                    )
                }
                launch {
                    morphState.widthT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.76f,
                            stiffness = 345f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.38f else morphState.widthT.velocity,
                    )
                }
                launch {
                    morphState.heightT.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = 315f,
                            visibilityThreshold = 0.002f,
                        ),
                        initialVelocity = if (fromRest) 0.30f else morphState.heightT.velocity,
                    )
                }
                for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                    if (slotIdx >= activeLaunchCount) {
                        morphState.bookPopTs[slotIdx].snapTo(1f)
                        continue
                    }
                    launch {
                        if (fromRest && slotIdx > 0) {
                            delay((slotIdx * 12L).coerceAtMost(96L))
                        }
                        val isLead = slotIdx == 0
                        morphState.bookPopTs[slotIdx].animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = if (isLead) 0.80f else 0.76f,
                                stiffness = if (isLead) 335f else 355f,
                                visibilityThreshold = 0.002f,
                            ),
                            initialVelocity = if (fromRest) {
                                if (isLead) 0.42f else 0.62f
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
            val closeDamping = 0.88f
            val nearSettledAtClose = maxOf(
                morphState.widthT.value,
                morphState.heightT.value,
                morphState.centerT.value,
            ) >= 0.96f
            if (nearSettledAtClose) {
                morphState.popArcEnvelope.snapTo(0f)
            }
            coroutineScope {
                if (!nearSettledAtClose && morphState.popArcEnvelope.value > 0.002f) {
                    launch {
                        morphState.popArcEnvelope.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                        )
                    }
                }
                // Unified Glasmio V2 Liquid Glass absorb cadence (graceful synchronized hull + book gather)
                launch {
                    morphState.centerT.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = closeDamping,
                            stiffness = if (fastClose) 640f else 345f,
                            visibilityThreshold = 0.004f,
                        ),
                    )
                }
                launch {
                    morphState.widthT.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = closeDamping,
                            stiffness = if (fastClose) 620f else 355f,
                            visibilityThreshold = 0.004f,
                        ),
                    )
                }
                launch {
                    morphState.heightT.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = closeDamping,
                            stiffness = if (fastClose) 600f else 330f,
                            visibilityThreshold = 0.004f,
                        ),
                    )
                }
                for (slotIdx in 0 until MAX_SERIES_FLYING_ITEMS) {
                    if (morphState.bookPopTs[slotIdx].value > 0.001f) {
                        launch {
                            val isLead = slotIdx == 0
                            morphState.bookPopTs[slotIdx].animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.90f,
                                    stiffness = when {
                                        fastClose && isLead -> 640f
                                        fastClose -> 700f
                                        isLead -> 355f
                                        else -> 400f
                                    },
                                    visibilityThreshold = 0.004f,
                                ),
                            )
                        }
                    } else {
                        morphState.bookPopTs[slotIdx].snapTo(0f)
                    }
                }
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
