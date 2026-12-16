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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.SettingsHeroTheme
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
    // Reset scroll-hidden Main Dock whenever switching tabs, starting a tab transition, or entering batch mode.
    LaunchedEffect(
        selectedTabState.value,
        isTabPagerTransitioningState.value,
        isShelfBatchDockActive,
        hideDockState.value,
    ) {
        if (sharedTopChromeHost.mainDockScrollHidden) {
            sharedTopChromeHost.mainDockScrollHidden = false
        }
    }
    val homeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
    val isSingleSearchDrillActive = selectedTabState.value == 0 &&
        homeSearchFlipHost?.isSearchFaceState?.value == true &&
        homeSearchFlipHost.isSingleSearchDrillDownState.value
    val lowerMiniDockOnScroll = (sharedTopChromeHost.mainDockScrollHidden || isSingleSearchDrillActive) &&
        !isTabPagerTransitioningState.value &&
        !isShelfBatchDockActive &&
        selectedTabState.value == 0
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

internal val DOCK_CAPTURE_SHADOW_PAD_DP = 24.dp

@Composable
internal fun BoxScope.MainBottomNavigationDockSlot(
    selectedTabState: MutableIntState,
    palette: AppPalette,
    isShelfBatchDockActive: Boolean,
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
    readerFullyOpaque: Boolean,
    dockCenterIconCenterXPxState: MutableFloatState,
    dockBottom: androidx.compose.ui.unit.Dp,
    dockCaptureLayer: GraphicsLayer? = null,
    captureDockForPopoverProvider: () -> Boolean = { false },
    dockOriginInRootRef: Array<Offset>? = null,
    dockCaptureValidRef: BooleanArray? = null,
) {
    val statsAdaptiveChrome = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    val adaptiveDockIsLightOverrideState = remember(statsAdaptiveChrome, isShelfBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isShelfBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockIsLightOverrideState?.value
            } else {
                null
            }
        }
    }
    val adaptiveDockLuminanceState = remember(statsAdaptiveChrome, isShelfBatchDockActive) {
        derivedStateOf {
            if (selectedTabState.intValue == 2 &&
                !isShelfBatchDockActive &&
                statsAdaptiveChrome?.wallFaceState?.value != com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall
            ) {
                statsAdaptiveChrome?.dockZoneLuminanceState?.floatValue ?: -1f
            } else {
                -1f
            }
        }
    }
    // Keep palette & contextualAction composition-stable across Tab 0/1/2 <-> Tab 3 so switching
    // to/from Settings triggers ZERO full-Dock recompositions; Settings accent tint & `+` orb hide
    // are resolved inside LiquidNavigationDock in draw-phase / snapshotFlow.
    val settingsHeroPrimary = SettingsHeroTheme.primary
    val settingsAccentPalette = remember(palette, settingsHeroPrimary) {
        palette.copy(
            primary = SettingsHeroTheme.accent(palette.isLight, settingsHeroPrimary),
            primarySoft = SettingsHeroTheme.dockSoft(palette.isLight, settingsHeroPrimary),
        )
    }
    val hideContextualActionOnSettingsTab = !importInProgress && !importJustCompleted
    val sharedTopChromeHostForDock = LocalSharedTopChromeHost.current
    val statsPureShowcaseActiveState = remember(statsAdaptiveChrome, selectedTabState, isShelfBatchDockActive) {
        derivedStateOf {
            !isShelfBatchDockActive &&
                selectedTabState.intValue == 2 &&
                statsAdaptiveChrome?.pureAllShowcaseModeState?.value == true
        }
    }
    val feedScrollDockHiddenState = remember(sharedTopChromeHostForDock, selectedTabState, isShelfBatchDockActive) {
        derivedStateOf {
            !isShelfBatchDockActive &&
                selectedTabState.intValue == 0 &&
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
        settingsAccentPalette = settingsAccentPalette,
        hideContextualActionOnSettingsTab = hideContextualActionOnSettingsTab,
        adaptivePhotoOverlayMode = false,
        adaptiveSurfaceIsLightOverride = null,
        adaptiveSurfaceOverrideState = adaptiveDockIsLightOverrideState,
        adaptiveLuminanceState = adaptiveDockLuminanceState,
        hidden = hideDockState.value,
        onSelected = onSelected,
        contextualAction = contextualAction,
        onOffscreenSettledChanged = { dockOffscreenSettledState.value = it },
        backdrop = activeDockBackdrop,
        batchMode = isShelfBatchDockActive,
        batchAllSelected = shelfBatchAllSelectedState.value,
        batchHasSelection = shelfBatchHasSelectionState.value,
        batchSingleSelected = shelfBatchSingleSelectedState.value,
        batchDeleteArmed = shelfBatchDeleteArmedState.value,
        onBatchSelectAll = { shelfBatchActionsState.value?.onSelectAll?.invoke() },
        onBatchMoveToShelf = { shelfBatchActionsState.value?.onMoveToShelf?.invoke() },
        onBatchEditSingleBook = { shelfBatchActionsState.value?.onEditSingleBook?.invoke() },
        onBatchMergeSeries = { shelfBatchActionsState.value?.onMergeSeries?.invoke() },
        onBatchDelete = { shelfBatchActionsState.value?.onDelete?.invoke() },
        onBatchExit = { shelfBatchActionsState.value?.onExit?.invoke() },
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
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
            .onGloballyPositioned { coords ->
                dockOriginInRootRef?.set(0, coords.positionInRoot())
            }
            .drawWithContent {
                if (dockCaptureLayer != null && captureDockForPopoverProvider()) {
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx > 1 && hPx > 1) {
                        // Pad the Offscreen FBO on all 4 sides so LiquidNavigationDock's 12-14dp
                        // PrebakedOuterShadow and press-swell never hard-clip to the tight Dock bounds.
                        val padPx = DOCK_CAPTURE_SHADOW_PAD_DP.roundToPx()
                        val padF = padPx.toFloat()
                        dockCaptureLayer.record(size = IntSize(wPx + padPx * 2, hPx + padPx * 2)) {
                            translate(left = padF, top = padF) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        dockCaptureValidRef?.set(0, true)
                        translate(left = -padF, top = -padF) {
                            drawLayer(dockCaptureLayer)
                        }
                        return@drawWithContent
                    }
                }
                dockCaptureValidRef?.set(0, false)
                drawContent()
            }
            .graphicsLayer(),
    )
}

@Composable
internal fun MainOnlineComicDetailSlot(
    homeSearchFlipHost: com.squartor.reader.ui.screens.HomeSearchFlipHost,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    selectedTabState: MutableIntState,
) {
    val content = homeSearchFlipHost.detailPageOverlayContentState.value
    // Root-level guard for system edge-back. The Detail content publishes its animated close
    // request here; keeping this handler in the always-mounted slot prevents the Activity from
    // finishing when the overlay content is hosted through a stored composable lambda.
    // Disabled while closing so edge-back is never swallowed during the retiring flight.
    BackHandler(enabled = content != null && homeSearchFlipHost.detailPageBackEnabledState.value) {
        homeSearchFlipHost.detailPageDismissRequestState.value?.invoke()
    }
    // Parallel retiring online comic flights render strictly below the active Detail page
    // (1:1 mirror of RetiringHeroFlightOverlayLayer below MainReaderHeroOverlay).
    com.squartor.reader.ui.screens.RetiringOnlineComicDetailOverlayLayer(
        retiringFlights = homeSearchFlipHost.retiringDetailFlights,
        liveRectResolver = { key -> homeSearchFlipHost.liveComicCoverRectResolver?.invoke(key) },
    )
    if (content != null) {
        // Rendered in tree order directly above MainHeroUnifiedBlurFreezeContainer and strictly
        // below MainReaderHeroOverlayHost (which uses default zIndex 0f), so opening a local book
        // Reader Hero always covers a closing online comic detail card cleanly.
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            content()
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
