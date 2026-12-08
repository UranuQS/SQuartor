package com.squartor.reader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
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
        "第 $activeJumpPage / $activeJumpMaxPage 页"
    } else {
        "第 $activeJumpPage 页"
    }
    val pageJumpAnchorContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(36.dp)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = pageJumpAnchorLabel,
                color = accentOnGlass,
                style = opticalCenteredButtonTextStyle(13.sp, FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = accentOnGlass.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = showPageJumpMenu,
        anchorBoundsInRoot = pageJumpAnchorRect,
        items = pageJumpItems,
        palette = palette,
        onDismiss = onDismissPageJumpMenu,
        backdrop = effectivePopoverBackdrop,
        width = 176.dp,
        anchorCornerDp = 18.dp,
        anchorContent = pageJumpAnchorContent,
        tintOverride = Color.Unspecified,
        onPresentingChanged = onPageJumpPresentingChanged,
        onOrbVisibilityChanged = onPageJumpAnchorVisibilityChanged,
    )

    // ── Popover 0B: Left Category & Ranking High-Frost Liquid Glass Morphing Panel (Scheme A: 0 extra grid rows!) ──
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
    val categoryAnchorTint = if (categoryAnchorIsActive) {
        if (palette.isLight) palette.accentText else lerpColor(palette.primarySoft, Color.White, 0.22f)
    } else {
        if (palette.isLight) Color(0xFF1F232C) else Color(0xFFF2F4FA)
    }
    val categoryAnchorContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(38.dp)
                .padding(horizontal = 6.dp),
        ) {
            Icon(
                imageVector = if (categoryAnchorIsRanking) Icons.Rounded.LocalFireDepartment else Icons.Rounded.GridView,
                contentDescription = null,
                tint = categoryAnchorTint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = categoryAnchorLabel,
                color = categoryAnchorTint,
                style = opticalCenteredButtonTextStyle(
                    13.sp,
                    if (categoryAnchorIsActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = categoryAnchorTint.copy(alpha = 0.72f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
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
        horizontalMarginDp = 20.dp,
        anchorCornerDp = 18.dp,
        panelCornerDp = 24.dp,
        anchorContent = categoryAnchorContent,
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
        val combinedRightPresenting = showModeNow || modePopoverPresenting ||
            showMoreNow || morePopoverPresenting ||
            showSearchSortNow || searchSortPopoverPresenting ||
            showSearchFilterNow || searchFilterPopoverPresenting
        val combinedRightOrbVis = minOf(
            if (showModeNow) 0f else modeOrbVisibility,
            if (showMoreNow) 0f else moreOrbVisibility,
            if (showSearchSortNow) 0f else searchSortOrbVisibility,
            if (showSearchFilterNow) 0f else searchFilterOrbVisibility,
        )
        SideEffect {
            flipHost.rightActionMenuPresentingState.value = combinedRightPresenting
            flipHost.rightActionMenuOrbVisState.floatValue = combinedRightOrbVis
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
        VitroGlassPopoverMenu(
            visible = showModeNow,
            anchorBoundsInRoot = flipHost.modeAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = modeMenuItems,
            palette = palette,
            onDismiss = { flipHost.showModeMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 184.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = Icons.AutoMirrored.Rounded.MenuBook,
            anchorIconSize = 19.dp,
            onPresentingChanged = { modePopoverPresenting = it },
            onOrbVisibilityChanged = { modeOrbVisibility = it },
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
            anchorIcon = Icons.Rounded.MoreHoriz,
            anchorIconSize = 19.dp,
            onPresentingChanged = { morePopoverPresenting = it },
            onOrbVisibilityChanged = { moreOrbVisibility = it },
        )

        // ── Popover 4: Single-Source Search Drill-Down Sort (`排序`) ──
        val activeSortMode = flipHost.singleSearchSortModeState.value
        val searchSortItems = remember(activeSortMode, haptics) {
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
        VitroGlassPopoverMenu(
            visible = showSearchSortNow,
            anchorBoundsInRoot = flipHost.modeAnchorBoundsState.value.takeIf { it != Rect.Zero },
            items = searchSortItems,
            palette = palette,
            onDismiss = { flipHost.showSearchSortMenuState.value = false },
            backdrop = effectivePopoverBackdrop,
            width = 206.dp,
            anchorCornerDp = 22.dp,
            anchorIcon = Icons.Rounded.SwapVert,
            anchorIconSize = 19.dp,
            onPresentingChanged = { searchSortPopoverPresenting = it },
            onOrbVisibilityChanged = { searchSortOrbVisibility = it },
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
            activeSingleSearchComics.isNotEmpty() &&
            activeSingleSearchComics.count { it.cover.isNotBlank() } * 4 < activeSingleSearchComics.size
        val searchFilterItems = remember(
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
                if (hasAnyFilter) {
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
            anchorIcon = Icons.Rounded.Tune,
            anchorIconSize = 19.dp,
            onPresentingChanged = { searchFilterPopoverPresenting = it },
            onOrbVisibilityChanged = { searchFilterOrbVisibility = it },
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
