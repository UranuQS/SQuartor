package com.squartor.reader.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal fun computeOnlineBrowseFeedGridMetrics(
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    exploreTopEdgeClearance: Dp,
    dockBottom: Dp,
    dockPillTopFromBottom: Dp,
    topInset: Dp,
    searchShiftDp: Dp,
    viewMode: OnlineComicViewMode,
    palette: AppPalette,
): OnlineBrowseFeedGridMetrics {
    // 1:1 PIXEL-IDENTICAL copy of Shelf Paged 3-column grid (`ShelfBookGridPager.kt`) —
    // Row 1, Row 2, Row 3 Y-coordinates, cover heights & 10dp rowGap match Shelf PIXEL-FOR-PIXEL!
    val colGapDp = 10.5.dp
    val rowGapDp = 10.dp
    val stackHeadroomDp = 5.dp
    val captionHeightDp = 31.5.dp
    val topStartDp = exploreTopEdgeClearance
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topStartDp - 6.dp).coerceAtLeast(380.dp)
    val gridWidthDp = (containerWidthDp - 32.dp).coerceAtLeast(240.dp)
    val naturalCellWDp = ((gridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
    val maxRowSlotHDp = ((availStageHeightDp - rowGapDp * 2f) / 3f).coerceAtLeast(120.dp)
    val coverHeightDp = minOf(
        naturalCellWDp * 1.40f,
        (maxRowSlotHDp - stackHeadroomDp - captionHeightDp).coerceAtLeast(88.dp),
    )
    val rowCellHeightDp = stackHeadroomDp + coverHeightDp + captionHeightDp
    val pageContentHeightDp = (rowCellHeightDp * 3f + rowGapDp * 2f).coerceAtMost(availStageHeightDp)
    val extraStageSlackDp = (availStageHeightDp - pageContentHeightDp).coerceAtLeast(0.dp)
    val gridBasePageTopDp = topStartDp + extraStageSlackDp * 0.30f
    val pagePitchDp = (dockTopDp - gridBasePageTopDp + 4.dp).coerceAtLeast(pageContentHeightDp + 14.dp)
    // Continuous-scroll 4th-row alignment (1:1 unified with ShelfGridContinuousScroll):
    // Row 4's cover top aligns flush (+0dp) with Mini-Dock top.
    val continuousGridTargetTopDp = dockTopDp
    val continuousGridSpanDp = (continuousGridTargetTopDp - topStartDp - stackHeadroomDp).coerceAtLeast(rowCellHeightDp * 3f)
    val continuousGridRowGapDp = ((continuousGridSpanDp - rowCellHeightDp * 3f) / 3f).coerceIn(6.dp, 24.dp)
    val continuousGridTopDp = (continuousGridTargetTopDp - stackHeadroomDp - (rowCellHeightDp + continuousGridRowGapDp) * 3f)
        .coerceAtLeast(topStartDp)
    val row4DockAlignSpacerDp = 0.dp
    val listTopPadding = (if (viewMode == OnlineComicViewMode.Grid3) gridBasePageTopDp else topStartDp) + searchShiftDp

    // Exact 3-row-flush Shelf List sizing (`ShelfBookGridPager.kt:536-548`)!
    val listTopDividerDp = exploreTopEdgeClearance + 2.dp
    val listAvailStageHeightDp = (dockTopDp - listTopDividerDp).coerceAtLeast(420.dp)
    val listRowSlotHeightDp = (listAvailStageHeightDp / 3f).coerceAtLeast(140.dp)
    val listRowVerticalPadDp = ((listRowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 26.dp)
    // Continuous-scroll List 4th-row alignment (1:1 unified with ShelfListContinuousScroll):
    // Row 4's cover top aligns flush (+0dp) with Mini-Dock top.
    val continuousListRowVerticalPadDp = ((listRowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 24.dp)
    val continuousListRowSlotHeightDp = ((listAvailStageHeightDp - continuousListRowVerticalPadDp) / 3f).coerceAtLeast(140.dp)
    val listCoverWidthDp = ((listRowSlotHeightDp - listRowVerticalPadDp * 2).coerceAtLeast(112.dp).value * 0.67f).dp
    val listDividerStartIndentDp = listCoverWidthDp + 20.dp
    val listRowDividerColor = if (palette.isLight) {
        Color(0xFF3C3C43).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }
    return OnlineBrowseFeedGridMetrics(
        colGapDp = colGapDp,
        rowGapDp = rowGapDp,
        continuousGridRowGapDp = continuousGridRowGapDp,
        continuousGridTopDp = continuousGridTopDp,
        stackHeadroomDp = stackHeadroomDp,
        captionHeightDp = captionHeightDp,
        coverHeightDp = coverHeightDp,
        rowCellHeightDp = rowCellHeightDp,
        gridPageContentHeightDp = pageContentHeightDp,
        gridPagePitchDp = pagePitchDp,
        row4DockAlignSpacerDp = row4DockAlignSpacerDp,
        listTopPadding = listTopPadding,
        gridBasePageTopDp = gridBasePageTopDp,
        listTopDividerDp = listTopDividerDp,
        listAvailStageHeightDp = listAvailStageHeightDp,
        searchShiftDp = searchShiftDp,
        listRowSlotHeightDp = listRowSlotHeightDp,
        listRowVerticalPadDp = listRowVerticalPadDp,
        continuousListRowSlotHeightDp = continuousListRowSlotHeightDp,
        continuousListRowVerticalPadDp = continuousListRowVerticalPadDp,
        listDividerStartIndentDp = listDividerStartIndentDp,
        listRowDividerColor = listRowDividerColor,
        topInset = topInset,
        dockBottom = dockBottom,
        dockPillTopFromBottom = dockPillTopFromBottom,
    )
}

@Composable
internal fun OnlineBrowseFeedStageLayer(
    onlineWallCoordsRef: Array<LayoutCoordinates?>,
    useOnlineTopPreBlur: Boolean,
    isFlippingNowState: State<Boolean>,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    palette: AppPalette,
    onlinePreBlurDp: Float,
    onlinePreBlurScale: Float,
    onlineTopPreBlur: SharedPreBlurredVitroBackdrop,
    localWallBackdrop: GlassSceneBackdrop,
    needLocalWallBackdrop: Boolean,
    canvasBg: Color,
    browseMode: OnlineBrowseMode,
    enabledSources: List<VeneraSourceRecord>,
    enabledNovelSources: List<LegadoBookSource>,
    searchableNovelSources: List<LegadoBookSource>,
    metrics: OnlineBrowseFeedGridMetrics,
    accent: Color,
    accentOnGlass: Color,
    ctaInk: Color,
    flipHost: HomeSearchFlipHost?,
    searchExpanded: Boolean,
    novelController: OnlineLightNovelBrowseController,
    isShowingSearch: Boolean,
    expandedSearchSourceKey: String?,
    onExpandedSearchSourceKeyChanged: (String?) -> Unit,
    activeTagCategory: ActiveTagCategoryState?,
    activeExploreSource: VeneraSourceRecord?,
    activeNovelSource: LegadoBookSource?,
    explorePage: Int,
    exploreContinuousAnchorPage: Int,
    tagContinuousAnchorPage: Int,
    viewMode: OnlineComicViewMode,
    feedBrowseFlow: OnlineFeedBrowseFlow,
    isContinuousScrollFlow: Boolean,
    searchQuery: String,
    searchHistory: List<String>,
    onClearSearchHistory: () -> Unit,
    directMatches: List<VeneraComicSummary>,
    directMatchLoading: Boolean,
    savedWebComicsByKey: Map<String, BookEntry>,
    savedWebNovelsByKey: Map<String, BookEntry>,
    dynamicChromeBottomDp: Dp,
    repo: VeneraSourceRepository,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    context: Context,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
    recordHistory: (String) -> Unit,
    runSearch: (String) -> Unit,
    launchOnlineComicDetail: (ActiveOnlineComicLaunch) -> Unit,
    searchSections: List<OnlineSearchSourceSection>,
    exploreComics: List<VeneraComicSummary>,
    exploreLoading: Boolean,
    exploreLoadingMore: Boolean,
    exploreError: String?,
    exploreHasMore: Boolean,
    exploreSnapshotsByTabId: Map<String, List<VeneraComicSummary>>,
    tagSnapshotsByTabId: Map<String, List<VeneraComicSummary>>,
    isFeedSlideTransitioningState: MutableState<Boolean>,
    onRetryExplore: () -> Unit,
    onRetryTagCategory: (ActiveTagCategoryState) -> Unit,
    onLoadNextExplorePage: () -> Unit,
    onLoadMoreExplorePage: () -> Unit,
    onLoadNextTagCategoryPage: (ActiveTagCategoryState) -> Unit,
    onLoadMoreTagCategoryPage: (ActiveTagCategoryState?) -> Unit,
    onLoadMoreSourceSearch: (String) -> Unit,
    onOpenNovelLogin: (LegadoBookSource) -> Unit,
    tagPageBoundaries: List<ContinuousPageBoundary>,
    explorePageBoundaries: List<ContinuousPageBoundary>,
    continuousScrollCommand: ContinuousScrollCommand?,
    isContinuousScrollResetting: Boolean,
    onContinuousScrollCommandHandled: (Int) -> Unit,
    onContinuousVisiblePageChanged: (modeTag: String, visibleP: Int) -> Unit,
) {
    val stageDensity = androidx.compose.ui.platform.LocalDensity.current
    val darkTopCoolBlackHeightPx = with(stageDensity) { (metrics.topInset + 148.dp).toPx() }
    val darkTopCoolBlackBrush = remember(palette.isLight, darkTopCoolBlackHeightPx) {
        if (palette.isLight || darkTopCoolBlackHeightPx <= 1f) {
            null
        } else {
            val coolBlack = Color(0xFF0C0C11)
            Brush.verticalGradient(
                0.00f to coolBlack,
                0.42f to coolBlack.copy(alpha = 0.94f),
                0.72f to coolBlack.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = darkTopCoolBlackHeightPx,
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> onlineWallCoordsRef[0] = coords }
            .drawWithContent {
                this@drawWithContent.drawContent()
                if (useOnlineTopPreBlur && !isFlippingNowState.value) {
                    val searchFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                    val topRegionFraction = 0.36f
                    val topSig = (((if (palette.isLight) 1L else 0L) * 31L +
                        palette.primary.toArgb().toLong()) * 31L) +
                        (onlinePreBlurDp * 100f).roundToInt().toLong()
                    onlineTopPreBlur.bakeTopRegion(
                        drawScope = this,
                        sourceBackdrop = localWallBackdrop,
                        fullResBlurPx = onlinePreBlurDp.dp.toPx(),
                        downsampleScale = onlinePreBlurScale,
                        heightFraction = topRegionFraction,
                        sourceCoords = onlineWallCoordsRef[0],
                        minBakeIntervalMs = if (searchFrac in 0.005f..0.995f) 0L else 28L,
                        contentSignature = topSig,
                    )
                }
            }
            .then(if (needLocalWallBackdrop) Modifier.glassSceneBackdrop(localWallBackdrop) else Modifier)
            .drawBehind {
                if (needLocalWallBackdrop) {
                    drawRect(canvasBg)
                    if (darkTopCoolBlackBrush != null) {
                        // Mirror MainSharedTopWaterfallAmbientProducer's dark top cool-black (#0C0C11)
                        // behind top Liquid Glass capsules & search bar so local backdrop fill never
                        // occludes the cool-black header into pure #000000.
                        drawRect(
                            brush = darkTopCoolBlackBrush,
                            size = Size(size.width, darkTopCoolBlackHeightPx),
                        )
                    }
                }
            },
    ) {
        // Root MainSharedTopWaterfallAmbientProducer owns the unified top skylight and bottom dock glow.
        val isNovelBrowseMode = browseMode == OnlineBrowseMode.LightNovel
        if (!isNovelBrowseMode && enabledSources.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = metrics.listTopPadding + 16.dp,
                        start = 20.dp,
                        end = 20.dp,
                        bottom = metrics.dockBottom + 96.dp,
                    ),
            ) {
                LiquidGlassEmptyStateCard(
                    icon = Icons.Rounded.Extension,
                    iconTint = accent,
                    title = "还没有启用漫画书源",
                    body = "前往「扩展与书源」粘贴书源仓库链接或导入本地 .js 脚本即可浏览与搜索。",
                    ctaLabel = "打开扩展与书源",
                    onCtaClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                    palette = palette,
                    accent = accent,
                    ctaInk = ctaInk,
                    bottomClearance = 0.dp,
                )
            }
        } else if (isNovelBrowseMode && enabledNovelSources.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = metrics.listTopPadding + 16.dp,
                        start = 20.dp,
                        end = 20.dp,
                        bottom = metrics.dockBottom + 96.dp,
                    ),
            ) {
                LiquidGlassEmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    iconTint = accent,
                    title = "还没有启用轻小说书源",
                    body = "前往「扩展与书源」订阅 Legado JSON 书源链接或导入本地 .json 书源文件，即可浏览、搜索与在线阅读轻小说。",
                    ctaLabel = "打开扩展与书源",
                    onCtaClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                    palette = palette,
                    accent = accent,
                    ctaInk = ctaInk,
                    bottomClearance = 0.dp,
                )
            }
        } else {
            // Shelf-identical unified feed pipeline shared 1:1 between Comic AND Light Novel:
            // - Tab / Page switch -> pure opaque horizontal slide (ZERO translucent flash!)
            // - ViewMode switch (Grid <-> List) or Explore <-> Search -> crisp pure fadeIn+scaleIn(0.98f) (ZERO sideways jump!)
            val novelShowingSearch = isNovelBrowseMode && searchExpanded && novelController.submittedSearch.isNotBlank()
            val activeSingleSearchKey = when {
                isNovelBrowseMode && novelShowingSearch && expandedSearchSourceKey != null -> expandedSearchSourceKey
                !isNovelBrowseMode && isShowingSearch && expandedSearchSourceKey != null -> expandedSearchSourceKey
                else -> null
            }
            val tagCat = if (!isNovelBrowseMode && !searchExpanded) activeTagCategory else null
            val modeTag = when {
                isNovelBrowseMode && searchExpanded && !novelShowingSearch -> "search_typing"
                isNovelBrowseMode && novelShowingSearch && activeSingleSearchKey != null -> "novel_search_single_$activeSingleSearchKey"
                isNovelBrowseMode && novelShowingSearch -> "search_grouped"
                isNovelBrowseMode -> "novel_explore_${activeNovelSource?.bookSourceUrl.orEmpty()}_${novelController.selectedKindIdx}"
                searchExpanded && !isShowingSearch -> "search_typing"
                !isShowingSearch && tagCat != null -> "tag_cat_${tagCat.sourceKey}_${tagCat.category}"
                !isShowingSearch -> "explore"
                activeSingleSearchKey != null -> "search_single_$activeSingleSearchKey"
                else -> "search_grouped"
            }
            val activeSingleSearchPage = activeSingleSearchKey?.let { key ->
                val sec = if (isNovelBrowseMode) {
                    novelController.searchSections.firstOrNull { it.sourceKey == key }
                } else {
                    searchSections.firstOrNull { it.sourceKey == key }
                }
                sec?.currentPage
            } ?: 1
            val transitionKey = remember(
                isNovelBrowseMode,
                modeTag,
                activeSingleSearchKey,
                activeSingleSearchPage,
                activeExploreSource?.key,
                explorePage,
                exploreContinuousAnchorPage,
                tagCat?.page,
                tagCat?.selectedOptions,
                tagContinuousAnchorPage,
                activeNovelSource?.bookSourceUrl,
                novelController.selectedKindIdx,
                novelController.webFilterState,
                novelController.explorePage,
                novelController.continuousAnchorPage,
                viewMode,
                feedBrowseFlow,
            ) {
                val activeFilterSignature = when {
                    isNovelBrowseMode && !searchExpanded -> novelController.webFilterState.toString()
                    tagCat != null -> tagCat.selectedOptions.joinToString("|")
                    else -> ""
                }
                val activePageNum = when {
                    activeSingleSearchKey != null && !isContinuousScrollFlow -> activeSingleSearchPage
                    searchExpanded -> 0
                    isContinuousScrollFlow && isNovelBrowseMode -> novelController.continuousAnchorPage
                    isContinuousScrollFlow && tagCat != null -> tagContinuousAnchorPage
                    isContinuousScrollFlow -> exploreContinuousAnchorPage
                    isNovelBrowseMode -> novelController.explorePage
                    tagCat != null -> tagCat.page
                    else -> explorePage
                }
                val activeTabId = when {
                    activeSingleSearchKey != null && !isContinuousScrollFlow -> "${modeTag}_p$activeSingleSearchPage"
                    searchExpanded -> modeTag
                    isNovelBrowseMode -> if (isContinuousScrollFlow) {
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
                    tagCat != null -> if (isContinuousScrollFlow) {
                        "tag_${tagCat.sourceKey}_${tagCat.category}_cont_p$tagContinuousAnchorPage"
                    } else {
                        "tag_${tagCat.sourceKey}_${tagCat.category}_p${tagCat.page}"
                    }
                    else -> if (isContinuousScrollFlow) {
                        "${activeExploreSource?.key ?: "none"}_cont_p$exploreContinuousAnchorPage"
                    } else {
                        "${activeExploreSource?.key ?: "none"}_p$explorePage"
                    }
                }
                ComicFeedTransitionKey(
                    modeTag = modeTag,
                    tabIndex = activePageNum,
                    tabId = activeTabId,
                    viewMode = viewMode,
                    browseFlow = feedBrowseFlow,
                    filterSignature = activeFilterSignature,
                )
            }
            val sharedShimmerClock = rememberOnlineComicShimmerClock()
            CompositionLocalProvider(LocalOnlineComicShimmerClock provides sharedShimmerClock) {
                AnimatedContent(
                    targetState = transitionKey,
                    transitionSpec = {
                        val isSameSourcePageTurn = (targetState.modeTag == "explore" ||
                            targetState.modeTag.startsWith("tag_cat_") ||
                            targetState.modeTag.startsWith("novel_explore_") ||
                            targetState.modeTag.startsWith("search_single_") ||
                            targetState.modeTag.startsWith("novel_search_single_")) &&
                            targetState.modeTag == initialState.modeTag &&
                            targetState.filterSignature == initialState.filterSignature &&
                            targetState.viewMode == initialState.viewMode &&
                            targetState.tabId.substringBefore("_p") == initialState.tabId.substringBefore("_p") &&
                            targetState.tabIndex != initialState.tabIndex
                        if (isSameSourcePageTurn) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.82f,
                                stiffness = 460f,
                                visibilityThreshold = IntOffset(1, 1),
                            )
                            val forward = targetState.tabIndex > initialState.tabIndex
                            if (forward) {
                                slideInHorizontally(slideSpec) { w -> w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> -w }
                            } else {
                                slideInHorizontally(slideSpec) { w -> -w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> w }
                            }
                        } else {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(200, easing = FastOutSlowInEasing))) togetherWith
                                fadeOut(tween(130, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "comicSegmentFeedTransition",
                    modifier = Modifier.fillMaxSize(),
                ) { target ->
                    if (target.modeTag == "search_typing") {
                        OnlineSearchTypingHistoryView(
                            browseMode = browseMode,
                            searchQuery = searchQuery,
                            searchHistory = searchHistory,
                            directMatches = directMatches,
                            directMatchLoading = directMatchLoading,
                            savedWebComicsByKey = savedWebComicsByKey,
                            listRowSlotHeightDp = metrics.listRowSlotHeightDp,
                            listRowVerticalPadDp = metrics.listRowVerticalPadDp,
                            listDividerStartIndentDp = metrics.listDividerStartIndentDp,
                            listRowDividerColor = metrics.listRowDividerColor,
                            dynamicChromeBottomDp = dynamicChromeBottomDp,
                            dockBottom = metrics.dockBottom,
                            repo = repo,
                            palette = palette,
                            accent = accent,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onClearHistory = {
                                onClearSearchHistory()
                                saveOnlineSearchHistory(context, emptyList())
                            },
                            onSelectHistoryKeyword = { kw ->
                                if (isNovelBrowseMode) {
                                    flipHost?.searchQueryState?.value = kw
                                    onExpandedSearchSourceKeyChanged(null)
                                    recordHistory(kw)
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    novelController.runSearch(kw, searchableNovelSources)
                                } else {
                                    runSearch(kw)
                                }
                            },
                            onSelectDirectComic = { comic, originRect, coverBmp ->
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                launchOnlineComicDetail(
                                    ActiveOnlineComicLaunch(
                                        summary = comic,
                                        originRect = originRect,
                                        initialCoverBitmap = coverBmp,
                                        sourceSlotKind = HeroLandingSlotKind.ShelfList,
                                    ),
                                )
                            },
                        )
                    } else if (target.modeTag == "search_grouped") {
                        OnlineGroupedSearchResultsView(
                            isNovelBrowseMode = isNovelBrowseMode,
                            activeSearchSections = if (isNovelBrowseMode) novelController.searchSections else searchSections,
                            novelController = novelController,
                            searchExpanded = searchExpanded,
                            topInset = metrics.topInset,
                            dynamicChromeBottomDp = dynamicChromeBottomDp,
                            dockBottom = metrics.dockBottom,
                            dockPillTopFromBottom = metrics.dockPillTopFromBottom,
                            canvasBg = canvasBg,
                            listRowDividerColor = metrics.listRowDividerColor,
                            repo = repo,
                            palette = palette,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onExpandSource = { sourceKey ->
                                flipHost?.resetSingleSearchRefine()
                                onExpandedSearchSourceKeyChanged(sourceKey)
                            },
                            onLaunchComicDetail = launchOnlineComicDetail,
                        )
                    } else {
                        OnlineBrowseFeedGridView(
                            target = target,
                            activeSingleSearchKey = activeSingleSearchKey,
                            tagCat = tagCat,
                            activeExploreSource = activeExploreSource,
                            activeNovelSource = activeNovelSource,
                            explorePage = explorePage,
                            exploreContinuousAnchorPage = exploreContinuousAnchorPage,
                            tagContinuousAnchorPage = tagContinuousAnchorPage,
                            exploreComics = exploreComics,
                            exploreLoading = exploreLoading,
                            exploreLoadingMore = exploreLoadingMore,
                            exploreError = exploreError,
                            exploreHasMore = exploreHasMore,
                            exploreSnapshotsByTabId = exploreSnapshotsByTabId,
                            tagSnapshotsByTabId = tagSnapshotsByTabId,
                            searchSections = searchSections,
                            novelController = novelController,
                            searchExpanded = searchExpanded,
                            singleSearchSortMode = flipHost?.singleSearchSortModeState?.value ?: SingleSearchSortMode.Default,
                            singleSearchStatusFilter = flipHost?.singleSearchStatusFilterState?.value,
                            singleSearchEngineFilter = flipHost?.singleSearchEngineFilterState?.value,
                            singleSearchTagFilter = flipHost?.singleSearchTagFilterState?.value,
                            onResetSingleSearchRefine = { flipHost?.resetSingleSearchRefine() },
                            savedWebComicsByKey = savedWebComicsByKey,
                            savedWebNovelsByKey = savedWebNovelsByKey,
                            metrics = metrics,
                            canvasBg = canvasBg,
                            accent = accent,
                            accentOnGlass = accentOnGlass,
                            sharedShimmerClock = sharedShimmerClock,
                            isSlideTransitioningProvider = { transition.currentState != transition.targetState },
                            isFeedSlideTransitioningState = isFeedSlideTransitioningState,
                            repo = repo,
                            palette = palette,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onLaunchComicDetail = launchOnlineComicDetail,
                            onRetryExplore = onRetryExplore,
                            onRetryTagCategory = onRetryTagCategory,
                            onLoadNextExplorePage = onLoadNextExplorePage,
                            onLoadMoreExplorePage = onLoadMoreExplorePage,
                            onLoadNextTagCategoryPage = onLoadNextTagCategoryPage,
                            onLoadMoreTagCategoryPage = onLoadMoreTagCategoryPage,
                            onLoadMoreSourceSearch = onLoadMoreSourceSearch,
                            onOpenNovelLogin = onOpenNovelLogin,
                            onOpenSourcesSettings = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                            activeContinuousBoundaries = when {
                                target.modeTag.startsWith("novel_") -> novelController.explorePageBoundaries
                                target.modeTag.startsWith("tag_cat_") -> tagPageBoundaries
                                else -> explorePageBoundaries
                            },
                            continuousScrollCommand = continuousScrollCommand,
                            isContinuousScrollResetting = isContinuousScrollResetting,
                            onContinuousScrollCommandHandled = onContinuousScrollCommandHandled,
                            onContinuousVisiblePageChanged = { visibleP ->
                                onContinuousVisiblePageChanged(target.modeTag, visibleP)
                            },
                        )
                    }
                }
            }
        }
    }
}

internal fun launchExploreNextPagePrefetch(
    scope: CoroutineScope,
    repo: VeneraSourceRepository,
    src: VeneraSourceRecord,
    currentPage: Int,
): Job = scope.launch(Dispatchers.IO) {
    val nextPage = currentPage + 1
    delay(120L)
    val res = repo.peekCachedExplore(src.key, 0, nextPage)
        ?: runCatching { repo.loadExplore(src.key, 0, page = nextPage, forceRefresh = false) }.getOrNull()
        ?: return@launch
    if (res.comics.isEmpty()) return@launch
    // Warm all 12 visible grid covers of `nextPage` into GPU-resident HARDWARE LruCache
    // so tapping「下一页」slides directly into fully painted covers at locked 144fps!
    val gate = Semaphore(3)
    coroutineScope {
        res.comics.take(12).map { item ->
            async(Dispatchers.IO) {
                if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                    gate.withPermit {
                        runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                    }
                }
            }
        }.awaitAll()
    }
    // Quietly pre-warm `page + 2` JSON metadata too so rapid double-tapping「下一页」hits cache!
    val page2 = nextPage + 1
    val maxP = res.maxPage?.takeIf { it > 0 }
    if ((maxP == null || page2 <= maxP) && repo.peekCachedExplore(src.key, 0, page2) == null) {
        delay(180L)
        runCatching { repo.loadExplore(src.key, 0, page = page2, forceRefresh = false) }
    }
}

internal fun launchTagNextPagePrefetch(
    scope: CoroutineScope,
    repo: VeneraSourceRepository,
    sourceKey: String,
    category: String,
    param: String?,
    options: List<String>,
    currentPage: Int,
): Job = scope.launch(Dispatchers.IO) {
    val nextPage = currentPage + 1
    delay(140L)
    val res = repo.peekCachedCategoryComics(sourceKey, category, param, options, nextPage)
        ?: runCatching {
            repo.loadCategoryComics(
                sourceKey = sourceKey,
                category = category,
                param = param,
                options = options,
                page = nextPage,
            )
        }.getOrNull()
        ?: return@launch
    if (res.comics.isEmpty()) return@launch
    val gate = Semaphore(3)
    coroutineScope {
        res.comics.take(12).map { item ->
            async(Dispatchers.IO) {
                if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                    gate.withPermit {
                        runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                    }
                }
            }
        }.awaitAll()
    }
}

@Composable
internal fun OnlineBrowsePendingRequestsEffects(
    context: Context,
    flipHost: HomeSearchFlipHost?,
    repo: VeneraSourceRepository,
    novelController: OnlineLightNovelBrowseController,
    browseMode: OnlineBrowseMode,
    searchExpanded: Boolean,
    isShowingSearch: Boolean,
    searchQuery: String,
    enabledSources: List<VeneraSourceRecord>,
    allSources: List<VeneraSourceRecord>,
    searchableNovelSources: List<LegadoBookSource>,
    onDismissActiveDetail: () -> Unit,
    onClearTagCategory: () -> Unit,
    onClearExpandedSearchSource: () -> Unit,
    onHidePageJumpMenu: () -> Unit,
    recordHistory: (String) -> Unit,
    onLoadTagCategory: (
        sourceKey: String,
        sourceName: String,
        displayLabel: String,
        category: String,
        param: String?,
    ) -> Unit,
    onRunSearch: (String) -> Unit,
    onLaunchComicDetail: (ActiveOnlineComicLaunch) -> Unit,
    directMatches: List<VeneraComicSummary>,
    onDirectMatchesChanged: (List<VeneraComicSummary>) -> Unit,
    onDirectMatchLoadingChanged: (Boolean) -> Unit,
) {
    // Consume Tag-Tap requests from OnlineComicDetailPage:
    // Prefer native Venera `comic.onClickTag(namespace, tag)` -> `categoryComics.load(...)` with 5B top-left pill;
    // gracefully fall back to global multi-source search if the source doesn't map this tag to a category.
    val pendingTagToken = flipHost?.pendingTagSearchTokenState?.intValue ?: 0
    androidx.compose.runtime.LaunchedEffect(pendingTagToken) {
        val tag = flipHost?.pendingTagSearchQueryState?.value?.trim().orEmpty()
        val tagSourceKey = flipHost?.pendingTagSearchSourceKeyState?.value
        val tagNamespace = flipHost?.pendingTagSearchNamespaceState?.value.orEmpty()
        val tagIsNovel = flipHost?.pendingTagSearchIsNovelState?.value == true || tagNamespace == "__light_novel__"
        if (pendingTagToken > 0 && tag.isNotEmpty()) {
            onDismissActiveDetail()
            flipHost?.pendingTagSearchQueryState?.value = null
            flipHost?.pendingTagSearchSourceKeyState?.value = null
            flipHost?.pendingTagSearchNamespaceState?.value = null
            flipHost?.pendingTagSearchIsNovelState?.value = false
            if (tagIsNovel) {
                onClearTagCategory()
                onClearExpandedSearchSource()
                flipHost?.setBrowseMode(OnlineBrowseMode.LightNovel)
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = tag
                recordHistory(tag)
                val targetNovelSearchSources = searchableNovelSources.ifEmpty {
                    novelController.repo.sources.value.filter { it.enabled && it.hasSearch }
                }
                novelController.runSearch(tag, targetNovelSearchSources)
                return@LaunchedEffect
            }
            val resolvedAction = if (!tagSourceKey.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    repo.resolveTagAction(tagSourceKey, tagNamespace, tag)
                }
            } else {
                null
            }
            if (resolvedAction != null && resolvedAction.action == "category" && !tagSourceKey.isNullOrBlank()) {
                val srcName = enabledSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: allSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: tagSourceKey
                flipHost.collapseSearch()
                onHidePageJumpMenu()
                onLoadTagCategory(tagSourceKey, srcName, tag, resolvedAction.keyword, resolvedAction.param)
            } else {
                onClearTagCategory()
                val kw = resolvedAction?.keyword?.takeIf { it.isNotBlank() } ?: tag
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = kw
                onRunSearch(kw)
            }
        }
    }

    // Consume Shelf / ReadingNow / Reader Book Info -> unified Online Detail open requests (comic + novel)
    val pendingOpenDetailToken = flipHost?.pendingOpenDetailTokenState?.intValue ?: 0
    androidx.compose.runtime.LaunchedEffect(pendingOpenDetailToken) {
        val targetSummary = flipHost?.pendingOpenDetailSummaryState?.value
        val targetNovelSummary = flipHost?.pendingOpenDetailNovelSummaryState?.value
        val originRect = flipHost?.pendingOpenDetailOriginRectState?.value ?: Rect.Zero
        val sourceBookId = flipHost?.pendingOpenDetailSourceBookIdState?.value
        val sourceSlotKind = flipHost?.pendingOpenDetailSlotKindState?.value
            ?: HeroLandingSlotKind.Other
        val sourceCover = flipHost?.pendingOpenDetailInitialCoverState?.value
        val instant = flipHost?.pendingOpenDetailInstantState?.value == true
        val landingBottomFadeActive = flipHost?.pendingOpenDetailLandingBottomFadeActiveState?.value == true
        val landingBottomFadeShelfSpec = flipHost?.pendingOpenDetailLandingBottomFadeShelfSpecState?.value == true
        val landingBottomFadeMiniDockOnly = flipHost?.pendingOpenDetailLandingBottomFadeMiniDockOnlyState?.value == true
        val restingSlotAlpha = (flipHost?.pendingOpenDetailRestingSlotAlphaState?.floatValue ?: 1f).coerceIn(0.4f, 1f)
        val statsChromeSnapshot = flipHost?.pendingOpenDetailStatsChromeSnapshotState?.value
        if (pendingOpenDetailToken > 0 && targetSummary != null) {
            flipHost.pendingOpenDetailSummaryState.value = null
            flipHost.pendingOpenDetailNovelSummaryState.value = null
            flipHost.pendingOpenDetailOriginRectState.value = null
            flipHost.pendingOpenDetailSourceBookIdState.value = null
            flipHost.pendingOpenDetailSlotKindState.value = HeroLandingSlotKind.Other
            flipHost.pendingOpenDetailInitialCoverState.value = null
            flipHost.pendingOpenDetailInstantState.value = false
            flipHost.pendingOpenDetailLandingBottomFadeActiveState.value = false
            flipHost.pendingOpenDetailLandingBottomFadeShelfSpecState.value = false
            flipHost.pendingOpenDetailLandingBottomFadeMiniDockOnlyState.value = false
            flipHost.pendingOpenDetailRestingSlotAlphaState.floatValue = 1f
            flipHost.pendingOpenDetailStatsChromeSnapshotState.value = null
            val cachedCover = sourceCover ?: if (sourceBookId != null) {
                // Library/Recent books with no local cover render typographic covers at rest;
                // never swap in an unrelated network thumbnail that would flash on landing.
                null
            } else if (targetNovelSummary != null) {
                LegadoSourceRepository.getInstance(context)
                    .getCachedCoverBitmap(targetNovelSummary.sourceUrl, targetNovelSummary.coverUrl)
            } else {
                repo.getCachedCoverBitmap(targetSummary.sourceKey, targetSummary.cover)
            }
            onLaunchComicDetail(
                ActiveOnlineComicLaunch(
                    summary = targetSummary,
                    originRect = originRect,
                    initialCoverBitmap = cachedCover,
                    skipOpenHeroAnimation = instant,
                    sourceBookId = sourceBookId,
                    sourceSlotKind = sourceSlotKind,
                    novelSummary = targetNovelSummary,
                    landingBottomFadeActive = landingBottomFadeActive,
                    landingBottomFadeUseShelfSpec = landingBottomFadeShelfSpec,
                    landingBottomFadeMiniDockOnly = landingBottomFadeMiniDockOnly,
                    landingMainDockVisible = landingBottomFadeActive && !landingBottomFadeMiniDockOnly,
                    restingSlotAlpha = restingSlotAlpha,
                    statsChromeSnapshot = if (sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
                        statsChromeSnapshot
                    } else {
                        null
                    },
                ),
            )
        }
    }

    // Live debounced direct-ID / comic-URL resolution across all enabled Venera sources (`idMatch` / `linkToId`)
    val latestDirectMatches = androidx.compose.runtime.rememberUpdatedState(directMatches)
    androidx.compose.runtime.LaunchedEffect(browseMode, searchExpanded, isShowingSearch, searchQuery, enabledSources.map { it.key }) {
        val q = searchQuery.trim()
        if (browseMode != OnlineBrowseMode.Comic || !searchExpanded || isShowingSearch || q.length < 3 || enabledSources.isEmpty()) {
            onDirectMatchesChanged(emptyList())
            onDirectMatchLoadingChanged(false)
            return@LaunchedEffect
        }
        val looksDirectCandidate = q.startsWith("http://", ignoreCase = true) ||
            q.startsWith("https://", ignoreCase = true) ||
            Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(q) ||
            enabledSources.any { src ->
                val pattern = src.idMatch?.takeIf { it.isNotBlank() } ?: return@any false
                runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(q) }.getOrDefault(false)
            }
        if (!looksDirectCandidate) {
            onDirectMatchesChanged(emptyList())
            onDirectMatchLoadingChanged(false)
            return@LaunchedEffect
        }
        delay(340)
        onDirectMatchesChanged(emptyList())
        onDirectMatchLoadingChanged(true)
        try {
            repo.resolveDirectComicCandidates(q) { resolved ->
                withContext(Dispatchers.Main) {
                    val cur = latestDirectMatches.value
                    val exists = cur.any { it.sourceKey == resolved.sourceKey && it.id == resolved.id }
                    if (!exists) {
                        onDirectMatchesChanged(cur + resolved)
                    }
                }
            }
        } finally {
            onDirectMatchLoadingChanged(false)
        }
    }
}

@Composable
internal fun OnlineBrowseDetailOverlayHostBridge(
    activeComicLaunch: ActiveOnlineComicLaunch?,
    isReaderOpen: Boolean,
    flipHost: HomeSearchFlipHost?,
    repo: VeneraSourceRepository,
    novelController: OnlineLightNovelBrowseController,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    heroAirborneKeyState: MutableState<String?>,
    onOpenBook: (BookEntry, Rect?) -> Unit,
    onDismissFinished: () -> Unit,
) {
    OnlineComicDetailFullScreenHost(
        launch = activeComicLaunch,
        isReaderOpen = isReaderOpen,
        flipHost = flipHost,
        repo = repo,
        novelRepo = novelController.repo,
        palette = palette,
        libraryBooks = libraryBooks,
        availableShelves = flipHost?.availableShelvesState?.value.orEmpty(),
        onHeroSlotStateChanged = { key, _ ->
            // Coverless full-width vertical-stretch morphs paint a 100% opaque `canvasBg` curtain
            // over `[curTop, curBottom] ⊇ [sr.top, sr.bottom]` on every frame `p ∈ [0, 1]`, so the
            // underlying row never bleeds through. Keeping it visible (`heroSlotAlpha = 1f`) inside
            // `rootBackdrop` / `rootPreBlur` guarantees Bottom Mini-Dock & Main Dock glass refract
            // the real resting row text instead of snapping to a blank white hole on takeoff/landing!
            val effectiveHideKey = if (activeComicLaunch?.isCoverlessRowLaunch == true) null else key
            if (heroAirborneKeyState.value != effectiveHideKey) {
                heroAirborneKeyState.value = effectiveHideKey
            }
            if (key == null) {
                flipHost?.detailHeroBookIdState?.value = null
            } else {
                // Re-arm the library source-cover hide state when the close flight starts, and
                // ALWAYS overwrite (including with null when launched from Explore) so a prior
                // library/recent bookId can NEVER stay stuck hidden!
                flipHost?.detailHeroBookIdState?.value = activeComicLaunch?.sourceBookId
            }
        },
        onOpenChapterInReader = { details, chIdx, detailCoverRect ->
            val handler = flipHost?.onUpsertAndOpenComic
            if (handler != null) {
                val entry = handler(details, chIdx, true)
                heroAirborneKeyState.value = null
                flipHost.detailHeroBookIdState.value = null
                onOpenBook(entry, detailCoverRect)
            }
        },
        onOpenNovelChapterInReader = { novelDetails, chIdx, detailCoverRect ->
            val handler = flipHost?.onUpsertAndOpenNovel
            if (handler != null) {
                val entry = handler(novelDetails, chIdx)
                heroAirborneKeyState.value = null
                flipHost.detailHeroBookIdState.value = null
                onOpenBook(entry, detailCoverRect)
            }
        },
        onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
            flipHost?.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
        },
        onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
            flipHost?.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
        },
        onCreateShelf = { name ->
            flipHost?.onCreateShelf?.invoke(name)
        },
        onSearchByTag = { sourceKey, namespace, tag ->
            val isNovelTag = namespace == "__light_novel__"
            flipHost?.triggerTagSearch(
                tag = tag,
                sourceKey = sourceKey,
                namespace = if (isNovelTag) "" else namespace,
                isLightNovel = isNovelTag,
            )
        },
        onDismissFinished = onDismissFinished,
    )
}
