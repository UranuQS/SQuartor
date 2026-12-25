package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.OnlineNovelSummary
import com.squartor.reader.ui.glass.scrollEdgeVeil

internal const val ONLINE_PAGED_NEXT_SLOT_SENTINEL = -1
internal const val GRID3_PAGED_MIN_ITEMS_PER_BUNDLE = 36
internal const val GRID3_PAGED_MAX_EXTRA_FETCHES = 2

/**
 * Determines whether 3-column Grid Paged Mode (`9 items/screen`) should silently bundle another
 * remote page so sources returning only 18–20 items/page (2 screens = 1 swipe) reach at least
 * 4 vertical screens (`36 items = 3 swipes`, capped at 2 silent extra fetches). Sources already
 * returning `>= 36` items/page incur 0 extra requests; ListView and Continuous Scroll stay untouched.
 */
internal fun shouldExtendGrid3PagedBundle(
    isPagedMode: Boolean,
    isGrid3: Boolean,
    currentItemCount: Int,
    hasMore: Boolean,
    extraPagesFetched: Int,
): Boolean = isPagedMode &&
    isGrid3 &&
    hasMore &&
    currentItemCount in 1 until GRID3_PAGED_MIN_ITEMS_PER_BUNDLE &&
    extraPagesFetched < GRID3_PAGED_MAX_EXTRA_FETCHES

/**
 * Resolves the next remote page to load when advancing via the floating `( › )` Next-Page Orb
 * or Page-Jump popover `下一页`, cleanly jumping past silently bundled remote pages in Paged Mode.
 */
internal fun resolveNextExploreRemotePage(
    currentPage: Int,
    bundledEndPage: Int,
    isContinuousScroll: Boolean,
): Int {
    val safeCur = currentPage.coerceAtLeast(1)
    return if (isContinuousScroll) {
        safeCur + 1
    } else {
        maxOf(safeCur, bundledEndPage.coerceAtLeast(safeCur)) + 1
    }
}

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
 * Aligns a paginated feed slice (plus any carryover from the previous page) to fill vertical snap
 * pages cleanly with ZERO orphaned gaps and ZERO dropped books (leftovers seamlessly prepend onto
 * the next page):
 * - When [reserveNextSlot] is `true` (3×3 Grid where the cover-shaped "下一页" deck card occupies
 *   the 9th slot): aligns to `k * pageUnit - 1` (`9k + 8`).
 * - When [reserveNextSlot] is `false` (ListView & coverless text lists where "下一页" renders as
 *   a compact footer bar rather than stealing a full ~200dp row): aligns to `k * pageUnit`.
 */
internal fun <T> alignPagedFeedSlice(
    rawItems: List<T>,
    carryoverIn: List<T>,
    hasMore: Boolean,
    pageUnit: Int,
    keyOf: (T) -> String,
    trimFullPagesWhenNoMore: Boolean = false,
    reserveNextSlot: Boolean = true,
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
    val targetCount = if (reserveNextSlot) {
        when {
            combined.size >= unit - 1 -> ((combined.size + 1) / unit) * unit - 1
            unit == 9 && combined.size >= 3 -> ((combined.size + 1) / 3) * 3 - 1
            else -> combined.size
        }
    } else {
        if (combined.size >= unit) (combined.size / unit) * unit else combined.size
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
    appendNextSlotSentinel: Boolean = true,
): List<List<Int>> {
    if (itemCount <= 0) return emptyList()
    val perPage = slotsPerPage.coerceAtLeast(1)
    val appendSentinel = hasNextRemotePage && appendNextSlotSentinel
    val totalSlots = itemCount + if (appendSentinel) 1 else 0
    val raw = ArrayList<Int>(totalSlots)
    for (i in 0 until itemCount) {
        raw.add(i)
    }
    if (appendSentinel) {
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
    val isContinuousScroll = target.browseFlow == OnlineFeedBrowseFlow.ContinuousScroll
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
    val rawActiveComics = when {
        isNovelSearchTarget -> refinedSingleSearchComics
        isNovelTarget -> remember(activeNovelSummaries) {
            activeNovelSummaries.map { it.toUnifiedFeedSummary() }
        }
        isSingleSearch -> refinedSingleSearchComics
        isTagCategory && isContinuousScroll -> if (target.tabId == currentTagTabId) {
            if (tagCat.loading) emptyList() else tagCat.comics
        } else {
            tagSnapshotsByTabId[target.tabId].orEmpty()
        }
        isTagCategory -> tagSnapshotsByTabId[target.tabId]
            ?: if (target.tabId == currentTagTabId) tagCat.comics else emptyList()
        isContinuousScroll -> if (target.tabId == currentExploreTabId) {
            if (exploreLoading) emptyList() else exploreComics
        } else {
            exploreSnapshotsByTabId[target.tabId].orEmpty()
        }
        else -> exploreSnapshotsByTabId[target.tabId]
            ?: if (target.tabId == currentExploreTabId && !exploreLoading) exploreComics else emptyList()
    }
    val blockStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current
    val activeComics = remember(
        rawActiveComics,
        blockStyle.blockedTags,
        blockStyle.blockMatchTitle,
        novelController.novelBySummaryKey.size,
    ) {
        if (blockStyle.blockedTags.isEmpty()) {
            rawActiveComics
        } else {
            rawActiveComics.filterNot { comic ->
                val novelTags = novelController.novelBySummaryKey["${comic.sourceKey}::${comic.id}"]?.tags
                val combinedTags = if (novelTags.isNullOrEmpty()) comic.tags else (comic.tags + novelTags)
                com.squartor.reader.model.ContentBlockingFilter.shouldBlockOnlineItem(
                    title = comic.title,
                    tags = combinedTags,
                    subtitle = comic.subtitle,
                    blockedTags = blockStyle.blockedTags,
                    matchTitle = blockStyle.blockMatchTitle,
                )
            }
        }
    }
    val activeLoading = when {
        isNovelSearchTarget -> singleSearchSec?.loading == true && activeComics.isEmpty()
        isNovelTarget -> (target.tabId == currentNovelExploreTabId && (novelController.kindsLoading || novelController.exploreLoading)) && activeComics.isEmpty()
        isSingleSearch -> singleSearchSec?.loading == true
        isTagCategory -> (target.tabId == currentTagTabId && tagCat.loading) && activeComics.isEmpty()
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
        isContinuousScroll,
        isSingleSearch,
        activeSingleSearchKey,
        hasActiveRefineFilter,
        refinedSingleSearchComics.size,
        rawSingleSearchComics.size,
        activeHasMore,
        singleSearchSec?.loadingMore,
    ) {
        val key = activeSingleSearchKey
        if (isContinuousScroll &&
            isSingleSearch &&
            key != null &&
            hasActiveRefineFilter &&
            refinedSingleSearchComics.size < 8 &&
            activeHasMore &&
            singleSearchSec?.loadingMore != true &&
            singleSearchSec?.loading != true &&
            filterAutoLoadPages < 4
        ) {
            filterAutoLoadPages += 1
            if (isNovelSearchTarget) {
                novelController.loadMoreSearch(key)
            } else {
                onLoadMoreSourceSearch(key)
            }
        }
    }
    val activeLoadingMore = when {
        isSingleSearch -> singleSearchSec?.loadingMore == true
        isContinuousScroll && isNovelTarget -> novelController.exploreLoadingMore
        isContinuousScroll && isTagCategory -> tagCat.loadingMore
        isContinuousScroll -> exploreLoadingMore
        else -> false
    }
    val activePageHasNext = when {
        isSingleSearch -> activeHasMore
        isNovelTarget -> novelController.exploreHasMore
        isTagCategory -> tagCat.hasMore
        else -> exploreHasMore
    }
    val targetNovelSourceForFeed = if (isNovelSearchTarget && activeSingleSearchKey != null) {
        novelController.repo.sources.value.firstOrNull { it.bookSourceUrl == activeSingleSearchKey }
            ?: activeNovelSource
    } else {
        activeNovelSource
    }
    val sourceIsLikelyCoverless = isNovelTarget &&
        targetNovelSourceForFeed?.let { s ->
            s.ruleExplore?.coverUrl.isNullOrBlank() && s.ruleSearch?.coverUrl.isNullOrBlank()
        } == true
    val isCoverlessNovelFeed = isNovelTarget && (
        (activeComics.isNotEmpty() && activeComics.count { it.cover.isNotBlank() } * 4 < activeComics.size) ||
            (activeComics.isEmpty() && sourceIsLikelyCoverless)
        )
    val columnsCount = if (target.viewMode == OnlineComicViewMode.Grid3 && !isCoverlessNovelFeed) 3 else 1
    val useVerticalSnapPager = !isContinuousScroll &&
        !activeLoading &&
        activeComics.isNotEmpty()
    val feedGridState = rememberLazyGridState()
    // Keep single-source search drill-down anchored cleanly at index 0 whenever sort or filters change.
    val singleSearchRefineResetKey = remember(
        isSingleSearch,
        singleSearchSortMode,
        singleSearchStatusFilter,
        singleSearchEngineFilter,
        singleSearchTagFilter,
    ) {
        if (!isSingleSearch) {
            null
        } else {
            listOf(
                singleSearchSortMode,
                singleSearchStatusFilter,
                singleSearchEngineFilter,
                singleSearchTagFilter,
            )
        }
    }
    val prevSingleSearchRefineKeyRef = remember { arrayOf<Any?>(singleSearchRefineResetKey) }
    if (prevSingleSearchRefineKeyRef[0] != singleSearchRefineResetKey) {
        prevSingleSearchRefineKeyRef[0] = singleSearchRefineResetKey
        if (singleSearchRefineResetKey != null) {
            feedGridState.requestScrollToItem(0, 0)
        }
    }
    var singleSearchRefineResetInit by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(singleSearchRefineResetKey) {
        if (!singleSearchRefineResetInit) {
            singleSearchRefineResetInit = true
            return@LaunchedEffect
        }
        if (singleSearchRefineResetKey != null) {
            feedGridState.scrollToItem(0, 0)
            androidx.compose.runtime.withFrameNanos { }
            if (feedGridState.firstVisibleItemIndex != 0 || feedGridState.firstVisibleItemScrollOffset != 0) {
                feedGridState.scrollToItem(0, 0)
            }
        }
    }
    if (!useVerticalSnapPager) {
        val onlineFlipHost = LocalHomeSearchFlipHost.current
        val feedFirstComicId = activeComics.firstOrNull()?.id.orEmpty()
        val feedCount = activeComics.size
        val feedTabId = target.tabId
        SideEffect {
            activeFeedScrollCheckRef[0] = { feedGridState.isScrollInProgress }
            onlineFlipHost?.onlineBrowseVisualSigProvider = {
                var h = feedTabId.hashCode()
                h = 31 * h + feedCount
                h = 31 * h + feedFirstComicId.hashCode()
                h = 31 * h + feedGridState.firstVisibleItemIndex
                h = 31 * h + (feedGridState.firstVisibleItemScrollOffset / 16)
                h
            }
        }
        LaunchedEffect(onlineFlipHost, feedTabId, feedCount, feedFirstComicId) {
            onlineFlipHost?.onlineBrowseVisualSigTickState?.let { it.intValue += 1 }
        }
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
            isTagCategory -> tagCat.page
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

    // Seamless infinite scroll for single-source search drill-down (Comic & Light Novel) in Continuous Scroll mode:
    // auto-prefetch the next page as the user approaches the bottom without any manual button!
    LaunchedEffect(
        feedGridState,
        isContinuousScroll,
        isSingleSearch,
        isNovelSearchTarget,
        activeHasMore,
        activeLoadingMore,
        singleSearchSec?.sourceKey,
        activeComics.size,
    ) {
        if (!isContinuousScroll || !isSingleSearch || singleSearchSec == null || !activeHasMore || activeLoadingMore) return@LaunchedEffect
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
            isSingleSearch ||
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
                    isTagCategory -> onLoadMoreTagCategoryPage(tagCat)
                    else -> onLoadMoreExplorePage()
                }
            }
        }
    }

    // Scheme 5B: Breadcrumb lives in the top-left capsule (`‹ Komiic | 8本`), so ALL 3 feeds
    // (Explore, Tag Category, Single-Source Drill-Down) share pixel-identical Shelf alignment
    // and shift cleanly beneath the floating search bar whenever `searchExpanded` is active.
    val effectiveTopPadding = if (columnsCount == 3) {
        metrics.continuousGridTopDp + metrics.searchShiftDp
    } else {
        metrics.listTopDividerDp + metrics.searchShiftDp
    }
    val horizontalFeedPadding = 16.dp
    val continuousTopVeilSpec = remember(metrics.topInset) { shelfTopScrollEdgeSpec(metrics.topInset) }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val allowDockAutoHide = isContinuousScroll && !isSingleSearch && !searchExpanded && !useVerticalSnapPager
    LaunchedEffect(allowDockAutoHide, target.tabId) {
        if (!allowDockAutoHide && sharedTopChromeHost != null) {
            if (sharedTopChromeHost.mainDockScrollHidden) {
                sharedTopChromeHost.mainDockScrollHidden = false
            }
            if (sharedTopChromeHost.mainDockScrollHintState.floatValue != 0f || sharedTopChromeHost.mainDockScrollTracking) {
                sharedTopChromeHost.mainDockScrollHintState.floatValue = 0f
                sharedTopChromeHost.mainDockScrollTracking = false
            }
        }
    }
    LaunchedEffect(useVerticalSnapPager, sharedTopChromeHost) {
        if (!useVerticalSnapPager && sharedTopChromeHost?.tab0MiniDockShowNextOrb == true) {
            sharedTopChromeHost.tab0MiniDockShowNextOrb = false
        }
    }
    LaunchedEffect(feedGridState, allowDockAutoHide) {
        if (!allowDockAutoHide || sharedTopChromeHost == null) return@LaunchedEffect
        snapshotFlow { !feedGridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTop ->
                if (atTop) {
                    if (sharedTopChromeHost.mainDockScrollHidden) {
                        sharedTopChromeHost.mainDockScrollHidden = false
                    }
                    if (sharedTopChromeHost.mainDockScrollHintState.floatValue != 0f || sharedTopChromeHost.mainDockScrollTracking) {
                        sharedTopChromeHost.mainDockScrollHintState.floatValue = 0f
                        sharedTopChromeHost.mainDockScrollTracking = false
                    }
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
        isHiddenProvider = { sharedTopChromeHost?.mainDockScrollHidden == true },
        onScrollHintChanged = { p, trk ->
            sharedTopChromeHost?.let {
                it.mainDockScrollHintState.floatValue = p
                it.mainDockScrollTracking = trk
            }
        },
    )
    val feedOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
    SideEffect {
        val slidingNow = isSlideTransitioningProvider()
        if (isFeedSlideTransitioningState.value != slidingNow) {
            isFeedSlideTransitioningState.value = slidingNow
        }
    }
    // Reuse the single feed-level on-demand shimmer clock for all 27 skeleton blocks
    // and all loading covers (ZERO rememberInfiniteTransition allocations per page!).
    val skeletonShimmerActive = activeLoading && activeComics.isEmpty()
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
        restingSlotAlpha: Float = 1f,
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
        val isSingleSearchLanding = searchExpanded && isSingleSearch
        val landingBottomFadeActive = !searchExpanded || isSingleSearchLanding
        val landingMainDockVisible = !searchExpanded &&
            sharedTopChromeHost?.mainDockScrollHidden != true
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
                landingBottomFadeActive = landingBottomFadeActive,
                landingBottomFadeMiniDockOnly = isSingleSearchLanding,
                landingMainDockVisible = landingMainDockVisible,
                restingSlotAlpha = restingSlotAlpha,
            ),
        )
    }
    val feedBodyPhaseKey = when {
        activeLoading && activeComics.isEmpty() -> "loading"
        activeComics.isEmpty() -> "empty"
        else -> {
            val headSig = activeComics.take(3).joinToString("|") { "${it.sourceKey}:${it.id}" }
            "loaded:${if (useVerticalSnapPager) "snap" else "cont"}:$headSig"
        }
    }
    val feedBodySnapshot = remember(feedBodyPhaseKey, activeComics, activeNovelSummaries, useVerticalSnapPager, activeLoading) {
        OnlineFeedBodyPhaseSnapshot(
            phaseKey = feedBodyPhaseKey,
            comics = activeComics,
            novelSummaries = activeNovelSummaries,
            useSnapPager = useVerticalSnapPager,
            loading = activeLoading,
        )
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
            AnimatedContent(
                targetState = feedBodySnapshot,
                contentKey = { it.phaseKey },
                transitionSpec = {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.988f, animationSpec = tween(220, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "onlineFeedBodyPhaseTransition",
                modifier = Modifier.fillMaxSize(),
            ) { bodySnap ->
                val isLivePhase = bodySnap.phaseKey == feedBodyPhaseKey
                val renderComics = if (isLivePhase) activeComics else bodySnap.comics
                val renderNovelSummaries = if (isLivePhase) activeNovelSummaries else bodySnap.novelSummaries
                val renderSnapPager = if (isLivePhase) useVerticalSnapPager else bodySnap.useSnapPager
                val renderLoading = if (isLivePhase) activeLoading else bodySnap.loading
                val activeGridState = if (isLivePhase) feedGridState else rememberLazyGridState()
                if (renderSnapPager) {
                    OnlineBrowseVerticalSnapPager(
                        pagerKey = "${target.tabId}_${columnsCount}_${isCoverlessNovelFeed}_${singleSearchRefineResetKey?.hashCode() ?: 0}",
                        activeComics = renderComics,
                        activeNovelSummaries = renderNovelSummaries,
                        novelController = novelController,
                        savedWebComicsByKey = savedWebComicsByKey,
                        savedWebNovelsByKey = savedWebNovelsByKey,
                        columnsCount = columnsCount,
                        isNovelTarget = isNovelTarget,
                        isCoverlessNovelFeed = isCoverlessNovelFeed,
                        activePageHasNext = activePageHasNext,
                        metrics = metrics,
                        repo = repo,
                        novelRepo = novelRepoForFeed,
                        palette = palette,
                        heroSlotAlphaProvider = heroSlotAlphaProvider,
                        liveComicCoverRects = liveComicCoverRects,
                        activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                        onOpenItem = ::openFeedItem,
                    )
                } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columnsCount),
                    state = activeGridState,
                    flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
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
                            enableTop = activeGridState.canScrollBackward,
                            enableBottom = false,
                            enabled = true,
                        )
                        .then(feedOverscrollMod),
                ) {
                    if (isSingleSearch && !renderLoading && renderComics.isEmpty()) {
                    val filteredEmpty = rawSingleSearchComics.isNotEmpty()
                    val singleSearchErr = singleSearchSec?.error?.takeIf { it.isNotBlank() }
                    item(key = "search_empty_msg", span = { GridItemSpan(maxLineSpan) }) {
                        AppleEmptyStateView(
                            icon = if (filteredEmpty) SquartorIcons.Tune else SquartorIcons.Search,
                            headline = when {
                                filteredEmpty -> "当前筛选条件下暂无匹配结果"
                                singleSearchErr != null -> "搜索暂时遇到问题"
                                isNovelSearchTarget -> "未找到相关轻小说"
                                else -> "未找到相关漫画"
                            },
                            subtitle = when {
                                filteredEmpty -> "当前关键词已有返回结果，放宽或清除筛选条件即可查看。"
                                singleSearchErr != null -> singleSearchErr
                                else -> "试试简化书名、去掉标点，或切换其他书源重新搜索。"
                            },
                            palette = palette,
                            accentOverride = accent,
                            iconTintOverride = accentOnGlass,
                            primaryAction = if (filteredEmpty) {
                                AppleEmptyStateAction(
                                    label = "清除筛选",
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onResetSingleSearchRefine()
                                    },
                                )
                            } else {
                                null
                            },
                            modifier = Modifier.padding(vertical = 64.dp),
                        )
                    }
                }

                if (renderLoading && renderComics.isEmpty()) {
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
                } else if (renderComics.isEmpty() && !isSingleSearch) {
                    item(key = "explore_empty_state", span = { GridItemSpan(maxLineSpan) }) {
                        val rawErr = when {
                            isNovelSearchTarget -> novelController.searchError.orEmpty()
                            isNovelTarget -> novelController.exploreError?.takeIf { it.isNotBlank() }
                                ?: novelController.kindsError.orEmpty()
                            isTagCategory -> tagCat.error.orEmpty()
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
                        val emptyIcon = when {
                            isLoginRequired || isNovelLoginOrVerify -> SquartorIcons.Login
                            isNovelSearchTarget -> SquartorIcons.Search
                            else -> SquartorIcons.AutoStories
                        }
                        val emptyHeadline = when {
                            isLoginRequired -> "需要先登录账号"
                            isNovelLoginOrVerify -> "需要登录或验证"
                            rawErr.isNotBlank() -> "加载暂时遇到问题"
                            isNovelSearchTarget -> "未找到相关轻小说"
                            isNovelTarget && novelController.activeKinds.isEmpty() -> "暂无可用发现分类"
                            isTagCategory -> "该标签分类下暂无漫画"
                            else -> friendlyMessage
                        }
                        val emptySubtitle = when {
                            isLoginRequired || isNovelLoginOrVerify || rawErr.isNotBlank() -> friendlyMessage
                            isNovelSearchTarget -> "试试简化书名、去掉标点，或切换其他书源重新搜索。"
                            isNovelTarget && novelController.activeKinds.isEmpty() -> friendlyMessage
                            isTagCategory -> "稍后重试，或切换其他标签与排序继续探索。"
                            else -> "稍后点击下方重试，或切换其他书源与分类浏览。"
                        }
                        val retryAction = if (!isNovelSearchTarget) {
                            AppleEmptyStateAction(
                                label = "重试",
                                icon = SquartorIcons.Refresh,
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
                                    } else if (isTagCategory) {
                                        onRetryTagCategory(tagCat)
                                    } else {
                                        onRetryExplore()
                                    }
                                },
                            )
                        } else {
                            null
                        }
                        val loginAction = when {
                            isNovelLoginOrVerify -> AppleEmptyStateAction(
                                label = "登录 / 同步 Cookie",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenNovelLogin(activeNovelSource)
                                },
                            )
                            isLoginRequired -> AppleEmptyStateAction(
                                label = "前往登录",
                                onClick = onOpenSourcesSettings,
                            )
                            else -> null
                        }
                        AppleEmptyStateView(
                            icon = emptyIcon,
                            headline = emptyHeadline,
                            subtitle = emptySubtitle,
                            palette = palette,
                            accentOverride = accent,
                            iconTintOverride = accentOnGlass,
                            primaryAction = loginAction ?: retryAction,
                            secondaryAction = if (loginAction != null) retryAction else null,
                            modifier = Modifier.padding(vertical = 72.dp),
                        )
                    }
                } else {
                    val insertDockAlignSpacer = columnsCount == 3 &&
                        renderComics.size > 9 &&
                        metrics.row4DockAlignSpacerDp > 0.5.dp
                    val firstBlockCount = if (insertDockAlignSpacer) 9 else renderComics.size
                    val feedItemContentType = when {
                        isCoverlessNovelFeed -> "online_novel_text"
                        columnsCount == 3 -> "online_grid3"
                        else -> "online_list"
                    }
                    items(
                        count = firstBlockCount,
                        key = { idx ->
                            val c = renderComics[idx]
                            "${if (isNovelTarget) "n" else if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id.ifBlank { "noid" }}_$idx"
                        },
                        contentType = { feedItemContentType },
                    ) { idx ->
                        val comic = renderComics[idx]
                        val comicKey = "${comic.sourceKey}::${comic.id}"
                        val novelSum = if (isNovelTarget) {
                            renderNovelSummaries.getOrNull(idx)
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
                                    showDivider = idx < renderComics.lastIndex,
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
                                            hasCoverlessBottomDivider = idx < renderComics.lastIndex,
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
                                    showDivider = idx < renderComics.lastIndex,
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
                        item(
                            key = "row4_dock_align_spacer",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "online_spacer",
                        ) {
                            Spacer(modifier = Modifier.height(metrics.row4DockAlignSpacerDp))
                        }
                        items(
                            count = renderComics.size - 9,
                            key = { relIdx ->
                                val absIdx = relIdx + 9
                                val c = renderComics[absIdx]
                                "${if (isNovelTarget) "n" else if (isSingleSearch) "s" else "e"}_${c.sourceKey}_${c.id.ifBlank { "noid" }}_$absIdx"
                            },
                            contentType = { "online_grid3" },
                        ) { relIdx ->
                            val absIdx = relIdx + 9
                            val comic = renderComics[absIdx]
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

                    if (isLivePhase && activeLoadingMore) {
                        item(key = "load_more_footer", span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 10.dp),
                            ) {
                                LiquidGlassActivityIndicator(
                                    color = accent,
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
}

private data class OnlineFeedBodyPhaseSnapshot(
    val phaseKey: String,
    val comics: List<VeneraComicSummary>,
    val novelSummaries: List<OnlineNovelSummary>,
    val useSnapPager: Boolean,
    val loading: Boolean,
)
