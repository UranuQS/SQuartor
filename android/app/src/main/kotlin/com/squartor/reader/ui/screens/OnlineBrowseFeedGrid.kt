package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlin.math.ceil
import kotlin.math.floor

internal const val ONLINE_PAGED_NEXT_SLOT_SENTINEL = -1

internal data class AlignedPagedSlice<T>(
    val displayed: List<T>,
    val carryoverOut: List<T>,
)

internal data class ContinuousPageBoundary(
    val page: Int,
    val startIndex: Int,
)

internal data class ContinuousScrollCommand(
    val token: Int,
    val targetIndex: Int,
    val animate: Boolean,
    val targetPage: Int? = null,
    val isReset: Boolean = false,
)

/**
 * Maps a logical item index (0-based into `activeComics`) to the `LazyVerticalGrid` slot index,
 * accounting for the optional full-span Row-4 dock alignment spacer inserted at index 9 in Grid3.
 */
internal fun toContinuousGridIndex(
    logicalItemIndex: Int,
    hasDockAlignSpacer: Boolean,
): Int {
    val safe = logicalItemIndex.coerceAtLeast(0)
    return if (hasDockAlignSpacer && safe >= 9) safe + 1 else safe
}

/**
 * Maps a `LazyVerticalGrid` first-visible item index back to a logical item index in `activeComics`.
 */
internal fun toLogicalFeedIndex(
    gridItemIndex: Int,
    hasDockAlignSpacer: Boolean,
): Int {
    val safe = gridItemIndex.coerceAtLeast(0)
    return if (hasDockAlignSpacer && safe > 9) safe - 1 else safe
}

/**
 * Resolves which remote page number is currently visible at the top of a continuous-scroll stream
 * given the logical [firstVisibleIndex] and ordered [boundaries] of loaded pages.
 */
internal fun resolveVisibleContinuousPage(
    firstVisibleIndex: Int,
    boundaries: List<ContinuousPageBoundary>,
    fallbackPage: Int,
): Int {
    if (boundaries.isEmpty()) return fallbackPage.coerceAtLeast(1)
    val idx = firstVisibleIndex.coerceAtLeast(0)
    var active = boundaries.first().page
    for (b in boundaries) {
        if (b.startIndex <= idx) {
            active = b.page
        } else {
            break
        }
    }
    return active.coerceAtLeast(1)
}

/**
 * Looks up the logical item start index of [targetPage] if it is already loaded inside the current
 * continuous-scroll stream; returns `null` if [targetPage] requires a fresh stream load.
 */
internal fun findContinuousPageStartIndex(
    targetPage: Int,
    boundaries: List<ContinuousPageBoundary>,
): Int? = boundaries.firstOrNull { it.page == targetPage }?.startIndex

/**
 * Resolves the highest logical item index on the topmost content row visible below
 * `contentPadding.top` (`offsetY + height / 2 >= 0`), skipping the optional Grid3 Row-4 dock
 * alignment spacer at grid index 9.
 *
 * Taking the maximum index on that visual row (rather than column 0) ensures sources whose
 * remote page size is not a multiple of 3 (e.g. 20 items/page -> Page 2 begins at col 2 of row 6)
 * immediately report Page 2 when jumped to instead of displaying Page 1 until scrolled another row.
 */
internal fun resolveTopContentRowMaxLogicalIndex(
    visibleItems: List<Triple<Int, Int, Int>>,
    hasDockAlignSpacer: Boolean,
): Int? {
    if (visibleItems.isEmpty()) return null
    val contentItems = if (hasDockAlignSpacer) {
        visibleItems.filterNot { it.first == 9 }
    } else {
        visibleItems
    }
    if (contentItems.isEmpty()) return null
    val topItem = contentItems.firstOrNull { (_, offsetY, height) -> offsetY + height / 2 >= 0 }
        ?: contentItems.first()
    val topY = topItem.second
    var maxGridIdx = topItem.first
    for ((idx, offsetY, _) in contentItems) {
        if (kotlin.math.abs(offsetY - topY) <= 8 && idx > maxGridIdx) {
            maxGridIdx = idx
        }
    }
    return toLogicalFeedIndex(gridItemIndex = maxGridIdx, hasDockAlignSpacer = hasDockAlignSpacer)
}

/**
 * Aligns a paginated feed slice (plus any carryover from the previous page) to `k * pageUnit - 1`
 * items when `hasMore == true`, so appending the single "下一页" action slot fills the final
 * vertical snap page to 100% with ZERO orphaned gaps and ZERO dropped books (leftovers seamlessly
 * prepend onto the next page).
 * - Cover-rich Grid3/ListView use `pageUnit = 9` (`9k + 8` simultaneously fills 3×3 Grid AND 3-row List!).
 * - Coverless text-only lists use `pageUnit = rowsPerPage` (`4k + 3` or `5k + 4`).
 */
internal fun <T> alignPagedFeedSlice(
    rawItems: List<T>,
    carryoverIn: List<T>,
    hasMore: Boolean,
    pageUnit: Int,
    keyOf: (T) -> String,
    trimFullPagesWhenNoMore: Boolean = false,
): AlignedPagedSlice<T> {
    val seen = HashSet<String>(carryoverIn.size + rawItems.size + 4)
    val combined = ArrayList<T>(carryoverIn.size + rawItems.size)
    for (item in carryoverIn) {
        if (seen.add(keyOf(item))) combined.add(item)
    }
    for (item in rawItems) {
        if (seen.add(keyOf(item))) combined.add(item)
    }
    val unit = pageUnit.coerceAtLeast(2)
    if (combined.isEmpty()) {
        return AlignedPagedSlice(displayed = combined, carryoverOut = emptyList())
    }
    if (!hasMore) {
        val targetCount = if (trimFullPagesWhenNoMore && combined.size >= unit) {
            (combined.size / unit) * unit
        } else {
            combined.size
        }
        return AlignedPagedSlice(
            displayed = if (targetCount < combined.size) combined.subList(0, targetCount).toList() else combined,
            carryoverOut = emptyList(),
        )
    }
    val targetCount = when {
        combined.size >= unit - 1 -> ((combined.size + 1) / unit) * unit - 1
        unit == 9 && combined.size >= 3 -> ((combined.size + 1) / 3) * 3 - 1
        else -> combined.size
    }.coerceIn(1, combined.size)
    return AlignedPagedSlice(
        displayed = combined.subList(0, targetCount).toList(),
        carryoverOut = if (targetCount < combined.size) combined.subList(targetCount, combined.size).toList() else emptyList(),
    )
}

internal fun buildOnlineVerticalPagedSlots(
    itemCount: Int,
    hasNextRemotePage: Boolean,
    slotsPerPage: Int,
): List<List<Int>> {
    if (itemCount <= 0) return emptyList()
    val perPage = slotsPerPage.coerceAtLeast(1)
    val totalSlots = itemCount + if (hasNextRemotePage) 1 else 0
    val raw = ArrayList<Int>(totalSlots)
    for (i in 0 until itemCount) {
        raw.add(i)
    }
    if (hasNextRemotePage) {
        raw.add(ONLINE_PAGED_NEXT_SLOT_SENTINEL)
    }
    return raw.chunked(perPage)
}

internal fun computeCoverlessRowsPerPagedScreen(
    comics: List<VeneraComicSummary>,
    availStageHeightDp: Float,
): Int {
    if (comics.isEmpty()) return 4
    val sample = comics.take(12)
    val estHeights = sample.map { comic ->
        val parsed = parseCoverlessNovelRowDisplay(
            title = comic.title,
            tags = comic.tags,
            description = comic.description,
        )
        val titleLines = if (comic.title.length > 18) 2 else 1
        val subtitleLines = if (parsed.subtitleOrOriginalTitle.isEmpty()) 0 else 1
        val tagLines = when {
            parsed.contentTags.isEmpty() -> 0
            parsed.contentTags.take(10).joinToString(" / ").length > 28 -> 2
            else -> 1
        }
        val hasFooter = parsed.statusLabel != null || parsed.statsParts.isNotEmpty()
        16f + titleLines * 21.5f +
            (if (subtitleLines > 0) 4f + subtitleLines * 18f else 0f) +
            (if (tagLines > 0) 5f + tagLines * 17f else 0f) +
            (if (hasFooter) 6f + 17f else 0f)
    }.sorted()
    val p75Height = estHeights[(estHeights.lastIndex * 3) / 4].coerceAtLeast(96f)
    return (availStageHeightDp / p75Height).toInt().coerceIn(3, 5)
}

@Immutable
internal data class OnlineBrowseFeedGridMetrics(
    val colGapDp: Dp,
    val rowGapDp: Dp,
    val continuousGridRowGapDp: Dp,
    val continuousGridTopDp: Dp,
    val stackHeadroomDp: Dp,
    val captionHeightDp: Dp,
    val coverHeightDp: Dp,
    val rowCellHeightDp: Dp,
    val gridPageContentHeightDp: Dp,
    val gridPagePitchDp: Dp,
    val row4DockAlignSpacerDp: Dp,
    val listTopPadding: Dp,
    val gridBasePageTopDp: Dp,
    val listTopDividerDp: Dp,
    val listAvailStageHeightDp: Dp,
    val searchShiftDp: Dp,
    val listRowSlotHeightDp: Dp,
    val listRowVerticalPadDp: Dp,
    val continuousListRowSlotHeightDp: Dp,
    val continuousListRowVerticalPadDp: Dp,
    val listDividerStartIndentDp: Dp,
    val listRowDividerColor: Color,
    val topInset: Dp,
    val dockBottom: Dp,
    val dockPillTopFromBottom: Dp,
)

/**
 * Explore Feed, Tag-Category Feed, Light Novel Feed, OR Single-Source Expanded Search Results
 * (Grid3 / List1 / Coverless Text-Only Light Novel list).
 */
@Composable
internal fun OnlineBrowseFeedGridView(
    target: ComicFeedTransitionKey,
    activeSingleSearchKey: String?,
    tagCat: ActiveTagCategoryState?,
    activeExploreSource: VeneraSourceRecord?,
    activeNovelSource: LegadoBookSource?,
    explorePage: Int,
    exploreContinuousAnchorPage: Int = 1,
    tagContinuousAnchorPage: Int = 1,
    exploreComics: List<VeneraComicSummary>,
    exploreLoading: Boolean,
    exploreLoadingMore: Boolean,
    exploreError: String?,
    exploreHasMore: Boolean,
    exploreSnapshotsByTabId: Map<String, List<VeneraComicSummary>>,
    tagSnapshotsByTabId: Map<String, List<VeneraComicSummary>>,
    searchSections: List<OnlineSearchSourceSection>,
    novelController: OnlineLightNovelBrowseController,
    searchExpanded: Boolean,
    singleSearchSortMode: SingleSearchSortMode = SingleSearchSortMode.Default,
    singleSearchStatusFilter: String? = null,
    singleSearchEngineFilter: String? = null,
    singleSearchTagFilter: String? = null,
    onResetSingleSearchRefine: () -> Unit = {},
    savedWebComicsByKey: Map<String, BookEntry>,
    savedWebNovelsByKey: Map<String, BookEntry>,
    metrics: OnlineBrowseFeedGridMetrics,
    canvasBg: Color,
    accent: Color,
    accentOnGlass: Color,
    powerSave: Boolean,
    sharedShimmerClock: OnlineComicShimmerClock,
    isSlideTransitioningProvider: () -> Boolean,
    isFeedSlideTransitioningState: MutableState<Boolean>,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    onLaunchComicDetail: (ActiveOnlineComicLaunch) -> Unit,
    onRetryExplore: () -> Unit,
    onRetryTagCategory: (ActiveTagCategoryState) -> Unit,
    onLoadNextExplorePage: () -> Unit,
    onLoadMoreExplorePage: () -> Unit,
    onLoadNextTagCategoryPage: (ActiveTagCategoryState) -> Unit,
    onLoadMoreTagCategoryPage: (ActiveTagCategoryState) -> Unit,
    onLoadMoreSourceSearch: (String) -> Unit,
    onOpenNovelLogin: (LegadoBookSource) -> Unit,
    onOpenSourcesSettings: () -> Unit,
    activeContinuousBoundaries: List<ContinuousPageBoundary> = emptyList(),
    continuousScrollCommand: ContinuousScrollCommand? = null,
    isContinuousScrollResetting: Boolean = false,
    onContinuousScrollCommandHandled: (Int) -> Unit = {},
    onContinuousVisiblePageChanged: (Int) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight

    val isNovelTarget = target.modeTag.startsWith("novel_")
    val isNovelSearchTarget = target.modeTag.startsWith("novel_search_single_")
    val isSingleSearch = target.modeTag.startsWith("search_single_") || isNovelSearchTarget
    val singleSearchSec = activeSingleSearchKey?.let { key ->
        if (isNovelSearchTarget) {
            novelController.searchSections.firstOrNull { it.sourceKey == key }
        } else {
            searchSections.firstOrNull { it.sourceKey == key }
        }
    }
    val isTagCategory = target.modeTag.startsWith("tag_cat_") && tagCat != null
    val isContinuousScroll = target.browseFlow == OnlineFeedBrowseFlow.ContinuousScroll &&
        !isSingleSearch &&
        !isNovelSearchTarget
    val currentExploreTabId = if (isContinuousScroll) {
        "${activeExploreSource?.key ?: "none"}_cont_p$exploreContinuousAnchorPage"
    } else {
        "${activeExploreSource?.key ?: "none"}_p$explorePage"
    }
    val currentTagTabId = tagCat?.let {
        if (isContinuousScroll) {
            "tag_${it.sourceKey}_${it.category}_cont_p$tagContinuousAnchorPage"
        } else {
            "tag_${it.sourceKey}_${it.category}_p${it.page}"
        }
    }
    val currentNovelExploreTabId = if (isContinuousScroll) {
        novelController.exploreContinuousTabId(
            activeNovelSource?.bookSourceUrl,
            novelController.selectedKindIdx,
            novelController.continuousAnchorPage,
        )
    } else {
        novelController.exploreTabId(
            activeNovelSource?.bookSourceUrl,
            novelController.selectedKindIdx,
            novelController.explorePage,
        )
    }
    val activeNovelSummaries = when {
        isNovelSearchTarget -> activeSingleSearchKey?.let { novelController.searchNovelsBySource[it] }.orEmpty()
        isNovelTarget && isContinuousScroll -> if (target.tabId == currentNovelExploreTabId) {
            if (novelController.exploreLoading) emptyList() else novelController.exploreNovels
        } else {
            novelController.exploreSnapshotsByTabId[target.tabId].orEmpty()
        }
        isNovelTarget -> novelController.exploreSnapshotsByTabId[target.tabId]
            ?: if (target.tabId == currentNovelExploreTabId && !novelController.exploreLoading) {
                novelController.exploreNovels
            } else {
                emptyList()
            }
        else -> emptyList()
    }
    val rawSingleSearchComics = singleSearchSec?.comics.orEmpty()
    val refinedSingleSearchComics = remember(
        isSingleSearch,
        rawSingleSearchComics,
        novelController.novelBySummaryKey.size,
        singleSearchSortMode,
        singleSearchStatusFilter,
        singleSearchEngineFilter,
        singleSearchTagFilter,
    ) {
        if (!isSingleSearch) {
            emptyList()
        } else {
            applySingleSearchRefine(
                comics = rawSingleSearchComics,
                novelByKey = novelController.novelBySummaryKey,
                sortMode = singleSearchSortMode,
                statusFilter = singleSearchStatusFilter,
                engineFilter = singleSearchEngineFilter,
                tagFilter = singleSearchTagFilter,
            )
        }
    }
    val activeComics = when {
        isNovelSearchTarget -> refinedSingleSearchComics
        isNovelTarget -> remember(activeNovelSummaries) {
            activeNovelSummaries.map { it.toUnifiedFeedSummary() }
        }
        isSingleSearch -> refinedSingleSearchComics
        isTagCategory && isContinuousScroll -> if (target.tabId == currentTagTabId) {
            if (tagCat!!.loading) emptyList() else tagCat.comics
        } else {
            tagSnapshotsByTabId[target.tabId].orEmpty()
        }
        isTagCategory -> tagSnapshotsByTabId[target.tabId]
            ?: if (target.tabId == currentTagTabId) tagCat!!.comics else emptyList()
        isContinuousScroll -> if (target.tabId == currentExploreTabId) {
            if (exploreLoading) emptyList() else exploreComics
        } else {
            exploreSnapshotsByTabId[target.tabId].orEmpty()
        }
        else -> exploreSnapshotsByTabId[target.tabId]
            ?: if (target.tabId == currentExploreTabId && !exploreLoading) exploreComics else emptyList()
    }
    val activeLoading = when {
        isNovelSearchTarget -> singleSearchSec?.loading == true && activeComics.isEmpty()
        isNovelTarget -> (target.tabId == currentNovelExploreTabId && (novelController.kindsLoading || novelController.exploreLoading)) && activeComics.isEmpty()
        isSingleSearch -> singleSearchSec?.loading == true
        isTagCategory -> (target.tabId == currentTagTabId && tagCat!!.loading) && activeComics.isEmpty()
        else -> (target.tabId == currentExploreTabId && exploreLoading) && activeComics.isEmpty()
    }
    val activeHasMore = if (isSingleSearch) (singleSearchSec?.hasMore == true) else false
    var filterAutoLoadPages by remember(
        activeSingleSearchKey,
        singleSearchStatusFilter,
        singleSearchEngineFilter,
        singleSearchTagFilter,
    ) { mutableIntStateOf(0) }
    val hasActiveRefineFilter = !singleSearchStatusFilter.isNullOrBlank() ||
        !singleSearchEngineFilter.isNullOrBlank() ||
        !singleSearchTagFilter.isNullOrBlank()
    LaunchedEffect(
        isSingleSearch,
        activeSingleSearchKey,
        hasActiveRefineFilter,
        refinedSingleSearchComics.size,
        rawSingleSearchComics.size,
        activeHasMore,
        singleSearchSec?.loadingMore,
    ) {
        val key = activeSingleSearchKey
        if (isSingleSearch &&
            key != null &&
            hasActiveRefineFilter &&
            refinedSingleSearchComics.size < 8 &&
            activeHasMore &&
            singleSearchSec?.loadingMore != true &&
            singleSearchSec?.loading != true &&
            filterAutoLoadPages < 4
        ) {
            filterAutoLoadPages += 1
            onLoadMoreSourceSearch(key)
        }
    }
    val activeLoadingMore = when {
        isSingleSearch -> singleSearchSec?.loadingMore == true
        isContinuousScroll && isNovelTarget -> novelController.exploreLoadingMore
        isContinuousScroll && isTagCategory -> tagCat!!.loadingMore
        isContinuousScroll -> exploreLoadingMore
        else -> false
    }
    val activePageHasNext = when {
        isNovelSearchTarget -> false
        isNovelTarget -> novelController.exploreHasMore
        isTagCategory -> tagCat!!.hasMore
        !isSingleSearch -> exploreHasMore
        else -> false
    }
    val activeNextPageNumber = when {
        isNovelTarget -> novelController.explorePage + 1
        isTagCategory -> tagCat!!.page + 1
        else -> explorePage + 1
    }
    val sourceIsLikelyCoverless = isNovelTarget &&
        activeNovelSource?.let { s ->
            s.ruleExplore?.coverUrl.isNullOrBlank() && s.ruleSearch?.coverUrl.isNullOrBlank()
        } == true
    val isCoverlessNovelFeed = isNovelTarget && (
        (activeComics.isNotEmpty() && activeComics.count { it.cover.isNotBlank() } * 4 < activeComics.size) ||
            (activeComics.isEmpty() && sourceIsLikelyCoverless)
        )
    val columnsCount = if (target.viewMode == OnlineComicViewMode.Grid3 && !isCoverlessNovelFeed) 3 else 1
    val useVerticalSnapPager = !isContinuousScroll &&
        !isSingleSearch &&
        !isNovelSearchTarget &&
        !activeLoading &&
        activeComics.isNotEmpty()
    val feedGridState = rememberLazyGridState()
    if (!useVerticalSnapPager) {
        SideEffect { activeFeedScrollCheckRef[0] = { feedGridState.isScrollInProgress } }
    }
    val hasDockAlignSpacerInGrid = columnsCount == 3 &&
        activeComics.size > 9 &&
        metrics.row4DockAlignSpacerDp > 0.5.dp
    var pendingContinuousScrollToken by remember(target.tabId) { mutableIntStateOf(0) }
    var lastHandledContinuousScrollToken by remember(target.tabId) { mutableIntStateOf(0) }
    var pinnedContinuousJumpPage by remember(target.tabId) { androidx.compose.runtime.mutableStateOf<Int?>(null) }

    LaunchedEffect(continuousScrollCommand?.token, isContinuousScroll, target.tabId) {
        val cmd = continuousScrollCommand ?: return@LaunchedEffect
        if (!isContinuousScroll || cmd.token <= 0) return@LaunchedEffect
        pinnedContinuousJumpPage = null
        pendingContinuousScrollToken = cmd.token
        val maxGridIdx = (activeComics.size + (if (hasDockAlignSpacerInGrid) 1 else 0) - 1).coerceAtLeast(0)
        val gridIdx = toContinuousGridIndex(
            logicalItemIndex = cmd.targetIndex,
            hasDockAlignSpacer = hasDockAlignSpacerInGrid,
        ).coerceIn(0, maxGridIdx)
        try {
            if (gridIdx > 0 && feedGridState.layoutInfo.totalItemsCount <= gridIdx) {
                androidx.compose.runtime.withFrameNanos { }
            }
            if (cmd.animate) {
                feedGridState.animateScrollToItem(gridIdx)
            } else {
                feedGridState.scrollToItem(gridIdx)
            }
        } finally {
            if (!cmd.isReset && cmd.targetPage != null) {
                val visibleTriples = feedGridState.layoutInfo.visibleItemsInfo.map {
                    Triple(it.index, it.offset.y, it.size.height)
                }
                val landedLogical = resolveTopContentRowMaxLogicalIndex(
                    visibleItems = visibleTriples,
                    hasDockAlignSpacer = hasDockAlignSpacerInGrid,
                )
                if (landedLogical != null && landedLogical < cmd.targetIndex && !feedGridState.canScrollForward) {
                    pinnedContinuousJumpPage = cmd.targetPage
                }
                onContinuousVisiblePageChanged(cmd.targetPage)
            }
            lastHandledContinuousScrollToken = cmd.token
            if (pendingContinuousScrollToken == cmd.token) {
                pendingContinuousScrollToken = 0
            }
            onContinuousScrollCommandHandled(cmd.token)
        }
    }

    val latestContinuousBoundaries by rememberUpdatedState(activeContinuousBoundaries)
    val latestHasDockAlignSpacer by rememberUpdatedState(hasDockAlignSpacerInGrid)
    val latestContinuousResetting by rememberUpdatedState(isContinuousScrollResetting)
    val latestActiveLoading by rememberUpdatedState(activeLoading)
    val latestContinuousCmdToken by rememberUpdatedState(continuousScrollCommand?.token ?: 0)
    val latestFallbackPage by rememberUpdatedState(
        when {
            isNovelTarget -> novelController.explorePage
            isTagCategory -> tagCat!!.page
            else -> explorePage
        },
    )

    LaunchedEffect(feedGridState, isContinuousScroll, target.tabId) {
        if (!isContinuousScroll) return@LaunchedEffect
        snapshotFlow { feedGridState.isScrollInProgress && pendingContinuousScrollToken == 0 }
            .distinctUntilChanged()
            .collect { manualScrolling ->
                if (manualScrolling && pinnedContinuousJumpPage != null) {
                    pinnedContinuousJumpPage = null
                }
            }
    }

    LaunchedEffect(feedGridState, isContinuousScroll, target.tabId) {
        if (!isContinuousScroll) return@LaunchedEffect
        snapshotFlow {
            val boundaries = latestContinuousBoundaries
            val awaitingCmd = latestContinuousCmdToken > 0 && latestContinuousCmdToken != lastHandledContinuousScrollToken
            if (boundaries.isEmpty() ||
                pendingContinuousScrollToken != 0 ||
                awaitingCmd ||
                latestContinuousResetting ||
                latestActiveLoading
            ) {
                return@snapshotFlow null
            }
            pinnedContinuousJumpPage?.let { pinned ->
                return@snapshotFlow pinned
            }
            val visible = feedGridState.layoutInfo.visibleItemsInfo
            val hasSpacer = latestHasDockAlignSpacer
            val logicalIdx = resolveTopContentRowMaxLogicalIndex(
                visibleItems = visible.map { Triple(it.index, it.offset.y, it.size.height) },
                hasDockAlignSpacer = hasSpacer,
            ) ?: toLogicalFeedIndex(
                gridItemIndex = feedGridState.firstVisibleItemIndex,
                hasDockAlignSpacer = hasSpacer,
            )
            resolveVisibleContinuousPage(
                firstVisibleIndex = logicalIdx,
                boundaries = boundaries,
                fallbackPage = latestFallbackPage,
            )
        }
            .distinctUntilChanged()
            .collect { visiblePage ->
                if (visiblePage != null) {
                    onContinuousVisiblePageChanged(visiblePage)
                }
            }
    }

    // Seamless infinite scroll for single-source search drill-down (Comic & Light Novel):
    // auto-prefetch the next page as the user approaches the bottom without any manual button!
    LaunchedEffect(
        feedGridState,
        isSingleSearch,
        isNovelSearchTarget,
        activeHasMore,
        activeLoadingMore,
        singleSearchSec?.sourceKey,
        activeComics.size,
    ) {
        if (!isSingleSearch || singleSearchSec == null || !activeHasMore || activeLoadingMore) return@LaunchedEffect
        val targetSourceKey = singleSearchSec.sourceKey
        snapshotFlow {
            val info = feedGridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= (total - 4).coerceAtLeast(0)
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd) {
                if (isNovelSearchTarget) {
                    novelController.loadMoreSearch(targetSourceKey)
                } else {
                    onLoadMoreSourceSearch(targetSourceKey)
                }
            }
        }
    }

    // Seamless infinite scroll for Explore / Tag-Category / Light Novel when user chooses「连续滚动」:
    // auto-appends the next page smoothly as the user approaches the bottom with ZERO page-turn snap!
    LaunchedEffect(
        feedGridState,
        isContinuousScroll,
        isContinuousScrollResetting,
        pendingContinuousScrollToken,
        isNovelTarget,
        isTagCategory,
        activePageHasNext,
        activeLoading,
        activeLoadingMore,
        activeComics.size,
        target.tabId,
    ) {
        if (!isContinuousScroll ||
            isContinuousScrollResetting ||
            pendingContinuousScrollToken != 0 ||
            !activePageHasNext ||
            activeLoading ||
            activeLoadingMore ||
            activeComics.isEmpty()
        ) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = feedGridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= (total - 6).coerceAtLeast(0)
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && !isContinuousScrollResetting && pendingContinuousScrollToken == 0) {
                when {
                    isNovelTarget -> novelController.loadMoreExplore(activeNovelSource, novelController.activeKind)
                    isTagCategory && tagCat != null -> onLoadMoreTagCategoryPage(tagCat)
                    else -> onLoadMoreExplorePage()
                }
            }
        }
    }

    // Scheme 5B: Breadcrumb lives in the top-left capsule (`‹ Komiic | 8本`), so ALL 3 feeds
    // (Explore, Tag Category, Single-Source Drill-Down) share pixel-identical Shelf alignment!
    val effectiveTopPadding = when {
        columnsCount == 3 && !isSingleSearch -> metrics.continuousGridTopDp + metrics.searchShiftDp
        columnsCount == 3 && isSingleSearch -> metrics.continuousGridTopDp
        else -> if (isSingleSearch) metrics.listTopDividerDp else (metrics.listTopDividerDp + metrics.searchShiftDp)
    }
    val horizontalFeedPadding = 16.dp
    val continuousTopVeilSpec = remember(metrics.topInset) { shelfTopScrollEdgeSpec(metrics.topInset) }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val allowDockAutoHide = isContinuousScroll && !isSingleSearch && !searchExpanded && !useVerticalSnapPager
    LaunchedEffect(allowDockAutoHide, target.tabId) {
        if (!allowDockAutoHide && sharedTopChromeHost?.mainDockScrollHidden == true) {
            sharedTopChromeHost.mainDockScrollHidden = false
        }
    }
    LaunchedEffect(feedGridState, allowDockAutoHide) {
        if (!allowDockAutoHide || sharedTopChromeHost == null) return@LaunchedEffect
        snapshotFlow { !feedGridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTop ->
                if (atTop && sharedTopChromeHost.mainDockScrollHidden) {
                    sharedTopChromeHost.mainDockScrollHidden = false
                }
            }
    }
    val dockAutoHideConn = com.squartor.reader.ui.glass.rememberDockAutoHideNestedScrollConnection(
        enabled = allowDockAutoHide && sharedTopChromeHost != null,
        isAtTopProvider = { !feedGridState.canScrollBackward },
        onScrollHiddenChanged = { hide ->
            if (sharedTopChromeHost != null && sharedTopChromeHost.mainDockScrollHidden != hide) {
                sharedTopChromeHost.mainDockScrollHidden = hide
            }
        },
    )
    val feedOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
    SideEffect {
        val slidingNow = isSlideTransitioningProvider()
        if (isFeedSlideTransitioningState.value != slidingNow) {
            isFeedSlideTransitioningState.value = slidingNow
        }
    }
    // Reuse the single feed-level on-demand shimmer clock for all 27 skeleton blocks
    // and all loading covers (ZERO rememberInfiniteTransition allocations per page!).
    val skeletonShimmerActive = activeLoading && activeComics.isEmpty() && !powerSave
    DisposableEffect(sharedShimmerClock, skeletonShimmerActive) {
        if (skeletonShimmerActive) {
            sharedShimmerClock.acquire()
            onDispose { sharedShimmerClock.release() }
        } else {
            onDispose { }
        }
    }
    val sharedSkeletonPhaseProvider: (() -> Float)? = if (skeletonShimmerActive) {
        remember(sharedShimmerClock) { { sharedShimmerClock.phaseState.floatValue } }
    } else {
        null
    }
    val novelRepoForFeed = if (isNovelTarget) novelController.repo else null
    val topChromeTapGuardYPx = with(LocalDensity.current) { (effectiveTopPadding - 10.dp).coerceAtLeast(0.dp).toPx() }
    fun openFeedItem(
        comic: VeneraComicSummary,
        absIdx: Int,
        originRect: Rect,
        coverBmp: Bitmap?,
        originContainerRect: Rect? = null,
        hasCoverlessTopDivider: Boolean = true,
        hasCoverlessBottomDivider: Boolean = true,
        isCoverlessRowLaunch: Boolean = false,
        showCoverlessSourceBadge: Boolean = false,
        coverlessSlotHeightDp: Dp? = null,
    ) {
        // Ignore accidental taps on scrolled-up cards whose center is obscured behind the top chrome
        // overlay (prevents ghost opens behind the top capsules & Hero closing over the status bar).
        if (originRect != Rect.Zero && originRect.center.y < topChromeTapGuardYPx) {
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val resolvedNovel = if (isNovelTarget) {
            activeNovelSummaries.getOrNull(absIdx)
                ?: novelController.novelBySummaryKey["${comic.sourceKey}::${comic.id}"]
        } else {
            null
        }
        val resolvedSlotKind = when {
            isCoverlessNovelFeed -> com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
            columnsCount == 3 -> com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfGrid3
            else -> com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfList
        }
        onLaunchComicDetail(
            ActiveOnlineComicLaunch(
                summary = comic,
                originRect = originRect,
                originContainerRect = originContainerRect,
                initialCoverBitmap = coverBmp,
                sourceSlotKind = resolvedSlotKind,
                novelSummary = resolvedNovel,
                hasCoverlessTopDivider = hasCoverlessTopDivider,
                hasCoverlessBottomDivider = hasCoverlessBottomDivider,
                isCoverlessRowLaunch = isCoverlessRowLaunch,
                showCoverlessSourceBadge = showCoverlessSourceBadge,
                coverlessSlotHeightDp = coverlessSlotHeightDp,
                topChromeClearancePx = topChromeTapGuardYPx,
            ),
        )
    }
    fun triggerNextRemotePage() {
        if (!activeLoading && activePageHasNext) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (isNovelTarget) {
                novelController.loadExplore(
                    activeNovelSource,
                    novelController.activeKind,
                    novelController.explorePage + 1,
                )
            } else if (isTagCategory && tagCat != null) {
                onLoadNextTagCategoryPage(tagCat)
            } else {
                onLoadNextExplorePage()
            }
        }
    }
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Hardware-cache outgoing/incoming page grids as single textures
                    // during the 240ms horizontal spring slide (0 recompositions!).
                    compositingStrategy = if (isSlideTransitioningProvider()) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                },
        ) {
            if (useVerticalSnapPager) {
                OnlineBrowseVerticalSnapPager(
                    pagerKey = "${target.tabId}_${columnsCount}_$isCoverlessNovelFeed",
                    activeComics = activeComics,
                    activeNovelSummaries = activeNovelSummaries,
                    novelController = novelController,
                    savedWebComicsByKey = savedWebComicsByKey,
                    savedWebNovelsByKey = savedWebNovelsByKey,
                    columnsCount = columnsCount,
                    isNovelTarget = isNovelTarget,
                    isCoverlessNovelFeed = isCoverlessNovelFeed,
                    activePageHasNext = activePageHasNext,
                    activeNextPageNumber = activeNextPageNumber,
                    activeLoading = activeLoading,
                    metrics = metrics,
                    repo = repo,
                    novelRepo = novelRepoForFeed,
                    palette = palette,
                    heroSlotAlphaProvider = heroSlotAlphaProvider,
                    liveComicCoverRects = liveComicCoverRects,
                    activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                    onOpenItem = ::openFeedItem,
                    onLoadNextRemotePage = ::triggerNextRemotePage,
                )
            } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columnsCount),
                state = feedGridState,
                contentPadding = PaddingValues(
                    top = effectiveTopPadding,
                    start = horizontalFeedPadding,
                    end = horizontalFeedPadding,
                    bottom = if (searchExpanded) metrics.dockBottom + 24.dp else metrics.dockPillTopFromBottom + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (columnsCount == 3) metrics.colGapDp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (columnsCount == 3) metrics.continuousGridRowGapDp else 0.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(dockAutoHideConn)
                    .scrollEdgeVeil(
                        spec = continuousTopVeilSpec,
                        enableTop = feedGridState.canScrollBackward,
                        enableBottom = false,
                        enabled = true,
                    )
                    .then(feedOverscrollMod),
            ) {
                if (isSingleSearch && !activeLoading && activeComics.isEmpty()) {
                    val filteredEmpty = rawSingleSearchComics.isNotEmpty()
                    item(key = "search_empty_msg", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                        ) {
                            Text(
                                text = when {
                                    filteredEmpty -> "当前筛选条件下暂无匹配结果"
                                    else -> singleSearchSec?.error ?: if (isNovelSearchTarget) "未找到相关轻小说" else "未找到相关漫画"
                                },
                                color = palette.muted,
                                fontSize = 13.5.sp,
                            )
                            if (filteredEmpty) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(34.dp)
                                        .glassPressable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onResetSingleSearchRefine()
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.Chrome,
                                            backdrop = null,
                                            isInteractive = false,
                                            showContrastBorder = false,
                                            shadowScale = 0.4f,
                                            showFingerHighlight = false,
                                        )
                                        .padding(horizontal = 16.dp),
                                ) {
                                    Text(
                                        text = "清除筛选",
                                        color = accentOnGlass,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeLoading && activeComics.isEmpty()) {
                    val skeletonCount = when {
                        isCoverlessNovelFeed -> 5
                        columnsCount == 3 -> 9
                        else -> 3
                    }
                    items(
                        count = skeletonCount,
                        key = { idx -> "feed_skel_${if (isCoverlessNovelFeed) "text" else columnsCount.toString()}_$idx" },
                    ) { idx ->
                        when {
                            isCoverlessNovelFeed -> {
                                OnlineNovelTextOnlyRowSkeleton(
                                    showDivider = idx < skeletonCount - 1,
                                    dividerColor = metrics.listRowDividerColor,
                                    palette = palette,
                                    sharedPhaseProvider = sharedSkeletonPhaseProvider,
                                )
                            }
                            columnsCount == 3 -> {
                                OnlineComicGridCardSkeleton(
                                    palette = palette,
                                    coverHeightDp = metrics.coverHeightDp,
                                    stackHeadroomDp = metrics.stackHeadroomDp,
                                    captionHeightDp = metrics.captionHeightDp,
                                    rowCellHeightDp = metrics.rowCellHeightDp,
                                    sharedPhaseProvider = sharedSkeletonPhaseProvider,
                                )
                            }
                            else -> {
                                OnlineComicListRowSkeleton(
                                    cardHeight = metrics.listRowSlotHeightDp,
                                    rowVerticalPad = metrics.listRowVerticalPadDp,
                                    showDivider = idx < skeletonCount - 1,
                                    dividerStartIndentDp = metrics.listDividerStartIndentDp,
                                    dividerColor = metrics.listRowDividerColor,
                                    palette = palette,
                                    sharedPhaseProvider = sharedSkeletonPhaseProvider,
                                )
                            }
                        }
                    }
                } else if (activeComics.isEmpty() && !isSingleSearch) {
                    item(key = "explore_empty_state", span = { GridItemSpan(maxLineSpan) }) {
                        val rawErr = when {
                            isNovelSearchTarget -> novelController.searchError.orEmpty()
                            isNovelTarget -> novelController.exploreError?.takeIf { it.isNotBlank() }
                                ?: novelController.kindsError.orEmpty()
                            isTagCategory -> tagCat?.error.orEmpty()
                            else -> exploreError.orEmpty()
                        }
                        val isNovelLoginOrVerify = isNovelTarget &&
                            activeNovelSource != null && (
                                novelController.kindsRequiresLogin ||
                                    (activeNovelSource.hasLoginConfig && rawErr.isNotBlank()) ||
                                    rawErr.contains("登录") ||
                                    rawErr.contains("未登录") ||
                                    rawErr.contains("login", ignoreCase = true) ||
                                    rawErr.contains("401") ||
                                    rawErr.contains("403") ||
                                    rawErr.contains("cloudflare", ignoreCase = true) ||
                                    rawErr.contains("验证") ||
                                    rawErr.contains("过盾")
                                )
                        val isLoginRequired = !isNovelTarget && (
                            rawErr.contains("not logged", ignoreCase = true) ||
                                rawErr.contains("login", ignoreCase = true) ||
                                rawErr.contains("未登录") ||
                                rawErr.contains("401") ||
                                rawErr.contains("unauthorized", ignoreCase = true)
                            )
                        val friendlyMessage = when {
                            isLoginRequired -> "该书源需要先登录账号才能浏览"
                            isNovelTarget && !novelController.kindsError.isNullOrBlank() -> novelController.kindsError.orEmpty()
                            isNovelTarget && novelController.kindsRequiresLogin -> "该书源需要登录账号或验证后才可获取分类"
                            rawErr.isNotBlank() -> rawErr
                            isNovelSearchTarget -> "未找到相关轻小说"
                            isNovelTarget && novelController.activeKinds.isEmpty() ->
                                if (activeNovelSource?.hasDynamicExplore == true) {
                                    "未能获取该书源的发现分类，请点击重试或登录后刷新"
                                } else {
                                    "当前书源未配置发现分类，可点击右上角搜索轻小说"
                                }
                            isNovelTarget -> "当前书源暂无发现内容"
                            isTagCategory -> "该标签分类下暂无漫画"
                            else -> "当前书源暂无发现流内容"
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp, horizontal = 24.dp),
                        ) {
                            Text(
                                text = friendlyMessage,
                                color = palette.muted,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!isNovelSearchTarget) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .height(36.dp)
                                            .glassPressable(
                                                onClick = {
                                                    if (isNovelTarget) {
                                                        val needsKindsReload = novelController.activeKinds.isEmpty() ||
                                                            novelController.activeKinds.all { LegadoBookSource.isAccountExploreKind(it) } ||
                                                            novelController.kindsError != null ||
                                                            novelController.kindsRequiresLogin
                                                        if (needsKindsReload) {
                                                            novelController.reloadExploreAndKinds(
                                                                activeNovelSource,
                                                                forceRefresh = true,
                                                            )
                                                        } else {
                                                            novelController.loadExplore(
                                                                activeNovelSource,
                                                                novelController.activeKind,
                                                                novelController.explorePage,
                                                                forceRefresh = true,
                                                            )
                                                        }
                                                    } else if (isTagCategory && tagCat != null) {
                                                        onRetryTagCategory(tagCat)
                                                    } else {
                                                        onRetryExplore()
                                                    }
                                                },
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = isDark,
                                            )
                                            .ios27GlassSurface(
                                                shape = CircleShape,
                                                palette = palette,
                                                style = readingStyle,
                                                variant = Ios27GlassVariant.SubtlePill,
                                                backdrop = null,
                                                showContrastBorder = false,
                                            )
                                            .padding(horizontal = 16.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = palette.text,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = "重试",
                                                color = palette.text,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                                if (isNovelLoginOrVerify && activeNovelSource != null) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .height(36.dp)
                                            .glassPressable(
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onOpenNovelLogin(activeNovelSource)
                                                },
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = isDark,
                                            )
                                            .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f), CircleShape)
                                            .padding(horizontal = 16.dp),
                                    ) {
                                        Text(
                                            text = "登录 / 同步 Cookie",
                                            color = accentOnGlass,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                if (isLoginRequired) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .height(36.dp)
                                            .glassPressable(
                                                onClick = onOpenSourcesSettings,
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = isDark,
                                            )
                                            .background(accent.copy(alpha = if (isDark) 0.24f else 0.14f), CircleShape)
                                            .padding(horizontal = 16.dp),
                                    ) {
                                        Text(
                                            text = "前往登录",
                                            color = accentOnGlass,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val insertDockAlignSpacer = columnsCount == 3 &&
                        activeComics.size > 9 &&
                        metrics.row4DockAlignSpacerDp > 0.5.dp
                    val firstBlockCount = if (insertDockAlignSpacer) 9 else activeComics.size
                    items(
                        count = firstBlockCount,
                        key = { idx ->
                            val c = activeComics[idx]
                            "${if (isNovelTarget) "n" else if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id.ifBlank { "noid" }}_$idx"
                        },
                    ) { idx ->
                        val comic = activeComics[idx]
                        val comicKey = "${comic.sourceKey}::${comic.id}"
                        val novelSum = if (isNovelTarget) {
                            activeNovelSummaries.getOrNull(idx)
                                ?: novelController.novelBySummaryKey[comicKey]
                        } else {
                            null
                        }
                        when {
                            isCoverlessNovelFeed -> {
                                OnlineNovelTextOnlyListRow(
                                    comic = comic,
                                    novelSummary = novelSum,
                                    existingBook = savedWebNovelsByKey[comicKey],
                                    showDivider = idx < activeComics.lastIndex,
                                    dividerColor = metrics.listRowDividerColor,
                                    // Top-left capsule already displays the active source in both Explore
                                    // and single-source Search drill-down (`< 轻小说机翻🤖 | 20本`), keeping
                                    // row typography and coverless landing preview 1:1 unified!
                                    showSourceBadge = false,
                                    palette = palette,
                                    heroSlotAlphaProvider = heroSlotAlphaProvider,
                                    liveRowRects = liveComicCoverRects,
                                    onSelect = { rowRect ->
                                        openFeedItem(
                                            comic = comic,
                                            absIdx = idx,
                                            originRect = rowRect,
                                            coverBmp = null,
                                            originContainerRect = rowRect.takeIf { it.width >= 32f && it.height >= 32f },
                                            hasCoverlessTopDivider = idx > 0,
                                            hasCoverlessBottomDivider = idx < activeComics.lastIndex,
                                            isCoverlessRowLaunch = true,
                                            showCoverlessSourceBadge = false,
                                            coverlessSlotHeightDp = null,
                                        )
                                    },
                                )
                            }
                            columnsCount == 3 -> {
                                OnlineComicGridCard(
                                    comic = comic,
                                    repo = repo,
                                    novelRepo = novelRepoForFeed,
                                    isLightNovel = isNovelTarget,
                                    palette = palette,
                                    coverHeightDp = metrics.coverHeightDp,
                                    stackHeadroomDp = metrics.stackHeadroomDp,
                                    captionHeightDp = metrics.captionHeightDp,
                                    rowCellHeightDp = metrics.rowCellHeightDp,
                                    showSourceInSubtitle = false,
                                    heroSlotAlphaProvider = heroSlotAlphaProvider,
                                    liveCoverRects = liveComicCoverRects,
                                    onSelect = { originRect, coverBmp ->
                                        openFeedItem(comic, idx, originRect, coverBmp)
                                    },
                                )
                            }
                            else -> {
                                OnlineComicListRow(
                                    comic = comic,
                                    existingBook = if (isNovelTarget) savedWebNovelsByKey[comicKey] else savedWebComicsByKey[comicKey],
                                    cardHeight = metrics.continuousListRowSlotHeightDp,
                                    rowVerticalPad = metrics.continuousListRowVerticalPadDp,
                                    showDivider = idx < activeComics.lastIndex,
                                    dividerStartIndentDp = metrics.listDividerStartIndentDp,
                                    dividerColor = metrics.listRowDividerColor,
                                    showSourceBadge = false,
                                    repo = repo,
                                    novelRepo = novelRepoForFeed,
                                    isLightNovel = isNovelTarget,
                                    novelSummary = novelSum,
                                    palette = palette,
                                    heroSlotAlphaProvider = heroSlotAlphaProvider,
                                    liveCoverRects = liveComicCoverRects,
                                    onSelect = { originRect, coverBmp ->
                                        openFeedItem(comic, idx, originRect, coverBmp)
                                    },
                                )
                            }
                        }
                    }
                    if (insertDockAlignSpacer) {
                        item(key = "row4_dock_align_spacer", span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(modifier = Modifier.height(metrics.row4DockAlignSpacerDp))
                        }
                        items(
                            count = activeComics.size - 9,
                            key = { relIdx ->
                                val absIdx = relIdx + 9
                                val c = activeComics[absIdx]
                                "${if (isNovelTarget) "n" else if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id.ifBlank { "noid" }}_$absIdx"
                            },
                        ) { relIdx ->
                            val absIdx = relIdx + 9
                            val comic = activeComics[absIdx]
                            OnlineComicGridCard(
                                comic = comic,
                                repo = repo,
                                novelRepo = novelRepoForFeed,
                                isLightNovel = isNovelTarget,
                                palette = palette,
                                coverHeightDp = metrics.coverHeightDp,
                                stackHeadroomDp = metrics.stackHeadroomDp,
                                captionHeightDp = metrics.captionHeightDp,
                                rowCellHeightDp = metrics.rowCellHeightDp,
                                showSourceInSubtitle = false,
                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                liveCoverRects = liveComicCoverRects,
                                onSelect = { originRect, coverBmp ->
                                    openFeedItem(comic, absIdx, originRect, coverBmp)
                                },
                            )
                        }
                    }

                    // Scheme B Borderless Translucent Stacked-Deck Cover-Shaped "下一页" Card in Paged Explore / Tag-Category / LightNovel Grid
                    if (!isContinuousScroll && !isSingleSearch && !isNovelSearchTarget && columnsCount == 3 && activePageHasNext && activeComics.isNotEmpty()) {
                        item(key = "explore_next_page_deck_card") {
                            OnlineComicNextPageDeckCard(
                                nextPageNumber = activeNextPageNumber,
                                isLoading = activeLoading,
                                palette = palette,
                                coverHeightDp = metrics.coverHeightDp,
                                stackHeadroomDp = metrics.stackHeadroomDp,
                                captionHeightDp = metrics.captionHeightDp,
                                rowCellHeightDp = metrics.rowCellHeightDp,
                                onClick = {
                                    if (!activeLoading && activePageHasNext) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isNovelTarget) {
                                            novelController.loadExplore(
                                                activeNovelSource,
                                                novelController.activeKind,
                                                novelController.explorePage + 1,
                                            )
                                        } else if (isTagCategory && tagCat != null) {
                                            onLoadNextTagCategoryPage(tagCat)
                                        } else {
                                            onLoadNextExplorePage()
                                        }
                                    }
                                },
                            )
                        }
                    } else if (!isContinuousScroll && columnsCount == 1 && !isSingleSearch && !isNovelSearchTarget && activePageHasNext && activeComics.isNotEmpty()) {
                        item(key = "list_next_page_footer", span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 6.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(36.dp)
                                        .glassPressable(
                                            onClick = {
                                                if (!activeLoading && activePageHasNext) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (isNovelTarget) {
                                                        novelController.loadExplore(
                                                            activeNovelSource,
                                                            novelController.activeKind,
                                                            novelController.explorePage + 1,
                                                        )
                                                    } else if (isTagCategory && tagCat != null) {
                                                        onLoadNextTagCategoryPage(tagCat)
                                                    } else {
                                                        onLoadNextExplorePage()
                                                    }
                                                }
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .ios27GlassSurface(
                                            shape = CircleShape,
                                            palette = palette,
                                            style = readingStyle,
                                            variant = Ios27GlassVariant.SubtlePill,
                                            backdrop = null,
                                            showContrastBorder = false,
                                        )
                                        .padding(horizontal = 18.dp),
                                ) {
                                    Text(
                                        text = "下一页 · 第 $activeNextPageNumber 页",
                                        color = palette.text.copy(alpha = 0.86f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (activeLoadingMore) {
                        item(key = "load_more_footer", span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "正在加载更多…",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * 1:1 Shelf-parity vertical snap-paging container (`分页切换`) for Online Comic & Light Novel feeds:
 * - Grid3: 3×3 = 9 covers per vertical page, matching [ShelfBookGridPager] physics, geometry & Dock-behind peek;
 * - Cover-rich ListView: 3 rows per vertical page, matching [ShelfListVerticalPager];
 * - Coverless Text-Only List: adaptive 3–4 fixed-height rows per vertical page so no row clips behind the Dock.
 */
@Composable
private fun OnlineBrowseVerticalSnapPager(
    pagerKey: String,
    activeComics: List<VeneraComicSummary>,
    activeNovelSummaries: List<com.squartor.reader.novel.OnlineNovelSummary>,
    novelController: OnlineLightNovelBrowseController,
    savedWebComicsByKey: Map<String, BookEntry>,
    savedWebNovelsByKey: Map<String, BookEntry>,
    columnsCount: Int,
    isNovelTarget: Boolean,
    isCoverlessNovelFeed: Boolean,
    activePageHasNext: Boolean,
    activeNextPageNumber: Int,
    activeLoading: Boolean,
    metrics: OnlineBrowseFeedGridMetrics,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    onOpenItem: (
        comic: VeneraComicSummary,
        absIdx: Int,
        originRect: Rect,
        coverBmp: Bitmap?,
        originContainerRect: Rect?,
        hasCoverlessTopDivider: Boolean,
        hasCoverlessBottomDivider: Boolean,
        isCoverlessRowLaunch: Boolean,
        showCoverlessSourceBadge: Boolean,
        coverlessSlotHeightDp: Dp?,
    ) -> Unit,
    onLoadNextRemotePage: () -> Unit,
) {
    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val pagerHandle = remember(pagerKey) { ShelfBookGridPagerHandle() }
    SideEffect { activeFeedScrollCheckRef[0] = { pagerHandle.isDraggingOrRebounding } }

    val coverlessRowsPerPage = remember(activeComics, isCoverlessNovelFeed, metrics.listAvailStageHeightDp) {
        if (isCoverlessNovelFeed) {
            computeCoverlessRowsPerPagedScreen(activeComics, metrics.listAvailStageHeightDp.value)
        } else {
            3
        }
    }
    val slotsPerPage = when {
        columnsCount == 3 -> 9
        isCoverlessNovelFeed -> coverlessRowsPerPage
        else -> 3
    }
    val pages = remember(activeComics.size, activePageHasNext, slotsPerPage) {
        buildOnlineVerticalPagedSlots(
            itemCount = activeComics.size,
            hasNextRemotePage = activePageHasNext,
            slotsPerPage = slotsPerPage,
        )
    }
    val totalPages = pages.size
    val maxPageIndex = (totalPages - 1).coerceAtLeast(0)

    val flipController = rememberShelfBookGridPageFlipController(
        handle = pagerHandle,
        totalPages = totalPages,
        maxPageIndex = maxPageIndex,
        isActiveRenderTarget = true,
        onVisualStateChanged = {},
    )
    val pagePosAnim = flipController.pagePosAnim

    val coverlessRowSlotHeightDp = (metrics.listAvailStageHeightDp / coverlessRowsPerPage.toFloat()).coerceAtLeast(104.dp)
    val pageTopDp = if (columnsCount == 3) {
        metrics.gridBasePageTopDp + metrics.searchShiftDp
    } else {
        metrics.listTopDividerDp + metrics.searchShiftDp
    }
    val pageContentHeightDp = when {
        columnsCount == 3 -> metrics.gridPageContentHeightDp
        isCoverlessNovelFeed -> coverlessRowSlotHeightDp * coverlessRowsPerPage.toFloat()
        else -> metrics.listRowSlotHeightDp * 3f
    }
    val pagePitchDp = if (columnsCount == 3) {
        metrics.gridPagePitchDp
    } else {
        metrics.listAvailStageHeightDp
    }
    val pagePitchPx = with(density) { pagePitchDp.toPx().coerceAtLeast(1f) }
    val latestPagePitchPx by rememberUpdatedState(pagePitchPx)

    val topVeilSpec = remember(metrics.topInset) { shelfTopScrollEdgeSpec(metrics.topInset) }
    val hasTopContentOverlap by remember {
        derivedStateOf { pagePosAnim.value > 0.002f }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeVeil(
                spec = topVeilSpec,
                enableTop = hasTopContentOverlap,
                enableBottom = false,
                enabled = true,
            )
            .shelfBookGridVerticalPageFlipGesture(
                totalPages = totalPages,
                maxPageIndex = maxPageIndex,
                handle = pagerHandle,
                controller = flipController,
                latestPagePitchPxProvider = { latestPagePitchPx },
                useTanhOverscroll = true,
            ),
    ) {
        val visiblePageRange by remember(maxPageIndex) {
            derivedStateOf {
                val pos = pagePosAnim.value
                val first = (floor(pos).toInt() - 1).coerceAtLeast(0)
                val last = (ceil(pos).toInt() + 1).coerceAtMost(maxPageIndex)
                first..last
            }
        }

        for (pageIdx in visiblePageRange) {
            val pageSlots = pages.getOrNull(pageIdx) ?: continue
            key(pageIdx) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = pageTopDp, start = 16.dp, end = 16.dp)
                        .height(pageContentHeightDp)
                        .graphicsLayer {
                            val belowProgress = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                            translationY = (pageIdx.toFloat() - pagePosAnim.value) * pagePitchPx
                            alpha = 1f - 0.30f * belowProgress
                            compositingStrategy = if (belowProgress > 0.001f) {
                                CompositingStrategy.ModulateAlpha
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                ) {
                    if (columnsCount == 3) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            for (row in 0 until 3) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(metrics.colGapDp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(metrics.rowCellHeightDp),
                                ) {
                                    for (col in 0 until 3) {
                                        val slotPos = row * 3 + col
                                        val slotVal = pageSlots.getOrNull(slotPos)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(metrics.rowCellHeightDp),
                                        ) {
                                            when {
                                                slotVal == null -> Unit
                                                slotVal == ONLINE_PAGED_NEXT_SLOT_SENTINEL -> {
                                                    OnlineComicNextPageDeckCard(
                                                        nextPageNumber = activeNextPageNumber,
                                                        isLoading = activeLoading,
                                                        palette = palette,
                                                        coverHeightDp = metrics.coverHeightDp,
                                                        stackHeadroomDp = metrics.stackHeadroomDp,
                                                        captionHeightDp = metrics.captionHeightDp,
                                                        rowCellHeightDp = metrics.rowCellHeightDp,
                                                        onClick = onLoadNextRemotePage,
                                                    )
                                                }
                                                else -> {
                                                    val comic = activeComics.getOrNull(slotVal)
                                                    if (comic != null) {
                                                        key("${comic.sourceKey}::${comic.id}") {
                                                            OnlineComicGridCard(
                                                                comic = comic,
                                                                repo = repo,
                                                                novelRepo = novelRepo,
                                                                isLightNovel = isNovelTarget,
                                                                palette = palette,
                                                                coverHeightDp = metrics.coverHeightDp,
                                                                stackHeadroomDp = metrics.stackHeadroomDp,
                                                                captionHeightDp = metrics.captionHeightDp,
                                                                rowCellHeightDp = metrics.rowCellHeightDp,
                                                                showSourceInSubtitle = false,
                                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                                liveCoverRects = liveComicCoverRects,
                                                                onSelect = { originRect, coverBmp ->
                                                                    onOpenItem(comic, slotVal, originRect, coverBmp, null, true, true, false, false, null)
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val rowHeightDp = if (isCoverlessNovelFeed) coverlessRowSlotHeightDp else metrics.listRowSlotHeightDp
                        Column(modifier = Modifier.fillMaxSize()) {
                            pageSlots.forEachIndexed { rowIdx, slotVal ->
                                val showRowDivider = if (isCoverlessNovelFeed) {
                                    slotVal != ONLINE_PAGED_NEXT_SLOT_SENTINEL &&
                                        (rowIdx < pageSlots.lastIndex || pageIdx < maxPageIndex)
                                } else {
                                    rowIdx < pageSlots.lastIndex &&
                                        pageSlots[rowIdx + 1] != ONLINE_PAGED_NEXT_SLOT_SENTINEL
                                }
                                if (slotVal == ONLINE_PAGED_NEXT_SLOT_SENTINEL) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(rowHeightDp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .height(38.dp)
                                                .glassPressable(
                                                    onClick = onLoadNextRemotePage,
                                                    shape = CircleShape,
                                                    tier = GlassPressTier.CapsuleItem,
                                                    isDarkSurface = isDark,
                                                )
                                                .ios27GlassSurface(
                                                    shape = CircleShape,
                                                    palette = palette,
                                                    style = readingStyle,
                                                    variant = Ios27GlassVariant.SubtlePill,
                                                    backdrop = null,
                                                    showContrastBorder = false,
                                                )
                                                .padding(horizontal = 20.dp),
                                        ) {
                                            Text(
                                                text = "下一页 · 第 $activeNextPageNumber 页",
                                                color = palette.text.copy(alpha = 0.86f),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                } else {
                                    val comic = activeComics.getOrNull(slotVal) ?: return@forEachIndexed
                                    val comicKey = "${comic.sourceKey}::${comic.id}"
                                    val novelSum = if (isNovelTarget) {
                                        activeNovelSummaries.getOrNull(slotVal)
                                            ?: novelController.novelBySummaryKey[comicKey]
                                    } else {
                                        null
                                    }
                                    key(comicKey) {
                                        if (isCoverlessNovelFeed) {
                                            OnlineNovelTextOnlyListRow(
                                                comic = comic,
                                                novelSummary = novelSum,
                                                existingBook = savedWebNovelsByKey[comicKey],
                                                showDivider = showRowDivider,
                                                dividerColor = metrics.listRowDividerColor,
                                                showSourceBadge = false,
                                                palette = palette,
                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                liveRowRects = liveComicCoverRects,
                                                slotHeightDp = rowHeightDp,
                                                onSelect = { rowRect ->
                                                    onOpenItem(
                                                        comic,
                                                        slotVal,
                                                        rowRect,
                                                        null,
                                                        rowRect.takeIf { it.width >= 32f && it.height >= 32f },
                                                        rowIdx > 0,
                                                        showRowDivider,
                                                        true,
                                                        false,
                                                        rowHeightDp,
                                                    )
                                                },
                                            )
                                        } else {
                                            OnlineComicListRow(
                                                comic = comic,
                                                existingBook = if (isNovelTarget) savedWebNovelsByKey[comicKey] else savedWebComicsByKey[comicKey],
                                                cardHeight = rowHeightDp,
                                                rowVerticalPad = metrics.listRowVerticalPadDp,
                                                showDivider = showRowDivider,
                                                dividerStartIndentDp = metrics.listDividerStartIndentDp,
                                                dividerColor = metrics.listRowDividerColor,
                                                showSourceBadge = false,
                                                repo = repo,
                                                novelRepo = novelRepo,
                                                isLightNovel = isNovelTarget,
                                                novelSummary = novelSum,
                                                palette = palette,
                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                liveCoverRects = liveComicCoverRects,
                                                onSelect = { originRect, coverBmp ->
                                                    onOpenItem(comic, slotVal, originRect, coverBmp, null, true, true, false, false, null)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
