package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface

/**
 * Clean Search Canvas shown while typing before submitting a search:
 * multi-row FlowRow search history when empty; swaps to live direct-ID matches (JM / nhentai / URL)
 * right below the search bar while typing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnlineSearchTypingHistoryView(
    browseMode: OnlineBrowseMode,
    searchQuery: String,
    searchHistory: List<String>,
    directMatches: List<VeneraComicSummary>,
    directMatchLoading: Boolean,
    savedWebComicsByKey: Map<String, BookEntry>,
    listRowSlotHeightDp: Dp,
    listRowVerticalPadDp: Dp,
    listDividerStartIndentDp: Dp,
    listRowDividerColor: Color,
    dynamicChromeBottomDp: Dp,
    dockBottom: Dp,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    accent: Color,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    onClearHistory: () -> Unit,
    onSelectHistoryKeyword: (String) -> Unit,
    onSelectDirectComic: (VeneraComicSummary, Rect, Bitmap?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val typingListState = rememberLazyListState()
    val typingFlipHost = LocalHomeSearchFlipHost.current
    val typingHistoryCount = searchHistory.size
    SideEffect {
        activeFeedScrollCheckRef[0] = { typingListState.isScrollInProgress }
        typingFlipHost?.onlineBrowseVisualSigProvider = {
            var h = 17
            h = 31 * h + typingHistoryCount
            h = 31 * h + typingListState.firstVisibleItemIndex
            h = 31 * h + (typingListState.firstVisibleItemScrollOffset / 16)
            h
        }
    }
    val typingOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        LazyColumn(
            state = typingListState,
            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
            contentPadding = PaddingValues(
                top = dynamicChromeBottomDp + 6.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = dockBottom + 24.dp,
            ),
            modifier = Modifier
                .fillMaxSize()
                .then(typingOverscrollMod),
        ) {
            if (searchQuery.isBlank()) {
                if (searchHistory.isNotEmpty()) {
                    item(key = "typing_history_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Text(
                                text = "最近搜索",
                                color = palette.text.copy(alpha = 0.68f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(26.dp)
                                    .glassPressable(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onClearHistory()
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .padding(horizontal = 8.dp),
                            ) {
                                Text(
                                    text = "清空",
                                    color = palette.muted.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    item(key = "typing_history_flow") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            searchHistory.forEach { kw ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(32.dp)
                                        .glassPressable(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectHistoryKeyword(kw)
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            isDarkSurface = isDark,
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                                        )
                                        .padding(horizontal = 13.dp),
                                ) {
                                    Text(
                                        text = kw.displayAppZh(),
                                        color = palette.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "typing_direct_hint") {
                    AnimatedContent(
                        targetState = browseMode,
                        transitionSpec = {
                            val dir = if (targetState == OnlineBrowseMode.LightNovel) 1 else -1
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(220, easing = FastOutSlowInEasing)) { h -> dir * (h / 3) }) togetherWith
                                (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(tween(140, easing = FastOutSlowInEasing)) { h -> -dir * (h / 3) })
                        },
                        label = "searchTypingHintModeMorph",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (searchHistory.isNotEmpty()) 18.dp else 8.dp),
                    ) { modeNow ->
                        Text(
                            text = if (modeNow == OnlineBrowseMode.LightNovel) {
                                "输入书名或作者关键词，搜索全部已启用的轻小说书源"
                            } else {
                                "输入关键词搜索全部书源，或输入 JM / nhentai 车号与链接直达"
                            },
                            color = palette.muted.copy(alpha = 0.56f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                if (directMatchLoading && directMatches.isEmpty()) {
                    item(key = "direct_id_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = null,
                                ),
                        ) {
                            OnlineComicDirectIdSkeleton(
                                cardHeight = listRowSlotHeightDp,
                                rowVerticalPad = listRowVerticalPadDp,
                                palette = palette,
                            )
                        }
                    }
                }
                if (directMatches.isNotEmpty()) {
                    item(key = "direct_id_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = null,
                                )
                                .padding(bottom = 4.dp),
                        ) {
                            Text(
                                text = "直达漫画",
                                color = palette.text.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (directMatchLoading) {
                                LiquidGlassActivityIndicator(
                                    color = accent,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    items(
                        count = directMatches.size,
                        key = { idx ->
                            val c = directMatches[idx]
                            "direct_${c.sourceKey}_${c.id.ifBlank { "noid" }}_$idx"
                        },
                    ) { idx ->
                        val comic = directMatches[idx]
                        val comicKey = "${comic.sourceKey}::${comic.id}"
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = null,
                                ),
                        ) {
                        OnlineComicListRow(
                            comic = comic,
                            existingBook = savedWebComicsByKey[comicKey],
                            cardHeight = listRowSlotHeightDp,
                            rowVerticalPad = listRowVerticalPadDp,
                            showDivider = true,
                            dividerStartIndentDp = listDividerStartIndentDp,
                            dividerColor = listRowDividerColor,
                            showSourceBadge = true,
                            repo = repo,
                            palette = palette,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveCoverRects = liveComicCoverRects,
                            onSelect = { originRect, coverBmp ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDirectComic(comic, originRect, coverBmp)
                            },
                        )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Scheme A Unified Grouped Per-Source Search (1:1 shared by Comic AND Light Novel):
 * Cover-rich sources show horizontal carousel + drill-down header; coverless Light Novel
 * sources show a clean clickable single-row source entry that drills directly into text list.
 */
@Composable
internal fun OnlineGroupedSearchResultsView(
    isNovelBrowseMode: Boolean,
    activeSearchSections: List<OnlineSearchSourceSection>,
    novelController: OnlineLightNovelBrowseController,
    searchExpanded: Boolean,
    topInset: Dp,
    dynamicChromeBottomDp: Dp,
    dockBottom: Dp,
    dockPillTopFromBottom: Dp,
    canvasBg: Color,
    listRowDividerColor: Color,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    onExpandSource: (String) -> Unit,
    onLaunchComicDetail: (ActiveOnlineComicLaunch) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val groupedTopChromeGuardYPx = with(LocalDensity.current) {
        (dynamicChromeBottomDp - 6.dp).coerceAtLeast(0.dp).toPx()
    }
    val nonEmptySections = activeSearchSections.filter { it.comics.isNotEmpty() }
    val pendingSections = activeSearchSections.filter { it.loading && it.comics.isEmpty() }
    val failedSections = activeSearchSections.filter { !it.loading && it.comics.isEmpty() && !it.error.isNullOrBlank() }
    val pendingCount = pendingSections.size
    val allFinishedEmpty = pendingCount == 0 && nonEmptySections.isEmpty()
    var failedExpanded by remember(activeSearchSections.map { it.sourceKey }) { mutableStateOf(false) }
    val groupedListState = rememberLazyListState()
    val orderedVisibleSections = remember(nonEmptySections, pendingSections) {
        (nonEmptySections + pendingSections).distinctBy { it.sourceKey }
    }
    // Pin scroll to top anchor ONLY when a faster non-empty source completes and prepends at index 0;
    // NEVER call scrollToItem(0) when a pending skeleton finishes empty or fails, which would cancel
    // LazyColumn's animateItem(fadeOutSpec) and cause empty/failed skeletons to snap-disappear in 1 frame.
    val firstNonEmptySourceKey = nonEmptySections.firstOrNull()?.sourceKey
    LaunchedEffect(firstNonEmptySourceKey) {
        if (firstNonEmptySourceKey != null &&
            !groupedListState.isScrollInProgress &&
            groupedListState.firstVisibleItemIndex <= 1 &&
            groupedListState.firstVisibleItemScrollOffset == 0
        ) {
            groupedListState.scrollToItem(0)
        }
    }
    val groupedFlipHost = LocalHomeSearchFlipHost.current
    val groupedSectionCount = nonEmptySections.size
    SideEffect {
        activeFeedScrollCheckRef[0] = { groupedListState.isScrollInProgress }
        groupedFlipHost?.onlineBrowseVisualSigProvider = {
            var h = 31
            h = 31 * h + groupedSectionCount
            h = 31 * h + (firstNonEmptySourceKey?.hashCode() ?: 0)
            h = 31 * h + groupedListState.firstVisibleItemIndex
            h = 31 * h + (groupedListState.firstVisibleItemScrollOffset / 16)
            h
        }
    }
    val groupedScrolled by remember(groupedListState) {
        derivedStateOf {
            groupedListState.firstVisibleItemIndex > 1 || groupedListState.firstVisibleItemScrollOffset > 0
        }
    }
    val groupedTopFadeHeightDp = topInset + 10.dp + 44.dp + 24.dp
    val groupedTopFadeBrush = remember(canvasBg) {
        Brush.verticalGradient(
            0.00f to canvasBg,
            0.42f to canvasBg.copy(alpha = 0.92f),
            0.76f to canvasBg.copy(alpha = 0.48f),
            1.00f to Color.Transparent,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val groupedOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            LazyColumn(
                state = groupedListState,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                contentPadding = PaddingValues(
                    top = (dynamicChromeBottomDp - 18.dp).coerceAtLeast(0.dp),
                    bottom = (if (searchExpanded) dockBottom + 24.dp else dockPillTopFromBottom + 20.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .then(groupedOverscrollMod),
            ) {
                // Fixed 0dp top anchor prevents Compose LazyColumn from chasing a previously-first
                // pending source's key downward when another source finishes first and prepends.
                item(key = "grouped_search_top_anchor") {
                    Spacer(modifier = Modifier.height(0.dp))
                }
                // Always keep `lazyItems(orderedVisibleSections)` mounted unconditionally (never split
                // inside `if (allFinishedEmpty) ... else ...`) so when the final pending source finishes
                // empty or fails, its skeleton smoothly fades out via `animateItem(fadeOutSpec)` while
                // the empty state / failure bar smoothly fades & glides into place!
                lazyItems(
                    items = orderedVisibleSections,
                    key = { "sec_${it.sourceKey}" },
                ) { section ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                fadeOutSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                placementSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                            ),
                    ) {
                        AnimatedContent(
                            targetState = section.comics.isNotEmpty(),
                            transitionSpec = {
                                fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(durationMillis = 150, easing = FastOutSlowInEasing))
                            },
                            label = "searchSourceSkeletonToResult",
                        ) { hasResults ->
                            if (!hasResults) {
                                OnlineComicSearchPendingSourceSkeletonSection(
                                    sourceName = section.sourceName,
                                    palette = palette,
                                )
                            } else {
                                val isCoverlessSection = isNovelBrowseMode &&
                                    section.comics.isNotEmpty() &&
                                    section.comics.count { it.cover.isNotBlank() } * 4 < section.comics.size
                                val canDrillDown = isCoverlessSection || section.comics.size > 3 || section.hasMore
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (canDrillDown) {
                                                    Modifier.clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onExpandSource(section.sourceKey)
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(
                                                horizontal = 16.dp,
                                                vertical = if (isCoverlessSection) 10.dp else 2.dp,
                                            ),
                                    ) {
                                        Text(
                                            text = section.sourceName.displayAppZh(),
                                            color = palette.text,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (canDrillDown) {
                                            Icon(
                                                imageVector = SquartorIcons.ChevronRight,
                                                contentDescription = "查看全部",
                                                tint = palette.muted.copy(alpha = 0.80f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }

                                        if (isCoverlessSection) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                                    .height(0.5.dp)
                                                    .background(listRowDividerColor),
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.height(10.dp))

                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                val carouselComics = section.comics.take(15)
                                                val sectionNovels = if (isNovelBrowseMode) {
                                                    novelController.searchNovelsBySource[section.sourceKey].orEmpty()
                                                } else {
                                                    emptyList()
                                                }
                                                items(
                                                    count = carouselComics.size,
                                                    key = { idx ->
                                                        val c = carouselComics[idx]
                                                        "${c.sourceKey}_${c.id.ifBlank { "noid" }}_$idx"
                                                    },
                                                ) { idx ->
                                                    val comic = carouselComics[idx]
                                                    OnlineComicHorizontalSearchCard(
                                                        comic = comic,
                                                        repo = repo,
                                                        novelRepo = if (isNovelBrowseMode) novelController.repo else null,
                                                        isLightNovel = isNovelBrowseMode,
                                                        palette = palette,
                                                        heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                        liveCoverRects = liveComicCoverRects,
                                                        onSelect = { originRect, coverBmp ->
                                                            if (originRect != Rect.Zero && originRect.center.y < groupedTopChromeGuardYPx) {
                                                                return@OnlineComicHorizontalSearchCard
                                                            }
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            val resolvedNovel = if (isNovelBrowseMode) {
                                                                sectionNovels.getOrNull(idx)
                                                                    ?: novelController.novelBySummaryKey["${comic.sourceKey}::${comic.id}"]
                                                            } else {
                                                                null
                                                            }
                                                            onLaunchComicDetail(
                                                                ActiveOnlineComicLaunch(
                                                                    summary = comic,
                                                                    originRect = originRect,
                                                                    initialCoverBitmap = coverBmp,
                                                                    sourceSlotKind = com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfGrid3,
                                                                    novelSummary = resolvedNovel,
                                                                    topChromeClearancePx = groupedTopChromeGuardYPx,
                                                                ),
                                                            )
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
                if (allFinishedEmpty) {
                    item(key = "grouped_search_empty") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                                )
                                .padding(vertical = 56.dp, horizontal = 24.dp),
                        ) {
                            AppleEmptyStateView(
                                icon = SquartorIcons.Search,
                                headline = if (isNovelBrowseMode) "未找到相关轻小说" else "未找到相关漫画",
                                subtitle = if (failedSections.isNotEmpty()) {
                                    "部分书源请求异常，可检查下方失败原因，或更换关键词重试。"
                                } else {
                                    "试试简化书名、搜索作者原名，或检查已启用的书源。"
                                },
                                palette = palette,
                            )
                            if (failedSections.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(22.dp))
                                OnlineSearchFailedSourcesList(
                                    failedSections = failedSections,
                                    listRowDividerColor = listRowDividerColor,
                                    palette = palette,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else if (failedSections.isNotEmpty()) {
                    item(key = "grouped_search_failed_summary") {
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (failedExpanded) 90f else 0f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "failedSourcesChevron",
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                                )
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            failedExpanded = !failedExpanded
                                        }
                                        .padding(vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "${failedSections.size} 个书源搜索失败",
                                        color = palette.muted.copy(alpha = 0.82f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = SquartorIcons.ChevronRight,
                                        contentDescription = if (failedExpanded) "收起失败详情" else "查看失败详情",
                                        tint = palette.muted.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer { rotationZ = chevronRotation },
                                    )
                                }
                                AnimatedVisibility(
                                    visible = failedExpanded,
                                    enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) +
                                        fadeIn(tween(180, easing = FastOutSlowInEasing)),
                                    exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) +
                                        fadeOut(tween(140, easing = FastOutSlowInEasing)),
                                ) {
                                    OnlineSearchFailedSourcesList(
                                        failedSections = failedSections,
                                        listRowDividerColor = listRowDividerColor,
                                        palette = palette,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        val groupedFadeAlpha by animateFloatAsState(
            targetValue = if (groupedScrolled) 1f else 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "groupedTopFadeAlpha",
        )
        if (groupedFadeAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(groupedTopFadeHeightDp)
                    .graphicsLayer { alpha = groupedFadeAlpha }
                    .background(groupedTopFadeBrush),
            )
        }
    }
}

private fun formatSearchSourceErrorReason(raw: String): String {
    val msg = raw.trim()
    val low = msg.lowercase()
    return when {
        low.contains("403") || low.contains("cloudflare") || low.contains("just a moment") ->
            "被站点拦截（可能需要先在书源中登录或过盾验证）"
        low.contains("not logged in") || low.contains("login") || low.contains("unauthorized") || low.contains("401") ->
            "需要先登录该书源账号"
        low.contains("timeout") || low.contains("timed out") ->
            "请求超时，请检查网络或代理"
        low.contains("unknownhost") || low.contains("failed to connect") || low.contains("connect") ->
            "无法连接书源服务器，请检查网络或代理"
        else -> msg
    }
}

@Composable
private fun OnlineSearchFailedSourcesList(
    failedSections: List<OnlineSearchSourceSection>,
    listRowDividerColor: Color,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        failedSections.forEachIndexed { idx, sec ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(listRowDividerColor),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = sec.sourceName.displayAppZh(),
                    color = palette.text.copy(alpha = 0.80f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatSearchSourceErrorReason(sec.error.orEmpty()),
                    color = palette.muted.copy(alpha = 0.84f),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
