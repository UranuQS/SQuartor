package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.abs

internal const val MAX_SERIES_FLYING_ITEMS = 15
internal const val SERIES_BENTO_HERO_ITEM_KEY = "__series_bento_hero__"
internal const val SERIES_BENTO_GAP_DP = 10f
internal const val SERIES_BENTO_HERO_CORNER_DP = 12f
internal const val SERIES_BENTO_TILE_CORNER_DP = 10f
internal const val SERIES_BENTO_FULL_CAPTION_HEIGHT_DP = 56f

/**
 * Returns `true` when every book in the collection has a compact short title (e.g. `第一卷`,
 * `第 02 卷`, `番外篇`) so the grid uses the ultra-clean single-line caption row (`24.dp`);
 * returns `false` for mixed collections with full distinct book titles so each tile gets a
 * spacious 2-line title + subtle progress row (`46.dp`) without awkward truncation.
 */
internal fun usesCompactSingleLineSeriesCaptions(
    books: List<BookEntry>,
    seriesTitle: String,
): Boolean {
    if (books.isEmpty() || seriesTitle.isBlank()) return false
    return books.all { book ->
        formatSeriesVolumeShortTitle(book.title, seriesTitle).length <= 6
    }
}

/**
 * Universal collection subtitle: shows `Author · N 本` when all books share one author, or
 * `N 本 · 已读完 M 本` / `N 本藏书` for mixed-author book folders.
 */
internal fun formatSeriesCollectionSubtitle(books: List<BookEntry>): String {
    val count = books.size
    val distinctAuthors = books.mapNotNull { b ->
        b.author.trim().takeIf { it.isNotEmpty() && it != "未知作者" }
    }.distinct()
    return if (distinctAuthors.size == 1) {
        "${distinctAuthors[0]} · $count 本"
    } else {
        val finishedCount = books.count { it.isFinished }
        if (finishedCount > 0) {
            "$count 本 · 已读完 $finishedCount 本"
        } else {
            "$count 本藏书"
        }
    }
}

internal data class SeriesBentoMetrics(
    val innerWidthPx: Float,
    val gapPx: Float,
    val colWidthPx: Float,
    val smallCoverHeightPx: Float,
    val captionTotalHeightPx: Float,
    val smallTileHeightPx: Float,
    val heroWidthPx: Float,
    val heroCoverHeightPx: Float,
    val heroCornerPx: Float,
    val smallCornerPx: Float,
    val isTwoBookLayout: Boolean,
    val twoBookRightWidthPx: Float,
    val twoBookRightCoverHeightPx: Float,
) {
    val bentoBlockHeightPx: Float
        get() = heroCoverHeightPx + captionTotalHeightPx
}

/**
 * Deterministic Option A Magazine Asymmetric Bento geometry shared 1:1 across:
 * - `SeriesBentoHeroBlock` layout inside `LazyVerticalGrid`
 * - Frame-0 True One-Shot Hero Lead Cover target rect before first placement
 * - Closing snapshot geometry (`SeriesModalClosingChromeBranch`) for 0.00px jump on unmount
 *
 * For 3+ volumes, Left Hero spans 2 columns (`2 * colW + gap`) and Right stacks Vol 2 + Vol 3
 * (`2 * smallTileH + gap`), aligning the Hero bottom caption baseline 0.00px flush with Vol 3
 * while preserving a natural ~0.67 hardcover book aspect ratio.
 * For 2 volumes, both covers render side-by-side at symmetrical 50% / 50% equal width & height
 * (12.dp gap, zero filler card) so the floating series card stays clean and balanced.
 */
internal fun computeSeriesBentoMetrics(
    bookCount: Int,
    panelWidthPx: Float,
    density: Density,
    isCompactCaption: Boolean = true,
): SeriesBentoMetrics = with(density) {
    val hPadPx = 16.dp.toPx()
    val innerW = (panelWidthPx - hPadPx * 2f).coerceAtLeast(120f)
    val gapPx = SERIES_BENTO_GAP_DP.dp.toPx()
    val colW = ((innerW - gapPx * 2f) / 3f).coerceAtLeast(32f)
    val smallCoverH = colW / 0.71f
    // Single-line compact caption: 6.dp spacer + 18.dp row = 24.dp
    // Full 2-line title caption: 5.dp spacer + 35.dp (2 lines @ 12sp/15sp) + 2.dp gap + 14.dp status = 56.dp
    val captionTotalH = if (isCompactCaption) 24.dp.toPx() else SERIES_BENTO_FULL_CAPTION_HEIGHT_DP.dp.toPx()
    val smallTileH = smallCoverH + captionTotalH
    val heroCornerPx = SERIES_BENTO_HERO_CORNER_DP.dp.toPx()
    val smallCornerPx = SERIES_BENTO_TILE_CORNER_DP.dp.toPx()
    if (bookCount == 2) {
        val twoGapPx = 12.dp.toPx()
        val avail = (innerW - twoGapPx).coerceAtLeast(80f)
        val halfW = (avail * 0.5f).coerceAtLeast(56f)
        val halfCoverH = halfW / 0.71f
        SeriesBentoMetrics(
            innerWidthPx = innerW,
            gapPx = twoGapPx,
            colWidthPx = colW,
            smallCoverHeightPx = smallCoverH,
            captionTotalHeightPx = captionTotalH,
            smallTileHeightPx = smallTileH,
            heroWidthPx = halfW,
            heroCoverHeightPx = halfCoverH,
            heroCornerPx = heroCornerPx,
            smallCornerPx = heroCornerPx,
            isTwoBookLayout = true,
            twoBookRightWidthPx = halfW,
            twoBookRightCoverHeightPx = halfCoverH,
        )
    } else {
        val heroW = colW * 2f + gapPx
        val blockH = smallTileH * 2f + gapPx
        val heroCoverH = (blockH - captionTotalH).coerceAtLeast(smallCoverH)
        SeriesBentoMetrics(
            innerWidthPx = innerW,
            gapPx = gapPx,
            colWidthPx = colW,
            smallCoverHeightPx = smallCoverH,
            captionTotalHeightPx = captionTotalH,
            smallTileHeightPx = smallTileH,
            heroWidthPx = heroW,
            heroCoverHeightPx = heroCoverH,
            heroCornerPx = heroCornerPx,
            smallCornerPx = smallCornerPx,
            isTwoBookLayout = false,
            twoBookRightWidthPx = colW,
            twoBookRightCoverHeightPx = smallCoverH,
        )
    }
}

internal data class SeriesFlyingEntry(
    val book: BookEntry,
    val slotIndex: Int,
    val capturedTargetRect: Rect?,
    val targetCornerPx: Float,
    val isOffscreenLead: Boolean = false,
)

/**
 * Single-source per-frame geometry cache populated from native iOS 26 [Ios26ZoomSpec]
 * (`StatsAnnotationsZoomEngine`) and shared zero-allocation across Drop Shadow, Resting
 * Back-Cards, Solid Editorial Floating Card, and Source Cover Cross-Fade.
 */
internal class SeriesHullSnapshot {
    var overlayW: Float = 1f
    var overlayH: Float = 1f

    // Fixed settled floating card rect in overlay-local coordinates
    var panelLeft: Float = 0f
    var panelTop: Float = 0f
    var panelW: Float = 1f
    var panelH: Float = 1f

    // Origin Shelf stack lead cover rect in overlay-local coordinates
    var originLeft: Float = 0f
    var originTop: Float = 0f
    var originW: Float = 1f
    var originH: Float = 1f
    var topClearancePx: Float = 0f

    // Live iOS 26 UIZoomTransition frame rect & continuous corner radius
    var left: Float = 0f
    var top: Float = 0f
    var right: Float = 1f
    var bottom: Float = 1f
    var cornerDp: Float = 10f
    var cornerPx: Float = 0f

    // GPU-only graphicsLayer translation, overshoot momentum, and crossfade channels
    var glassTranslationX: Float = 0f
    var glassTranslationY: Float = 0f
    var baseScaleX: Float = 1f
    var baseScaleY: Float = 1f
    var overshootOffsetX: Float = 0f
    var overshootOffsetY: Float = 0f
    var overshootScaleX: Float = 1f
    var overshootScaleY: Float = 1f
    var progress: Float = 0f
    var sourceAlpha: Float = 1f
    var detailAlpha: Float = 0f
    var shadowFade: Float = 0f

    // True One-Shot Hero Lead Cover live rect in overlay-local coordinates (`[child 3]`)
    var oneShotLeadActive: Boolean = false
    var leadLeft: Float = 0f
    var leadTop: Float = 0f
    var leadRight: Float = 1f
    var leadBottom: Float = 1f
    var leadCornerPx: Float = 0f
    var leadOvershootOffsetX: Float = 0f
    var leadOvershootOffsetY: Float = 0f
    var leadOvershootScaleX: Float = 1f
    var leadOvershootScaleY: Float = 1f
    var leadAlpha: Float = 0f

    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val leadWidth: Float get() = (leadRight - leadLeft).coerceAtLeast(1f)
    val leadHeight: Float get() = (leadBottom - leadTop).coerceAtLeast(1f)

    fun currentRect(): Rect = Rect(left, top, right, bottom)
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
    minVisibleFraction: Float = 0.40f,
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
        if (hasPanelBounds && !isSeriesEntryRectVisibleInPanel(localRect, panelTop, panelBottom, minVisibleFraction = minVisibleFraction)) {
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
    listRowMetrics: ShelfListRowMetrics = DEFAULT_SERIES_LIST_ROW_METRICS,
): Rect = with(density) {
    val hPad = 16.dp.toPx()
    if (isGridMode) {
        val gap = SERIES_BENTO_GAP_DP.dp.toPx()
        val colW = ((panelW - hPad * 2f - gap * 2f) / 3f).coerceAtLeast(16f)
        val coverH = colW / 0.71f
        val rowStep = coverH + 24.dp.toPx() + gap
        val col = slotIndex % 3
        val row = slotIndex / 3
        val l = panelLeft + hPad + col * (colW + gap)
        val t = panelTop + topClearancePx + row * rowStep
        Rect(l, t, l + colW, t + coverH)
    } else {
        val rowPadV = listRowMetrics.rowVerticalPadDp.toPx()
        val coverW = listRowMetrics.coverWidthDp.toPx()
        val coverH = listRowMetrics.coverHeightDp.toPx()
        val rowStep = listRowMetrics.rowSlotHeightDp.toPx()
        val l = panelLeft + hPad
        val t = panelTop + slotIndex * rowStep + rowPadV
        Rect(l, t, l + coverW, t + coverH)
    }
}

/**
 * State host for the Series modal's native iOS 26 `UIZoomTransition` & `ZoomDismissPhysics.ios26`
 * engine (shared 1:1 with Annotations Zoom Modal: push/pop aspect lead-lag, underdamped cushioned
 * landing overshoot, interactive grab-point pull-to-dismiss & back-swipe, velocity-carrying arc).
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

    // Native iOS 26 UIZoomTransition + interactive ZoomDismissPhysics Animatables
    val flightProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val departureProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val carryX: Animatable<Float, AnimationVector1D> = Animatable(0f)
    val carryY: Animatable<Float, AnimationVector1D> = Animatable(0f)

    var isOpeningFlight: Boolean by mutableStateOf(initialIsSeriesOpen)
    var activeDeparture: Ios26ZoomDeparture? by mutableStateOf(null)
    var activeDepartureHeroFrame: Ios26ZoomFrame? by mutableStateOf(null)
    var liveDragFrame: Ios26ZoomFrame? by mutableStateOf(null)
    var liveDragProgress: Float by mutableFloatStateOf(1f)
    var activeDragGesture: Ios26DismissGesture? by mutableStateOf(null)
    var pendingInteractiveCommit: Boolean by mutableStateOf(false)
    var dragChaseTick: Int by mutableIntStateOf(0)

    // Read only in draw/graphicsLayer phase for atomic post-flight handoff
    val settledOpenState: MutableState<Boolean> = mutableStateOf(false)
    val panelContentCoordsRef: Array<LayoutCoordinates?> = arrayOfNulls(1)
    val workingBooksRef: Array<List<BookEntry>> = arrayOf(initialBooks)
    val closeSnapshotRef: Array<List<SeriesFlyingEntry>?> = arrayOfNulls(1)
    val lastOpenStateRef: BooleanArray = booleanArrayOf(initialIsSeriesOpen)
    val currentModalFrameRef: Array<Ios26ZoomFrame?> = arrayOfNulls(1)

    /**
     * Strict settled-open guard: never returns `true` while an interactive pull/swipe drag or
     * departure arc is active, even if an earlier open spring finishes its sub-pixel tail mid-drag.
     */
    val isEffectivelySettledOpen: Boolean
        get() = settledOpenState.value &&
            isSeriesOpen &&
            activeDragGesture == null &&
            liveDragFrame == null &&
            activeDeparture == null

    // Non-State live frame inputs synchronized synchronously during composition before Measure/Draw.
    var isSeriesOpen: Boolean = initialIsSeriesOpen
    var isGridMode: Boolean = true
    var isReorderMode: Boolean = false
    var isCompactCaption: Boolean = false
    var hasLeadCoverBitmap: Boolean = true
    var isFromCompactList: Boolean = false
    var listRowMetrics: ShelfListRowMetrics = DEFAULT_SERIES_LIST_ROW_METRICS
    var density: Density = initialDensity
    var flyingEntries: List<SeriesFlyingEntry> = emptyList()
    var liveOriginRectProvider: (() -> Rect?)? = null
    var isScrolledFromTopProvider: (() -> Boolean)? = null

    fun isBentoLayoutActive(bookCount: Int = workingBooksRef[0].size): Boolean =
        isGridMode && bookCount >= 2

    fun currentEffectiveDepth(): Float {
        val dep = activeDeparture
        return when {
            liveDragFrame != null -> liveDragProgress
            dep != null -> {
                val u = departureProgress.value.coerceIn(0f, 1f)
                if (dep.toSource) dep.progress * (1f - u) else dep.progress + (1f - dep.progress) * u
            }
            else -> flightProgress.value.coerceIn(0f, 1f)
        }.coerceIn(0f, 1f)
    }

    fun sourceCornerDp(): Float = if (isFromCompactList) 12f else 10f

    fun targetCornerDp(): Float = Ios26ZoomSpec.SCRAPBOOK_MODAL_CORNER_DP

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
        if (!isEffectivelySettledOpen) return null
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
     * Synchronously captures all currently visible items & their exact resting rects when closing
     * so `SeriesModalClosingChromeBranch` renders the exact same panel without any `ScrollableNode`
     * blocking rapid taps on underlying Shelf tiles.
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
                settledOpenState.value = false
                val liveBooks = workingBooksRef[0].ifEmpty { drawerBooks }
                val booksById = liveBooks.associateBy { it.id }
                val bentoActive = isGridMode && !isReorderMode && liveBooks.size >= 2
                val visibleIds = if (isGridMode) {
                    val out = ArrayList<String>(16)
                    for (info in modalGridState.layoutInfo.visibleItemsInfo) {
                        val k = info.key as? String ?: continue
                        if (k == SERIES_BENTO_HERO_ITEM_KEY) {
                            liveBooks.take(3).forEach { b -> out.add(b.id) }
                        } else {
                            out.add(k)
                        }
                    }
                    out
                } else {
                    modalListState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
                }
                val targetCorner = if (isGridMode) gridTileCornerPx else listRowCornerPx
                val bentoMetrics = if (bentoActive && hullState.panelW > 1f) {
                    computeSeriesBentoMetrics(
                        bookCount = liveBooks.size,
                        panelWidthPx = hullState.panelW,
                        density = density,
                        isCompactCaption = isCompactCaption,
                    )
                } else {
                    null
                }
                val orderedVisible = visibleIds.distinct().mapNotNull { booksById[it] }
                val resolvedVisible = orderedVisible.mapIndexed { idx, book ->
                    val liveLocalRect = seriesTileCoverCoords[book.id]
                        ?.let { resolveRestingLocalRect(it) }
                        ?: seriesLiveState.openTileRects[book.id]
                            ?.takeIf { it.width >= 8f && it.height >= 8f }
                            ?.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
                    val localRect = liveLocalRect
                        ?: if (bentoMetrics != null && idx == 0) {
                            val l = hullState.panelLeft + with(density) { 16.dp.toPx() }
                            val t = hullState.panelTop + hullState.topClearancePx
                            Rect(l, t, l + bentoMetrics.heroWidthPx, t + bentoMetrics.heroCoverHeightPx)
                        } else if (bentoMetrics != null && bentoMetrics.isTwoBookLayout && idx == 1) {
                            val l = hullState.panelLeft + with(density) { 16.dp.toPx() } +
                                bentoMetrics.heroWidthPx + bentoMetrics.gapPx
                            val t = hullState.panelTop + hullState.topClearancePx
                            Rect(l, t, l + bentoMetrics.twoBookRightWidthPx, t + bentoMetrics.twoBookRightCoverHeightPx)
                        } else {
                            computeSeriesDeterministicTargetRect(
                                slotIndex = idx,
                                isGridMode = isGridMode,
                                panelLeft = hullState.panelLeft,
                                panelTop = hullState.panelTop,
                                panelW = hullState.panelW,
                                topClearancePx = hullState.topClearancePx,
                                density = density,
                                listRowMetrics = listRowMetrics,
                            )
                        }
                    Triple(idx, book, localRect)
                }
                val leadBook = liveBooks.firstOrNull()
                val fallbackLeadTarget = if (bentoMetrics != null) {
                    val l = hullState.panelLeft + with(density) { 16.dp.toPx() }
                    val t = hullState.panelTop + hullState.topClearancePx
                    Rect(l, t, l + bentoMetrics.heroWidthPx, t + bentoMetrics.heroCoverHeightPx)
                } else {
                    computeSeriesDeterministicTargetRect(
                        slotIndex = 0,
                        isGridMode = isGridMode,
                        panelLeft = hullState.panelLeft,
                        panelTop = hullState.panelTop,
                        panelW = hullState.panelW,
                        topClearancePx = hullState.topClearancePx,
                        density = density,
                        listRowMetrics = listRowMetrics,
                    )
                }
                val captured = buildSeriesCloseFlyingEntries(
                    leadBook = leadBook,
                    resolvedVisible = resolvedVisible,
                    panelTop = hullState.panelTop,
                    panelH = hullState.panelH,
                    targetCornerPx = targetCorner,
                    fallbackLeadTargetRect = fallbackLeadTarget,
                    maxItems = MAX_SERIES_FLYING_ITEMS,
                    minVisibleFraction = 0.05f,
                ).map { entry ->
                    if (bentoMetrics != null && leadBook != null && entry.book.id == leadBook.id) {
                        entry.copy(targetCornerPx = bentoMetrics.heroCornerPx)
                    } else {
                        entry
                    }
                }
                if (captured.isNotEmpty()) {
                    closeSnapshotRef[0] = captured
                }
            } else if (!lastOpenStateRef[0] && isSeriesOpen) {
                lastOpenStateRef[0] = true
                if (currentEffectiveDepth() <= 0.05f) {
                    closeSnapshotRef[0] = null
                }
            }
        }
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
            listRowMetrics = listRowMetrics,
        )
    }

    /**
     * Resolves the settled resting rect & corner radius of the Series Lead Cover inside the modal
     * panel (overlay-local coordinates) plus whether it is meaningfully visible in the panel viewport.
     */
    fun resolveSettledLeadTargetInOverlay(): Triple<Rect, Float, Boolean> {
        val liveBooks = workingBooksRef[0]
        val leadBook = liveBooks.firstOrNull()
        val bentoActive = isBentoLayoutActive(liveBooks.size)
        val defaultCornerDp = when {
            bentoActive -> SERIES_BENTO_HERO_CORNER_DP
            isGridMode -> SERIES_BENTO_TILE_CORNER_DP
            else -> SERIES_LIST_COVER_CORNER_DP
        }
        val panelTop = hullState.panelTop
        val panelBottom = panelTop + hullState.panelH

        if (!isSeriesOpen && leadBook != null) {
            val snapEntry = closeSnapshotRef[0]?.firstOrNull { it.book.id == leadBook.id }
            if (snapEntry != null) {
                val rect = snapEntry.capturedTargetRect
                if (!snapEntry.isOffscreenLead && rect != null && rect.width >= 12f && rect.height >= 12f) {
                    val cornerDp = with(density) { snapEntry.targetCornerPx.toDp().value }.coerceIn(4f, 20f)
                    return Triple(rect, cornerDp, true)
                }
                if (snapEntry.isOffscreenLead) {
                    val fallbackRect = rect ?: computeDeterministicLeadTargetRect(bentoActive, liveBooks.size)
                    return Triple(fallbackRect, defaultCornerDp, false)
                }
            }
        }

        if (leadBook != null) {
            val liveCoords = seriesTileCoverCoords[leadBook.id]?.takeIf { it.isAttached }
            val liveRect = liveCoords?.let { resolveRestingLocalRect(it) }
            if (liveRect != null && liveRect.width >= 12f && liveRect.height >= 12f) {
                val visible = hullState.panelH <= 1f || isSeriesEntryRectVisibleInPanel(
                    rect = liveRect,
                    panelTop = panelTop,
                    panelBottom = panelBottom,
                    minVisibleFraction = 0.42f,
                )
                return Triple(liveRect, defaultCornerDp, visible)
            }
        }

        val deterministicRect = computeDeterministicLeadTargetRect(bentoActive, liveBooks.size)
        val scrolledAwayFromTop = isScrolledFromTopProvider?.invoke() == true
        return Triple(deterministicRect, defaultCornerDp, !scrolledAwayFromTop)
    }

    private fun computeDeterministicLeadTargetRect(bentoActive: Boolean, bookCount: Int): Rect {
        return if (bentoActive && hullState.panelW > 1f) {
            val metrics = computeSeriesBentoMetrics(
                bookCount = bookCount,
                panelWidthPx = hullState.panelW,
                density = density,
                isCompactCaption = isCompactCaption,
            )
            val l = hullState.panelLeft + with(density) { 16.dp.toPx() }
            val t = hullState.panelTop + hullState.topClearancePx
            Rect(l, t, l + metrics.heroWidthPx, t + metrics.heroCoverHeightPx)
        } else {
            computeSeriesDeterministicTargetRect(
                slotIndex = 0,
                isGridMode = isGridMode,
                panelLeft = hullState.panelLeft,
                panelTop = hullState.panelTop,
                panelW = hullState.panelW,
                topClearancePx = hullState.topClearancePx,
                density = density,
                listRowMetrics = listRowMetrics,
            )
        }
    }

    /**
     * Maps the settled Bento Hero cover rect from `panelRect` into the exact finger-released
     * interactive card frame so committed pull-to-dismiss / back-swipe also flies 100% one-shot!
     */
    fun computeInteractiveReleasedHeroFrame(heldCardFrame: Ios26ZoomFrame): Ios26ZoomFrame? {
        if (!hasLeadCoverBitmap || hullState.panelW <= 1f || hullState.panelH <= 1f) return null
        val (settledRect, settledCornerDp, isVisible) = resolveSettledLeadTargetInOverlay()
        if (!isVisible) return null
        val scale = (heldCardFrame.rect.width / hullState.panelW).coerceIn(0.20f, 1.15f)
        val dx = (settledRect.left - hullState.panelLeft) * scale
        val dy = (settledRect.top - hullState.panelTop) * scale
        val w = settledRect.width * scale
        val h = settledRect.height * scale
        val releasedRect = Rect(
            left = heldCardFrame.rect.left + dx,
            top = heldCardFrame.rect.top + dy,
            right = heldCardFrame.rect.left + dx + w,
            bottom = heldCardFrame.rect.top + dy + h,
        )
        return Ios26ZoomFrame(
            rect = releasedRect,
            cornerDp = (settledCornerDp * scale).coerceAtLeast(4f),
            sourceOpacity = 1f,
        )
    }

    /**
     * Evaluates the exact native iOS 26 [Ios26ZoomFrame] for the current draw frame (push, pop with
     * underdamped momentum overshoot, interactive grab-point drag, or velocity-carrying arc landing),
     * plus the synchronized True One-Shot Hero Lead Cover trajectory (`[child 3]`).
     */
    fun ensureHullUpdatedForCurrentFrame(): Float {
        @Suppress("UNUSED_VARIABLE")
        val tick = dragChaseTick
        if (!isSeriesOpen) {
            val liveRoot = liveOriginRectProvider?.invoke()?.takeIf { it.width >= 8f && it.height >= 8f }
            if (liveRoot != null) {
                val lx = liveRoot.left - overlayOriginInRoot.x
                val ly = liveRoot.top - overlayOriginInRoot.y
                val lw = liveRoot.width.coerceAtLeast(16f)
                val lh = liveRoot.height.coerceAtLeast(16f)
                if (abs(lx - hullState.originLeft) > 0.25f ||
                    abs(ly - hullState.originTop) > 0.25f ||
                    abs(lw - hullState.originW) > 0.25f ||
                    abs(lh - hullState.originH) > 0.25f
                ) {
                    hullState.originLeft = lx
                    hullState.originTop = ly
                    hullState.originW = lw
                    hullState.originH = lh
                }
            }
        }

        val sourceRect = Rect(
            hullState.originLeft,
            hullState.originTop,
            hullState.originLeft + hullState.originW,
            hullState.originTop + hullState.originH,
        )
        val targetRect = Rect(
            hullState.panelLeft,
            hullState.panelTop,
            hullState.panelLeft + hullState.panelW,
            hullState.panelTop + hullState.panelH,
        )
        val srcCornerDp = sourceCornerDp()
        val dstCornerDp = targetCornerDp()
        val dragF = liveDragFrame
        val dep = activeDeparture
        val zoomFrame: Ios26ZoomFrame = when {
            dragF != null -> dragF
            dep != null -> ios26DepartureFrame(
                u = departureProgress.value,
                from = dep.frame,
                toRect = if (dep.toSource) sourceRect else targetRect,
                toCornerDp = if (dep.toSource) srcCornerDp else dstCornerDp,
                toSource = dep.toSource,
                carryOffset = if (dep.toSource) Offset(carryX.value, carryY.value) else Offset.Zero,
            )
            else -> ios26FlightFrame(
                t = flightProgress.value,
                sourceRect = sourceRect,
                targetRect = targetRect,
                pushing = isOpeningFlight,
                sourceCornerDp = srcCornerDp,
                modalCornerDp = dstCornerDp,
                verticalLead = false,
            )
        }
        currentModalFrameRef[0] = zoomFrame

        val effectiveDepth = currentEffectiveDepth()
        val isInteractiveHoldOrReturn = dragF != null || (dep != null && !dep.toSource)
        val interactiveLandingU = dep?.takeIf { it.toSource }?.let { departureProgress.value }
        val crossFade = computeScrapbookZoomCrossFadeAlphas(
            progress = effectiveDepth,
            pushing = isOpeningFlight,
            interactiveHoldOrReturn = isInteractiveHoldOrReturn,
            interactiveLandingU = interactiveLandingU,
        )
        // Scheme A (iOS App Store Today / UIZoomTransition solid card):
        // Keep the entire Series card (white/dark sheet + Vol 1 text + all sibling volumes)
        // 100% SOLID (`alpha = 1f`) throughout expansion, pull-down drag, and shrink-back flight,
        // tucking cleanly behind the 100% opaque lead cover only at the final overlap window
        // (zero mid-air translucent ghost card, zero white AA fringe at rest).
        val solidCardAlpha = computeSeriesSolidCardAlpha(
            progress = effectiveDepth,
            pushing = isOpeningFlight,
            interactiveHoldOrReturn = isInteractiveHoldOrReturn,
            interactiveLandingU = interactiveLandingU,
        )
        val curW = zoomFrame.rect.width.coerceAtLeast(16f)
        val curH = zoomFrame.rect.height.coerceAtLeast(16f)
        val panelCx = hullState.panelLeft + hullState.panelW * 0.5f
        val panelCy = hullState.panelTop + hullState.panelH * 0.5f
        val cornerPx = with(density) { zoomFrame.cornerDp.coerceAtLeast(2f).dp.toPx() }
            .coerceIn(0f, minOf(curW, curH) * 0.5f)

        hullState.left = zoomFrame.rect.left
        hullState.top = zoomFrame.rect.top
        hullState.right = zoomFrame.rect.right
        hullState.bottom = zoomFrame.rect.bottom
        hullState.cornerDp = zoomFrame.cornerDp.coerceAtLeast(2f)
        hullState.cornerPx = cornerPx
        hullState.glassTranslationX = zoomFrame.rect.center.x - panelCx
        hullState.glassTranslationY = zoomFrame.rect.center.y - panelCy
        hullState.baseScaleX = (curW / hullState.panelW.coerceAtLeast(1f)).coerceAtLeast(1f)
        hullState.baseScaleY = (curH / hullState.panelH.coerceAtLeast(1f)).coerceAtLeast(1f)
        hullState.overshootOffsetX = zoomFrame.overshootOffset.x
        hullState.overshootOffsetY = zoomFrame.overshootOffset.y
        hullState.overshootScaleX = zoomFrame.overshootScaleX
        hullState.overshootScaleY = zoomFrame.overshootScaleY
        hullState.progress = effectiveDepth
        hullState.sourceAlpha = crossFade.sourceAlpha
        hullState.detailAlpha = if (hasLeadCoverBitmap && workingBooksRef[0].isNotEmpty()) {
            solidCardAlpha
        } else {
            crossFade.detailAlpha
        }
        hullState.shadowFade = ios26ShadowFade(
            currentWidthPx = curW,
            sourceWidthPx = sourceRect.width,
            targetWidthPx = targetRect.width,
        )

        // Compute True One-Shot Hero Lead Cover trajectory (`[child 3]`):
        // - Settled open, user already scrolled away from top during open spring tail, OR interactive
        //   finger hold/return -> tile inside `[child 2]` owns the cover directly (clipped natively inside
        //   the card bounds so fast-scrolling down during open NEVER pins Vol 1 over scrolled volumes!).
        // - Open / programmatic close / interactive commit landing -> `[child 3]` flies the exact same
        //   lead cover continuously at alpha = 1f between Shelf `originRect` and Bento Hero slot (0 fade!).
        val leadSettled = isEffectivelySettledOpen
        val scrolledWhileOpening = isSeriesOpen &&
            isOpeningFlight &&
            (isScrolledFromTopProvider?.invoke() == true)
        if (leadSettled ||
            scrolledWhileOpening ||
            isInteractiveHoldOrReturn ||
            !hasLeadCoverBitmap ||
            workingBooksRef[0].isEmpty()
        ) {
            hullState.oneShotLeadActive = false
            hullState.leadAlpha = 0f
        } else {
            val (settledLeadRect, settledLeadCornerDp, leadVisibleInPanel) = resolveSettledLeadTargetInOverlay()
            val leadFrame: Ios26ZoomFrame
            val resolvedLeadAlpha: Float
            if (dep != null && dep.toSource) {
                val depHeroFrom = activeDepartureHeroFrame
                if (leadVisibleInPanel && depHeroFrom != null) {
                    leadFrame = ios26DepartureFrame(
                        u = departureProgress.value,
                        from = depHeroFrom,
                        toRect = sourceRect,
                        toCornerDp = srcCornerDp,
                        toSource = true,
                        carryOffset = Offset(carryX.value, carryY.value),
                    )
                    resolvedLeadAlpha = 1f
                } else {
                    leadFrame = zoomFrame
                    resolvedLeadAlpha = zoomSmoothstep01(0.28f, 0.78f, departureProgress.value)
                }
            } else if (leadVisibleInPanel) {
                leadFrame = ios26FlightFrame(
                    t = flightProgress.value,
                    sourceRect = sourceRect,
                    targetRect = settledLeadRect,
                    pushing = isOpeningFlight,
                    sourceCornerDp = srcCornerDp,
                    modalCornerDp = settledLeadCornerDp,
                    verticalLead = false,
                )
                resolvedLeadAlpha = 1f
            } else {
                leadFrame = zoomFrame
                resolvedLeadAlpha = if (isOpeningFlight) {
                    1f - zoomSmoothstep01(0.06f, 0.38f, effectiveDepth)
                } else {
                    1f - zoomSmoothstep01(0.18f, 0.62f, effectiveDepth)
                }
            }
            val lW = leadFrame.rect.width.coerceAtLeast(8f)
            val lH = leadFrame.rect.height.coerceAtLeast(8f)
            val lCornerPx = with(density) { leadFrame.cornerDp.coerceAtLeast(2f).dp.toPx() }
                .coerceIn(0f, minOf(lW, lH) * 0.5f)
            hullState.oneShotLeadActive = resolvedLeadAlpha > 0.003f
            hullState.leadLeft = leadFrame.rect.left
            hullState.leadTop = leadFrame.rect.top
            hullState.leadRight = leadFrame.rect.right
            hullState.leadBottom = leadFrame.rect.bottom
            hullState.leadCornerPx = lCornerPx
            hullState.leadOvershootOffsetX = leadFrame.overshootOffset.x
            hullState.leadOvershootOffsetY = leadFrame.overshootOffset.y
            hullState.leadOvershootScaleX = leadFrame.overshootScaleX
            hullState.leadOvershootScaleY = leadFrame.overshootScaleY
            hullState.leadAlpha = resolvedLeadAlpha
        }

        seriesLiveState.boundsT = effectiveDepth
        seriesLiveState.contentAlpha = crossFade.detailAlpha
        return effectiveDepth
    }

    fun coverAlphaForBook(bookId: String): Float {
        val leadId = workingBooksRef[0].firstOrNull()?.id ?: return 1f
        if (bookId != leadId) return 1f
        ensureHullUpdatedForCurrentFrame()
        return if (hullState.oneShotLeadActive) 0f else 1f
    }

    fun chromeAlphaForBook(@Suppress("UNUSED_PARAMETER") bookId: String): Float = 1f
}

/**
 * Solid App Store Today / iOS 26 card opacity curve for the Series Modal sheet (`[child 2]`):
 * - Interactive drag hold / cancel return: always `1f` (solid);
 * - Open (`pushing = true`): ramps `0 -> 1` in `[0.00, 0.055]` while still occluded by the
 *   Shelf cover (0 white AA corner fringe), then expands 100% solid (`1f`) across `[0.055, 1.0]`;
 * - Tap-close (`pushing = false`): stays 100% solid (`1f`) across `[1.0, 0.095]` as it shrinks
 *   straight back into the cover bounds, tucking behind the solid lead cover in `[0.095, 0.015]`;
 * - Interactive pull-release (`interactiveLandingU != null`): stays 100% solid (`1f`) across
 *   `u = [0.0, 0.84]` (zero mid-air ghost translucency), tucking away in `[0.84, 0.96]`.
 */
internal fun computeSeriesSolidCardAlpha(
    progress: Float,
    pushing: Boolean,
    interactiveHoldOrReturn: Boolean,
    interactiveLandingU: Float?,
): Float {
    if (interactiveHoldOrReturn) return 1f
    if (interactiveLandingU != null) {
        return 1f - zoomSmoothstep01(0.84f, 0.96f, interactiveLandingU.coerceIn(0f, 1f))
    }
    val t = progress.coerceIn(0f, 1f)
    return if (pushing) {
        zoomSmoothstep01(0.00f, 0.055f, t)
    } else {
        zoomSmoothstep01(0.015f, 0.095f, t)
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
