package com.squartor.reader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
import com.squartor.reader.comic.VeneraSearchOptionGroup
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverPlacement
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.scrollEdgeVeil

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
    effectivePopoverBackdrop: GlassSceneBackdrop?,
    enabledSources: List<VeneraSourceRecord>,
    explorableSources: List<VeneraSourceRecord>,
    selectedSourceKey: String?,
    selectedSource: VeneraSourceRecord?,
    activeExploreSource: VeneraSourceRecord?,
    activeTagCategory: ActiveTagCategoryState?,
    explorePage: Int,
    exploreLoadedMaxPage: Int = explorePage,
    exploreBundledEndPage: Int = explorePage,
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
    singleSearchPage: Int = 1,
    singleSearchHasMore: Boolean = false,
    onSingleSearchGoToPage: (Int) -> Unit = {},
    activeComicSearchOptions: List<String?> = emptyList(),
    onApplyComicSearchOptions: (sourceKey: String, options: List<String?>, isDefault: Boolean) -> Unit = { _, _, _ -> },
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val readingStyle = com.squartor.reader.ui.glass.LocalReadingStyle.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val fullMiniDockRect = sharedTopChromeHost?.tab0MiniDockFullRect?.takeIf { !it.isEmpty }
    val miniDockPortal = sharedTopChromeHost?.tab0MiniDockForegroundPortal
    // Match resting UnifiedFloatingBottomMiniDock's Light-Mode clean porcelain veil (`0.28f` over base tint)
    // bit-for-bit so expanding & collapsing Page Jump / Category popovers have zero brightness or contrast snap!
    val discoveryMiniDockAnchorTint = remember(isDark, readingStyle.glassBlurLevel) {
        resolveDiscoveryMiniDockAnchorTint(isDark = isDark, blurLevel = readingStyle.glassBlurLevel)
    }

    // ── Popover 0: Center Page-Jump Popover — pure neutral Liquid Glass (shared across Discover & Single-Source Search!) ──
    val isNovelBrowseNow = browseMode == OnlineBrowseMode.LightNovel
    val isSingleSearchDrillNow = flipHost?.isSingleSearchDrillDownState?.value == true
    val activeJumpPage = when {
        isSingleSearchDrillNow -> singleSearchPage
        isNovelBrowseNow -> if (isContinuousScrollFlow) novelController.continuousVisiblePage else novelController.explorePage
        else -> {
            val cat = activeTagCategory?.takeIf { !searchExpanded }
            if (cat != null) {
                if (isContinuousScrollFlow) continuousTagPage else cat.page
            } else {
                explorePage
            }
        }
    }
    val activeLoadedMaxPage = when {
        isSingleSearchDrillNow -> singleSearchPage
        isNovelBrowseNow -> novelController.explorePage
        else -> activeTagCategory?.takeIf { !searchExpanded }?.page ?: exploreLoadedMaxPage
    }
    val activeBundledEndPage = when {
        isSingleSearchDrillNow -> singleSearchPage
        isNovelBrowseNow -> novelController.exploreBundledEndPage.coerceAtLeast(activeJumpPage)
        else -> activeTagCategory?.takeIf { !searchExpanded }?.bundledEndPage?.coerceAtLeast(activeJumpPage)
            ?: exploreBundledEndPage.coerceAtLeast(activeJumpPage)
    }
    val activeNextRemotePage = if (isSingleSearchDrillNow) {
        activeJumpPage + 1
    } else {
        resolveNextExploreRemotePage(
            currentPage = activeJumpPage,
            bundledEndPage = activeBundledEndPage,
            isContinuousScroll = isContinuousScrollFlow,
        )
    }
    val activeJumpMaxPage = when {
        isSingleSearchDrillNow -> if (singleSearchHasMore) null else activeJumpPage
        isNovelBrowseNow -> null
        else -> activeTagCategory?.takeIf { !searchExpanded }?.maxPage ?: exploreMaxPage
    }
    val pageJumpItems = remember(
        browseMode,
        isSingleSearchDrillNow,
        singleSearchPage,
        singleSearchHasMore,
        activeJumpPage,
        activeLoadedMaxPage,
        activeBundledEndPage,
        activeNextRemotePage,
        activeJumpMaxPage,
        isContinuousScrollFlow,
        activeExploreSource?.key,
        activeTagCategory?.category,
        activeTagCategory?.selectedOptions,
        activeNovelSource?.bookSourceUrl,
        novelController.activeKind?.title,
        expandedSearchSourceKey,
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
            if (isSingleSearchDrillNow) {
                if (targetP != activeJumpPage) {
                    onSingleSearchGoToPage(targetP)
                }
            } else if (targetP != activeJumpPage || (isContinuousScrollFlow && targetP == 1)) {
                onGoToPage(targetP)
            }
        }
        val hasNextPage = if (isSingleSearchDrillNow) {
            singleSearchHasMore
        } else {
            knownMax == null || activeBundledEndPage < knownMax
        }
        buildList {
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
            if (activeJumpPage > 1) {
                add(
                    VitroGlassPopoverItem(
                        label = "上一页",
                        selected = false,
                        tint = accentOnGlass,
                        onClick = { jumpToPage(activeJumpPage - 1) },
                    ),
                )
            }
            if (hasNextPage) {
                add(
                    VitroGlassPopoverItem(
                        label = "下一页",
                        selected = false,
                        tint = accentOnGlass,
                        onClick = { jumpToPage(activeNextRemotePage) },
                    ),
                )
            }
        }
    }
    VitroGlassPopoverMenu(
        visible = showPageJumpMenu,
        anchorBoundsInRoot = fullMiniDockRect ?: pageJumpAnchorRect,
        items = pageJumpItems,
        palette = palette,
        onDismiss = onDismissPageJumpMenu,
        backdrop = effectivePopoverBackdrop,
        width = 176.dp,
        anchorCornerDp = 22.dp,
        anchorContent = null,
        anchorPortal = if (fullMiniDockRect != null) miniDockPortal else null,
        tintOverride = Color.Unspecified,
        anchorTintOverride = discoveryMiniDockAnchorTint,
        placement = VitroPopoverPlacement.CoverAnchor,
        opening = LiquidGlassPopupOpening.Grow,
        onPresentingChanged = onPageJumpPresentingChanged,
        onOrbVisibilityChanged = onPageJumpAnchorVisibilityChanged,
    )

    // ── Popover 0B: Left Category & Ranking Liquid Glass Panel (full-width Grow bloom directly from Mini-Dock) ──
    val categoryTargetSource = activeExploreSource ?: selectedSource ?: enabledSources.firstOrNull()
    val hasCategoryTarget = if (isNovelBrowseNow) activeNovelSource != null else categoryTargetSource != null
    val categoryPanelVisibleNow = showCategoryPanel && !searchExpanded && hasCategoryTarget
    // Aggregate presenting & anchor visibility across BOTH Mini-Dock category-slot panels (Category/Ranking +
    // Single-Search Filter) so Panel #2's idle `visible = false` SideEffect NEVER clobbers Panel #1's `0f`
    // anchor visibility when switching `月 / 综合` inside the open Category/Ranking panel!
    var categoryPanelLocalPresenting by remember { mutableStateOf(false) }
    var categoryPanelLocalOrbVis by remember { mutableFloatStateOf(1f) }
    var searchFilterPopoverPresenting by remember { mutableStateOf(false) }
    var searchFilterOrbVisibility by remember { mutableFloatStateOf(1f) }
    fun publishCategoryAnchorState() {
        val searchFilterOpen = flipHost?.showSearchFilterMenuState?.value == true
        onCategoryPanelPresentingChanged(
            categoryPanelVisibleNow || categoryPanelLocalPresenting ||
                searchFilterOpen || searchFilterPopoverPresenting,
        )
        onCategoryAnchorVisibilityChanged(
            minOf(categoryPanelLocalOrbVis, searchFilterOrbVisibility),
        )
    }
    SideEffect {
        publishCategoryAnchorState()
    }
    VitroGlassMorphingPanel(
        visible = categoryPanelVisibleNow,
        anchorBoundsInRoot = fullMiniDockRect ?: categoryAnchorRect,
        palette = palette,
        onDismiss = onDismissCategoryPanel,
        backdrop = effectivePopoverBackdrop,
        horizontalMarginDp = 16.dp,
        anchorCornerDp = 22.dp,
        panelCornerDp = 28.dp,
        opening = LiquidGlassPopupOpening.Grow,
        anchorContent = null,
        anchorPortal = if (fullMiniDockRect != null) miniDockPortal else null,
        tintOverride = appleCategorySheetShellTint(palette.isLight),
        anchorTintOverride = discoveryMiniDockAnchorTint,
        scrimAlpha = 0f,
        onPresentingChanged = {
            categoryPanelLocalPresenting = it
            publishCategoryAnchorState()
        },
        onOrbVisibilityChanged = {
            categoryPanelLocalOrbVis = it
            publishCategoryAnchorState()
        },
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
                    onDismiss = onDismissCategoryPanel,
                    onSelectKind = { idx ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        novelController.selectKind(idx, nSrc)
                        onNovelSourceOrKindResetToFirstPage()
                    },
                    onSelectKindKeepOpen = { idx ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        novelController.selectKind(idx, nSrc)
                        onNovelSourceOrKindResetToFirstPage()
                    },
                    webFilterState = novelController.webFilterState,
                    onUpdateWebFilter = { next, ensureKindIdx ->
                        if (ensureKindIdx != null) {
                            novelController.selectedKindIdx = ensureKindIdx
                        }
                        novelController.updateWebFilter(next, nSrc)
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
                    activeCategory = if (!searchExpanded) activeTagCategory else null,
                    palette = palette,
                    accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f),
                    onDismiss = onDismissCategoryPanel,
                    onSelectDefaultExplore = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectDefaultExplore()
                    },
                    onSelectRankingWithOptions = { rankingItem, isDedicated, selectedOpts ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectRankingWithOptions(src, rankingItem, isDedicated, selectedOpts)
                    },
                    onSelectCategoryItem = { item, selectedOpts ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCategoryItem(src, item, selectedOpts)
                    },
                )
            }
        }
    }

    // ── Popover 1: Top-Left `[ • 漫画/轻小说 | <当前书源> ⌄ ]` Finger-Tracking Liquid Glass Source Switcher! ──
    if (flipHost != null) {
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

        // Separate presenting/orbVis tracking for Mode, More, and Single-Search Sort popovers
        var modePopoverPresenting by remember { mutableStateOf(false) }
        var morePopoverPresenting by remember { mutableStateOf(false) }
        var searchSortPopoverPresenting by remember { mutableStateOf(false) }
        var modeOrbVisibility by remember { mutableFloatStateOf(1f) }
        var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
        var searchSortOrbVisibility by remember { mutableFloatStateOf(1f) }
        val showModeNow = flipHost.showModeMenuState.value
        val showMoreNow = flipHost.showMoreMenuState.value
        val showSearchSortNow = flipHost.showSearchSortMenuState.value
        val showSearchFilterNow = flipHost.showSearchFilterMenuState.value
        fun publishRightAnchorState() {
            val modeOpen = flipHost.showModeMenuState.value
            val moreOpen = flipHost.showMoreMenuState.value
            flipHost.rightActionMenuPresentingState.value = modeOpen || modePopoverPresenting ||
                moreOpen || morePopoverPresenting
            flipHost.rightActionMenuOrbVisState.floatValue = minOf(modeOrbVisibility, moreOrbVisibility)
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
                    browseMode == OnlineBrowseMode.LightNovel -> Icons.AutoMirrored.Rounded.MenuBook
                    else -> Icons.Rounded.Extension
                }
                val slots = buildList {
                    add(slot1Icon to slot1Tint)
                    if (!isSingleDrillAnchor && bothExtensionsAnchor) {
                        add(slot2Icon to palette.text)
                    }
                    add(Icons.Rounded.MoreHoriz to palette.text)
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
        // Apple HIG `.displayInline` inline-grouped menu (1:1 unified with Shelf top-right `···`).
        val moreMenuItems = remember(viewMode, feedBrowseFlow, isCoverlessNovelFeedNow, haptics) {
            buildList {
                if (!isCoverlessNovelFeedNow) {
                    add(
                        VitroGlassPopoverItem(
                            label = "三列网格",
                            icon = Icons.Rounded.GridView,
                            selected = viewMode == OnlineComicViewMode.Grid3,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                flipHost.setViewMode(OnlineComicViewMode.Grid3)
                            },
                        ),
                    )
                    add(
                        VitroGlassPopoverItem(
                            label = "列表视图",
                            icon = Icons.AutoMirrored.Rounded.ViewList,
                            selected = viewMode == OnlineComicViewMode.List,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                flipHost.setViewMode(OnlineComicViewMode.List)
                            },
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
                OnlineFeedBrowseFlow.entries.forEachIndexed { idx, flow ->
                    val flowIcon = when (flow) {
                        OnlineFeedBrowseFlow.Paged -> Icons.Rounded.AutoStories
                        OnlineFeedBrowseFlow.ContinuousScroll -> Icons.Rounded.ViewStream
                    }
                    add(
                        VitroGlassPopoverItem(
                            label = flow.label,
                            icon = flowIcon,
                            selected = feedBrowseFlow == flow,
                            sectionBreakBefore = idx == 0,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                flipHost.setFeedBrowseFlow(flow)
                            },
                        ),
                    )
                }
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
        val drillComicSource = remember(isNovelBrowseNow, expandedSearchSourceKey, enabledSources) {
            if (isNovelBrowseNow || expandedSearchSourceKey.isNullOrBlank()) {
                null
            } else {
                enabledSources.firstOrNull { it.key == expandedSearchSourceKey }
            }
        }
        val comicSearchGroups = remember(drillComicSource) {
            drillComicSource?.searchOptions?.filter { it.options.isNotEmpty() }.orEmpty()
        }
        val defaultComicSearchOptions = remember(comicSearchGroups) {
            resolveDefaultComicSearchOptions(comicSearchGroups)
        }
        val effectiveComicSearchOptions = remember(activeComicSearchOptions, defaultComicSearchOptions) {
            if (activeComicSearchOptions.size == defaultComicSearchOptions.size && defaultComicSearchOptions.isNotEmpty()) {
                activeComicSearchOptions
            } else {
                defaultComicSearchOptions
            }
        }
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

        // ── Popover 5: Single-Source Search Drill-Down Filter Sheet (1:1 Discover real source schema; ZERO fabricated facets!) ──
        val drillWebKinds = remember(effectiveDrillKinds) {
            val apiEntries = effectiveDrillKinds.mapIndexedNotNull { idx, kind ->
                if (isNovelWebApiKind(kind)) idx to kind else null
            }
            if (!isNovelWebFilterableGroup(apiEntries)) {
                emptyList()
            } else {
                apiEntries.map { it.second }
            }
        }
        var searchWebKindIdx by remember(drillNovelSource?.bookSourceUrl, submittedQuery) {
            androidx.compose.runtime.mutableIntStateOf(0)
        }
        var searchWebFilter by remember(drillNovelSource?.bookSourceUrl, submittedQuery) {
            mutableStateOf(NovelWebFilterState())
        }
        fun buildNovelWebFilterSummary(kindIdx: Int, filter: NovelWebFilterState): String? {
            val labels = ArrayList<String>(5)
            when (filter.type) {
                1 -> labels.add("连载中")
                2 -> labels.add("已完结")
                3 -> labels.add("短篇")
            }
            when (filter.level) {
                1 -> labels.add("一般向")
                2 -> labels.add("R18")
            }
            when (filter.translate) {
                1 -> labels.add("GPT")
                2 -> labels.add("Sakura")
            }
            if (kindIdx > 0) {
                drillWebKinds.getOrNull(kindIdx)?.title?.displayAppZh(t2sEnabled)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { labels.add(it) }
            }
            when (filter.sort) {
                1 -> labels.add("按点击")
                2 -> labels.add("按相关")
            }
            return if (labels.isEmpty()) null else formatSingleSearchFilterSummary(labels)
        }
        fun buildComicSearchFilterSummary(options: List<String?>): String? {
            val labels = ArrayList<String>(comicSearchGroups.size)
            comicSearchGroups.forEachIndexed { idx, grp ->
                val cur = options.getOrNull(idx)
                val def = defaultComicSearchOptions.getOrNull(idx)
                if (cur == def || cur.isNullOrBlank()) return@forEachIndexed
                val grpType = grp.type.lowercase()
                if (grpType == "multi-select") {
                    val selectedVals = parseComicMultiSelectValues(cur)
                    val defVals = parseComicMultiSelectValues(def)
                    if (selectedVals == defVals) return@forEachIndexed
                    selectedVals.forEach { v ->
                        val text = grp.options.firstOrNull { it.value == v }?.text
                            ?.ifBlank { v }?.displayAppZh(t2sEnabled)?.trim()
                            ?: v.displayAppZh(t2sEnabled).trim()
                        if (text.isNotEmpty()) labels.add(text)
                    }
                } else {
                    val text = grp.options.firstOrNull { it.value == cur }?.text
                        ?.ifBlank { cur }?.displayAppZh(t2sEnabled)?.trim()
                        ?: cur.displayAppZh(t2sEnabled).trim()
                    if (text.isNotEmpty()) labels.add(text)
                }
            }
            return if (labels.isEmpty()) null else formatSingleSearchFilterSummary(labels)
        }
        fun buildNovelMatrixFilterSummary(partIdx: Int, sortIdx: Int): String? {
            val matrix = drillServerMatrix ?: return null
            val labels = ArrayList<String>(2)
            if (partIdx > 0) {
                matrix.partitions.getOrNull(partIdx)?.first?.displayAppZh(t2sEnabled)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { labels.add(it) }
            }
            if (sortIdx > 0) {
                matrix.sortLabels.getOrNull(sortIdx)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { labels.add(it) }
            }
            return if (labels.isEmpty()) null else formatSingleSearchFilterSummary(labels)
        }
        fun applyNovelWebSearchFilter(nextKindIdx: Int, nextFilter: NovelWebFilterState) {
            val src = drillNovelSource ?: return
            val safeIdx = nextKindIdx.coerceIn(0, (drillWebKinds.size - 1).coerceAtLeast(0))
            val baseKind = drillWebKinds.getOrNull(safeIdx) ?: return
            searchWebKindIdx = safeIdx
            searchWebFilter = nextFilter
            val isDefault = safeIdx == 0 && nextFilter == NovelWebFilterState()
            flipHost.singleSearchServerFilterActiveState.value = !isDefault
            flipHost.singleSearchServerSortActiveState.value = nextFilter.sort != 0
            flipHost.singleSearchServerFilterLabelState.value = if (isDefault) {
                null
            } else {
                buildNovelWebFilterSummary(safeIdx, nextFilter)
            }
            val overrideUrl = if (isDefault) {
                null
            } else {
                val filteredKind = applyNovelWebFilter(baseKind, nextFilter)
                val raw = filteredKind.url.trim()
                val optIdx = raw.indexOf(",{")
                val urlPartRaw = if (optIdx >= 0) raw.substring(0, optIdx) else raw
                val optTail = if (optIdx >= 0) raw.substring(optIdx) else ""
                val resolvedBase = if (urlPartRaw.startsWith("http://", ignoreCase = true) ||
                    urlPartRaw.startsWith("https://", ignoreCase = true)
                ) {
                    urlPartRaw
                } else {
                    val hostBase = src.bookSourceUrl.trim().trimEnd('/')
                    if (urlPartRaw.startsWith("/")) "$hostBase$urlPartRaw" else "$hostBase/$urlPartRaw"
                }
                val queryRx = Regex("""([?&])query=[^&]*""", RegexOption.IGNORE_CASE)
                val withQuery = if (queryRx.containsMatchIn(resolvedBase)) {
                    queryRx.replaceFirst(resolvedBase, "$1query={{key}}")
                } else {
                    val sep = if (resolvedBase.contains('?')) '&' else '?'
                    "$resolvedBase${sep}query={{key}}"
                }
                withQuery + optTail
            }
            novelController.reloadSingleSourceSearch(
                sourceUrl = src.bookSourceUrl,
                partitionIdx = safeIdx,
                sortIdx = nextFilter.sort,
                searchUrlOverride = overrideUrl,
            )
        }
        val hasAnyRealSearchFilterActive = flipHost.singleSearchServerFilterActiveState.value ||
            flipHost.singleSearchServerSortActiveState.value
        VitroGlassMorphingPanel(
            visible = showSearchFilterNow,
            anchorBoundsInRoot = fullMiniDockRect ?: categoryAnchorRect,
            palette = palette,
            onDismiss = { flipHost.showSearchFilterMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            horizontalMarginDp = 16.dp,
            anchorCornerDp = 22.dp,
            panelCornerDp = 28.dp,
            opening = LiquidGlassPopupOpening.Grow,
            anchorContent = null,
            anchorPortal = if (fullMiniDockRect != null) miniDockPortal else null,
            tintOverride = appleCategorySheetShellTint(palette.isLight),
            anchorTintOverride = discoveryMiniDockAnchorTint,
            scrimAlpha = 0f,
            onPresentingChanged = {
                searchFilterPopoverPresenting = it
                publishCategoryAnchorState()
            },
            onOrbVisibilityChanged = {
                searchFilterOrbVisibility = it
                publishCategoryAnchorState()
            },
        ) {
            val colors = rememberAppleCategorySheetColors(
                palette = palette,
                accentTint = if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f),
            )
            val hasComicSearchFilter = drillComicSource != null && comicSearchGroups.isNotEmpty()
            val hasWebFilter = drillNovelSource != null && drillWebKinds.size > 1
            val hasMatrixFilter = drillNovelSource != null && drillServerMatrix != null
            val filterScrollState = rememberScrollState()
            val filterOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
            Box(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 456.dp)
                        .clipToBounds()
                        .scrollEdgeVeil(
                            spec = ScrollEdgeTokens.TocSheet,
                            enableTop = filterScrollState.canScrollBackward,
                            enableBottom = filterScrollState.canScrollForward,
                            topFadeEndOverride = APPLE_SHEET_VEIL_TOP_END_DP,
                            enabled = true,
                        ),
                ) {
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (filterScrollState.maxValue > 0) filterOverscrollMod else Modifier)
                                .verticalScroll(filterScrollState)
                                .padding(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = APPLE_SHEET_CONTENT_TOP_PADDING_DP,
                                    bottom = 20.dp,
                                ),
                        ) {
                    if (hasComicSearchFilter) {
                        val targetSrc = drillComicSource
                        comicSearchGroups.forEachIndexed { grpIdx, grp ->
                            val grpType = grp.type.lowercase()
                            val currentRaw = effectiveComicSearchOptions.getOrNull(grpIdx)
                            val multiSet = if (grpType == "multi-select") {
                                parseComicMultiSelectValues(currentRaw)
                            } else {
                                emptySet()
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AppleSheetSectionLabel(
                                    text = grp.label.ifBlank { "选项 ${grpIdx + 1}" }.displayAppZh(t2sEnabled),
                                    colors = colors,
                                )
                                AppleCompactFilterPillRow(
                                    options = grp.options,
                                    isSelected = { opt ->
                                        when (grpType) {
                                            "multi-select" -> opt.value in multiSet
                                            else -> currentRaw == opt.value
                                        }
                                    },
                                    labelOf = { opt ->
                                        opt.text.ifBlank { opt.value }.displayAppZh(t2sEnabled)
                                    },
                                    colors = colors,
                                    onSelect = { opt ->
                                        val nextVal: String? = when (grpType) {
                                            "multi-select" -> {
                                                val updated = LinkedHashSet(multiSet)
                                                if (!updated.add(opt.value)) {
                                                    updated.remove(opt.value)
                                                }
                                                serializeComicMultiSelectValues(updated)
                                            }
                                            "dropdown" -> {
                                                if (currentRaw == opt.value && grp.defaultValue == null) null else opt.value
                                            }
                                            else -> opt.value
                                        }
                                        val nextList = effectiveComicSearchOptions.toMutableList()
                                        if (grpIdx in nextList.indices) {
                                            nextList[grpIdx] = nextVal
                                        }
                                        val isDefaultNow = nextList == defaultComicSearchOptions
                                        flipHost.singleSearchServerFilterActiveState.value = !isDefaultNow
                                        flipHost.singleSearchServerFilterLabelState.value = if (isDefaultNow) {
                                            null
                                        } else {
                                            buildComicSearchFilterSummary(nextList)
                                        }
                                        onApplyComicSearchOptions(targetSrc.key, nextList, isDefaultNow)
                                    },
                                )
                            }
                        }
                    } else if (hasWebFilter) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "来源", colors = colors)
                            AppleCompactFilterPillRow(
                                options = drillWebKinds.indices.toList(),
                                isSelected = { idx -> idx == searchWebKindIdx },
                                labelOf = { idx -> drillWebKinds[idx].title.displayAppZh(t2sEnabled) },
                                colors = colors,
                                onSelect = { idx -> applyNovelWebSearchFilter(idx, searchWebFilter) },
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "类型", colors = colors)
                            AppleCompactFilterPillRow(
                                options = listOf(0 to "全部", 1 to "连载中", 2 to "已完结", 3 to "短篇"),
                                isSelected = { it.first == searchWebFilter.type },
                                labelOf = { it.second },
                                colors = colors,
                                onSelect = { applyNovelWebSearchFilter(searchWebKindIdx, searchWebFilter.copy(type = it.first)) },
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "分级", colors = colors)
                            AppleCompactFilterPillRow(
                                options = listOf(0 to "全部", 1 to "一般向", 2 to "R18"),
                                isSelected = { it.first == searchWebFilter.level },
                                labelOf = { it.second },
                                colors = colors,
                                onSelect = { applyNovelWebSearchFilter(searchWebKindIdx, searchWebFilter.copy(level = it.first)) },
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "翻译", colors = colors)
                            AppleCompactFilterPillRow(
                                options = listOf(0 to "全部", 1 to "GPT", 2 to "Sakura"),
                                isSelected = { it.first == searchWebFilter.translate },
                                labelOf = { it.second },
                                colors = colors,
                                onSelect = { applyNovelWebSearchFilter(searchWebKindIdx, searchWebFilter.copy(translate = it.first)) },
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "排序", colors = colors)
                            AppleCompactFilterPillRow(
                                options = listOf(0 to "更新", 1 to "点击", 2 to "相关"),
                                isSelected = { it.first == searchWebFilter.sort },
                                labelOf = { it.second },
                                colors = colors,
                                onSelect = { applyNovelWebSearchFilter(searchWebKindIdx, searchWebFilter.copy(sort = it.first)) },
                            )
                        }
                    } else if (hasMatrixFilter) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleSheetSectionLabel(text = "分区", colors = colors)
                            AppleCompactFilterPillRow(
                                options = drillServerMatrix.partitions.indices.toList(),
                                isSelected = { pIdx -> activeServerPartIdx == pIdx },
                                labelOf = { pIdx -> drillServerMatrix.partitions[pIdx].first.displayAppZh(t2sEnabled) },
                                colors = colors,
                                onSelect = { pIdx ->
                                    val partKinds = drillServerMatrix.partitions[pIdx].second
                                    val targetKindUrl = partKinds.getOrNull(activeServerSortIdx)?.second?.url
                                        ?: partKinds.first().second.url
                                    val overrideUrl = if (pIdx == 0 && activeServerSortIdx == 0) {
                                        null
                                    } else {
                                        buildMatrixSearchUrlOverride(drillNovelSource, targetKindUrl)
                                    }
                                    flipHost.singleSearchServerFilterActiveState.value = pIdx != 0
                                    flipHost.singleSearchServerFilterLabelState.value =
                                        buildNovelMatrixFilterSummary(pIdx, activeServerSortIdx)
                                    novelController.reloadSingleSourceSearch(
                                        sourceUrl = drillNovelSource.bookSourceUrl,
                                        partitionIdx = pIdx,
                                        sortIdx = activeServerSortIdx,
                                        searchUrlOverride = overrideUrl,
                                    )
                                },
                            )
                        }
                        if (drillServerMatrix.sortLabels.isNotEmpty()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AppleSheetSectionLabel(text = "排序", colors = colors)
                                AppleCompactFilterPillRow(
                                    options = drillServerMatrix.sortLabels.indices.toList(),
                                    isSelected = { sIdx -> activeServerSortIdx == sIdx },
                                    labelOf = { sIdx -> drillServerMatrix.sortLabels[sIdx] },
                                    colors = colors,
                                    onSelect = { sIdx ->
                                        val targetKindUrl = drillServerMatrix.partitions
                                            .getOrNull(activeServerPartIdx)?.second
                                            ?.getOrNull(sIdx)?.second?.url.orEmpty()
                                        val overrideUrl = if (activeServerPartIdx == 0 && sIdx == 0) {
                                            null
                                        } else {
                                            buildMatrixSearchUrlOverride(drillNovelSource, targetKindUrl)
                                        }
                                        flipHost.singleSearchServerSortActiveState.value = sIdx != 0
                                        flipHost.singleSearchServerFilterLabelState.value =
                                            buildNovelMatrixFilterSummary(activeServerPartIdx, sIdx)
                                        novelController.reloadSingleSourceSearch(
                                            sourceUrl = drillNovelSource.bookSourceUrl,
                                            partitionIdx = activeServerPartIdx,
                                            sortIdx = sIdx,
                                            searchUrlOverride = overrideUrl,
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "当前书源搜索无额外筛选条件",
                            color = colors.textMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        )
                    }
                        }
                    }
                }

                AppleSheetFloatingHeaderOverlay(
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (hasAnyRealSearchFilterActive) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .height(30.dp)
                                    .then(
                                        if (!colors.isDark) {
                                            Modifier.shadow(
                                                elevation = 1.5.dp,
                                                shape = CircleShape,
                                                ambientColor = Color.Black.copy(alpha = 0.06f),
                                                spotColor = Color.Black.copy(alpha = 0.10f),
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clip(CircleShape)
                                    .background(colors.closeBg, CircleShape)
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (hasComicSearchFilter) {
                                            val targetSrc = drillComicSource
                                            flipHost.singleSearchServerFilterActiveState.value = false
                                            flipHost.singleSearchServerFilterLabelState.value = null
                                            onApplyComicSearchOptions(targetSrc.key, defaultComicSearchOptions, true)
                                        } else if (hasWebFilter) {
                                            applyNovelWebSearchFilter(0, NovelWebFilterState())
                                        } else if (hasMatrixFilter) {
                                            flipHost.singleSearchServerFilterActiveState.value = false
                                            flipHost.singleSearchServerSortActiveState.value = false
                                            flipHost.singleSearchServerFilterLabelState.value = null
                                            novelController.reloadSingleSourceSearch(
                                                sourceUrl = drillNovelSource.bookSourceUrl,
                                                partitionIdx = 0,
                                                sortIdx = 0,
                                                searchUrlOverride = null,
                                            )
                                        }
                                    }
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    text = "重置",
                                    color = colors.accentTint,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                            }
                        }
                        Text(
                            text = "筛选",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.align(Alignment.Center),
                        )
                        AppleSheetCloseButton(
                            colors = colors,
                            onClick = { flipHost.showSearchFilterMenuState.value = false },
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        }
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

internal fun resolveDefaultComicSearchOptions(groups: List<VeneraSearchOptionGroup>): List<String?> =
    groups.map { grp ->
        when (grp.type.lowercase()) {
            "multi-select" -> {
                val def = grp.defaultValue?.trim()
                if (!def.isNullOrEmpty() && def.startsWith("[")) def else "[]"
            }
            "dropdown" -> grp.defaultValue
            else -> grp.defaultValue ?: grp.options.firstOrNull()?.value.orEmpty()
        }
    }

internal fun parseComicMultiSelectValues(raw: String?): Set<String> {
    val trimmed = raw?.trim().orEmpty()
    if (!trimmed.startsWith("[")) return emptySet()
    return runCatching {
        val arr = org.json.JSONArray(trimmed)
        buildSet {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i, "")
                if (v.isNotEmpty()) add(v)
            }
        }
    }.getOrDefault(emptySet())
}

internal fun serializeComicMultiSelectValues(values: Set<String>): String =
    org.json.JSONArray().apply { values.forEach { put(it) } }.toString()

/**
 * Formats active single-source search filter labels for the compact left slot of the bottom
 * Mini-Dock (Scheme A):
 * - 0 active filters -> `"筛选"`
 * - 1 active filter  -> exact filter label (capped cleanly at ~5.5 CJK visual units)
 * - >= 2 filters     -> `"<primary> +N"` (prefers the first concise label <= 4 CJK units so e.g.
 *   `[kakuyomu, 连载中, 一般向, 按点击]` displays as `"连载中 +3"` without clipping).
 */
internal fun formatSingleSearchFilterSummary(activeLabels: List<String>): String {
    val clean = activeLabels.map { it.trim() }.filter { it.isNotEmpty() }
    if (clean.isEmpty()) return "筛选"
    fun visualUnits(s: String): Float {
        var u = 0f
        for (ch in s) {
            u += if (ch.code > 0x7F) 1f else 0.56f
        }
        return u
    }
    fun compactToken(s: String, maxUnits: Float): String {
        if (visualUnits(s) <= maxUnits) return s
        val sb = StringBuilder()
        var acc = 0f
        for (ch in s) {
            val w = if (ch.code > 0x7F) 1f else 0.56f
            if (acc + w > maxUnits - 0.5f) break
            sb.append(ch)
            acc += w
        }
        return if (sb.isEmpty()) s.take(1) else "$sb…"
    }
    if (clean.size == 1) {
        return compactToken(clean[0], maxUnits = 5.5f)
    }
    val extra = clean.size - 1
    val primary = clean.firstOrNull { visualUnits(it) <= 4.0f } ?: clean[0]
    return "${compactToken(primary, maxUnits = 3.8f)} +$extra"
}
