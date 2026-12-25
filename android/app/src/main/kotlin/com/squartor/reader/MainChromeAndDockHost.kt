package com.squartor.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.SharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.VitroPopoverHostState
import com.squartor.reader.ui.glass.computeLightColorWashPalette
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.reader.AudiobookDockCompactState
import com.squartor.reader.ui.reader.GlobalAudiobookMiniBar
import com.squartor.reader.ui.screens.HomeSearchFlipHost
import com.squartor.reader.ui.screens.ReadingNowTopWaterfallAmbient
import com.squartor.reader.ui.screens.SharedPagerChevronHost
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.selectWaterfallBookIds
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.FolderScanCandidate
import com.squartor.reader.ui.state.FolderScanPreviewState
import com.squartor.reader.ui.state.ImportActivity
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Centralized UI-chrome, Dock, Shelf selection/series modal, Settings sub-page, and Tab transition
 * state holder for `SQuartorRootApp`. Keeps high-frequency chrome mutations isolated inside
 * `State` handles so sub-hosts subscribe only to what they need.
 */
@Stable
internal class MainChromeAndDockState(
    val selectedTabState: MutableIntState,
    val showStatsDetailState: MutableState<Boolean>,
    val showImportPageState: MutableState<Boolean>,
    val shelfSelectionModeState: MutableState<Boolean>,
    val shelfBatchAllSelectedState: MutableState<Boolean>,
    val shelfBatchHasSelectionState: MutableState<Boolean>,
    val shelfBatchSingleSelectedState: MutableState<Boolean>,
    val shelfBatchDeleteArmedState: MutableState<Boolean>,
    val shelfBatchActionsState: MutableState<ShelfBatchActions?>,
    val shelfEnterBatchTokenState: MutableIntState,
    val shelfSeriesSheetOpenState: MutableState<Boolean>,
    val shelfSeriesSheetRenderedState: MutableState<Boolean>,
    val shelfDismissSeriesRef: Array<(() -> Unit)?>,
    val settingsSubPageOpenState: MutableState<Boolean>,
    val showAddBookMenuState: MutableState<Boolean>,
    val addPopoverPresentingState: MutableState<Boolean>,
    val folderImportPresentingState: MutableState<Boolean>,
    val addOrbVisibilityState: MutableFloatState,
    val showCreateShelfFromDockState: MutableState<Boolean>,
    val addDockOrbBoundsState: MutableState<Rect?>,
    val statsAdaptiveChromeHost: StatsAdaptiveChromeHost,
    val homeSearchFlipHost: HomeSearchFlipHost,
    val audiobookDockCompactState: AudiobookDockCompactState,
    val sharedPagerChevronHost: SharedPagerChevronHost,
    val sharedTopChromeHost: SharedTopChromeHost,
    val popoverHostState: VitroPopoverHostState,
    val homeShelfMorphState: HomeShelfMorphState,
    val tabTransitionCoordinator: TabTransitionCoordinator,
    val isRecentRowInteractingState: MutableState<Boolean>,
    val dockCenterIconCenterXPxState: MutableFloatState,
    val readingNowRecentCoverBoundsPxState: MutableState<Offset>,
    val dockOffscreenHiddenState: MutableState<Boolean>,
    val rootSubpageParallaxState: MutableFloatState,
) {
    fun dismissOverlaysForBookOpen() {
        showStatsDetailState.value = false
        showImportPageState.value = false
        showAddBookMenuState.value = false
        shelfSelectionModeState.value = false
        shelfBatchSingleSelectedState.value = false
        shelfBatchDeleteArmedState.value = false
        settingsSubPageOpenState.value = false
    }
}

@Composable
internal fun rememberMainChromeAndDockState(
    initialStatsGroupBySeries: Boolean = false,
): MainChromeAndDockState {
    val selectedTabState = rememberSaveable { mutableIntStateOf(0) }
    val showStatsDetailState = rememberSaveable { mutableStateOf(false) }
    val showImportPageState = rememberSaveable { mutableStateOf(false) }
    val shelfSelectionModeState = remember { mutableStateOf(false) }
    val shelfBatchAllSelectedState = remember { mutableStateOf(false) }
    val shelfBatchHasSelectionState = remember { mutableStateOf(false) }
    val shelfBatchSingleSelectedState = remember { mutableStateOf(false) }
    val shelfBatchDeleteArmedState = remember { mutableStateOf(false) }
    val shelfBatchActionsState = remember { mutableStateOf<ShelfBatchActions?>(null) }
    val shelfEnterBatchTokenState = remember { mutableIntStateOf(0) }
    val shelfSeriesSheetOpenState = remember { mutableStateOf(false) }
    val shelfSeriesSheetRenderedState = remember { mutableStateOf(false) }
    val shelfDismissSeriesRef = remember { arrayOfNulls<(() -> Unit)?>(1) }
    val settingsSubPageOpenState = remember { mutableStateOf(false) }
    val showAddBookMenuState = remember { mutableStateOf(false) }
    val addPopoverPresentingState = remember { mutableStateOf(false) }
    val folderImportPresentingState = remember { mutableStateOf(false) }
    val addOrbVisibilityState = remember { mutableFloatStateOf(1f) }
    val showCreateShelfFromDockState = remember { mutableStateOf(false) }
    val addDockOrbBoundsState = remember { mutableStateOf<Rect?>(null) }
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val statsAdaptiveChromeHost = remember { StatsAdaptiveChromeHost() }
    val homeSearchFlipHost = remember(appContext) { HomeSearchFlipHost(appContext, deferDiskPrefsLoad = true) }
    LaunchedEffect(homeSearchFlipHost) {
        homeSearchFlipHost.hydrateSavedPrefsFromDisk()
        com.squartor.reader.ui.screens.OnlineBrowsePrefsSyncBus.version.collect { ver ->
            if (ver > 0L) {
                homeSearchFlipHost.reloadSavedPrefsFromDisk()
            }
        }
    }
    val audiobookDockCompactState = remember { AudiobookDockCompactState() }
    SideEffect {
        audiobookDockCompactState.onExpandFromCompactOrb = {
            audiobookDockCompactState.isCompactRequestedState.value = false
        }
    }
    val sharedPagerChevronHost = remember { SharedPagerChevronHost() }
    val sharedTopChromeHost = remember {
        SharedTopChromeHost().apply {
            tab2GroupBySeries = initialStatsGroupBySeries
        }
    }
    val popoverHostState = rememberVitroPopoverHostState()
    val homeShelfMorphState = remember {
        HomeShelfMorphState(
            isActiveState = mutableStateOf(false),
            morphTState = mutableFloatStateOf(0f),
        )
    }
    val tabTransitionCoordinator = remember { TabTransitionCoordinator(selectedTabState.intValue) }
    val isRecentRowInteractingState = remember { mutableStateOf(false) }
    val dockCenterIconCenterXPxState = remember { mutableFloatStateOf(-1f) }
    val readingNowRecentCoverBoundsPxState = remember { mutableStateOf(Offset.Unspecified) }
    val dockOffscreenHiddenState = remember { mutableStateOf(false) }
    val rootSubpageParallaxState = remember { mutableFloatStateOf(0f) }

    return remember(
        selectedTabState,
        showStatsDetailState,
        showImportPageState,
        tabTransitionCoordinator,
        statsAdaptiveChromeHost,
        homeSearchFlipHost,
        audiobookDockCompactState,
        popoverHostState,
    ) {
        MainChromeAndDockState(
            selectedTabState = selectedTabState,
            showStatsDetailState = showStatsDetailState,
            showImportPageState = showImportPageState,
            shelfSelectionModeState = shelfSelectionModeState,
            shelfBatchAllSelectedState = shelfBatchAllSelectedState,
            shelfBatchHasSelectionState = shelfBatchHasSelectionState,
            shelfBatchSingleSelectedState = shelfBatchSingleSelectedState,
            shelfBatchDeleteArmedState = shelfBatchDeleteArmedState,
            shelfBatchActionsState = shelfBatchActionsState,
            shelfEnterBatchTokenState = shelfEnterBatchTokenState,
            shelfSeriesSheetOpenState = shelfSeriesSheetOpenState,
            shelfSeriesSheetRenderedState = shelfSeriesSheetRenderedState,
            shelfDismissSeriesRef = shelfDismissSeriesRef,
            settingsSubPageOpenState = settingsSubPageOpenState,
            showAddBookMenuState = showAddBookMenuState,
            addPopoverPresentingState = addPopoverPresentingState,
            folderImportPresentingState = folderImportPresentingState,
            addOrbVisibilityState = addOrbVisibilityState,
            showCreateShelfFromDockState = showCreateShelfFromDockState,
            addDockOrbBoundsState = addDockOrbBoundsState,
            statsAdaptiveChromeHost = statsAdaptiveChromeHost,
            homeSearchFlipHost = homeSearchFlipHost,
            audiobookDockCompactState = audiobookDockCompactState,
            sharedPagerChevronHost = sharedPagerChevronHost,
            sharedTopChromeHost = sharedTopChromeHost,
            popoverHostState = popoverHostState,
            homeShelfMorphState = homeShelfMorphState,
            tabTransitionCoordinator = tabTransitionCoordinator,
            isRecentRowInteractingState = isRecentRowInteractingState,
            dockCenterIconCenterXPxState = dockCenterIconCenterXPxState,
            readingNowRecentCoverBoundsPxState = readingNowRecentCoverBoundsPxState,
            dockOffscreenHiddenState = dockOffscreenHiddenState,
            rootSubpageParallaxState = rootSubpageParallaxState,
        )
    }
}

/**
 * Warm FBO metadata cache for the Tab-0 top waterfall slide layer & shared waterfall layer fast-copy.
 */
internal class MainWaterfallSlideCache {
    var recorded = false
    var w = 0
    var h = 0
    var light = false
    var washSeedArgb = 0
    var filterOrd = -1
    var tick = -1
    var flowSec = Float.NaN
    var frozenTickForTransition = -1
    var slideFrameGen = -1
    var sharedFrameGen = 0
    var sharedRecorded = false
    var sharedW = 0
    var sharedH = 0
    var sharedLight = false
    var sharedWashSeedArgb = 0
    var sharedFilterOrd = -1
    var sharedTick = -1
    var sharedFlowSec = Float.NaN
    var preBlurBakeVersion = -1L
    val sharedRecordTick = mutableIntStateOf(0)
}

/**
 * Drives `TabTransitionCoordinator.driveTabSelection`, waterfall slide warm-cache synchronization
 * & release, and ambient VSync flow clock (active ONLY on settled Tab 0 idle).
 */
@Composable
internal fun rememberMainWaterfallFlowAndTabTransitionDriver(
    chromeState: MainChromeAndDockState,
    palette: AppPalette,
    style: ReadingStyle,
    isLight: Boolean,
    overlayCoveringRootState: State<Boolean>,
    retainedReaderBookIdState: State<String?>,
    readerFullyOpaqueState: State<Boolean>,
    isThemeRevealingState: State<Boolean>,
    tabLayerCaches: Array<TabPageLayerCache>,
    tabEpochProviderRef: Array<(Int) -> Int>,
    liveTabEpochProviderRef: Array<(Int) -> Int>,
    isTabInternalTransitionRunning: (Int) -> Boolean,
    sharedWaterfallLayer: GraphicsLayer?,
    waterfallSlideLayer: GraphicsLayer,
    waterfallSlideCache: MainWaterfallSlideCache,
): FloatState {
    val tabTransitionCoordinator = chromeState.tabTransitionCoordinator
    val selectedTabState = chromeState.selectedTabState
    val homeShelfMorphState = chromeState.homeShelfMorphState
    val isTabPagerTransitioningState = tabTransitionCoordinator.isTransitioningState

    val waterfallFlowCoolDownReadyState = remember { mutableStateOf(true) }
    LaunchedEffect(tabTransitionCoordinator, retainedReaderBookIdState, chromeState.homeSearchFlipHost) {
        snapshotFlow {
            val detailHost = chromeState.homeSearchFlipHost
            val detailActive = detailHost.detailPageOverlayContentState.value != null ||
                detailHost.standaloneDetailLaunchState.value != null ||
                detailHost.detailHeroBookIdState.value != null ||
                detailHost.retiringDetailFlights.isNotEmpty()
            Triple(
                tabTransitionCoordinator.isTransitioningState.value,
                tabTransitionCoordinator.settledTabState.intValue,
                retainedReaderBookIdState.value != null || detailActive,
            )
        }.collectLatest { (isTrans, settledTab, readerOrDetailRetained) ->
            if (isTrans || settledTab != 0 || readerOrDetailRetained) {
                waterfallFlowCoolDownReadyState.value = false
            } else if (!waterfallFlowCoolDownReadyState.value) {
                // 切回 Tab 0 或 Hero/详情页关书落位后错峰 96ms 再恢复瀑布流 60fps 漂移与预模糊，
                // 避免关书最后一帧与全屏 Vitro 液态玻璃解冻同帧叠加触发掉帧尖峰。
                delay(96L)
                waterfallFlowCoolDownReadyState.value = true
            }
        }
    }
    val ambientFlowActiveState = remember {
        derivedStateOf {
            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                !overlayCoveringRootState.value &&
                selectedTabState.intValue == 0 &&
                tabTransitionCoordinator.settledTabState.intValue == 0 &&
                !chromeState.homeSearchFlipHost.isSearchFaceState.value &&
                chromeState.homeSearchFlipHost.flipProgressState.floatValue <=
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW &&
                waterfallFlowCoolDownReadyState.value &&
                !chromeState.showStatsDetailState.value &&
                !chromeState.showImportPageState.value &&
                retainedReaderBookIdState.value == null &&
                !readerFullyOpaqueState.value &&
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value == null &&
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value == null &&
                chromeState.homeSearchFlipHost.detailHeroBookIdState.value == null &&
                chromeState.homeSearchFlipHost.retiringDetailFlights.isEmpty() &&
                !isThemeRevealingState.value &&
                !tabTransitionCoordinator.isTransitioningState.value &&
                !chromeState.showAddBookMenuState.value &&
                !chromeState.addPopoverPresentingState.value &&
                !chromeState.showCreateShelfFromDockState.value
        }
    }
    val waterfallMinFrameIntervalNanos = if (com.squartor.reader.ui.glass.RenderPerfLabState.waterfallLowFps24) {
        42_000_000L
    } else {
        27_000_000L
    }
    val sharedFlowSecondsState = rememberAmbientFlowSeconds(
        isActiveState = ambientFlowActiveState,
        minFrameIntervalNanos = waterfallMinFrameIntervalNanos,
    )

    val latestIsLightForTabTransState = rememberUpdatedState(isLight)
    val latestWashSeedArgbState = rememberUpdatedState(palette.primary.toArgb())
    val latestFilterOrdState = rememberUpdatedState(
        style.activeWaterfallFilter(palette.isLight).ordinal * 16 +
            style.activeWaterfallTransitionStyle(palette.isLight).ordinal,
    )

    fun isWaterfallSlideFresh(
        expectedLight: Boolean,
        expectedTick: Int,
    ): Boolean {
        val expectedWash = latestWashSeedArgbState.value
        val expectedFilter = latestFilterOrdState.value
        if (!waterfallSlideCache.recorded ||
            waterfallSlideCache.w <= 0 ||
            waterfallSlideCache.h <= 0 ||
            waterfallSlideCache.light != expectedLight ||
            waterfallSlideCache.washSeedArgb != expectedWash ||
            waterfallSlideCache.filterOrd != expectedFilter ||
            waterfallSlideCache.tick != expectedTick ||
            waterfallSlideCache.flowSec.isNaN()
        ) {
            return false
        }
        // Require exact frame-generation lockstep with `sharedWaterfallLayer` (0.00px drift on BOTH
        // exit and return — eliminates the old 1.8s stale-snapshot jump across Tab 0 <-> 1/2/3!).
        return waterfallSlideCache.slideFrameGen == waterfallSlideCache.sharedFrameGen
    }

    fun canFastCopySharedWaterfall(
        expectedLight: Boolean,
        expectedTick: Int,
    ): Boolean {
        val expectedWash = latestWashSeedArgbState.value
        val expectedFilter = latestFilterOrdState.value
        return sharedWaterfallLayer != null &&
            waterfallSlideCache.sharedRecorded &&
            waterfallSlideCache.sharedW > 0 &&
            waterfallSlideCache.sharedH > 0 &&
            waterfallSlideCache.sharedLight == expectedLight &&
            waterfallSlideCache.sharedWashSeedArgb == expectedWash &&
            waterfallSlideCache.sharedFilterOrd == expectedFilter &&
            waterfallSlideCache.sharedTick == expectedTick
    }

    DisposableEffect(tabTransitionCoordinator) {
        onDispose {
            waterfallSlideCache.frozenTickForTransition = -1
            tabTransitionCoordinator.disposeTransitionFlags()
        }
    }

    LaunchedEffect(selectedTabState, tabTransitionCoordinator) {
        tabTransitionCoordinator.driveTabSelection(
            selectedTabState = selectedTabState,
            onBeforeStartTransition = { fromTab, toTab ->
                // 切页开始前原子冻结双端 tabEpoch 与瀑布流 versionTick，杜绝滑动中途后台封面解码触发重录或闪帧
                tabTransitionCoordinator.freezeTransitionEpochs(
                    fromTab = fromTab,
                    toTab = toTab,
                    liveEpochProvider = liveTabEpochProviderRef[0],
                )
                val frozenTick = CoverAssetCache.waterfallVersionTick
                waterfallSlideCache.frozenTickForTransition = frozenTick
                if (fromTab == 0 || toTab == 0) {
                    val curFlow = sharedFlowSecondsState.floatValue
                    val tab0Cache = tabLayerCaches[0]
                    val isSearchFaceNow = chromeState.homeSearchFlipHost.isSearchFaceState.value
                    val tab0FlipT = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                    val tab0MidFlip = tab0FlipT in 0.005f..0.995f
                    // Sync Tab 0's frozen glass-card layer (`pageLayers[0]`) with the exact
                    // `waterfallPreBlur.bakeVersion` on BOTH exit and return so the big Hero / Footprint
                    // cards never snap to an older blurred waterfall frame during Tab 0 <-> 1/2/3 slides.
                    val isDynamicWaterfall =
                        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                            com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                    val curPreBlurVer = waterfallSlideCache.preBlurBakeVersion
                    val tab0FaceMismatched = tab0Cache.recordedComicFace != isSearchFaceNow || tab0MidFlip
                    val canReuseWarmTab0Bitmap = tab0Cache.bitmap != null &&
                        !tab0FaceMismatched &&
                        shouldReuseTab0HardwareBitmapForSlide(
                            isSearchFace = isSearchFaceNow,
                            isDynamicWaterfall = isDynamicWaterfall,
                            curFlowSec = curFlow,
                            bitmapFlowSec = tab0Cache.bitmapFlowSec,
                        )
                    val tab0FlowDrifted = !canReuseWarmTab0Bitmap && !isSearchFaceNow && isDynamicWaterfall && (
                        tab0Cache.recordedFlowSec.isNaN() ||
                            (curPreBlurVer > 0L && tab0Cache.recordedWaterfallBakeVersion != curPreBlurVer) ||
                            (curPreBlurVer <= 0L && abs(tab0Cache.recordedFlowSec - curFlow) > 0.02f) ||
                            (tab0Cache.bitmap != null && (
                                tab0Cache.bitmapFlowSec.isNaN() ||
                                    (curPreBlurVer > 0L && tab0Cache.bitmapWaterfallBakeVersion != curPreBlurVer) ||
                                    (curPreBlurVer <= 0L && abs(tab0Cache.bitmapFlowSec - curFlow) > 0.02f)
                                ))
                        )
                    if (!tab0Cache.hasRecorded || tab0FlowDrifted || tab0FaceMismatched) {
                        tab0Cache.dirtyRevision++
                        tab0Cache.bitmap = null
                    }
                    // Exact frame-gen sync: whenever live Tab 0 rendered any newer waterfall frame
                    // (`slideFrameGen != sharedFrameGen`), mark slide FBO stale while keeping
                    // `sharedRecorded = true` so `canFastCopySharedWaterfall` blits `sharedWaterfallLayer`
                    // in 0.05ms on Frame 0 (0.00px cover jump on BOTH exit and return!).
                    if (waterfallSlideCache.recorded &&
                        waterfallSlideCache.slideFrameGen != waterfallSlideCache.sharedFrameGen
                    ) {
                        waterfallSlideCache.recorded = false
                    }
                }
                if (fromTab == 1 || toTab == 1) {
                    val isDynamicShelfWf =
                        com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                            com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                    val curShelfFlow = chromeState.sharedTopChromeHost.tab1WaterfallFlowSecProvider?.invoke()
                    if (curShelfFlow != null) {
                        val tab1Cache = tabLayerCaches[1]
                        val tab1FlowDrifted = isDynamicShelfWf && (
                            tab1Cache.recordedFlowSec.isNaN() ||
                                abs(tab1Cache.recordedFlowSec - curShelfFlow) > 0.02f ||
                                (tab1Cache.bitmap != null &&
                                    (tab1Cache.bitmapFlowSec.isNaN() || abs(tab1Cache.bitmapFlowSec - curShelfFlow) > 0.02f))
                            )
                        if (!tab1Cache.hasRecorded || tab1FlowDrifted) {
                            tab1Cache.dirtyRevision++
                            tab1Cache.bitmap = null
                        }
                    }
                }
                if (fromTab in 0..3 && isTabInternalTransitionRunning(fromTab)) {
                    tabLayerCaches[fromTab].dirtyRevision++
                    tabLayerCaches[fromTab].bitmap = null
                }
                if (toTab in 0..3 && isTabInternalTransitionRunning(toTab)) {
                    tabLayerCaches[toTab].dirtyRevision++
                    tabLayerCaches[toTab].bitmap = null
                }
            },
            needsPrepareProvider = { fromTab, targetTab ->
                val fromEpoch = tabEpochProviderRef[0](fromTab)
                val toEpoch = tabEpochProviderRef[0](targetTab)
                val fromCache = tabLayerCaches[fromTab]
                val toCache = tabLayerCaches[targetTab]
                val hasValidFromBitmap = fromCache.bitmap != null &&
                    fromCache.bitmapEpoch == fromEpoch &&
                    fromCache.bitmapRevision == fromCache.dirtyRevision
                val needRecordFrom = fromTab in 0..3 && !hasValidFromBitmap && (
                    !fromCache.hasRecorded ||
                        fromCache.recordedEpoch != fromEpoch ||
                        fromCache.recordedRevision != fromCache.dirtyRevision
                    )
                val hasValidToBitmap = toCache.bitmap != null &&
                    toCache.bitmapEpoch == toEpoch &&
                    toCache.bitmapRevision == toCache.dirtyRevision
                val needRecordTo = targetTab in 0..3 && !hasValidToBitmap && (
                    !toCache.hasRecorded ||
                        toCache.recordedEpoch != toEpoch ||
                        toCache.recordedRevision != toCache.dirtyRevision
                    )
                val expectedTick = waterfallSlideCache.frozenTickForTransition
                    .takeIf { it >= 0 }
                    ?: CoverAssetCache.waterfallVersionTick
                val curLight = latestIsLightForTabTransState.value
                val needWaterfall = (fromTab == 0 || targetTab == 0) &&
                    !canFastCopySharedWaterfall(curLight, expectedTick) &&
                    !isWaterfallSlideFresh(
                        expectedLight = curLight,
                        expectedTick = expectedTick,
                    )
                needRecordFrom || needRecordTo || needWaterfall
            },
            isPrepareStillPending = { fromTab, targetTab ->
                val fromEpoch = tabEpochProviderRef[0](fromTab)
                val toEpoch = tabEpochProviderRef[0](targetTab)
                val fromCache = tabLayerCaches[fromTab]
                val toCache = tabLayerCaches[targetTab]
                val fromValidBitmap = fromCache.bitmap != null &&
                    fromCache.bitmapEpoch == fromEpoch &&
                    fromCache.bitmapRevision == fromCache.dirtyRevision
                val toValidBitmap = toCache.bitmap != null &&
                    toCache.bitmapEpoch == toEpoch &&
                    toCache.bitmapRevision == toCache.dirtyRevision
                val expectedTick = waterfallSlideCache.frozenTickForTransition
                    .takeIf { it >= 0 }
                    ?: CoverAssetCache.waterfallVersionTick
                val curLight = latestIsLightForTabTransState.value
                val needWaterfall = (fromTab == 0 || targetTab == 0) &&
                    !canFastCopySharedWaterfall(curLight, expectedTick) &&
                    !isWaterfallSlideFresh(
                        expectedLight = curLight,
                        expectedTick = expectedTick,
                    )
                needWaterfall ||
                    (fromTab in 0..3 && !fromValidBitmap && (!fromCache.hasRecorded || fromCache.recordedEpoch != fromEpoch || fromCache.recordedRevision != fromCache.dirtyRevision)) ||
                    (targetTab in 0..3 && !toValidBitmap && (!toCache.hasRecorded || toCache.recordedEpoch != toEpoch || toCache.recordedRevision != toCache.dirtyRevision))
            },
            onTransitionCompleted = { _, _ ->
                waterfallSlideCache.frozenTickForTransition = -1
                // 静置切页间保持 waterfallSlideLayer 暖缓存（不因落位 Tab 2/3 立即销毁 FBO），
                // 仅在进全屏阅读器、深浅切换或封面变更时由下方 snapshotFlow 统一释放，显著压低 3->0 / 2->0 返回首帧录制尖峰。
            },
        )
    }

    // 在四页静置切页间保持 waterfallSlideLayer 暖缓存（供 1->0 / 2->0 / 3->0 零录制直滑）；
    // 仅在进全屏阅读器、主题深浅切换或封面 tick 变更时统一释放显存，零异步清除竞态且零根部重组。
    LaunchedEffect(Unit) {
        snapshotFlow {
            val isTrans = isTabPagerTransitioningState.value
            val curLight = latestIsLightForTabTransState.value
            val liveTick = CoverAssetCache.waterfallVersionTick
            val coverChanged = waterfallSlideCache.recorded &&
                waterfallSlideCache.tick >= 0 &&
                waterfallSlideCache.tick != liveTick
            !isTrans && (
                readerFullyOpaqueState.value ||
                    isThemeRevealingState.value ||
                    (waterfallSlideCache.recorded && waterfallSlideCache.light != curLight) ||
                    coverChanged
                )
        }.collect { shouldRelease ->
            if (shouldRelease && !isTabPagerTransitioningState.value) {
                waterfallSlideCache.sharedRecorded = false
                if (waterfallSlideCache.recorded) {
                    waterfallSlideCache.recorded = false
                    waterfallSlideCache.frozenTickForTransition = -1
                    waterfallSlideLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
            }
        }
    }

    return sharedFlowSecondsState
}

/**
 * Passive vertical scroll observer for iOS 26 Apple Music dual-state dock compaction:
 * never consumes scroll deltas (returns Offset.Zero), skips Tab 2 Stats 2D poster wall,
 * compacts Dock -> `[CurrentTabOrb] [AudiobookMiniCapsule] [+]` after 32dp downward scroll
 * and expands cleanly back after 18dp upward scroll.
 */
@Composable
internal fun rememberAudiobookScrollCompactConnection(
    audiobookDockCompactState: AudiobookDockCompactState,
    selectedTabState: MutableIntState,
    density: Density,
): NestedScrollConnection = remember(audiobookDockCompactState, selectedTabState, density) {
    val compactDownThresholdPx = with(density) { 32.dp.toPx() }
    val expandUpThresholdPx = with(density) { 18.dp.toPx() }
    object : NestedScrollConnection {
        private var downAccumPx = 0f
        private var upAccumPx = 0f
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val dy = consumed.y
            if (!audiobookDockCompactState.isAudiobookMiniVisibleState.value ||
                selectedTabState.intValue == 2
            ) {
                downAccumPx = 0f
                upAccumPx = 0f
                return Offset.Zero
            }
            if (dy < -0.5f) {
                downAccumPx += -dy
                upAccumPx = 0f
                if (downAccumPx >= compactDownThresholdPx &&
                    !audiobookDockCompactState.isCompactRequestedState.value
                ) {
                    audiobookDockCompactState.isCompactRequestedState.value = true
                    downAccumPx = 0f
                }
            } else if (dy > 0.5f) {
                upAccumPx += dy
                downAccumPx = 0f
                if (upAccumPx >= expandUpThresholdPx &&
                    audiobookDockCompactState.isCompactRequestedState.value
                ) {
                    audiobookDockCompactState.isCompactRequestedState.value = false
                    upAccumPx = 0f
                }
            }
            return Offset.Zero
        }
    }
}

/**
 * Isolated Top Chrome, Main Dock (`+ ↔ ⇄` contextual orb & add popover), SeriesModal, and Sub-page
 * host layer mounted inside the unified app blur-freeze container (`readerFullyOpaque = false`).
 */
@Composable
internal fun BoxScope.MainChromeAndSubpagesHost(
    viewModel: AppViewModel,
    chromeState: MainChromeAndDockState,
    heroState: MainReaderHeroState,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    needRootBackdrop: Boolean,
    rootBackdrop: GlassBackdrop,
    activeDockBackdrop: GlassBackdrop?,
    shelves: List<String>,
    displayTabBooks: List<BookEntry>,
    displayTabDailyTotals: Map<String, Int>,
    displayTabStats: Map<String, Map<String, Int>>,
    importActivity: ImportActivity?,
    importInProgress: Boolean,
    importProgress: Float,
    importJustCompleted: Boolean,
    errorMessage: String?,
    hideDockState: State<Boolean>,
    dockOffscreenSettledState: MutableState<Boolean>,
    stableOpenBook: (BookEntry) -> Unit,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    folderScanPreview: FolderScanPreviewState?,
    onConfirmFolderImport: (List<FolderScanCandidate>) -> Unit,
    renderTopChromeAndSubpages: Boolean = true,
    renderBottomDocksAndPopovers: Boolean = true,
    heroDockRetreatDepthProvider: (() -> Float)? = null,
    heroOverlayOpenTargetProvider: (() -> Boolean)? = null,
    isHeroDockFreezeActiveProvider: (() -> Boolean)? = null,
    dockBackdropVersionProvider: (() -> Long)? = null,
) {
    // Dismiss `+` popover menu cleanly whenever Stats Tab 2 enters pure `All` showcase mode
    // or Discovery/Shelf continuous scroll hides the Main Dock.
    if (renderBottomDocksAndPopovers) {
        LaunchedEffect(chromeState.statsAdaptiveChromeHost, chromeState.sharedTopChromeHost) {
            snapshotFlow {
                (chromeState.selectedTabState.intValue == 2 &&
                    chromeState.statsAdaptiveChromeHost.pureAllShowcaseModeState.value) ||
                    ((chromeState.selectedTabState.intValue == 0 || chromeState.selectedTabState.intValue == 1) &&
                        chromeState.sharedTopChromeHost.mainDockScrollHidden)
            }.distinctUntilChanged().collect { shouldDismissAddMenu ->
                if (shouldDismissAddMenu) {
                    chromeState.showAddBookMenuState.value = false
                }
            }
        }
    }

    val tabCoord = chromeState.tabTransitionCoordinator
    MainSubpagesAndDockLayer(
        viewModel = viewModel,
        style = style,
        palette = palette,
        isLight = isLight,
        needRootBackdrop = needRootBackdrop,
        rootBackdrop = rootBackdrop,
        activeDockBackdrop = activeDockBackdrop,
        popoverHostState = chromeState.popoverHostState,
        sharedTopChromeHost = chromeState.sharedTopChromeHost,
        shelves = shelves,
        displayTabBooks = displayTabBooks,
        displayTabDailyTotals = displayTabDailyTotals,
        displayTabStats = displayTabStats,
        importActivity = importActivity,
        importInProgress = importInProgress,
        importProgress = importProgress,
        importJustCompleted = importJustCompleted,
        errorMessage = errorMessage,
        selectedTabState = chromeState.selectedTabState,
        showStatsDetailState = chromeState.showStatsDetailState,
        showImportPageState = chromeState.showImportPageState,
        shelfSelectionModeState = chromeState.shelfSelectionModeState,
        shelfBatchAllSelectedState = chromeState.shelfBatchAllSelectedState,
        shelfBatchHasSelectionState = chromeState.shelfBatchHasSelectionState,
        shelfBatchSingleSelectedState = chromeState.shelfBatchSingleSelectedState,
        shelfBatchDeleteArmedState = chromeState.shelfBatchDeleteArmedState,
        shelfBatchActionsState = chromeState.shelfBatchActionsState,
        shelfEnterBatchTokenState = chromeState.shelfEnterBatchTokenState,
        shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
        shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
        settingsSubPageOpenState = chromeState.settingsSubPageOpenState,
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        retiringHeroBookIdsState = remember(heroState, chromeState) {
            derivedStateOf {
                val detailHost = chromeState.homeSearchFlipHost
                val hasActiveDetail = detailHost.detailPageOverlayContentState.value != null ||
                    detailHost.standaloneDetailLaunchState.value != null
                buildList {
                    heroState.retiringHeroFlights.forEach { add(it.book.id) }
                    if (hasActiveDetail) {
                        detailHost.detailHeroBookIdState.value?.let { add(it) }
                    }
                    detailHost.retiringDetailFlights.forEach { f ->
                        f.sourceBookId?.let { add(it) }
                    }
                }
            }
        },
        hideDockState = hideDockState,
        dockOffscreenSettledState = dockOffscreenSettledState,
        // MainSubpagesAndDockLayer 整体处于外层统一冻结容器之内，readerFullyOpaque 时外层 drawWithContent 已直接早退（0 GPU）；
        // 始终保持 readerFullyOpaque = false 避免顶栏卸载与 Dock 退化为乳白 Glass.Identity，彻底根除关书首帧顶栏/Dock 闪现。
        readerFullyOpaque = false,
        showAddBookMenuState = chromeState.showAddBookMenuState,
        addPopoverPresentingState = chromeState.addPopoverPresentingState,
        folderImportPresentingState = chromeState.folderImportPresentingState,
        addOrbVisibilityState = chromeState.addOrbVisibilityState,
        showCreateShelfFromDockState = chromeState.showCreateShelfFromDockState,
        addDockOrbBoundsState = chromeState.addDockOrbBoundsState,
        dockCenterIconCenterXPxState = chromeState.dockCenterIconCenterXPxState,
        isTabPagerTransitioningState = tabCoord.isTransitioningState,
        settledTabState = tabCoord.settledTabState,
        activeTransitionPreparingState = tabCoord.preparingState,
        activeTransitionFromTabState = tabCoord.fromTabState,
        activeTransitionToTabState = tabCoord.toTabState,
        activeTransitionProgress = tabCoord.progress,
        stableOpenBook = stableOpenBook,
        onPickBookFiles = onPickBookFiles,
        onPickBookFolder = onPickBookFolder,
        folderScanPreview = folderScanPreview,
        onConfirmFolderImport = onConfirmFolderImport,
        renderTopChromeAndSubpages = renderTopChromeAndSubpages,
        renderBottomDocksAndPopovers = renderBottomDocksAndPopovers,
        heroDockRetreatDepthProvider = heroDockRetreatDepthProvider,
        heroOverlayOpenTargetProvider = heroOverlayOpenTargetProvider,
        isHeroDockFreezeActiveProvider = isHeroDockFreezeActiveProvider,
        dockBackdropVersionProvider = dockBackdropVersionProvider,
        rootSubpageParallaxState = chromeState.rootSubpageParallaxState,
    )
}

/**
 * Isolated recomposition host for `GlobalAudiobookMiniBar`:
 * collects `viewModel.audiobookState` inside its own scope so per-sentence TTS ticks and
 * tab/showcase toggles never recompose `SQuartorRootApp` or the 4 Tab screens!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainGlobalAudiobookMiniBarHost(
    viewModel: AppViewModel,
    activeBook: BookEntry?,
    activeBookState: State<BookEntry?>? = null,
    retainedReaderBookIdState: State<String?>,
    palette: AppPalette,
    chromeState: MainChromeAndDockState,
    sourceCapsuleAlphaState: State<Float>,
    backdrop: GlassBackdrop?,
    onCoverBoundsChanged: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val resolvedActiveBook = activeBookState?.value ?: activeBook
    val audiobookState by viewModel.audiobookState.collectAsState()
    val selectedTab = chromeState.selectedTabState.value
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(navBarBottom)
    val isTab2PureShowcase = selectedTab == 2 && chromeState.statsAdaptiveChromeHost.pureAllShowcaseModeState.value
    val shelfSeriesOpen = chromeState.shelfSeriesSheetOpenState.value
    val shelfSelecting = chromeState.shelfSelectionModeState.value
    val settingsSubOpen = chromeState.settingsSubPageOpenState.value
    val addMenuOpen = chromeState.showAddBookMenuState.value
    val addPopoverOpen = chromeState.addPopoverPresentingState.value
    // Separate business presence from spatial-morph handoff: NEVER gate miniBarBaseVisible on
    // !audiobookPlayerExpanded so opening/closing the full-screen player never triggers a
    // reverse slideInVertically / slideOutVertically bounce on GlobalAudiobookMiniBar or Main Dock.
    val miniBarBaseVisible = audiobookState.active &&
        (audiobookState.isPlaying || audiobookState.hasStartedPlayback) &&
        resolvedActiveBook == null &&
        retainedReaderBookIdState.value == null &&
        !chromeState.showStatsDetailState.value &&
        !chromeState.showImportPageState.value &&
        !(selectedTab == 1 && (shelfSeriesOpen || shelfSelecting)) &&
        !(selectedTab == 3 && settingsSubOpen) &&
        !isTab2PureShowcase &&
        !addMenuOpen &&
        !addPopoverOpen

    SideEffect {
        chromeState.audiobookDockCompactState.isAudiobookMiniVisibleState.value = miniBarBaseVisible
    }
    LaunchedEffect(
        miniBarBaseVisible,
        selectedTab,
        shelfSelecting,
        addMenuOpen,
        addPopoverOpen,
    ) {
        chromeState.audiobookDockCompactState.isCompactRequestedState.value = false
    }

    GlobalAudiobookMiniBar(
        visible = miniBarBaseVisible,
        state = audiobookState,
        palette = palette,
        onExpandPlayer = { viewModel.openAudiobookPlayer(null) },
        onExpandPlayerWithBounds = { rect -> viewModel.openAudiobookPlayer(rect) },
        onTogglePlayPause = { viewModel.audiobookManager.togglePlayPause() },
        onStop = viewModel::stopAudiobook,
        backdrop = backdrop,
        compactProgressProvider = { chromeState.audiobookDockCompactState.compactProgressState.floatValue },
        handoffAlphaProvider = { sourceCapsuleAlphaState.value },
        dockBottom = dockBottom,
        hasRightContextualOrb = true,
        extraBottomClearance = if (selectedTab == 2) 56.dp else 0.dp,
        onCoverBoundsChanged = onCoverBoundsChanged,
        modifier = modifier,
    )
}

internal const val WATERFALL_MIN_BAKE_INTERVAL_MS = 84L

/**
 * Tab-0 persistent top diagonal cover waterfall producer, status-bar scrim, warm `waterfallSlideLayer`
 * recorder, and 68%-height `waterfallPreBlur.bakeTopRegion` pipeline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainSharedTopWaterfallAmbientProducer(
    displayTabBooks: List<BookEntry>,
    palette: AppPalette,
    style: ReadingStyle,
    useSharedPreBlur: Boolean,
    sharedPreBlurFullResDp: Float,
    sharedPreBlurDownsampleScale: Float,
    sharedWaterfallVitroBackdrop: GlassBackdrop,
    sharedWaterfallLayer: GraphicsLayer?,
    sharedWaterfallCoordsState: MutableState<LayoutCoordinates?>,
    waterfallPreBlur: SharedPreBlurredVitroBackdrop,
    waterfallSlideLayer: GraphicsLayer,
    waterfallSlideCache: MainWaterfallSlideCache,
    tabCoord: TabTransitionCoordinator,
    ambientGlowColorsState: State<Pair<Color, Color>>,
    sharedFlowSecondsState: FloatState,
    showSharedTopWaterfallState: State<Boolean>,
    readerFullyOpaqueState: State<Boolean>,
    retainedReaderBookIdState: State<String?>? = null,
    isDetailActiveProvider: (() -> Boolean)? = null,
    isThemeRevealingState: State<Boolean>,
    onForceRefreshTab0LayerCache: (() -> Unit)? = null,
) {
    val isTabPagerTransitioningState = tabCoord.isTransitioningState
    val curBlurDpCenti = (sharedPreBlurFullResDp * 100f).roundToInt()
    val materialReentryTracker = remember {
        object {
            var lastBlurDpCenti: Int = curBlurDpCenti
            var pendingForceBakeOnTab0: Boolean = false
            var lastBakedFlowSec: Float = Float.NaN
        }
    }
    if (materialReentryTracker.lastBlurDpCenti != curBlurDpCenti) {
        materialReentryTracker.lastBlurDpCenti = curBlurDpCenti
        waterfallSlideCache.recorded = false
        waterfallSlideCache.sharedRecorded = false
        materialReentryTracker.pendingForceBakeOnTab0 = true
    }
    val sharedWaterfallBookIds = remember(displayTabBooks, style.hideR18InWaterfall) {
        selectWaterfallBookIds(displayTabBooks, maxCount = 48, hideR18 = style.hideR18InWaterfall)
    }
    val hasWaterfallCovers = sharedWaterfallBookIds.isNotEmpty()
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    if (sharedTopChromeHost != null && sharedTopChromeHost.tab0HasWaterfallCovers != hasWaterfallCovers) {
        androidx.compose.runtime.SideEffect {
            sharedTopChromeHost.tab0HasWaterfallCovers = hasWaterfallCovers
        }
    }
    LaunchedEffect(sharedWaterfallBookIds) {
        waterfallSlideCache.recorded = false
        waterfallSlideCache.sharedRecorded = false
    }
    val sharedStatusTopInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val lightWaterfallUsesWash = hasWaterfallCovers && style.activeWaterfallFilter(true).usesLightColorWashStage
    val sharedStatusScrimColor = remember(palette.isLight, palette.background, palette.primary, lightWaterfallUsesWash) {
        if (palette.isLight) {
            if (lightWaterfallUsesWash) computeLightColorWashPalette(palette.primary).shadow else Color.White
        } else {
            lerpColor(palette.background, Color.White, 0.055f)
        }
    }
    val sharedStatusScrimPeak = when {
        !hasWaterfallCovers -> 0f
        !palette.isLight -> 0.72f
        lightWaterfallUsesWash -> 0.24f
        else -> 0.34f
    }
    val sharedStatusScrimBrush = remember(sharedStatusScrimColor, sharedStatusScrimPeak) {
        Brush.verticalGradient(
            0.00f to sharedStatusScrimColor.copy(alpha = sharedStatusScrimPeak),
            0.45f to sharedStatusScrimColor.copy(alpha = sharedStatusScrimPeak * 0.36f),
            1.00f to sharedStatusScrimColor.copy(alpha = 0f),
        )
    }

    val homeStageSurfaceBg = palette.unifiedCanvasBackground
    val darkTopCoolBlackBrush = remember(palette.isLight, hasWaterfallCovers) {
        if (palette.isLight || !hasWaterfallCovers) {
            null
        } else {
            val coolBlack = Color(0xFF0C0C11)
            Brush.verticalGradient(
                0.00f to coolBlack,
                0.42f to coolBlack.copy(alpha = 0.94f),
                0.72f to coolBlack.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(homeStageSurfaceBg),
    ) {
        if (darkTopCoolBlackBrush != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(sharedStatusTopInset + 148.dp)
                    .background(darkTopCoolBlackBrush),
            )
        }
        val waterfallTickState = remember {
            derivedStateOf {
                if (isTabPagerTransitioningState.value && waterfallSlideCache.frozenTickForTransition >= 0) {
                    waterfallSlideCache.frozenTickForTransition
                } else {
                    CoverAssetCache.waterfallVersionTick
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val cur = sharedWaterfallCoordsState.value
                    if ((!isTabPagerTransitioningState.value || cur == null || !cur.isAttached) && cur !== coords) {
                        sharedWaterfallCoordsState.value = coords
                    }
                }
                .drawWithContent {
                    syncVitroBackdropCoordinates(
                        from = sharedWaterfallVitroBackdrop,
                        to = waterfallPreBlur.backdrop,
                        fallbackCoords = sharedWaterfallCoordsState.value,
                    )
                    if (!showSharedTopWaterfallState.value) {
                        val labWaterfallOff = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                            com.squartor.reader.ui.glass.LabWaterfallMode.Off
                        if (waterfallSlideCache.recorded &&
                            (readerFullyOpaqueState.value || isThemeRevealingState.value || labWaterfallOff)
                        ) {
                            waterfallSlideCache.recorded = false
                            if (labWaterfallOff) {
                                waterfallSlideCache.sharedRecorded = false
                            }
                            waterfallSlideLayer.compositingStrategy = LayerCompositingStrategy.Auto
                        }
                        return@drawWithContent
                    }
                    val isTrans = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                    val isPreparing = isTrans && tabCoord.preparingState.value
                    val isSliding = isTrans && tabCoord.isSlidingState.value
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if ((isPreparing || isSliding) && wPx > 0 && hPx > 0) {
                        val curWashArgb = palette.primary.toArgb()
                        val curFilterOrd = style.activeWaterfallFilter(palette.isLight).ordinal * 16 +
                            style.activeWaterfallTransitionStyle(palette.isLight).ordinal
                        if (isSliding &&
                            waterfallSlideCache.recorded &&
                            waterfallSlideCache.slideFrameGen == waterfallSlideCache.sharedFrameGen &&
                            waterfallSlideCache.w == wPx &&
                            waterfallSlideCache.h == hPx &&
                            waterfallSlideCache.light == palette.isLight &&
                            waterfallSlideCache.washSeedArgb == curWashArgb &&
                            waterfallSlideCache.filterOrd == curFilterOrd
                        ) {
                            return@drawWithContent
                        }
                        val expectedTick = waterfallSlideCache.frozenTickForTransition
                            .takeIf { it >= 0 }
                            ?: CoverAssetCache.waterfallVersionTick
                        val curFlow = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                            sharedFlowSecondsState.floatValue
                        }
                        val isLeavingHome = tabCoord.fromTabState.value == 0
                        val canReuse = waterfallSlideCache.recorded &&
                            waterfallSlideCache.slideFrameGen == waterfallSlideCache.sharedFrameGen &&
                            waterfallSlideCache.w == wPx &&
                            waterfallSlideCache.h == hPx &&
                            waterfallSlideCache.light == palette.isLight &&
                            waterfallSlideCache.washSeedArgb == curWashArgb &&
                            waterfallSlideCache.filterOrd == curFilterOrd &&
                            waterfallSlideCache.tick == expectedTick &&
                            !waterfallSlideCache.flowSec.isNaN()
                        if (!canReuse) {
                            val copyLayer = if (sharedWaterfallLayer != null &&
                                waterfallSlideCache.sharedRecorded &&
                                waterfallSlideCache.sharedW == wPx &&
                                waterfallSlideCache.sharedH == hPx &&
                                waterfallSlideCache.sharedLight == palette.isLight &&
                                waterfallSlideCache.sharedWashSeedArgb == curWashArgb &&
                                waterfallSlideCache.sharedFilterOrd == curFilterOrd &&
                                waterfallSlideCache.sharedTick == expectedTick
                            ) {
                                sharedWaterfallLayer
                            } else {
                                null
                            }
                            waterfallSlideLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                            waterfallSlideLayer.record(size = IntSize(wPx, hPx)) {
                                if (copyLayer != null) {
                                    drawLayer(copyLayer)
                                } else {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            if (copyLayer == null) {
                                waterfallSlideCache.sharedRecorded = true
                                waterfallSlideCache.sharedW = wPx
                                waterfallSlideCache.sharedH = hPx
                                waterfallSlideCache.sharedLight = palette.isLight
                                waterfallSlideCache.sharedWashSeedArgb = curWashArgb
                                waterfallSlideCache.sharedFilterOrd = curFilterOrd
                                waterfallSlideCache.sharedTick = expectedTick
                                waterfallSlideCache.sharedFlowSec = curFlow
                                waterfallSlideCache.sharedFrameGen++
                            }
                            waterfallSlideCache.recorded = true
                            waterfallSlideCache.w = wPx
                            waterfallSlideCache.h = hPx
                            waterfallSlideCache.light = palette.isLight
                            waterfallSlideCache.washSeedArgb = curWashArgb
                            waterfallSlideCache.filterOrd = curFilterOrd
                            waterfallSlideCache.tick = expectedTick
                            waterfallSlideCache.slideFrameGen = waterfallSlideCache.sharedFrameGen
                            waterfallSlideCache.flowSec = if (copyLayer != null) {
                                waterfallSlideCache.sharedFlowSec
                            } else {
                                curFlow
                            }
                        } else if (waterfallSlideLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                            waterfallSlideLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        }
                        if (isPreparing) {
                            if (!isLeavingHome &&
                                useSharedPreBlur &&
                                (materialReentryTracker.pendingForceBakeOnTab0 || !waterfallPreBlur.hasBaked)
                            ) {
                                val wfPrepSig = ((((if (palette.isLight) 1L else 0L) * 31L +
                                    curWashArgb.toLong()) * 31L +
                                    curFilterOrd.toLong()) * 31L +
                                    expectedTick.toLong()) * 31L +
                                    (sharedPreBlurFullResDp * 100f).roundToInt().toLong()
                                waterfallPreBlur.bakeTopRegion(
                                    drawScope = this,
                                    sourceBackdrop = sharedWaterfallVitroBackdrop,
                                    fullResBlurPx = sharedPreBlurFullResDp.dp.toPx(),
                                    downsampleScale = sharedPreBlurDownsampleScale,
                                    heightFraction = 0.68f,
                                    sourceCoords = sharedWaterfallCoordsState.value,
                                    minBakeIntervalMs = 0L,
                                    contentSignature = wfPrepSig,
                                )
                                if (waterfallPreBlur.hasBaked) {
                                    waterfallSlideCache.preBlurBakeVersion = waterfallPreBlur.bakeVersion
                                }
                            }
                            if (isLeavingHome) {
                                drawLayer(waterfallSlideLayer)
                            }
                            return@drawWithContent
                        }
                        if (isSliding && waterfallSlideCache.recorded) {
                            return@drawWithContent
                        }
                    }
                    this@drawWithContent.drawContent()
                    if (wPx > 0 && hPx > 0) {
                        val prevRecorded = waterfallSlideCache.sharedRecorded
                        val prevLight = waterfallSlideCache.sharedLight
                        val prevWash = waterfallSlideCache.sharedWashSeedArgb
                        val prevFilter = waterfallSlideCache.sharedFilterOrd
                        val nextWash = palette.primary.toArgb()
                        val nextFilter =
                            style.activeWaterfallFilter(palette.isLight).ordinal * 16 +
                                style.activeWaterfallTransitionStyle(palette.isLight).ordinal
                        waterfallSlideCache.sharedRecorded = true
                        waterfallSlideCache.sharedW = wPx
                        waterfallSlideCache.sharedH = hPx
                        waterfallSlideCache.sharedLight = palette.isLight
                        waterfallSlideCache.sharedWashSeedArgb = nextWash
                        waterfallSlideCache.sharedFilterOrd = nextFilter
                        waterfallSlideCache.sharedTick = CoverAssetCache.waterfallVersionTick
                        waterfallSlideCache.sharedFrameGen++
                        if (!prevRecorded || prevLight != palette.isLight || prevWash != nextWash || prevFilter != nextFilter) {
                            waterfallSlideCache.sharedRecordTick.intValue++
                        }
                        val heroOrReaderActive = readerFullyOpaqueState.value ||
                            retainedReaderBookIdState?.value != null ||
                            (isDetailActiveProvider?.invoke() == true)
                        val heroFreezeCapturing = heroOrReaderActive && !isTabPagerTransitioningState.value
                        if (!heroFreezeCapturing) {
                            // Read flow clock without registering a Snapshot draw-scope dependency on
                            // `sharedFlowSecondsState`: ReadingNowTopWaterfallAmbient already invalidates
                            // this DrawScope once per newly delivered off-thread GPU HardwareBitmap (or
                            // once per tick on live fallback), eliminating the redundant pre-bake MainActivity
                            // full-screen draw that doubled Home idle RenderThread work (114 -> 37 FPS).
                            val curSettledFlow = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                                sharedFlowSecondsState.floatValue
                            }
                            waterfallSlideCache.sharedFlowSec = curSettledFlow
                            val flowNeedsImmediateSync = materialReentryTracker.lastBakedFlowSec.isNaN() ||
                                abs(materialReentryTracker.lastBakedFlowSec - curSettledFlow) > 0.02f
                            val forceFirstFrameBake = materialReentryTracker.pendingForceBakeOnTab0 ||
                                (useSharedPreBlur && (!waterfallPreBlur.hasBaked || flowNeedsImmediateSync))
                            if (useSharedPreBlur && !isTabPagerTransitioningState.value) {
                                val wfStaticSig = ((((if (palette.isLight) 1L else 0L) * 31L +
                                    palette.primary.toArgb().toLong()) * 31L +
                                    waterfallSlideCache.sharedFilterOrd.toLong()) * 31L +
                                    waterfallSlideCache.sharedTick.toLong()) * 31L +
                                    (sharedPreBlurFullResDp * 100f).roundToInt().toLong()
                                val prevBakeVer = waterfallPreBlur.bakeVersion
                                waterfallPreBlur.bakeTopRegion(
                                    drawScope = this,
                                    sourceBackdrop = sharedWaterfallVitroBackdrop,
                                    fullResBlurPx = sharedPreBlurFullResDp.dp.toPx(),
                                    downsampleScale = sharedPreBlurDownsampleScale,
                                    heightFraction = 0.68f,
                                    sourceCoords = sharedWaterfallCoordsState.value,
                                    minBakeIntervalMs = if (forceFirstFrameBake) 0L else WATERFALL_MIN_BAKE_INTERVAL_MS,
                                    contentSignature = wfStaticSig,
                                )
                                if (waterfallPreBlur.hasBaked) {
                                    waterfallSlideCache.preBlurBakeVersion = waterfallPreBlur.bakeVersion
                                    if (waterfallPreBlur.bakeVersion != prevBakeVer) {
                                        materialReentryTracker.lastBakedFlowSec = curSettledFlow
                                    }
                                }
                                if (materialReentryTracker.pendingForceBakeOnTab0 && waterfallPreBlur.hasBaked) {
                                    materialReentryTracker.pendingForceBakeOnTab0 = false
                                    onForceRefreshTab0LayerCache?.invoke()
                                }
                            } else if (materialReentryTracker.pendingForceBakeOnTab0 && !isTabPagerTransitioningState.value) {
                                materialReentryTracker.pendingForceBakeOnTab0 = false
                                onForceRefreshTab0LayerCache?.invoke()
                            }
                        } else if (useSharedPreBlur && !waterfallPreBlur.hasBaked && !readerFullyOpaqueState.value) {
                            val wfStaticSig = ((((if (palette.isLight) 1L else 0L) * 31L +
                                palette.primary.toArgb().toLong()) * 31L +
                                waterfallSlideCache.sharedFilterOrd.toLong()) * 31L +
                                waterfallSlideCache.sharedTick.toLong()) * 31L +
                                (sharedPreBlurFullResDp * 100f).roundToInt().toLong()
                            waterfallPreBlur.bakeTopRegion(
                                drawScope = this,
                                sourceBackdrop = sharedWaterfallVitroBackdrop,
                                fullResBlurPx = sharedPreBlurFullResDp.dp.toPx(),
                                downsampleScale = sharedPreBlurDownsampleScale,
                                heightFraction = 0.68f,
                                sourceCoords = sharedWaterfallCoordsState.value,
                                minBakeIntervalMs = 0L,
                                contentSignature = wfStaticSig,
                            )
                            if (waterfallPreBlur.hasBaked) {
                                waterfallSlideCache.preBlurBakeVersion = waterfallPreBlur.bakeVersion
                            }
                        }
                    }
                }
                .glassBackdrop(sharedWaterfallVitroBackdrop)
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints)
                    layout(p.width, p.height) { p.place(0, 0) }
                },
        ) {
            ReadingNowTopWaterfallAmbient(
                bookIds = sharedWaterfallBookIds,
                palette = palette,
                versionTick = waterfallTickState.value,
                heroGlow = palette.primary,
                secondaryGlow = palette.primarySoft,
                flowTimeProvider = { sharedFlowSecondsState.floatValue },
                surfaceBgColor = homeStageSurfaceBg,
                pauseFlowProvider = {
                    isTabPagerTransitioningState.value ||
                        (retainedReaderBookIdState?.value != null) ||
                        (isDetailActiveProvider?.invoke() == true) ||
                        readerFullyOpaqueState.value ||
                        !showSharedTopWaterfallState.value
                },
                glowColorsState = ambientGlowColorsState,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sharedStatusTopInset + if (palette.isLight) 14.dp else 22.dp)
                    .background(sharedStatusScrimBrush),
            )
        }
    }
}

/**
 * Horizontal tab-slide stage placed inside `rootBackdrop` so top capsules, filter bars, and bottom
 * Dock refract live sliding tab frames in 1:1 lockstep with `waterfallSlideLayer`.
 */
@Composable
internal fun MainTabSlideOverlayLayer(
    pageLayers: List<GraphicsLayer>,
    tabLayerCaches: Array<TabPageLayerCache>,
    tabCoord: TabTransitionCoordinator,
    tabEpochProviderRef: Array<(Int) -> Int>,
    waterfallSlideLayer: GraphicsLayer,
    waterfallSlideCache: MainWaterfallSlideCache,
    showSharedTopWaterfallState: State<Boolean>,
    isThemeRevealingState: State<Boolean>,
    palette: AppPalette,
) {
    val isTabPagerTransitioningState = tabCoord.isTransitioningState
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val isTrans = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                    val fromT = tabCoord.fromTabState.value
                    val toT = tabCoord.toTabState.value
                    val isSlide = isTrans && tabCoord.isSlidingState.value &&
                        fromT != toT && (fromT == 0 || toT == 0)
                    if (!showSharedTopWaterfallState.value || !isSlide) {
                        alpha = 0f
                        translationX = 0f
                    } else {
                        val rawP = tabCoord.progress.value
                        if (fromT == 0) {
                            val clampedP = rawP.coerceIn(0f, 1f)
                            alpha = if (clampedP < 0.9997f) 1f else 0f
                            translationX = -size.width * clampedP
                        } else {
                            alpha = 1f
                            translationX = -size.width * (1f - rawP)
                        }
                    }
                }
                .drawWithContent {
                    val isTrans = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                    val fromT = tabCoord.fromTabState.value
                    val toT = tabCoord.toTabState.value
                    val isSlide = isTrans && tabCoord.isSlidingState.value &&
                        fromT != toT && (fromT == 0 || toT == 0)
                    if (showSharedTopWaterfallState.value && isSlide && waterfallSlideCache.recorded) {
                        if (!palette.isLight) {
                            // Dark mode: ReadingNowTopWaterfallAmbient fills 0.67h..1.00h with solid
                            // unifiedDarkCanvas, which would otherwise occlude the stationary bottom
                            // DitheredDockBottomThemeGlow during tab slides and pop it back on settle.
                            clipRect(bottom = size.height * 0.68f) {
                                drawLayer(waterfallSlideLayer)
                            }
                        } else {
                            drawLayer(waterfallSlideLayer)
                        }
                    }
                },
        )
        TabTransitionOverlay(
            pageLayers = pageLayers,
            tabLayerCaches = tabLayerCaches,
            isTabPagerTransitioningState = isTabPagerTransitioningState,
            activeTransitionPreparingState = tabCoord.preparingState,
            activeTransitionSlidingState = tabCoord.isSlidingState,
            activeTransitionFromTabState = tabCoord.fromTabState,
            activeTransitionToTabState = tabCoord.toTabState,
            activeTransitionProgressState = remember(tabCoord.progress) {
                tabCoord.progress.asState()
            },
            tabEpochProvider = remember(tabEpochProviderRef) {
                { tab -> tabEpochProviderRef[0](tab) }
            },
            isThemeRevealingState = rememberUpdatedState(isThemeRevealingState.value),
            isLightTheme = palette.isLight,
            backgroundColor = if (palette.isLight) palette.background else palette.unifiedDarkCanvas,
        )
    }
}
