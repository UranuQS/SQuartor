package com.squartor.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DockBatchModeVariant
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.screens.ShelfBatchActions
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState

@Composable
internal fun BoxScope.MainSharedTopChromeSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    selectedTabState: MutableIntState,
    palette: AppPalette,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    settingsSubPageOpenState: State<Boolean>,
    readerFullyOpaque: Boolean,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
) {
    val topBarTransitionProgressState = remember(activeTransitionProgress) {
        activeTransitionProgress.asState()
    }
    SharedTopChromeBar(
        host = sharedTopChromeHost,
        selectedTabState = selectedTabState,
        palette = palette,
        showStatsDetailState = showStatsDetailState,
        showImportPageState = showImportPageState,
        settingsSubPageOpenState = settingsSubPageOpenState,
        suspended = readerFullyOpaque,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        transitionFromTabState = activeTransitionFromTabState,
        transitionToTabState = activeTransitionToTabState,
        transitionProgressState = topBarTransitionProgressState,
    )
}

@Composable
internal fun BoxScope.MainStatsMiniDockSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    selectedTabState: State<Int>,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionPreparingState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgress: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    isShelfBatchDockActive: Boolean,
    hideDockState: State<Boolean>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    readerFullyOpaque: Boolean,
    style: ReadingStyle,
    fallbackPalette: AppPalette,
    backdrop: GlassBackdrop?,
    dockBottom: androidx.compose.ui.unit.Dp,
) {
    // Guard against the 1-2 frame `preparingState == true` window where `activeTransitionProgress`
    // still holds `1.0f` from the prior slide, completely eliminating destination-text flash on tab switch!
    val transitionProgressState = remember(activeTransitionProgress, activeTransitionPreparingState) {
        derivedStateOf {
            if (activeTransitionPreparingState.value) 0f else activeTransitionProgress.value.coerceIn(0f, 1f)
        }
    }
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val isTab0DiscoverFace = homeSearchFlipHost?.isSearchFaceState?.value == true
    // Reset scroll-compacted Main Dock whenever switching tabs, flipping Discover <-> ReadingNow,
    // starting a tab transition, or entering batch mode.
    LaunchedEffect(
        selectedTabState.value,
        isTab0DiscoverFace,
        isTabPagerTransitioningState.value,
        isShelfBatchDockActive,
        hideDockState.value,
    ) {
        if (sharedTopChromeHost.mainDockScrollHidden) {
            sharedTopChromeHost.mainDockScrollHidden = false
        }
    }
    val isSingleSearchDrillActive = selectedTabState.value == 0 &&
        isTab0DiscoverFace &&
        homeSearchFlipHost.isSingleSearchDrillDownState.value
    val lowerMiniDockOnScroll = (sharedTopChromeHost.mainDockScrollHidden || isSingleSearchDrillActive) &&
        !isTabPagerTransitioningState.value &&
        !isShelfBatchDockActive &&
        ((selectedTabState.value == 0 && isTab0DiscoverFace) || selectedTabState.value == 1)
    com.squartor.reader.ui.screens.UnifiedFloatingBottomMiniDock(
        selectedTabState = selectedTabState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        transitionFromTabState = activeTransitionFromTabState,
        transitionToTabState = activeTransitionToTabState,
        transitionProgressState = transitionProgressState,
        isShelfBatchDockActive = isShelfBatchDockActive,
        hideDockState = hideDockState,
        showStatsDetailState = showStatsDetailState,
        showImportPageState = showImportPageState,
        readerFullyOpaque = readerFullyOpaque,
        appPalette = fallbackPalette,
        style = style,
        backdrop = backdrop,
        dockBottom = dockBottom,
        lowerToMainDockBottom = lowerMiniDockOnScroll,
        isSingleSearchDrill = isSingleSearchDrillActive,
        discoveryVisible = sharedTopChromeHost.tab0MiniDockVisible,
        discoveryPage = sharedTopChromeHost.tab0MiniDockPage,
        discoveryMaxPage = sharedTopChromeHost.tab0MiniDockMaxPage,
        discoveryHasNext = sharedTopChromeHost.tab0MiniDockHasNext,
        discoveryShowNextOrb = sharedTopChromeHost.tab0MiniDockShowNextOrb,
        discoveryLoading = sharedTopChromeHost.tab0MiniDockLoading,
        discoveryCategoryLabel = sharedTopChromeHost.tab0MiniDockCategoryLabel,
        discoveryCategoryActive = sharedTopChromeHost.tab0MiniDockCategoryActive,
        discoveryCategoryIsRanking = sharedTopChromeHost.tab0MiniDockCategoryIsRanking,
        discoveryRightLabelOverride = sharedTopChromeHost.tab0MiniDockRightLabelOverride,
        discoveryRightActive = sharedTopChromeHost.tab0MiniDockRightActive,
        discoveryLeftVisProvider = { sharedTopChromeHost.tab0MiniDockLeftVisProvider?.invoke() ?: 1f },
        discoveryCenterVisProvider = { sharedTopChromeHost.tab0MiniDockCenterVisProvider?.invoke() ?: 1f },
        discoverySwipeDismissProgressProvider = { sharedTopChromeHost.tab0MiniDockSwipeDismissProgressProvider?.invoke() ?: 0f },
        onDiscoveryLeftPlaced = { rect -> sharedTopChromeHost.tab0MiniDockOnLeftPlaced?.invoke(rect) },
        onDiscoveryCenterPlaced = { rect -> sharedTopChromeHost.tab0MiniDockOnCenterPlaced?.invoke(rect) },
        onDiscoveryFullPillPlaced = { rect -> sharedTopChromeHost.tab0MiniDockFullRect = rect },
        onDiscoveryForegroundPortalChanged = { portal -> sharedTopChromeHost.tab0MiniDockForegroundPortal = portal },
        onDiscoveryCategoryClick = { sharedTopChromeHost.tab0MiniDockOnCategoryClick?.invoke() },
        onDiscoveryPrevPage = { sharedTopChromeHost.tab0MiniDockOnPrevPage?.invoke() },
        onDiscoveryNextPage = { sharedTopChromeHost.tab0MiniDockOnNextPage?.invoke() },
        onDiscoveryPageJumpClick = { sharedTopChromeHost.tab0MiniDockOnPageJumpClick?.invoke() },
        shelfVisible = sharedTopChromeHost.tab1MiniDockVisible,
        shelfSelectedIndex = sharedTopChromeHost.tab1MiniDockSelectedIndex,
        onShelfSelectIndex = { idx -> sharedTopChromeHost.tab1MiniDockOnSelectIndex?.invoke(idx) },
        shelfTrailingLabel = sharedTopChromeHost.tab1MiniDockCountText,
        shelfMaxBookCount = sharedTopChromeHost.tab1MiniDockMaxCount,
        shelfPetReactionKey = sharedTopChromeHost.tab1MiniDockPetReactionKey,
        shelfPetRelocationEpoch = sharedTopChromeHost.tab1MiniDockRelocationEpoch,
        shelfStraddleDeltaYPx = sharedTopChromeHost.tab1MiniDockStraddleDeltaYPx,
        shelfStraddleTopInRootPx = sharedTopChromeHost.tab1MiniDockStraddleTopInRootPx,
        shelfFlightEpoch = sharedTopChromeHost.tab1MiniDockFlightEpoch,
        shelfFlightToBottom = sharedTopChromeHost.tab1MiniDockFlightToBottom,
        onShelfFlightActiveChanged = { active -> sharedTopChromeHost.tab1MiniDockFlightActive = active },
        shelfAccentPaletteProvider = { sharedTopChromeHost.resolvedTab1AccentPalette },
        posterCameraFocused = sharedTopChromeHost.tab2CameraFocused,
        posterGranularity = sharedTopChromeHost.tab2Granularity,
        onPosterSelectGranularity = { next -> sharedTopChromeHost.tab2OnSelectGranularity?.invoke(next) },
        posterBotIsLightState = sharedTopChromeHost.tab2BotIsLightState,
        posterBotLuminanceState = sharedTopChromeHost.tab2BotLumState,
        annotVisible = sharedTopChromeHost.tab2AnnotMiniDockVisible,
        annotSelectedIndex = sharedTopChromeHost.tab2AnnotSelectedIndex,
        onAnnotSelectIndex = { idx -> sharedTopChromeHost.tab2AnnotOnSelectIndex?.invoke(idx) },
        modifier = Modifier.align(Alignment.BottomCenter),
    )
}

@Composable
internal fun BoxScope.MainBottomNavigationDockSlot(
    selectedTabState: MutableIntState,
    palette: AppPalette,
    isShelfBatchDockActive: Boolean,
    isAnnotBatchDockActive: Boolean = false,
    sharedTopChromeHost: SharedTopChromeHost? = null,
    hideDockState: State<Boolean>,
    onSelected: (Int) -> Unit,
    contextualAction: DockContextualAction,
    dockOffscreenSettledState: MutableState<Boolean>,
    activeDockBackdrop: GlassBackdrop?,
    shelfBatchAllSelectedState: State<Boolean>,
    shelfBatchHasSelectionState: State<Boolean>,
    shelfBatchSingleSelectedState: State<Boolean>,
    shelfBatchDeleteArmedState: State<Boolean>,
    shelfBatchActionsState: State<ShelfBatchActions?>,
    importInProgress: Boolean,
    importProgress: Float,
    importJustCompleted: Boolean,
    onCancelImport: (() -> Unit)? = null,
    readerFullyOpaque: Boolean,
    dockCenterIconCenterXPxState: MutableFloatState,
    dockBottom: androidx.compose.ui.unit.Dp,
) {
    val isAnyBatchDockActive = isShelfBatchDockActive || isAnnotBatchDockActive
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val adaptiveDockIsLightOverrideState = remember(statsAdaptiveChrome, isAnyBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isAnyBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockIsLightOverrideState?.value
            } else {
                null
            }
        }
    }
    val adaptiveDockLuminanceState = remember(statsAdaptiveChrome, isAnyBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isAnyBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockZoneLuminanceState?.floatValue ?: -1f
            } else {
                -1f
            }
        }
    }
    // Keep palette & contextualAction composition-stable across Tab 0/1/2 <-> Tab 3 so switching
    // to/from Settings triggers ZERO full-Dock recompositions; Settings follows global palette accent.
    val hideContextualActionOnSettingsTab = !importInProgress && !importJustCompleted
    val sharedTopChromeHostForDock = sharedTopChromeHost ?: LocalSharedTopChromeHost.current
    val statsPureShowcaseActiveState = remember(statsAdaptiveChrome, selectedTabState, isAnyBatchDockActive) {
        derivedStateOf {
            !isAnyBatchDockActive &&
                selectedTabState.intValue == 2 &&
                statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true
        }
    }
    val homeSearchFlipHostForDock = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val feedScrollDockHiddenState = remember(sharedTopChromeHostForDock, homeSearchFlipHostForDock, selectedTabState, isAnyBatchDockActive) {
        derivedStateOf {
            !isAnyBatchDockActive &&
                (
                    (selectedTabState.intValue == 0 && homeSearchFlipHostForDock?.isSearchFaceState?.value == true) ||
                        selectedTabState.intValue == 1
                    ) &&
                sharedTopChromeHostForDock?.mainDockScrollHidden == true
        }
    }
    // Invisible touch shield spanning the Dock band + bottom system-gesture inset (below LiquidNavigationDock
    // in Z-order) so upward home-gesture swipes or stray touches around Dock gaps/corners never pass through
    // to tap underlying books/posters on Home, Shelf, Stats, or Settings.
    // Stats `全部` and Discovery/Shelf scroll-hide lower the Mini-Dock into this exact band, so the shield
    // must be absent there or it would consume every Mini-Dock tap/drag while Main Dock is hidden.
    if (!hideDockState.value && !statsPureShowcaseActiveState.value && !feedScrollDockHiddenState.value) {
        Spacer(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(dockBottom + 62.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
        )
    }
    LiquidNavigationDock(
        selectedIndex = 0,
        selectedIndexState = selectedTabState,
        palette = palette,
        settingsAccentPalette = null,
        shelfAccentPaletteProvider = { sharedTopChromeHostForDock?.resolvedTab1AccentPalette },
        hideContextualActionOnSettingsTab = hideContextualActionOnSettingsTab,
        adaptivePhotoOverlayMode = false,
        adaptiveSurfaceIsLightOverride = null,
        adaptiveSurfaceOverrideState = adaptiveDockIsLightOverrideState,
        adaptiveLuminanceState = adaptiveDockLuminanceState,
        hidden = hideDockState.value,
        onSelected = onSelected,
        onExpandFromCompact = {
            if (sharedTopChromeHostForDock?.mainDockScrollHidden == true) {
                sharedTopChromeHostForDock.mainDockScrollHidden = false
            }
        },
        contextualAction = contextualAction,
        onOffscreenSettledChanged = { dockOffscreenSettledState.value = it },
        backdrop = activeDockBackdrop,
        batchMode = isAnyBatchDockActive,
        batchVariant = if (isAnnotBatchDockActive) DockBatchModeVariant.Annotations else DockBatchModeVariant.ShelfBooks,
        batchAllSelected = if (isAnnotBatchDockActive) {
            sharedTopChromeHostForDock?.tab2AnnotBatchAllSelected == true
        } else {
            shelfBatchAllSelectedState.value
        },
        batchHasSelection = if (isAnnotBatchDockActive) {
            sharedTopChromeHostForDock?.tab2AnnotBatchHasSelection == true
        } else {
            shelfBatchHasSelectionState.value
        },
        batchSingleSelected = if (isAnnotBatchDockActive) {
            sharedTopChromeHostForDock?.tab2AnnotBatchSingleSelected == true
        } else {
            shelfBatchSingleSelectedState.value
        },
        batchDeleteArmed = if (isAnnotBatchDockActive) {
            sharedTopChromeHostForDock?.tab2AnnotBatchDeleteArmed == true
        } else {
            shelfBatchDeleteArmedState.value
        },
        onBatchSelectAll = {
            if (isAnnotBatchDockActive) {
                sharedTopChromeHostForDock?.tab2AnnotOnBatchSelectAll?.invoke()
            } else {
                shelfBatchActionsState.value?.onSelectAll?.invoke()
            }
        },
        onBatchMoveToShelf = { shelfBatchActionsState.value?.onMoveToShelf?.invoke() },
        onBatchReadingStatus = { shelfBatchActionsState.value?.onOpenReadingStatus?.invoke() },
        onBatchEditSingleBook = { shelfBatchActionsState.value?.onEditSingleBook?.invoke() },
        onBatchMergeSeries = { shelfBatchActionsState.value?.onMergeSeries?.invoke() },
        onBatchEditAnnotation = { sharedTopChromeHostForDock?.tab2AnnotOnBatchEdit?.invoke() },
        onBatchDelete = {
            if (isAnnotBatchDockActive) {
                sharedTopChromeHostForDock?.tab2AnnotOnBatchDelete?.invoke()
            } else {
                shelfBatchActionsState.value?.onDelete?.invoke()
            }
        },
        onBatchExit = {
            if (isAnnotBatchDockActive) {
                sharedTopChromeHostForDock?.tab2AnnotOnExitSelection?.invoke()
            } else {
                shelfBatchActionsState.value?.onExit?.invoke()
            }
        },
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
        onCancelImport = onCancelImport,
        unmountWhenOffscreen = false,
        // Keep Liquid Glass live throughout Dock hide/show slide transitions (UI_DESIGN_SPEC redline #1);
        // offscreen-settled draw skipping is already handled synchronously by `suppressOffscreenDraw`
        // inside LiquidNavigationDock, avoiding any 1-frame async LaunchedEffect opaque-fallback flash on wake-up.
        suspendGlassBlur = readerFullyOpaque,
        suspendBackgroundBlur = readerFullyOpaque,
        onCenterDestinationCenterXChanged = { cx ->
            if (abs(dockCenterIconCenterXPxState.floatValue - cx) > 0.25f) {
                dockCenterIconCenterXPxState.floatValue = cx
            }
        },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = dockBottom)
            .graphicsLayer(),
    )
}

// The reader returns above its own detail. A newer detail covers that flight while
// remaining below the dock (66). Neither cover's geometry or animation is interrupted.
internal fun detailOverlayZIndex(readerClosing: Boolean, parentLaunchId: Long, launchId: Long): Float =
    if (readerClosing && launchId != 0L && launchId != parentLaunchId) 65.75f else 65f

@Composable
internal fun MainOnlineComicDetailSlot(
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost,
    heroState: MainReaderHeroState,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    selectedTabState: MutableIntState,
    readerFullyOpaqueState: State<Boolean>? = null,
    iosPushParallaxProgressProvider: () -> Float = { 0f },
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val slotScope = androidx.compose.runtime.rememberCoroutineScope()
    // Consume legacy token-based Detail launch requests (e.g. Updates subpage) directly at root
    // without ever mounting Tab 0's Explore back face!
    val pendingOpenDetailToken = homeSearchFlipHost.pendingOpenDetailTokenState.intValue
    LaunchedEffect(pendingOpenDetailToken) {
        val targetSummary = homeSearchFlipHost.pendingOpenDetailSummaryState.value
        val targetNovelSummary = homeSearchFlipHost.pendingOpenDetailNovelSummaryState.value
        val originRect = homeSearchFlipHost.pendingOpenDetailOriginRectState.value ?: androidx.compose.ui.geometry.Rect.Zero
        val sourceBookId = homeSearchFlipHost.pendingOpenDetailSourceBookIdState.value
        val sourceSlotKind = homeSearchFlipHost.pendingOpenDetailSlotKindState.value
        val sourceCover = homeSearchFlipHost.pendingOpenDetailInitialCoverState.value
        val instant = homeSearchFlipHost.pendingOpenDetailInstantState.value
        val landingBottomFadeActive = homeSearchFlipHost.pendingOpenDetailLandingBottomFadeActiveState.value
        val landingBottomFadeShelfSpec = homeSearchFlipHost.pendingOpenDetailLandingBottomFadeShelfSpecState.value
        val landingBottomFadeMiniDockOnly = homeSearchFlipHost.pendingOpenDetailLandingBottomFadeMiniDockOnlyState.value
        val restingSlotAlpha = homeSearchFlipHost.pendingOpenDetailRestingSlotAlphaState.floatValue.coerceIn(0.4f, 1f)
        val statsChromeSnapshot = homeSearchFlipHost.pendingOpenDetailStatsChromeSnapshotState.value
        if (pendingOpenDetailToken > 0 && targetSummary != null) {
            homeSearchFlipHost.pendingOpenDetailSummaryState.value = null
            homeSearchFlipHost.pendingOpenDetailNovelSummaryState.value = null
            homeSearchFlipHost.pendingOpenDetailOriginRectState.value = null
            homeSearchFlipHost.pendingOpenDetailSourceBookIdState.value = null
            homeSearchFlipHost.pendingOpenDetailSlotKindState.value = com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
            homeSearchFlipHost.pendingOpenDetailInitialCoverState.value = null
            homeSearchFlipHost.pendingOpenDetailInstantState.value = false
            homeSearchFlipHost.pendingOpenDetailLandingBottomFadeActiveState.value = false
            homeSearchFlipHost.pendingOpenDetailLandingBottomFadeShelfSpecState.value = false
            homeSearchFlipHost.pendingOpenDetailLandingBottomFadeMiniDockOnlyState.value = false
            homeSearchFlipHost.pendingOpenDetailRestingSlotAlphaState.floatValue = 1f
            homeSearchFlipHost.pendingOpenDetailStatsChromeSnapshotState.value = null
            val cachedCover = sourceCover ?: if (sourceBookId != null) {
                null
            } else if (targetNovelSummary != null) {
                com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
                    .getCachedCoverBitmap(targetNovelSummary.sourceUrl, targetNovelSummary.coverUrl)
            } else {
                com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
                    .getCachedCoverBitmap(targetSummary.sourceKey, targetSummary.cover)
            }
            homeSearchFlipHost.launchRootOnlineDetail(
                rawLaunch = com.squartor.reader.ui.screens.ActiveOnlineComicLaunch(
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
                    statsChromeSnapshot = if (sourceSlotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.StatsPosterTile) {
                        statsChromeSnapshot
                    } else {
                        null
                    },
                ),
                scope = slotScope,
                density = density,
            )
        }
    }

    val rootLaunch = homeSearchFlipHost.activeRootDetailLaunchState.value
    val rawContent = homeSearchFlipHost.detailPageOverlayContentState.value
    val externalContent = rawContent?.takeIf { it !== com.squartor.reader.ui.screens.ROOT_DETAIL_ACTIVE_SENTINEL }
    val hasDetail = rootLaunch != null || externalContent != null
    // Root-level guard for system edge-back. The Detail content publishes its animated close
    // request here; keeping this handler in the always-mounted slot prevents the Activity from
    // finishing when the overlay content is hosted through a stored composable lambda.
    // Disabled while closing so edge-back is never swallowed during the retiring flight.
    BackHandler(enabled = hasDetail && homeSearchFlipHost.detailPageBackEnabledState.value) {
        homeSearchFlipHost.detailPageDismissRequestState.value?.invoke()
    }
    // Parallel retiring online comic flights render strictly below the active Detail page
    // (1:1 mirror of RetiringHeroFlightOverlayLayer below MainReaderHeroOverlay).
    com.squartor.reader.ui.screens.RetiringOnlineComicDetailOverlayLayer(
        retiringFlights = homeSearchFlipHost.retiringDetailFlights,
        liveRectResolver = { key, sourceBookId ->
            when {
                sourceBookId != null && homeSearchFlipHost.showRecentReadingPageState.value ->
                    homeSearchFlipHost.recentReadingBookBoundsResolver?.invoke(sourceBookId)
                sourceBookId != null && homeSearchFlipHost.showComicUpdatesPageState.value ->
                    homeSearchFlipHost.updatesBookBoundsResolver?.invoke(sourceBookId)
                sourceBookId != null && selectedTabState.intValue == 1 ->
                    homeSearchFlipHost.shelfBookBoundsResolver?.invoke(sourceBookId)
                sourceBookId == null && selectedTabState.intValue == 0 ->
                    homeSearchFlipHost.liveComicCoverRectResolver?.invoke(key)
                else -> null
            }
        },
    )
    if (hasDetail) {
        val detailZ = detailOverlayZIndex(
            readerClosing = heroState.activeReaderBookIdState.value == null &&
                (heroState.retainedReaderBookIdState.value != null || heroState.retiringHeroFlights.isNotEmpty()),
            parentLaunchId = heroState.parentDetailLaunchId.longValue,
            launchId = homeSearchFlipHost.activeDetailLaunchIdState.longValue,
        )
        val pushDimMaxAlpha = if (palette.isLight) 0.16f else 0.24f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(detailZ)
                .graphicsLayer {
                    val pushP = iosPushParallaxProgressProvider().coerceIn(0f, 1f)
                    translationX = com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX(
                        widthPx = size.width,
                        foregroundPresence = pushP,
                    )
                }
                .drawWithContent {
                    if (readerFullyOpaqueState?.value == true) {
                        // Reader is 100% opaque on top (`z >= 65.5f > detailZ = 65f`): skip
                        // drawing the completely occluded Detail waterfall, pre-blur, Back orb,
                        // and chapter list underneath (flips false synchronously on Frame 0 of Back).
                        return@drawWithContent
                    }
                    drawContent()
                    val pushP = iosPushParallaxProgressProvider().coerceIn(0f, 1f)
                    if (pushP > 0.003f) {
                        drawRect(color = Color.Black.copy(alpha = pushDimMaxAlpha * pushP))
                    }
                },
        ) {
            if (rootLaunch != null) {
                val repo = remember(context) {
                    com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
                }
                val novelRepo = remember(context) {
                    com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
                }
                com.squartor.reader.ui.screens.OnlineComicDetailFullScreenHost(
                    launch = rootLaunch,
                    isReaderOpen = homeSearchFlipHost.isReaderOpenState.value,
                    flipHost = homeSearchFlipHost,
                    repo = repo,
                    novelRepo = novelRepo,
                    palette = palette,
                    libraryBooks = libraryBooks,
                    pendingChapterIndexByBookId = homeSearchFlipHost.pendingChapterIndexByBookIdState.value,
                    availableShelves = availableShelves,
                    onHeroSlotStateChanged = { key, _ ->
                        val effectiveHideKey = if (rootLaunch.isCoverlessRowLaunch) null else key
                        if (homeSearchFlipHost.heroAirborneOnlineComicKeyState.value != effectiveHideKey) {
                            homeSearchFlipHost.heroAirborneOnlineComicKeyState.value = effectiveHideKey
                        }
                        if (key == null) {
                            homeSearchFlipHost.detailHeroBookIdState.value = null
                        } else {
                            homeSearchFlipHost.detailHeroBookIdState.value = rootLaunch.sourceBookId
                        }
                    },
                    onOpenChapterInReader = { details, chIdx, detailCoverRect ->
                        val handler = homeSearchFlipHost.onUpsertAndOpenComic
                        if (handler != null) {
                            val entry = handler(details, chIdx, true)
                            homeSearchFlipHost.heroAirborneOnlineComicKeyState.value = null
                            homeSearchFlipHost.detailHeroBookIdState.value = null
                            val slotKind = if (entry.format == com.squartor.reader.model.BookFormat.webComic ||
                                entry.format == com.squartor.reader.model.BookFormat.webNovel
                            ) {
                                com.squartor.reader.ui.glass.HeroLandingSlotKind.ComicDetailCover
                            } else {
                                com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
                            }
                            heroState.stableOpenBookFromTracker(entry, detailCoverRect, slotKind)
                        }
                    },
                    onOpenNovelChapterInReader = { novelDetails, chIdx, detailCoverRect ->
                        val handler = homeSearchFlipHost.onUpsertAndOpenNovel
                        if (handler != null) {
                            val entry = handler(novelDetails, chIdx)
                            homeSearchFlipHost.heroAirborneOnlineComicKeyState.value = null
                            homeSearchFlipHost.detailHeroBookIdState.value = null
                            val slotKind = if (entry.format == com.squartor.reader.model.BookFormat.webComic ||
                                entry.format == com.squartor.reader.model.BookFormat.webNovel
                            ) {
                                com.squartor.reader.ui.glass.HeroLandingSlotKind.ComicDetailCover
                            } else {
                                com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
                            }
                            heroState.stableOpenBookFromTracker(entry, detailCoverRect, slotKind)
                        }
                    },
                    onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
                        homeSearchFlipHost.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
                    },
                    onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
                        homeSearchFlipHost.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
                    },
                    onCreateShelf = { name ->
                        homeSearchFlipHost.onCreateShelf?.invoke(name)
                    },
                    onSearchByTag = { sourceKey, namespace, tag ->
                        val isNovelTag = namespace == "__light_novel__"
                        homeSearchFlipHost.triggerTagSearch(
                            tag = tag,
                            sourceKey = sourceKey,
                            namespace = if (isNovelTag) "" else namespace,
                            isLightNovel = isNovelTag,
                        )
                    },
                    renderInline = true,
                    onDismissFinished = {
                        homeSearchFlipHost.dismissActiveRootDetail()
                    },
                )
            } else {
                externalContent?.invoke()
            }
        }
    }
}

@Composable
internal fun MainReaderComicDetailOverlaySlot(
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    selectedTabState: MutableIntState,
    onDismissReaderForTagSearch: () -> Unit,
) {
    val standaloneLaunch = homeSearchFlipHost.standaloneDetailLaunchState.value ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) {
        com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
    }
    val novelRepo = remember(context) {
        com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(88f),
    ) {
        com.squartor.reader.ui.screens.OnlineComicDetailFullScreenHost(
            launch = standaloneLaunch,
            isReaderOpen = false, // Detail sits ABOVE Reader, so its BackHandler intercepts Back -> shrinks back into Reader!
            flipHost = null,
            repo = repo,
            novelRepo = novelRepo,
            palette = palette,
            libraryBooks = libraryBooks,
            pendingChapterIndexByBookId = homeSearchFlipHost.pendingChapterIndexByBookIdState.value,
            availableShelves = availableShelves,
            onHeroSlotStateChanged = { hiddenKey, slotAlpha ->
                // Orb-to-page container transform owns the top-right Detail orb slot while airborne;
                // flipping true -> false at close-landing (p <= 0.045f) triggers UI_DESIGN_SPEC §4 recoil.
                homeSearchFlipHost.standaloneDetailHideOrbState.value = hiddenKey != null && slotAlpha < 0.5f
                homeSearchFlipHost.standaloneDetailHideCoverState.value = false
            },
            onOpenChapterInReader = { _, chIdx, _ ->
                homeSearchFlipHost.onJumpOpenReaderToChapter?.invoke(chIdx)
            },
            onOpenNovelChapterInReader = { _, chIdx, _ ->
                homeSearchFlipHost.onJumpOpenReaderToChapter?.invoke(chIdx)
            },
            onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
                homeSearchFlipHost.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
            },
            onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
                homeSearchFlipHost.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
            },
            onCreateShelf = { name ->
                homeSearchFlipHost.onCreateShelf?.invoke(name)
            },
            onSearchByTag = { sourceKey, namespace, tag ->
                val isNovelTag = namespace == "__light_novel__"
                onDismissReaderForTagSearch()
                selectedTabState.intValue = 0
                homeSearchFlipHost.triggerTagSearch(
                    tag = tag,
                    sourceKey = sourceKey,
                    namespace = if (isNovelTag) "" else namespace,
                    isLightNovel = isNovelTag,
                )
            },
            renderInline = true,
            onDismissFinished = {
                homeSearchFlipHost.standaloneDetailHideOrbState.value = false
                homeSearchFlipHost.standaloneDetailHideCoverState.value = false
                homeSearchFlipHost.standaloneDetailLaunchState.value = null
            },
        )
    }
}

@Composable
internal fun MainShelfSeriesModalSlot(
    sharedTopChromeHost: SharedTopChromeHost,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfSeriesSheetRenderedState: State<Boolean>,
) {
    if (shelfSeriesSheetOpenState.value || shelfSeriesSheetRenderedState.value) {
        sharedTopChromeHost.tab1SeriesModalContent?.invoke()
    }
}

@Composable
internal fun MainStatsAnnotationsZoomModalSlot(
    sharedTopChromeHost: SharedTopChromeHost,
) {
    val active = sharedTopChromeHost.tab2AnnotationsZoomModalActive
    if (active) {
        sharedTopChromeHost.tab2AnnotationsZoomModalContent?.invoke()
    }
}

@Composable
internal fun MainShelfDialogsSlot(
    sharedTopChromeHost: SharedTopChromeHost,
) {
    val hasActiveDialog = sharedTopChromeHost.tab1HasActiveDialog
    var mounted by remember { mutableStateOf(hasActiveDialog) }
    LaunchedEffect(hasActiveDialog) {
        if (hasActiveDialog) {
            mounted = true
        } else if (mounted) {
            // Keep mounted briefly after dismissal so InWindowVitroModal/BottomSheet 140~200ms exit
            // fade/scale completes seamlessly without clipping, while 0 <-> 1 tab switches stay 0-mount.
            delay(320L)
            mounted = false
        }
    }
    if (hasActiveDialog || mounted) {
        sharedTopChromeHost.tab1DialogsContent?.invoke()
    }
}

/**
 * 全页面通用的静态底色背景（置于页面最底层 Z=0）：
 * 保留外部兼容签名，去除原先空转的 120Hz rememberAmbientFlowSeconds 与未用笔刷分配。
 */
@Composable
internal fun AmbientSubpageBackground(
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") topOnlyWhenPagerTransitioning: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isAnimating: Boolean = true,
    @Suppress("UNUSED_PARAMETER") isAnimatingState: State<Boolean>? = null,
    @Suppress("UNUSED_PARAMETER") topLimitFraction: Float = 0.58f,
) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        drawRect(color = palette.background)
    }
}

@Composable
internal fun BoxScope.SharedPagerChevronOverlay(
    sharedChevronHost: com.squartor.reader.ui.screens.SharedPagerChevronHost,
    selectedTabState: MutableIntState,
    hideDockState: State<Boolean>,
    isShelfBatchDockActive: Boolean,
    showAddBookMenuState: MutableState<Boolean>,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    dockCenterIconCenterXPxState: MutableFloatState,
    palette: AppPalette,
    dockBottom: androidx.compose.ui.unit.Dp,
) {
    val activeTab = selectedTabState.intValue
    val activeSlot = when (activeTab) {
        0 -> sharedChevronHost.tab0
        1 -> sharedChevronHost.tab1
        else -> null
    }
    val shouldShowChevron = activeSlot != null &&
        activeSlot.visible &&
        !hideDockState.value &&
        !isShelfBatchDockActive &&
        !showAddBookMenuState.value &&
        !shelfSeriesSheetOpenState.value &&
        !shelfSeriesSheetRenderedState.value
    val chevronPresenceAlphaState = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shouldShowChevron) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
        label = "sharedChevronPresence",
    )
    val chevronMounted by remember {
        androidx.compose.runtime.derivedStateOf { chevronPresenceAlphaState.value > 0.01f }
    }
    val activeSlotState = rememberUpdatedState(activeSlot)
    val chevronActiveState = remember {
        androidx.compose.runtime.derivedStateOf {
            val tab = selectedTabState.intValue
            (tab == 0 || tab == 1) && !hideDockState.value && !shelfSeriesSheetOpenState.value
        }
    }
    val chevronVisibleState = remember {
        androidx.compose.runtime.derivedStateOf {
            val slot = activeSlotState.value
            slot != null &&
                slot.visible &&
                !hideDockState.value &&
                !isShelfBatchDockActive &&
                !showAddBookMenuState.value &&
                !shelfSeriesSheetOpenState.value &&
                !shelfSeriesSheetRenderedState.value
        }
    }
    if (chevronMounted && activeSlot != null) {
        val accentColor = if (activeSlot.accentColor != Color.Unspecified) {
            activeSlot.accentColor
        } else {
            palette.accentText
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = dockBottom + 62.dp + 2.dp)
                .graphicsLayer { alpha = chevronPresenceAlphaState.value },
        ) {
            com.squartor.reader.ui.screens.PagerChevronCue(
                accentColor = accentColor,
                isAtLastPage = activeSlot.isAtLastPage,
                isFlipping = activeSlot.isFlipping,
                isActiveState = chevronActiveState,
                isVisibleState = chevronVisibleState,
                pagerTransitioningState = null,
                forwardContentDescription = activeSlot.forwardContentDescription,
                backwardContentDescription = activeSlot.backwardContentDescription,
                anchorCenterXPxProvider = { dockCenterIconCenterXPxState.floatValue },
                dragFadeProvider = { activeSlot.dragFadeProvider() },
                onClick = { activeSlot.onClick() },
            )
        }
    }
}
