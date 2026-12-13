package com.squartor.reader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import io.github.itshedimisawi.vitro.GlassBackdrop

/**
 * All floating Vitro Liquid Glass popovers + morphing panels + Legado quick login sheet
 * hosted by [ReadingNowOnlineComicSearchFace]:
 * - Popover 0: Center Page-Jump Popover
 * - Popover 0B: Left Category & Ranking High-Frost Morphing Panel
 * - Popover 1: Top-Left Source Switcher
 * - Popover 2: Top-Right Mode Switcher (`漫画` / `轻小说`)
 * - Popover 3: Top-Right Display & More (`三列网格` / `列表视图` / `书源管理`)
 * - Sheet: [LegadoSourceLoginDialog]
 */
@Composable
internal fun OnlineBrowsePopoversLayer(
    palette: AppPalette,
    accentOnGlass: Color,
    t2sEnabled: Boolean,
    browseMode: OnlineBrowseMode,
    viewMode: OnlineComicViewMode,
    searchExpanded: Boolean,
    isShowingSearch: Boolean,
    submittedQuery: String,
    flipHost: HomeSearchFlipHost?,
    effectivePopoverBackdrop: GlassBackdrop?,
    enabledSources: List<VeneraSourceRecord>,
    explorableSources: List<VeneraSourceRecord>,
    selectedSourceKey: String?,
    selectedSource: VeneraSourceRecord?,
    activeExploreSource: VeneraSourceRecord?,
    activeTagCategory: ActiveTagCategoryState?,
    explorePage: Int,
    exploreLoadedMaxPage: Int = explorePage,
    exploreMaxPage: Int?,
    isContinuousScrollFlow: Boolean = false,
    continuousTagPage: Int = 1,
    categorySchema: VeneraCategorySchema?,
    categorySchemaLoading: Boolean,
    enabledNovelSources: List<LegadoBookSource>,
    explorableNovelSources: List<LegadoBookSource>,
    activeNovelSource: LegadoBookSource?,
    novelController: OnlineLightNovelBrowseController,
    showPageJumpMenu: Boolean,
    pageJumpAnchorRect: Rect?,
    onDismissPageJumpMenu: () -> Unit,
    onPageJumpPresentingChanged: (Boolean) -> Unit,
    onPageJumpAnchorVisibilityChanged: (Float) -> Unit,
    showCategoryPanel: Boolean,
    categoryAnchorRect: Rect?,
    onDismissCategoryPanel: () -> Unit,
    onCategoryPanelPresentingChanged: (Boolean) -> Unit,
    onCategoryAnchorVisibilityChanged: (Float) -> Unit,
    novelLoginDialogSource: LegadoBookSource?,
    onOpenNovelLoginDialog: (LegadoBookSource) -> Unit,
    onDismissNovelLoginDialog: () -> Unit,
    onGoToPage: (Int) -> Unit,
    onSelectComicSource: (VeneraSourceRecord) -> Unit,
    onNovelSourceOrKindResetToFirstPage: () -> Unit = {},
    onSelectDefaultExplore: () -> Unit,
    onSelectRankingWithOptions: (VeneraSourceRecord, VeneraCategoryItem?, Boolean, List<String>) -> Unit,
    onSelectCategoryItem: (VeneraSourceRecord, VeneraCategoryItem, List<String>?) -> Unit,
    activeSingleSearchComics: List<com.squartor.reader.comic.VeneraComicSummary> = emptyList(),
    expandedSearchSourceKey: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight

    // ── Popover 0: Center Page-Jump Popover — pure neutral Liquid Glass (includes quick `‹ 上一页` when page > 1!) ──
    val isNovelBrowseNow = browseMode == OnlineBrowseMode.LightNovel
    val activeJumpPage = if (isNovelBrowseNow) {
        if (isContinuousScrollFlow) novelController.continuousVisiblePage else novelController.explorePage
    } else {
        val cat = activeTagCategory?.takeIf { !searchExpanded }
        if (cat != null) {
            if (isContinuousScrollFlow) continuousTagPage else cat.page
        } else {
            explorePage
        }
    }
    val activeLoadedMaxPage = if (isNovelBrowseNow) {
        novelController.explorePage
    } else {
        activeTagCategory?.takeIf { !searchExpanded }?.page ?: exploreLoadedMaxPage
    }
    val activeJumpMaxPage = if (isNovelBrowseNow) null else (activeTagCategory?.takeIf { !searchExpanded }?.maxPage ?: exploreMaxPage)
    val pageJumpItems = remember(
        browseMode,
        activeJumpPage,
        activeLoadedMaxPage,
        activeJumpMaxPage,
        isContinuousScrollFlow,
        activeExploreSource?.key,
        activeTagCategory?.category,
        activeTagCategory?.selectedOptions,
        activeNovelSource?.bookSourceUrl,
        novelController.activeKind?.title,
        accentOnGlass,
    ) {
        val knownMax = activeJumpMaxPage?.takeIf { it > 1 }
        val candidates = linkedSetOf<Int>()
        candidates.add(1)
        if (knownMax != null) {
            if (knownMax <= 10) {
                for (p in 1..knownMax) candidates.add(p)
            } else {
                for (p in 1..minOf(5, knownMax)) candidates.add(p)
                for (p in (activeJumpPage - 1)..(activeJumpPage + 2)) {
                    if (p in 1..knownMax) candidates.add(p)
                }
                listOf(10, 20, 50, knownMax).filter { it in 1..knownMax }.forEach { candidates.add(it) }
            }
        } else {
            val highWater = maxOf(5, activeJumpPage + 2, activeLoadedMaxPage)
            for (p in 1..highWater) candidates.add(p)
        }
        val jumpToPage: (Int) -> Unit = { targetP ->
            if (targetP != activeJumpPage || (isContinuousScrollFlow && targetP == 1)) {
                onGoToPage(targetP)
            }
        }
        buildList {
            if (activeJumpPage > 1) {
                add(
                    VitroGlassPopoverItem(
                        label = "上一页（第 ${activeJumpPage - 1} 页）",
                        icon = Icons.Rounded.ChevronLeft,
                        selected = false,
                        tint = accentOnGlass,
                        onClick = { jumpToPage(activeJumpPage - 1) },
                    ),
                )
            }
            candidates.sorted().take(10).forEach { targetP ->
                add(
                    VitroGlassPopoverItem(
                        label = if (targetP == 1 && activeJumpPage > 1) "回到第 1 页" else "第 $targetP 页",
                        selected = targetP == activeJumpPage,
                        tint = if (targetP == activeJumpPage) accentOnGlass else Color.Unspecified,
                        onClick = { jumpToPage(targetP) },
                    ),
                )
            }
        }
    }
    val pageJumpAnchorLabel = if (activeJumpMaxPage != null && activeJumpMaxPage > 1) {
        "$activeJumpPage/$activeJumpMaxPage"
    } else {
        "$activeJumpPage"
    }
    val activeCategoryForAnchor = if (!isNovelBrowseNow && !searchExpanded) activeTagCategory else null
    val categoryAnchorLabel = if (isNovelBrowseNow) {
        buildCompactNovelCategoryAnchorLabel(novelController.activeKind, t2sEnabled)
    } else {
        buildCompactCategoryAnchorLabel(activeCategoryForAnchor, t2sEnabled)
    }
    val categoryAnchorIsActive = if (isNovelBrowseNow) {
        novelController.activeKind != null
    } else {
        activeCategoryForAnchor != null
    }
    val categoryAnchorIsRanking = if (isNovelBrowseNow) {
        novelController.activeKind?.title?.let { isRankingLabel(it) } == true
    } else {
        activeCategoryForAnchor != null && (
            activeCategoryForAnchor.isDedicatedRanking ||
                isRankingLabel(activeCategoryForAnchor.category) ||
                isRankingLabel(activeCategoryForAnchor.displayLabel)
            )
    }
    // 1:1 Discovery Mini-Dock visual clone rendered atop the Stretch anchor body so the pill stays
    // intact, sags gently toward the stretching liquid neck, and hands back with zero seam!
    val discoveryAnchorHasMaxPage = activeJumpMaxPage != null && activeJumpMaxPage > 1
    val (discAnchorLeftW, discAnchorRightW) = resolveDiscoveryMiniDockSegmentWidths(
        categoryLabel = categoryAnchorLabel,
        pageText = pageJumpAnchorLabel,
        hasMaxPage = discoveryAnchorHasMaxPage,
    )
    val discoveryAnchorCanPrev = activeJumpPage > 1
    val discoveryAnchorCanNext = activeJumpMaxPage == null || activeJumpPage < activeJumpMaxPage
    val discoveryAnchorCanJump = discoveryAnchorCanPrev || discoveryAnchorCanNext || discoveryAnchorHasMaxPage
    val discoveryMiniDockAnchorContent: @Composable () -> Unit = {
        DiscoveryMiniDockInnerRow(
            leftWidth = discAnchorLeftW,
            rightWidth = discAnchorRightW,
            categoryLabel = categoryAnchorLabel.trim().ifEmpty { "分类" },
            categoryActive = categoryAnchorIsActive,
            categoryIsRanking = categoryAnchorIsRanking,
            pageText = pageJumpAnchorLabel,
            canGoPrev = discoveryAnchorCanPrev,
            canGoNext = discoveryAnchorCanNext,
            canJumpPage = discoveryAnchorCanJump,
            isLoading = false,
            appPalette = palette,
            interactive = false,
            onCategoryClick = {},
            onPrevPage = {},
            onNextPage = {},
            onPageJumpClick = {},
        )
    }
    VitroGlassPopoverMenu(
        visible = showPageJumpMenu,
        anchorBoundsInRoot = pageJumpAnchorRect,
        items = pageJumpItems,
        palette = palette,
        onDismiss = onDismissPageJumpMenu,
        backdrop = effectivePopoverBackdrop,
        width = 176.dp,
        anchorCornerDp = 22.dp,
        anchorContent = discoveryMiniDockAnchorContent,
        tintOverride = Color.Unspecified,
        placement = VitroPopoverPlacement.AdjacentVertical,
        opening = LiquidGlassPopupOpening.Stretch,
        anchorGapDp = 10.dp,
        onPresentingChanged = onPageJumpPresentingChanged,
        onOrbVisibilityChanged = onPageJumpAnchorVisibilityChanged,
    )

    // ── Popover 0B: Left Category & Ranking High-Frost Liquid Glass Panel (Video 2 Stretch liquid neck!) ──
    val categoryTargetSource = activeExploreSource ?: selectedSource ?: enabledSources.firstOrNull()
    val hasCategoryTarget = if (isNovelBrowseNow) activeNovelSource != null else categoryTargetSource != null
    val categoryPanelFrostTint = if (isDark) {
        Color(0xFF171A24).copy(alpha = 0.84f)
    } else {
        Color(0xFFF6F5F9).copy(alpha = 0.86f)
    }
    VitroGlassMorphingPanel(
        visible = showCategoryPanel && !searchExpanded && hasCategoryTarget,
        anchorBoundsInRoot = categoryAnchorRect,
        palette = palette,
        onDismiss = onDismissCategoryPanel,
        backdrop = effectivePopoverBackdrop,
        horizontalMarginDp = 16.dp,
        anchorCornerDp = 22.dp,
        panelCornerDp = 24.dp,
        opening = LiquidGlassPopupOpening.Stretch,
        anchorGapDp = 10.dp,
        anchorContent = discoveryMiniDockAnchorContent,
        tintOverride = categoryPanelFrostTint,
        scrimAlpha = if (isDark) 0.34f else 0.16f,
        onPresentingChanged = onCategoryPanelPresentingChanged,
        onOrbVisibilityChanged = onCategoryAnchorVisibilityChanged,
    ) {
        if (isNovelBrowseNow) {
            val nSrc = activeNovelSource
            if (nSrc != null) {
                OnlineNovelCategoryMorphPanelContent(
                    sourceName = nSrc.bookSourceName,
                    kinds = novelController.activeKinds,
                    selectedKindIdx = novelController.selectedKindIdx,
                    isLoading = novelController.kindsLoading,
                    palette = palette,
                    accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f),
                    onSelectKind = { idx ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissCategoryPanel()
                        novelController.selectKind(idx, nSrc)
                        onNovelSourceOrKindResetToFirstPage()
                    },
                    kindsError = novelController.kindsError,
                    kindsRequiresLogin = novelController.kindsRequiresLogin,
                    onRetry = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        novelController.reloadExploreAndKinds(nSrc, forceRefresh = true)
                    },
                    onOpenLogin = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissCategoryPanel()
                        onOpenNovelLoginDialog(nSrc)
                    },
                )
            }
        } else {
            val src = categoryTargetSource
            if (src != null) {
                val activeSchema = categorySchema?.takeIf { it.sourceKey == src.key }
                OnlineComicCategoryMorphPanelContent(
                    source = src,
                    schema = activeSchema,
                    isLoadingSchema = categorySchemaLoading && activeSchema == null,
                    activeCategory = activeCategoryForAnchor,
                    palette = palette,
                    accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f),
                    onSelectDefaultExplore = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissCategoryPanel()
                        onSelectDefaultExplore()
                    },
                    onSelectRankingWithOptions = { rankingItem, isDedicated, selectedOpts ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissCategoryPanel()
                        onSelectRankingWithOptions(src, rankingItem, isDedicated, selectedOpts)
                    },
                    onSelectCategoryItem = { item, selectedOpts ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissCategoryPanel()
                        onSelectCategoryItem(src, item, selectedOpts)
                    },
                )
            }
        }
    }

    // ── Popover 1: Top-Left `[ • 漫画/轻小说 | <当前书源> ⌄ ]` Finger-Tracking Liquid Glass Source Switcher! ──
    if (flipHost != null) {
        val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
        val activeSourceKey = selectedSourceKey ?: activeExploreSource?.key
        val orderedSources = remember(enabledSources, explorableSources) {
            explorableSources + enabledSources.filter { s ->
                explorableSources.none { it.key == s.key }
            }
        }
        val orderedNovelSources = remember(enabledNovelSources, explorableNovelSources) {
            explorableNovelSources + enabledNovelSources.filter { s ->
                explorableNovelSources.none { it.bookSourceUrl == s.bookSourceUrl }
            }
        }
        val activeNovelSourceUrl = activeNovelSource?.bookSourceUrl
        val leftAnchorRect = flipHost.leftAnchorBoundsState.value.takeIf { it != Rect.Zero }
        val sourceMenuItems = remember(
            browseMode,
            orderedSources,
            activeSourceKey,
            orderedNovelSources,
            activeNovelSourceUrl,
            isShowingSearch,
            submittedQuery,
        ) {
            if (browseMode == OnlineBrowseMode.Comic) {
                orderedSources.map { src ->
                    VitroGlassPopoverItem(
                        label = src.name,
                        icon = Icons.Rounded.Extension,
                        selected = activeSourceKey == src.key,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectComicSource(src)
                        },
                    )
                }
            } else if (orderedNovelSources.isNotEmpty()) {
                orderedNovelSources.map { src ->
                    VitroGlassPopoverItem(
                        label = src.bookSourceName,
                        icon = Icons.Rounded.Extension,
                        selected = activeNovelSourceUrl == src.bookSourceUrl,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (activeNovelSourceUrl == src.bookSourceUrl) {
                                novelController.resetToFirstPage(src)
                            } else {
                                novelController.selectSource(src.bookSourceUrl)
                            }
                            onNovelSourceOrKindResetToFirstPage()
                        },
                    )
                }
            } else {
                listOf(
                    VitroGlassPopoverItem(
                        label = "前往扩展与书源导入",
                        icon = Icons.Rounded.Tune,
                        selected = false,
                        onClick = { flipHost.onOpenComicSourcesSettings?.invoke() },
                    ),
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = flipHost.showSourceMenuState.value,
            anchorBoundsInRoot = leftAnchorRect,
            items = sourceMenuItems,
            palette = palette,
            onDismiss = { flipHost.showSourceMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 218.dp,
            anchorCornerDp = 22.dp,
            anchorPortal = sharedTopChromeHost?.leftForegroundPortal,
            tintOverride = Color.Unspecified,
            onPresentingChanged = { flipHost.sourceMenuPresentingState.value = it },
            onOrbVisibilityChanged = { flipHost.sourceMenuOrbVisState.floatValue = it },
        )

        // Separate presenting/orbVis tracking for Mode, More, and Single-Search Sort/Filter popovers
        var modePopoverPresenting by remember { mutableStateOf(false) }
        var morePopoverPresenting by remember { mutableStateOf(false) }
        var searchSortPopoverPresenting by remember { mutableStateOf(false) }
        var searchFilterPopoverPresenting by remember { mutableStateOf(false) }
        var modeOrbVisibility by remember { mutableFloatStateOf(1f) }
        var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
        var searchSortOrbVisibility by remember { mutableFloatStateOf(1f) }
        var searchFilterOrbVisibility by remember { mutableFloatStateOf(1f) }
        val showModeNow = flipHost.showModeMenuState.value
        val showMoreNow = flipHost.showMoreMenuState.value
        val showSearchSortNow = flipHost.showSearchSortMenuState.value
        val showSearchFilterNow = flipHost.showSearchFilterMenuState.value
        fun publishRightAnchorState() {
            val modeOpen = flipHost.showModeMenuState.value
            val moreOpen = flipHost.showMoreMenuState.value
            val sortOpen = flipHost.showSearchSortMenuState.value
            val filterOpen = flipHost.showSearchFilterMenuState.value
            flipHost.rightActionMenuPresentingState.value = modeOpen || modePopoverPresenting ||
                moreOpen || morePopoverPresenting ||
                sortOpen || searchSortPopoverPresenting ||
                filterOpen || searchFilterPopoverPresenting
            flipHost.rightActionMenuOrbVisState.floatValue = minOf(
                if (modeOpen) 0f else modeOrbVisibility,
                if (moreOpen) 0f else moreOrbVisibility,
                if (sortOpen) 0f else searchSortOrbVisibility,
                if (filterOpen) 0f else searchFilterOrbVisibility,
            )
        }
        SideEffect {
            publishRightAnchorState()
        }

        // ── Popover 2: Top-Right Slot 2 Mode Switcher (`漫画` / `轻小说`, only showing enabled extensions) ──
        val comicModeEnabled = flipHost.onlineComicEnabledState.value
        val novelModeEnabled = flipHost.onlineNovelEnabledState.value
        val modeMenuItems = remember(browseMode, comicModeEnabled, novelModeEnabled) {
            buildList {
                if (comicModeEnabled) {
                    add(
                        VitroGlassPopoverItem(
                            label = "漫画",
                            icon = Icons.Rounded.Extension,
                            selected = browseMode == OnlineBrowseMode.Comic,
                            onClick = { flipHost.setBrowseMode(OnlineBrowseMode.Comic) },
                        ),
                    )
                }
                if (novelModeEnabled) {
                    add(
                        VitroGlassPopoverItem(
                            label = "轻小说",
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            selected = browseMode == OnlineBrowseMode.LightNovel,
                            onClick = { flipHost.setBrowseMode(OnlineBrowseMode.LightNovel) },
                        ),
                    )
                }
            }
        }
        // 1:1 multi-icon capsule anchor copy so collapsing any top-right popover lands directly on all 3 icons
        // (`[ × | ⇅ | 🎛 ]` in single-source search, `[ 🔍/× | 📖/🧩 | ··· ]` in browse) with zero single-icon center flash!
        val isSingleDrillAnchor = flipHost.isSingleSearchDrillDownState.value
        val bothExtensionsAnchor =
            flipHost.onlineComicEnabledState.value && flipHost.onlineNovelEnabledState.value
        val sortActiveForAnchor = flipHost.singleSearchSortModeState.value != SingleSearchSortMode.Default ||
            flipHost.singleSearchServerSortActiveState.value
        val filterActiveForAnchor = flipHost.hasActiveSingleSearchFilter
        val searchHasQueryForAnchor = flipHost.searchQueryState.value.isNotBlank()
        val topRightCapsuleAnchorContent: @Composable () -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                val slot1Icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search
                val slot1Tint = if (searchExpanded || searchHasQueryForAnchor) accentOnGlass else palette.text
                val slot2Icon = when {
                    isSingleDrillAnchor -> Icons.Rounded.SwapVert
                    browseMode == OnlineBrowseMode.LightNovel -> Icons.AutoMirrored.Rounded.MenuBook
                    else -> Icons.Rounded.Extension
                }
                val slot2Tint = if (isSingleDrillAnchor && sortActiveForAnchor) accentOnGlass else palette.text
                val slot3Icon = if (isSingleDrillAnchor) Icons.Rounded.Tune else Icons.Rounded.MoreHoriz
                val slot3Tint = if (isSingleDrillAnchor && filterActiveForAnchor) accentOnGlass else palette.text
                val slots = buildList {
                    add(slot1Icon to slot1Tint)
                    if (isSingleDrillAnchor || bothExtensionsAnchor) {
                        add(slot2Icon to slot2Tint)
                    }
                    add(slot3Icon to slot3Tint)
                }
                slots.forEach { (ic, tint) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = ic,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
        VitroGlassPopoverMenu(
            visible = showModeNow,
            anchorBoundsInRoot = flipHost.modeAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = modeMenuItems,
            palette = palette,
            onDismiss = { flipHost.showModeMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 184.dp,
            anchorCornerDp = 22.dp,
            anchorContent = topRightCapsuleAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            onPresentingChanged = {
                modePopoverPresenting = it
                publishRightAnchorState()
            },
            onOrbVisibilityChanged = {
                modeOrbVisibility = it
                publishRightAnchorState()
            },
        )

        // ── Popover 3: Top-Right Slot 3 Display & Browse Flow (1:1 Shelf `视图样式` + `浏览方式`, NO `书源管理`) ──
        val feedBrowseFlow = flipHost.feedBrowseFlowState.value
        val isCoverlessNovelFeedNow = isNovelBrowseNow && !isShowingSearch && run {
            val items = novelController.exploreNovels
            val sourceLikelyCoverless = activeNovelSource?.let { s ->
                s.ruleExplore?.coverUrl.isNullOrBlank() && s.ruleSearch?.coverUrl.isNullOrBlank()
            } == true
            (items.isNotEmpty() && items.count { it.coverUrl.isNotBlank() } * 4 < items.size) ||
                (items.isEmpty() && sourceLikelyCoverless)
        }
        val moreMenuItems = remember(viewMode, feedBrowseFlow, isCoverlessNovelFeedNow, haptics) {
            buildList {
                if (!isCoverlessNovelFeedNow) {
                    add(
                        VitroGlassPopoverItem(
                            label = "视图样式",
                            icon = if (viewMode == OnlineComicViewMode.Grid3) {
                                Icons.Rounded.GridView
                            } else {
                                Icons.AutoMirrored.Rounded.ViewList
                            },
                            subItems = listOf(
                                VitroGlassPopoverItem(
                                    label = "三列网格",
                                    icon = Icons.Rounded.GridView,
                                    selected = viewMode == OnlineComicViewMode.Grid3,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        flipHost.setViewMode(OnlineComicViewMode.Grid3)
                                    },
                                ),
                                VitroGlassPopoverItem(
                                    label = "列表视图",
                                    icon = Icons.AutoMirrored.Rounded.ViewList,
                                    selected = viewMode == OnlineComicViewMode.List,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        flipHost.setViewMode(OnlineComicViewMode.List)
                                    },
                                ),
                            ),
                        ),
                    )
                } else {
                    add(
                        VitroGlassPopoverItem(
                            label = "列表视图",
                            icon = Icons.AutoMirrored.Rounded.ViewList,
                            selected = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                flipHost.setViewMode(OnlineComicViewMode.List)
                            },
                        ),
                    )
                }
                add(
                    VitroGlassPopoverItem(
                        label = "浏览方式",
                        icon = Icons.Rounded.SwapVert,
                        subItems = OnlineFeedBrowseFlow.entries.map { flow ->
                            VitroGlassPopoverItem(
                                label = flow.label,
                                selected = feedBrowseFlow == flow,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    flipHost.setFeedBrowseFlow(flow)
                                },
                            )
                        },
                    ),
                )
            }
        }
        VitroGlassPopoverMenu(
            visible = showMoreNow,
            anchorBoundsInRoot = flipHost.moreAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = moreMenuItems,
            palette = palette,
            onDismiss = { flipHost.showMoreMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 204.dp,
            anchorCornerDp = 22.dp,
            anchorContent = topRightCapsuleAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            onPresentingChanged = {
                morePopoverPresenting = it
                publishRightAnchorState()
            },
            onOrbVisibilityChanged = {
                moreOrbVisibility = it
                publishRightAnchorState()
            },
        )

        // Detect server-side matrix search capability (e.g. ESJ Zone: 4 partitions × 8 server sorts)
        val drillNovelSource = remember(isNovelBrowseNow, expandedSearchSourceKey, enabledNovelSources) {
            if (!isNovelBrowseNow || expandedSearchSourceKey.isNullOrBlank()) {
                null
            } else {
                enabledNovelSources.firstOrNull { it.bookSourceUrl == expandedSearchSourceKey }
            }
        }
        var dynamicDrillKinds by remember(drillNovelSource?.bookSourceUrl) {
            mutableStateOf<List<com.squartor.reader.novel.LegadoExploreKind>>(emptyList())
        }
        val effectiveDrillKinds = remember(
            drillNovelSource,
            novelController.activeKinds,
            novelController.activeKindsTargetUrl,
            dynamicDrillKinds,
        ) {
            val src = drillNovelSource ?: return@remember emptyList()
            src.exploreKinds.ifEmpty {
                novelController.repo.peekCachedExploreKinds(src.bookSourceUrl).orEmpty()
            }.ifEmpty {
                if (novelController.activeKindsTargetUrl == src.bookSourceUrl) novelController.activeKinds else emptyList()
            }.ifEmpty {
                dynamicDrillKinds
            }
        }
        androidx.compose.runtime.LaunchedEffect(drillNovelSource?.bookSourceUrl, effectiveDrillKinds.isEmpty()) {
            val src = drillNovelSource ?: return@LaunchedEffect
            if (effectiveDrillKinds.isEmpty() && src.hasDynamicExplore) {
                val res = runCatching {
                    novelController.repo.resolveExploreKindsWithStatus(src.bookSourceUrl, forceRefresh = false)
                }.getOrNull()
                if (res != null && res.kinds.isNotEmpty()) {
                    dynamicDrillKinds = res.kinds
                }
            }
        }
        val drillServerMatrix = remember(drillNovelSource, effectiveDrillKinds, t2sEnabled) {
            val src = drillNovelSource ?: return@remember null
            val rawMatrix = extractNovelExploreMatrix(effectiveDrillKinds, t2sEnabled) ?: return@remember null
            // Keep partitions whose explore URLs map cleanly onto server-side search URLs (e.g. 全部 / 原创 / 日轻 / 韩轻)
            val validParts = rawMatrix.partitions.filter { (title, list) ->
                val clean = title.trim().uppercase()
                clean != "R18" && list.isNotEmpty() && buildMatrixSearchUrlOverride(src, list.first().second.url) != null
            }
            if (validParts.size < 2) null else rawMatrix.copy(partitions = validParts)
        }
        val activeServerPartIdx = if (drillNovelSource != null && novelController.searchServerOverrideSourceUrl == drillNovelSource.bookSourceUrl) {
            novelController.searchServerPartitionIdx.coerceIn(0, ((drillServerMatrix?.partitions?.size ?: 1) - 1).coerceAtLeast(0))
        } else {
            0
        }
        val activeServerSortIdx = if (drillNovelSource != null && novelController.searchServerOverrideSourceUrl == drillNovelSource.bookSourceUrl) {
            novelController.searchServerSortIdx.coerceIn(0, ((drillServerMatrix?.sortLabels?.size ?: 1) - 1).coerceAtLeast(0))
        } else {
            0
        }

        // ── Popover 4: Single-Source Search Drill-Down Sort (`排序`) ──
        val activeSortMode = flipHost.singleSearchSortModeState.value
        val searchSortItems = remember(
            drillNovelSource,
            drillServerMatrix,
            activeServerPartIdx,
            activeServerSortIdx,
            activeSortMode,
            haptics,
        ) {
            if (drillNovelSource != null && drillServerMatrix != null) {
                drillServerMatrix.sortLabels.mapIndexed { sIdx, label ->
                    VitroGlassPopoverItem(
                        label = label,
                        icon = Icons.Rounded.SwapVert,
                        selected = activeServerSortIdx == sIdx,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val targetKindUrl = drillServerMatrix.partitions
                                .getOrNull(activeServerPartIdx)?.second
                                ?.getOrNull(sIdx)?.second?.url.orEmpty()
                            val overrideUrl = if (activeServerPartIdx == 0 && sIdx == 0) {
                                null
                            } else {
                                buildMatrixSearchUrlOverride(drillNovelSource, targetKindUrl)
                            }
                            flipHost.singleSearchSortModeState.value = SingleSearchSortMode.Default
                            flipHost.singleSearchServerSortActiveState.value = sIdx != 0
                            novelController.reloadSingleSourceSearch(
                                sourceUrl = drillNovelSource.bookSourceUrl,
                                partitionIdx = activeServerPartIdx,
                                sortIdx = sIdx,
                                searchUrlOverride = overrideUrl,
                            )
                            flipHost.showSearchSortMenuState.value = false
                        },
                    )
                }
            } else {
                SingleSearchSortMode.entries.map { mode ->
                    VitroGlassPopoverItem(
                        label = mode.label,
                        icon = Icons.Rounded.SwapVert,
                        selected = activeSortMode == mode,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            flipHost.singleSearchSortModeState.value = mode
                            flipHost.showSearchSortMenuState.value = false
                        },
                    )
                }
            }
        }
        VitroGlassPopoverMenu(
            visible = showSearchSortNow,
            anchorBoundsInRoot = flipHost.modeAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = searchSortItems,
            palette = palette,
            onDismiss = { flipHost.showSearchSortMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 206.dp,
            anchorCornerDp = 22.dp,
            anchorContent = topRightCapsuleAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            onPresentingChanged = {
                searchSortPopoverPresenting = it
                publishRightAnchorState()
            },
            onOrbVisibilityChanged = {
                searchSortOrbVisibility = it
                publishRightAnchorState()
            },
        )

        // ── Popover 5: Single-Source Search Drill-Down Filter & Category (`筛选分类`) ──
        val activeStatusFilter = flipHost.singleSearchStatusFilterState.value
        val activeEngineFilter = flipHost.singleSearchEngineFilterState.value
        val activeTagFilter = flipHost.singleSearchTagFilterState.value
        val hasAnyFilter = flipHost.hasActiveSingleSearchFilter
        val drillFacets = remember(activeSingleSearchComics, novelController.novelBySummaryKey.size) {
            extractSingleSearchFilterFacets(
                comics = activeSingleSearchComics,
                novelByKey = novelController.novelBySummaryKey,
            )
        }
        val isCoverlessDrillNow = isNovelBrowseNow &&
            drillServerMatrix == null &&
            activeSingleSearchComics.isNotEmpty() &&
            activeSingleSearchComics.count { it.cover.isNotBlank() } * 4 < activeSingleSearchComics.size
        val searchFilterItems = remember(
            drillNovelSource,
            drillServerMatrix,
            activeServerPartIdx,
            activeServerSortIdx,
            drillFacets,
            activeStatusFilter,
            activeEngineFilter,
            activeTagFilter,
            hasAnyFilter,
            isCoverlessDrillNow,
            viewMode,
            t2sEnabled,
            haptics,
        ) {
            buildList {
                if (drillNovelSource != null && drillServerMatrix != null) {
                    // Server-side partition filter (e.g. ESJ Zone: 全部 / 原创 / 日轻 / 韩轻)
                    drillServerMatrix.partitions.forEachIndexed { pIdx, (partTitle, partKinds) ->
                        add(
                            VitroGlassPopoverItem(
                                label = partTitle.displayAppZh(t2sEnabled),
                                icon = Icons.Rounded.GridView,
                                selected = activeServerPartIdx == pIdx,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val targetKindUrl = partKinds.getOrNull(activeServerSortIdx)?.second?.url
                                        ?: partKinds.first().second.url
                                    val overrideUrl = if (pIdx == 0 && activeServerSortIdx == 0) {
                                        null
                                    } else {
                                        buildMatrixSearchUrlOverride(drillNovelSource, targetKindUrl)
                                    }
                                    flipHost.singleSearchServerFilterActiveState.value = pIdx != 0
                                    novelController.reloadSingleSourceSearch(
                                        sourceUrl = drillNovelSource.bookSourceUrl,
                                        partitionIdx = pIdx,
                                        sortIdx = activeServerSortIdx,
                                        searchUrlOverride = overrideUrl,
                                    )
                                    flipHost.showSearchFilterMenuState.value = false
                                },
                            ),
                        )
                    }
                }
                if (hasAnyFilter && drillServerMatrix == null) {
                    add(
                        VitroGlassPopoverItem(
                            label = "清除全部筛选",
                            icon = Icons.Rounded.Tune,
                            selected = false,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                flipHost.singleSearchStatusFilterState.value = null
                                flipHost.singleSearchEngineFilterState.value = null
                                flipHost.singleSearchTagFilterState.value = null
                                flipHost.showSearchFilterMenuState.value = false
                            },
                        ),
                    )
                }
                if (drillFacets.statuses.isNotEmpty()) {
                    add(
                        VitroGlassPopoverItem(
                            label = if (activeStatusFilter != null) "类型 · $activeStatusFilter" else "连载类型",
                            icon = Icons.Rounded.GridView,
                            selected = activeStatusFilter != null,
                            subItems = buildList {
                                add(
                                    VitroGlassPopoverItem(
                                        label = "全部",
                                        selected = activeStatusFilter == null,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            flipHost.singleSearchStatusFilterState.value = null
                                            flipHost.showSearchFilterMenuState.value = false
                                        },
                                    ),
                                )
                                drillFacets.statuses.forEach { (st, _) ->
                                    add(
                                        VitroGlassPopoverItem(
                                            label = st,
                                            selected = activeStatusFilter == st,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                flipHost.singleSearchStatusFilterState.value = st
                                                flipHost.showSearchFilterMenuState.value = false
                                            },
                                        ),
                                    )
                                }
                            },
                        ),
                    )
                }
                if (drillFacets.engines.isNotEmpty()) {
                    add(
                        VitroGlassPopoverItem(
                            label = if (activeEngineFilter != null) "翻译 · $activeEngineFilter" else "翻译引擎",
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            selected = activeEngineFilter != null,
                            subItems = buildList {
                                add(
                                    VitroGlassPopoverItem(
                                        label = "全部",
                                        selected = activeEngineFilter == null,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            flipHost.singleSearchEngineFilterState.value = null
                                            flipHost.showSearchFilterMenuState.value = false
                                        },
                                    ),
                                )
                                drillFacets.engines.forEach { (eng, _) ->
                                    add(
                                        VitroGlassPopoverItem(
                                            label = eng,
                                            selected = activeEngineFilter == eng,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                flipHost.singleSearchEngineFilterState.value = eng
                                                flipHost.showSearchFilterMenuState.value = false
                                            },
                                        ),
                                    )
                                }
                            },
                        ),
                    )
                }
                if (drillFacets.ratings.isNotEmpty()) {
                    val activeRatingNow = activeTagFilter?.takeIf { r -> drillFacets.ratings.any { it.first == r } }
                    add(
                        VitroGlassPopoverItem(
                            label = if (activeRatingNow != null) "分级 · $activeRatingNow" else "内容分级",
                            icon = Icons.Rounded.Tune,
                            selected = activeRatingNow != null,
                            subItems = buildList {
                                add(
                                    VitroGlassPopoverItem(
                                        label = "全部",
                                        selected = activeRatingNow == null,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (activeRatingNow != null) flipHost.singleSearchTagFilterState.value = null
                                            flipHost.showSearchFilterMenuState.value = false
                                        },
                                    ),
                                )
                                drillFacets.ratings.forEach { (rat, _) ->
                                    add(
                                        VitroGlassPopoverItem(
                                            label = rat,
                                            selected = activeTagFilter == rat,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                flipHost.singleSearchTagFilterState.value = rat
                                                flipHost.showSearchFilterMenuState.value = false
                                            },
                                        ),
                                    )
                                }
                            },
                        ),
                    )
                }
                if (!isCoverlessDrillNow) {
                    add(
                        VitroGlassPopoverItem(
                            label = "视图样式",
                            icon = if (viewMode == OnlineComicViewMode.Grid3) {
                                Icons.Rounded.GridView
                            } else {
                                Icons.AutoMirrored.Rounded.ViewList
                            },
                            subItems = listOf(
                                VitroGlassPopoverItem(
                                    label = "三列网格",
                                    icon = Icons.Rounded.GridView,
                                    selected = viewMode == OnlineComicViewMode.Grid3,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        flipHost.setViewMode(OnlineComicViewMode.Grid3)
                                    },
                                ),
                                VitroGlassPopoverItem(
                                    label = "列表视图",
                                    icon = Icons.AutoMirrored.Rounded.ViewList,
                                    selected = viewMode == OnlineComicViewMode.List,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        flipHost.setViewMode(OnlineComicViewMode.List)
                                    },
                                ),
                            ),
                        ),
                    )
                }
                if (isEmpty()) {
                    add(
                        VitroGlassPopoverItem(
                            label = "当前结果暂无可用分类",
                            icon = Icons.Rounded.Tune,
                            selected = false,
                            onClick = { flipHost.showSearchFilterMenuState.value = false },
                        ),
                    )
                }
            }
        }
        VitroGlassPopoverMenu(
            visible = showSearchFilterNow,
            anchorBoundsInRoot = flipHost.moreAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = searchFilterItems,
            palette = palette,
            onDismiss = { flipHost.showSearchFilterMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 216.dp,
            anchorCornerDp = 22.dp,
            anchorContent = topRightCapsuleAnchorContent,
            anchorPortal = sharedTopChromeHost?.rightForegroundPortal,
            onPresentingChanged = {
                searchFilterPopoverPresenting = it
                publishRightAnchorState()
            },
            onOrbVisibilityChanged = {
                searchFilterOrbVisibility = it
                publishRightAnchorState()
            },
        )
    }

    // ── Legado Book Source Quick Login / WebView Cookie Sheet ──
    LegadoSourceLoginDialog(
        visible = novelLoginDialogSource != null,
        source = novelLoginDialogSource,
        repo = novelController.repo,
        palette = palette,
        backdrop = effectivePopoverBackdrop,
        onLoginSuccess = {
            val currentUrl = (novelLoginDialogSource ?: activeNovelSource)?.bookSourceUrl
            val latestSrc = currentUrl?.let { novelController.repo.findSource(it) }
                ?: novelController.repo.sources.value.firstOrNull { it.bookSourceUrl == novelController.selectedSourceUrl }
                ?: activeNovelSource
            onDismissNovelLoginDialog()
            if (latestSrc != null) {
                novelController.reloadExploreAndKinds(latestSrc, forceRefresh = true)
            }
        },
        onLoginStateCleared = {
            val srcToReload = novelLoginDialogSource ?: activeNovelSource
            if (srcToReload != null) {
                novelController.reloadExploreAndKinds(srcToReload, forceRefresh = true)
            }
        },
        onSourceUrlUpdated = { updatedSrc ->
            onOpenNovelLoginDialog(updatedSrc)
            novelController.selectSource(updatedSrc.bookSourceUrl)
            onNovelSourceOrKindResetToFirstPage()
            novelController.reloadExploreAndKinds(updatedSrc, forceRefresh = true)
        },
        onDismiss = onDismissNovelLoginDialog,
    )
}
