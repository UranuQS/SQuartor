package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.LocalSharedTopChromeHost
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalDockLiveSlideTickProvider
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim
import com.squartor.reader.ui.glass.DarkCoolEdgeBlack
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.roundToInt

/**
 * Layer 1.5 (`StatusBarEdgeVeil`) + Layer 2 Floating Vitro Liquid Glass Secondary Chrome:
 * Search Bar slot, Recent Searches Strip slot, and Scheme 3A 44dp Pagination Bar
 * (`⊞ 分类 ⌄ | 第 1 页 ⌄ | 下一页 ›`, hosted in SharedTopChromeHost when present or inline fallback).
 */
@Composable
internal fun BoxScope.OnlineBrowseSecondaryChromeOverlay(
    topInset: Dp,
    headerBaseTop: Dp,
    canvasBg: Color,
    accentOnGlass: Color,
    palette: AppPalette,
    browseMode: OnlineBrowseMode,
    searchExpanded: Boolean,
    searchQuery: String,
    searchHistory: List<String>,
    showRecentStrip: Boolean,
    showPaginationBar: Boolean,
    searchExpandAnim: Animatable<Float, AnimationVector1D>,
    recentStripExpandAnim: Animatable<Float, AnimationVector1D>,
    paginationBarExpandAnim: Animatable<Float, AnimationVector1D>,
    searchSlotFullHeightDp: Dp,
    recentStripFullHeightDp: Dp,
    focusRequester: FocusRequester,
    effectiveWallBackdrop: GlassSceneBackdrop?,
    suspendLocalGlass: Boolean,
    t2sEnabled: Boolean,
    activeExploreSource: VeneraSourceRecord?,
    activeTagCategory: ActiveTagCategoryState?,
    explorePage: Int,
    exploreLoadedMaxPage: Int = explorePage,
    exploreBundledEndPage: Int = explorePage,
    exploreMaxPage: Int?,
    exploreHasMore: Boolean,
    exploreLoading: Boolean,
    activeNovelSource: LegadoBookSource?,
    novelController: OnlineLightNovelBrowseController,
    isContinuousScrollFlow: Boolean = false,
    continuousTagPage: Int = 1,
    categoryAnchorVisibilityProvider: () -> Float,
    pageJumpAnchorVisibilityProvider: () -> Float,
    onCategoryAnchorRectPlaced: (Rect) -> Unit,
    onPageJumpAnchorRectPlaced: (Rect) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onRunHistorySearch: (String) -> Unit,
    onClearHistory: () -> Unit,
    onCategoryClick: () -> Unit,
    onPageJumpClick: () -> Unit,
    onGoToPage: (Int) -> Unit,
    isSingleSearchDrill: Boolean = false,
    singleSearchFilterLabel: String = "筛选",
    singleSearchFilterActive: Boolean = false,
    singleSearchPage: Int = 1,
    singleSearchHasMore: Boolean = false,
    singleSearchLoading: Boolean = false,
    onSingleSearchFilterClick: () -> Unit = {},
    onSingleSearchGoToPage: (Int) -> Unit = {},
    onSingleSearchPageJumpClick: () -> Unit = {},
    searchPresenceProvider: () -> Float = { 1f },
    searchPushBackModeProvider: () -> Boolean = { false },
    singleSearchRetainedActive: Boolean = false,
    singleSearchPresenceProvider: () -> Float = { 1f },
) {
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight

    // ── Layer 1.5: StatusBarEdgeVeil (1:1 MainUnifiedStatusBarEdgeVeilHost) ──
    if (!LocalRootHandlesStatusBarScrim.current) {
        StatusBarEdgeVeil(
            topInset = topInset,
            palette = palette,
            extraFadeDp = if (palette.isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_TOP_BAR_EXTRA_DP.dp else 36.dp,
            surfaceColor = if (palette.isLight) canvasBg else DarkCoolEdgeBlack,
            peakAlphaOverride = if (palette.isLight) com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH else 0.38f,
            useVitroLightEase = palette.isLight,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1.1f),
        )
    }

    // Transparent tap-absorbing band over the status bar + top capsule strip: absorbs stray clicks
    // in gaps between/around top capsules so scrolled-up books peeking behind the chrome never open
    // accidentally, while leaving vertical scroll drags completely untouched!
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(headerBaseTop + if (searchExpanded) 56.dp else 8.dp)
            .zIndex(1.5f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    )

    // ── Layer 2: Floating Real Vitro Liquid Glass Secondary Chrome (1:1 IDENTICAL across Comic & LightNovel!) ──
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = headerBaseTop)
            .zIndex(2f),
    ) {
        // 2a. Scheme 1A Clean Search Bar (1:1 ShelfSearchFilterSlot dimensions, NO duplicate inner `×`!)
        val showSearchSlot = searchExpanded || searchExpandAnim.value > 0.001f || searchPresenceProvider() > 0.001f
        if (showSearchSlot) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        val isPushBack = searchPushBackModeProvider()
                        val frac = if (isPushBack) 1f else searchExpandAnim.value.coerceIn(0f, 1f)
                        if (frac < 0.999f) {
                            val bottomBleedPx = 20.dp.toPx() * frac
                            clipRect(
                                left = -40.dp.toPx(),
                                top = 0f,
                                right = size.width + 40.dp.toPx(),
                                bottom = size.height + bottomBleedPx,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val isPushBack = searchPushBackModeProvider()
                        val frac = if (isPushBack) 1f else searchExpandAnim.value.coerceIn(0f, 1f)
                        val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                        layout(placeable.width, visibleHeight) {
                            placeable.placeRelative(0, visibleHeight - placeable.height)
                        }
                    },
            ) {
                val searchInteraction = remember { MutableInteractionSource() }
                val searchLiveSlideTickProvider = remember(searchPushBackModeProvider, searchPresenceProvider) {
                    {
                        if (searchPushBackModeProvider()) {
                            (1f - searchPresenceProvider().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 0.dp, start = 16.dp, end = 16.dp)
                        .graphicsLayer {
                            val isPushBack = searchPushBackModeProvider()
                            if (isPushBack) {
                                val presence = searchPresenceProvider().coerceIn(0f, 1f)
                                translationX = com.squartor.reader.ui.components.computeForegroundPushTranslationX(
                                    widthPx = size.width + 32.dp.toPx(),
                                    foregroundPresence = presence,
                                )
                                alpha = (presence / 0.25f).coerceIn(0f, 1f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            } else {
                                translationX = 0f
                                alpha = (searchExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    CompositionLocalProvider(
                        LocalDockLiveSlideTickProvider provides searchLiveSlideTickProvider,
                    ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = effectiveWallBackdrop,
                                isInteractive = false,
                                showContrastBorder = false,
                                shadowScale = 1f,
                                suspendVitroBlur = suspendLocalGlass,
                                showFingerHighlight = false,
                            )
                            .clickable(
                                interactionSource = searchInteraction,
                                indication = null,
                                onClick = { runCatching { focusRequester.requestFocus() } },
                            )
                            .padding(horizontal = 15.dp),
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Search,
                            contentDescription = null,
                            tint = palette.text.copy(alpha = if (isDark) 0.65f else 0.56f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                AnimatedContent(
                                    targetState = browseMode,
                                    transitionSpec = {
                                        val dir = if (targetState == OnlineBrowseMode.LightNovel) 1 else -1
                                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                            slideInVertically(tween(200, easing = FastOutSlowInEasing)) { h -> dir * (h / 2) }) togetherWith
                                            (fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                                slideOutVertically(tween(130, easing = FastOutSlowInEasing)) { h -> -dir * (h / 2) })
                                    },
                                    label = "searchPlaceholderModeMorph",
                                ) { modeNow ->
                                    Text(
                                        text = if (modeNow == OnlineBrowseMode.LightNovel) {
                                            "搜索全部轻小说书源…"
                                        } else {
                                            "搜索全部书源、车号或链接…"
                                        },
                                        color = palette.text.copy(alpha = if (isDark) 0.52f else 0.45f),
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChanged,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    color = palette.text,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(accentOnGlass),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                    }
                    }
                }
            }
        }

        // 2b. Compact Single-Row Recent Searches Strip (smooth lockstep expand -> ZERO twitch!)
        val showRecentSlot = showRecentStrip || recentStripExpandAnim.value > 0.001f
        if (showRecentSlot) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        val frac = recentStripExpandAnim.value.coerceIn(0f, 1f)
                        if (frac < 0.999f) {
                            val bottomBleedPx = 16.dp.toPx() * frac
                            clipRect(
                                left = -40.dp.toPx(),
                                top = 0f,
                                right = size.width + 40.dp.toPx(),
                                bottom = size.height + bottomBleedPx,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val frac = recentStripExpandAnim.value.coerceIn(0f, 1f)
                        val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                        layout(placeable.width, visibleHeight) {
                            placeable.placeRelative(0, visibleHeight - placeable.height)
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 0.dp)
                        .height(30.dp)
                        .graphicsLayer {
                            alpha = (recentStripExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                        }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    searchHistory.forEach { kw ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(30.dp)
                                .glassPressable(
                                    onClick = { onRunHistorySearch(kw) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = isDark,
                                )
                                .ios27GlassSurface(
                                    shape = CircleShape,
                                    palette = palette,
                                    style = readingStyle,
                                    variant = Ios27GlassVariant.SubtlePill,
                                    backdrop = effectiveWallBackdrop,
                                    isInteractive = false,
                                    showContrastBorder = false,
                                    suspendVitroBlur = suspendLocalGlass,
                                    showFingerHighlight = false,
                                )
                                .padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = kw.displayAppZh(),
                                color = palette.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(30.dp)
                            .glassPressable(
                                onClick = onClearHistory,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = isDark,
                            )
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = "清空",
                            color = palette.muted.copy(alpha = 0.75f),
                            fontSize = 11.5.sp,
                        )
                    }
                }
            }
        }

        // 2c. Scheme 3A: 44dp Liquid Glass Pagination Bar (`⊞ 分类 ⌄ | 第 1 页 ⌄ | 下一页 ›`),
        //     hosted in SharedTopChromeBar (OUTSIDE pageLayers!) so Tab 0 (Comic/Novel) <-> Tab 1 (Shelf)
        //     morphs in-place just like the top capsules! Falls back to inline rendering if standalone.
        val sharedTopChromeHost = LocalSharedTopChromeHost.current
        val renderPaginationSlot = showPaginationBar || paginationBarExpandAnim.value > 0.001f
        val isNovelMode = browseMode == OnlineBrowseMode.LightNovel
        val activePagedCat = if (!isNovelMode && !searchExpanded) activeTagCategory else null
        val novelKindLabel = buildCompactNovelCategoryAnchorLabel(novelController.activeKind, t2sEnabled)
        val barPage = if (isNovelMode) {
            if (isContinuousScrollFlow) novelController.continuousVisiblePage else novelController.explorePage
        } else if (activePagedCat != null) {
            if (isContinuousScrollFlow) continuousTagPage else activePagedCat.page
        } else {
            explorePage
        }
        val barBundledEndPage = if (isNovelMode) {
            novelController.exploreBundledEndPage.coerceAtLeast(barPage)
        } else if (activePagedCat != null) {
            activePagedCat.bundledEndPage.coerceAtLeast(barPage)
        } else {
            exploreBundledEndPage.coerceAtLeast(barPage)
        }
        val barNextRemotePage = resolveNextExploreRemotePage(
            currentPage = barPage,
            bundledEndPage = barBundledEndPage,
            isContinuousScroll = isContinuousScrollFlow,
        )
        val barMaxPage = if (isNovelMode) null else (activePagedCat?.maxPage ?: exploreMaxPage)
        val barHasMore = if (isNovelMode) {
            novelController.exploreHasMore || (isContinuousScrollFlow && barPage < novelController.explorePage)
        } else if (activePagedCat != null) {
            activePagedCat.hasMore || (isContinuousScrollFlow && barPage < activePagedCat.page)
        } else {
            exploreHasMore || (isContinuousScrollFlow && barPage < exploreLoadedMaxPage)
        }
        val barLoading = if (isNovelMode) (novelController.kindsLoading || novelController.exploreLoading) else (activePagedCat?.loading ?: exploreLoading)
        val barCategoryLabel = if (isNovelMode) novelKindLabel else buildCompactCategoryAnchorLabel(activePagedCat, t2sEnabled)
        val barCategoryActive = if (isNovelMode) (novelController.activeKind != null) else (activePagedCat != null)
        val barCategoryIsRanking = if (isNovelMode) {
            novelController.activeKind?.title?.let { isRankingLabel(it) } == true
        } else {
            activePagedCat != null && (
                activePagedCat.isDedicatedRanking ||
                    isRankingLabel(activePagedCat.category) ||
                    isRankingLabel(activePagedCat.displayLabel)
                )
        }
        val hasSecondaryBarTarget = if (isNovelMode) {
            activeNovelSource != null
        } else {
            activePagedCat != null || activeExploreSource != null
        }
        if (sharedTopChromeHost != null) {
            val latestBarPage = rememberUpdatedState(barPage)
            val latestBarNextRemotePage = rememberUpdatedState(barNextRemotePage)
            val latestBarMaxPage = rememberUpdatedState(barMaxPage)
            val latestBarHasMore = rememberUpdatedState(barHasMore)
            val latestBarLoading = rememberUpdatedState(barLoading)
            val latestBarCatLabel = rememberUpdatedState(barCategoryLabel)
            val latestBarCatActive = rememberUpdatedState(barCategoryActive)
            val latestBarCatIsRanking = rememberUpdatedState(barCategoryIsRanking)
            val latestGoToBarPage = rememberUpdatedState(onGoToPage)
            val latestOnCategoryClick = rememberUpdatedState(onCategoryClick)
            val latestOnPageJumpClick = rememberUpdatedState(onPageJumpClick)
            val latestOnCategoryAnchorRectPlaced = rememberUpdatedState(onCategoryAnchorRectPlaced)
            val latestOnPageJumpAnchorRectPlaced = rememberUpdatedState(onPageJumpAnchorRectPlaced)
            val latestCategoryVisProvider = rememberUpdatedState(categoryAnchorVisibilityProvider)
            val latestPageJumpVisProvider = rememberUpdatedState(pageJumpAnchorVisibilityProvider)
            val stableComicSecondarySlot = remember(sharedTopChromeHost) {
                @Composable { livePalette: AppPalette ->
                    val curPage = latestBarPage.value
                    val curMax = latestBarMaxPage.value
                    val curHasMore = latestBarHasMore.value
                    val curLoading = latestBarLoading.value
                    ComicPaginationBarInnerContent(
                        currentPage = curPage,
                        maxPage = curMax,
                        hasNextPage = curHasMore,
                        isLoading = curLoading,
                        palette = livePalette,
                        categoryLabel = latestBarCatLabel.value,
                        categoryActive = latestBarCatActive.value,
                        categoryIsRanking = latestBarCatIsRanking.value,
                        leftVisibilityProvider = { latestCategoryVisProvider.value() },
                        centerVisibilityProvider = { latestPageJumpVisProvider.value() },
                        onLeftPillPlaced = { rect -> latestOnCategoryAnchorRectPlaced.value(rect) },
                        onCategoryClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnCategoryClick.value()
                        },
                        onNextPage = {
                            if (curHasMore && !curLoading) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestGoToBarPage.value(latestBarNextRemotePage.value)
                            }
                        },
                        onCenterPillPlaced = { rect -> latestOnPageJumpAnchorRectPlaced.value(rect) },
                        onCenterClick = {
                            if (curPage > 1 || curHasMore || (curMax != null && curMax > 1)) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnPageJumpClick.value()
                            }
                        },
                    )
                }
            }
            val stableComicOffsetProvider = remember(searchExpandAnim, recentStripExpandAnim) {
                {
                    searchSlotFullHeightDp.value * searchExpandAnim.value.coerceIn(0f, 1f) +
                        recentStripFullHeightDp.value * recentStripExpandAnim.value.coerceIn(0f, 1f)
                }
            }
            val stableComicAlphaProvider = remember(paginationBarExpandAnim) {
                { paginationBarExpandAnim.value.coerceIn(0f, 1f) }
            }
            val latestIsSingleSearchDrill = rememberUpdatedState(isSingleSearchDrill)
            val latestSingleSearchPage = rememberUpdatedState(singleSearchPage)
            val latestSingleSearchHasMore = rememberUpdatedState(singleSearchHasMore)
            val latestSingleSearchLoading = rememberUpdatedState(singleSearchLoading)
            val latestOnSingleSearchFilterClick = rememberUpdatedState(onSingleSearchFilterClick)
            val latestOnSingleSearchGoToPage = rememberUpdatedState(onSingleSearchGoToPage)
            val latestOnSingleSearchPageJumpClick = rememberUpdatedState(onSingleSearchPageJumpClick)
            val comicSecondaryVisible = renderPaginationSlot && hasSecondaryBarTarget && !searchExpanded
            val miniDockVisibleNow = comicSecondaryVisible || isSingleSearchDrill
            val latestSingleSearchRetained = rememberUpdatedState(singleSearchRetainedActive || isSingleSearchDrill)
            val latestSingleSearchPresenceProvider = rememberUpdatedState(singleSearchPresenceProvider)
            val stableMiniLeftVis = remember(sharedTopChromeHost) { { latestCategoryVisProvider.value() } }
            val stableMiniCenterVis = remember(sharedTopChromeHost) { { latestPageJumpVisProvider.value() } }
            val stableMiniSwipeDismissProvider = remember(sharedTopChromeHost) {
                {
                    if (latestSingleSearchRetained.value) {
                        (1f - latestSingleSearchPresenceProvider.value().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }
            }
            val stableMiniOnLeftPlaced = remember(sharedTopChromeHost) { { rect: Rect -> latestOnCategoryAnchorRectPlaced.value(rect) } }
            val stableMiniOnCenterPlaced = remember(sharedTopChromeHost) { { rect: Rect -> latestOnPageJumpAnchorRectPlaced.value(rect) } }
            val stableMiniOnCategoryClick = remember(sharedTopChromeHost) {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (latestIsSingleSearchDrill.value) {
                        latestOnSingleSearchFilterClick.value()
                    } else {
                        latestOnCategoryClick.value()
                    }
                }
            }
            val stableMiniOnPrevPage = remember(sharedTopChromeHost) {
                {
                    if (latestIsSingleSearchDrill.value) {
                        val curP = latestSingleSearchPage.value
                        if (curP > 1 && !latestSingleSearchLoading.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSingleSearchGoToPage.value(curP - 1)
                        }
                    } else {
                        val curP = latestBarPage.value
                        if (curP > 1 && !latestBarLoading.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestGoToBarPage.value(curP - 1)
                        }
                    }
                }
            }
            val stableMiniOnNextPage = remember(sharedTopChromeHost) {
                {
                    if (latestIsSingleSearchDrill.value) {
                        if (latestSingleSearchHasMore.value && !latestSingleSearchLoading.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSingleSearchGoToPage.value(latestSingleSearchPage.value + 1)
                        }
                    } else if (latestBarHasMore.value && !latestBarLoading.value) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestGoToBarPage.value(latestBarNextRemotePage.value)
                    }
                }
            }
            val stableMiniOnPageJumpClick = remember(sharedTopChromeHost) {
                {
                    if (latestIsSingleSearchDrill.value) {
                        val curP = latestSingleSearchPage.value
                        if (curP > 1 || latestSingleSearchHasMore.value) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSingleSearchPageJumpClick.value()
                        }
                    } else {
                        val curP = latestBarPage.value
                        val curMax = latestBarMaxPage.value
                        if (curP > 1 || latestBarHasMore.value || (curMax != null && curMax > 1)) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnPageJumpClick.value()
                        }
                    }
                }
            }
            SideEffect {
                if (sharedTopChromeHost.tab0ComicSecondaryBarContent !== stableComicSecondarySlot) {
                    sharedTopChromeHost.tab0ComicSecondaryBarContent = stableComicSecondarySlot
                }
                sharedTopChromeHost.tab0ComicSecondaryBarVisible = comicSecondaryVisible
                sharedTopChromeHost.tab0ComicSecondaryBarOffsetYDpProvider = stableComicOffsetProvider
                sharedTopChromeHost.tab0ComicSecondaryBarAlphaProvider = stableComicAlphaProvider
                sharedTopChromeHost.tab0MiniDockVisible = miniDockVisibleNow
                sharedTopChromeHost.tab0MiniDockPage = if (isSingleSearchDrill) singleSearchPage else barPage
                sharedTopChromeHost.tab0MiniDockMaxPage = if (isSingleSearchDrill) null else barMaxPage
                sharedTopChromeHost.tab0MiniDockHasNext = if (isSingleSearchDrill) singleSearchHasMore else barHasMore
                sharedTopChromeHost.tab0MiniDockLoading = if (isSingleSearchDrill) singleSearchLoading else barLoading
                sharedTopChromeHost.tab0MiniDockCategoryLabel = if (isSingleSearchDrill) singleSearchFilterLabel else barCategoryLabel
                sharedTopChromeHost.tab0MiniDockCategoryActive = if (isSingleSearchDrill) singleSearchFilterActive else barCategoryActive
                sharedTopChromeHost.tab0MiniDockCategoryIsRanking = if (isSingleSearchDrill) false else barCategoryIsRanking
                sharedTopChromeHost.tab0MiniDockRightLabelOverride = null
                sharedTopChromeHost.tab0MiniDockRightActive = false
                if (sharedTopChromeHost.tab0MiniDockLeftVisProvider !== stableMiniLeftVis) {
                    sharedTopChromeHost.tab0MiniDockLeftVisProvider = stableMiniLeftVis
                }
                if (sharedTopChromeHost.tab0MiniDockCenterVisProvider !== stableMiniCenterVis) {
                    sharedTopChromeHost.tab0MiniDockCenterVisProvider = stableMiniCenterVis
                }
                if (sharedTopChromeHost.tab0MiniDockSwipeDismissProgressProvider !== stableMiniSwipeDismissProvider) {
                    sharedTopChromeHost.tab0MiniDockSwipeDismissProgressProvider = stableMiniSwipeDismissProvider
                }
                if (sharedTopChromeHost.tab0MiniDockOnLeftPlaced !== stableMiniOnLeftPlaced) {
                    sharedTopChromeHost.tab0MiniDockOnLeftPlaced = stableMiniOnLeftPlaced
                }
                if (sharedTopChromeHost.tab0MiniDockOnCenterPlaced !== stableMiniOnCenterPlaced) {
                    sharedTopChromeHost.tab0MiniDockOnCenterPlaced = stableMiniOnCenterPlaced
                }
                if (sharedTopChromeHost.tab0MiniDockOnCategoryClick !== stableMiniOnCategoryClick) {
                    sharedTopChromeHost.tab0MiniDockOnCategoryClick = stableMiniOnCategoryClick
                }
                if (sharedTopChromeHost.tab0MiniDockOnPrevPage !== stableMiniOnPrevPage) {
                    sharedTopChromeHost.tab0MiniDockOnPrevPage = stableMiniOnPrevPage
                }
                if (sharedTopChromeHost.tab0MiniDockOnNextPage !== stableMiniOnNextPage) {
                    sharedTopChromeHost.tab0MiniDockOnNextPage = stableMiniOnNextPage
                }
                if (sharedTopChromeHost.tab0MiniDockOnPageJumpClick !== stableMiniOnPageJumpClick) {
                    sharedTopChromeHost.tab0MiniDockOnPageJumpClick = stableMiniOnPageJumpClick
                }
            }
            DisposableEffect(sharedTopChromeHost) {
                onDispose {
                    sharedTopChromeHost.tab0ComicSecondaryBarContent = null
                    sharedTopChromeHost.tab0ComicSecondaryBarVisible = false
                    sharedTopChromeHost.tab0ComicSecondaryBarOffsetYDpProvider = null
                    sharedTopChromeHost.tab0ComicSecondaryBarAlphaProvider = null
                    sharedTopChromeHost.tab0MiniDockVisible = false
                    sharedTopChromeHost.tab0MiniDockShowNextOrb = false
                    sharedTopChromeHost.tab0MiniDockLeftVisProvider = null
                    sharedTopChromeHost.tab0MiniDockCenterVisProvider = null
                    sharedTopChromeHost.tab0MiniDockSwipeDismissProgressProvider = null
                    sharedTopChromeHost.tab0MiniDockOnLeftPlaced = null
                    sharedTopChromeHost.tab0MiniDockOnCenterPlaced = null
                    sharedTopChromeHost.tab0MiniDockOnCategoryClick = null
                    sharedTopChromeHost.tab0MiniDockOnPrevPage = null
                    sharedTopChromeHost.tab0MiniDockOnNextPage = null
                    sharedTopChromeHost.tab0MiniDockOnPageJumpClick = null
                }
            }
        } else if (renderPaginationSlot && hasSecondaryBarTarget) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        val frac = paginationBarExpandAnim.value.coerceIn(0f, 1f)
                        if (frac < 0.999f) {
                            val bottomBleedPx = 20.dp.toPx() * frac
                            clipRect(
                                left = -40.dp.toPx(),
                                top = 0f,
                                right = size.width + 40.dp.toPx(),
                                bottom = size.height + bottomBleedPx,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val frac = paginationBarExpandAnim.value.coerceIn(0f, 1f)
                        val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                        layout(placeable.width, visibleHeight) {
                            placeable.placeRelative(0, visibleHeight - placeable.height)
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .graphicsLayer {
                            alpha = (paginationBarExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                        },
                ) {
                    ComicLiquidPaginationBar(
                        currentPage = barPage,
                        maxPage = barMaxPage,
                        hasNextPage = barHasMore,
                        isLoading = barLoading,
                        palette = palette,
                        backdrop = effectiveWallBackdrop,
                        suspendBlur = suspendLocalGlass,
                        categoryLabel = barCategoryLabel,
                        categoryActive = barCategoryActive,
                        categoryIsRanking = barCategoryIsRanking,
                        leftVisibilityProvider = categoryAnchorVisibilityProvider,
                        centerVisibilityProvider = pageJumpAnchorVisibilityProvider,
                        onLeftPillPlaced = onCategoryAnchorRectPlaced,
                        onCategoryClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCategoryClick()
                        },
                        onNextPage = {
                            if (barHasMore && !barLoading) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onGoToPage(barNextRemotePage)
                            }
                        },
                        onCenterPillPlaced = onPageJumpAnchorRectPlaced,
                        onCenterClick = {
                            if (barPage > 1 || barHasMore || (barMaxPage != null && barMaxPage > 1)) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPageJumpClick()
                            }
                        },
                    )
                }
            }
        }
    }
}
