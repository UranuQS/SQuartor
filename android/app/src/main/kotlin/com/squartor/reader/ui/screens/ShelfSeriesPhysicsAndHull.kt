package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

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
        if (leadMeaningfullyVisible) {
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
    var liveOriginRectProvider: (() -> Rect?)? = null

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
        if (!isSeriesOpen) {
            // Track live Shelf scroll position on every draw frame during close so scrolling
            // the Shelf immediately after dismissing a Series never detaches the flying stack.
            val liveRoot = liveOriginRectProvider?.invoke()?.takeIf { it.width >= 8f && it.height >= 8f }
            if (liveRoot != null) {
                val lx = liveRoot.left - overlayOriginInRoot.x
                val ly = liveRoot.top - overlayOriginInRoot.y
                val lw = liveRoot.width.coerceAtLeast(16f)
                val lh = liveRoot.height.coerceAtLeast(16f)
                if (kotlin.math.abs(lx - hullState.originLeft) > 0.25f ||
                    kotlin.math.abs(ly - hullState.originTop) > 0.25f ||
                    kotlin.math.abs(lw - hullState.originW) > 0.25f ||
                    kotlin.math.abs(lh - hullState.originH) > 0.25f
                ) {
                    hullState.originLeft = lx
                    hullState.originTop = ly
                    hullState.originW = lw
                    hullState.originH = lh
                    hullState.invalidate()
                }
            }
        }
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

        // 1. Lively Glasmio Q-elastic Liquid Glass container bloom (~4% crisp spring overshoot, zero wobble)
        val shapedW = if (safeW > 1f) 1f + (safeW - 1f) * 0.86f else safeW
        val shapedH = if (safeH > 1f) 1f + (safeH - 1f) * 0.86f else safeH
        val shapedC = if (safeC > 1f) 1f + (safeC - 1f) * 0.86f else safeC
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
                1f + overshoot * 0.26f + 0.016f * sinArc * arcEnv
            } else {
                1f + overshoot * 0.34f + 0.024f * sinArc * u * arcEnv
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
