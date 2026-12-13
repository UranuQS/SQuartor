package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerAmbientCanvas
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalTabOvershootFractionState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.BookImportArrival
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.layer.GraphicsLayer

@Composable
internal fun MainTabLayerPrewarmEffects(
    isLight: Boolean,
    surfaceMaterialMode: com.squartor.reader.model.SurfaceMaterialMode,
    glassBlurLevel: Float,
    pageLayers: List<GraphicsLayer>,
    tabLayerCaches: Array<TabPageLayerCache>,
    readyForInitialPrewarm: Boolean,
    hasLoadedBooks: Boolean,
    homeCoverBurstGen: Int,
    shelfCoverBurstGen: Int,
    isThemeRevealingState: State<Boolean>,
    isTabPagerTransitioningState: State<Boolean>,
    activeReaderBookIdState: State<String?>,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    selectedTabState: MutableIntState,
    overlayCoveringRootState: State<Boolean>,
    tabEpochProviderRef: Array<(Int) -> Int>,
    prewarmTabTargetState: MutableIntState,
    prewarmPassState: MutableIntState,
    settledDisplayTabState: IntState,
    stageVisualInteractionTickState: MutableIntState,
    showAddBookMenuState: State<Boolean>,
    addPopoverPresentingState: State<Boolean>,
    isTabInternalTransitionRunning: (Int) -> Boolean,
    isRecentRowInteractingState: State<Boolean>,
    captureSnapshotTabTargetState: MutableIntState,
    readerFullyOpaqueState: State<Boolean>? = null,
    isWaterfallPreBlurBaked: () -> Boolean = { true },
) {
    var lastPrewarmedIsLight by remember { mutableStateOf(isLight) }
    val blurBucket = (glassBlurLevel * 100f).roundToInt()
    LaunchedEffect(isLight, surfaceMaterialMode, blurBucket) {
        for (t in 0..3) {
            pageLayers[t].compositingStrategy = LayerCompositingStrategy.Auto
            tabLayerCaches[t].dirtyRevision++
            tabLayerCaches[t].bitmap = null
        }
    }
    // 进入全屏不透明阅读器稳定 2s 后释放四页 Offscreen FBO 显存，退出阅读器回归静止空闲后
    // 自动按轻重顺序错帧补暖后台页 pageLayers，杜绝读几分钟后退出切页全部命中冷缓存掉帧！
    LaunchedEffect(readerFullyOpaqueState) {
        val opaqueState = readerFullyOpaqueState ?: return@LaunchedEffect
        var releasedWhileReading = false
        snapshotFlow { opaqueState.value }.distinctUntilChanged().collectLatest { opaque ->
            if (opaque) {
                delay(2_000L)
                if (opaqueState.value && !isTabPagerTransitioningState.value) {
                    for (t in 0..3) {
                        if (pageLayers[t].compositingStrategy != LayerCompositingStrategy.Auto) {
                            pageLayers[t].compositingStrategy = LayerCompositingStrategy.Auto
                        }
                        tabLayerCaches[t].hasRecorded = false
                        tabLayerCaches[t].bitmap = null
                        tabLayerCaches[t].dirtyRevision++
                    }
                    releasedWhileReading = true
                }
            } else if (releasedWhileReading) {
                releasedWhileReading = false
                snapshotFlow {
                    !overlayCoveringRootState.value &&
                        !isTabPagerTransitioningState.value &&
                        !isThemeRevealingState.value &&
                        activeReaderBookIdState.value == null
                }.first { it }
                delay(220L)
                for (t in listOf(3, 1, 2, 0)) {
                    if (isTabPagerTransitioningState.value ||
                        overlayCoveringRootState.value ||
                        isThemeRevealingState.value ||
                        activeReaderBookIdState.value != null
                    ) {
                        break
                    }
                    if (selectedTabState.intValue == t) continue
                    if (t == 0 && surfaceMaterialMode.usesRealtimeBackdrop && !isWaterfallPreBlurBaked()) {
                        continue
                    }
                    val cache = tabLayerCaches[t]
                    val epoch = tabEpochProviderRef[0](t)
                    val layerStrategyOffscreen = pageLayers[t].compositingStrategy == LayerCompositingStrategy.Offscreen
                    if (layerStrategyOffscreen &&
                        cache.hasRecorded &&
                        cache.recordedEpoch == epoch &&
                        cache.recordedRevision == cache.dirtyRevision
                    ) {
                        continue
                    }
                    try {
                        prewarmTabTargetState.intValue = t
                        prewarmPassState.intValue = 0
                        withFrameNanos { }
                        prewarmPassState.intValue = 1
                        withFrameNanos { }
                        if (t == 3) {
                            prewarmPassState.intValue = 2
                            withFrameNanos { }
                        }
                    } finally {
                        prewarmTabTargetState.intValue = -1
                    }
                    delay(if (t == 1) 40L else 28L)
                }
            }
        }
    }
    // Keep all 4 tab Offscreen layers warmly retained outside Reader so >1.5s real-human dwells
    // never tear down pageLayers and trigger Frame-0 needsPrepareProvider stalls (readerFullyOpaque releases cleanly above).
    // Deliberately exclude `shelfCoverBurstGen` so late off-screen shelf thumbnail bursts NEVER cancel
    // Tab 3 / Tab 0 prewarm.
    // Also skip any immediate t=24ms Tab 3 hijack so the cold-start first-tap window stays 100% free on UI thread!
    LaunchedEffect(readyForInitialPrewarm, hasLoadedBooks, homeCoverBurstGen, isLight, surfaceMaterialMode, blurBucket) {
        if (!readyForInitialPrewarm) return@LaunchedEffect
        // Prewarm background tab GPU RenderNodes (pageLayers) asynchronously without blocking
        // UI thread with multi-tab toImageBitmap() GPU->CPU pixel readbacks.
        withFrameNanos { }
        withFrameNanos { }
        if (lastPrewarmedIsLight != isLight) {
            snapshotFlow { !isThemeRevealingState.value && !isTabPagerTransitioningState.value }.first { it }
            delay(950L)
            lastPrewarmedIsLight = isLight
        } else {
            // Let cold-start Home settle and keep the initial ~1.4s window 100% free on the UI thread
            // so the user's very first tap NEVER collides with off-screen Tab 3/1/2 initial composition!
            delay(if (homeCoverBurstGen <= 1) 1_400L else 360L)
            if (isThemeRevealingState.value || overlayCoveringRootState.value || isTabPagerTransitioningState.value) {
                snapshotFlow {
                    !isThemeRevealingState.value &&
                        !overlayCoveringRootState.value &&
                        !isTabPagerTransitioningState.value
                }.first { it }
                delay(360L)
            }
        }
        val canPrewarmIdleNow = {
            activeReaderBookIdState.value == null &&
                !showStatsDetailState.value &&
                !showImportPageState.value &&
                !isTabPagerTransitioningState.value &&
                !overlayCoveringRootState.value &&
                !isThemeRevealingState.value &&
                !showAddBookMenuState.value &&
                !addPopoverPresentingState.value &&
                !isRecentRowInteractingState.value
        }
        if (canPrewarmIdleNow()) {
            // 冷启动首屏彻底闲置后按「最轻先暖」顺序（设置 -> 书架 -> 统计 -> 在读）拉大间隔错帧预热 GPU pageLayers，
            // 任何点击/浮层/翻转立刻让出主线程，避免冷启动首次点击撞上后台标签首次重组卡顿。
            for (t in listOf(3, 1, 2, 0)) {
                if (!canPrewarmIdleNow()) break
                if (selectedTabState.intValue == t) continue
                // Never prewarm Tab 0 into an offscreen snapshot while waterfallPreBlur has not yet
                // baked (e.g. after switching material on Tab 3 back to LiquidGlass while Tab 0 is hidden).
                if (t == 0 && surfaceMaterialMode.usesRealtimeBackdrop && !isWaterfallPreBlurBaked()) {
                    continue
                }
                val cache = tabLayerCaches[t]
                val epoch = tabEpochProviderRef[0](t)
                if (cache.hasRecorded &&
                    cache.recordedEpoch == epoch &&
                    cache.recordedRevision == cache.dirtyRevision
                ) {
                    continue
                }
                try {
                    prewarmTabTargetState.intValue = t
                    prewarmPassState.intValue = 0
                    withFrameNanos { }
                    if (!canPrewarmIdleNow()) break
                    prewarmPassState.intValue = 1
                    withFrameNanos { }
                    if (t == 3 && canPrewarmIdleNow()) {
                        prewarmPassState.intValue = 2
                        withFrameNanos { }
                    }
                } finally {
                    prewarmTabTargetState.intValue = -1
                }
                delay(220L)
            }
        }
    }
    // Isolated Tab-1-only refresh when late off-screen shelf cover thumbnails finish decoding.
    LaunchedEffect(shelfCoverBurstGen) {
        if (shelfCoverBurstGen <= 0 || !readyForInitialPrewarm) return@LaunchedEffect
        delay(120L)
        if (selectedTabState.intValue == 1 ||
            activeReaderBookIdState.value != null ||
            showStatsDetailState.value ||
            showImportPageState.value ||
            isTabPagerTransitioningState.value ||
            overlayCoveringRootState.value ||
            isThemeRevealingState.value ||
            prewarmTabTargetState.intValue >= 0
        ) {
            return@LaunchedEffect
        }
        val cache = tabLayerCaches[1]
        val epoch = tabEpochProviderRef[0](1)
        if (!cache.hasRecorded ||
            cache.recordedEpoch != epoch ||
            cache.recordedRevision != cache.dirtyRevision
        ) {
            try {
                prewarmTabTargetState.intValue = 1
                prewarmPassState.intValue = 0
                withFrameNanos { }
                prewarmPassState.intValue = 1
                withFrameNanos { }
            } finally {
                prewarmTabTargetState.intValue = -1
            }
        }
    }
    LaunchedEffect(selectedTabState) {
        snapshotFlow {
            val tab = settledDisplayTabState.intValue
            Triple(
                tab,
                stageVisualInteractionTickState.intValue,
                isTabPagerTransitioningState.value ||
                    overlayCoveringRootState.value ||
                    isThemeRevealingState.value ||
                    showAddBookMenuState.value ||
                    addPopoverPresentingState.value ||
                    isTabInternalTransitionRunning(tab) ||
                    (tab == 0 && isRecentRowInteractingState.value),
            )
        }.collectLatest { (tab, _, blocked) ->
            if (captureSnapshotTabTargetState.intValue != -1) {
                captureSnapshotTabTargetState.intValue = -1
            }
            if (blocked || tab !in 0..3) return@collectLatest
            val cache = tabLayerCaches[tab]
            val curLiveEpoch = tabEpochProviderRef[0](tab)
            val layerUpToDate = cache.hasRecorded &&
                cache.recordedRevision == cache.dirtyRevision &&
                cache.recordedEpoch == curLiveEpoch
            if (layerUpToDate) return@collectLatest
            val captureDelayMs = when {
                !cache.hasRecorded && tab == 0 -> 64L
                !cache.hasRecorded -> 260L
                else -> 850L
            }
            delay(captureDelayMs)
            if (isTabPagerTransitioningState.value ||
                overlayCoveringRootState.value ||
                isThemeRevealingState.value ||
                showAddBookMenuState.value ||
                addPopoverPresentingState.value ||
                isTabInternalTransitionRunning(tab) ||
                (tab == 0 && isRecentRowInteractingState.value)
            ) return@collectLatest
            if (settledDisplayTabState.intValue != tab) return@collectLatest
            val curEpoch = tabEpochProviderRef[0](tab)
            if (!cache.hasRecorded ||
                cache.recordedRevision != cache.dirtyRevision ||
                cache.recordedEpoch != curEpoch
            ) {
                try {
                    captureSnapshotTabTargetState.intValue = tab
                    withFrameNanos { }
                } finally {
                    captureSnapshotTabTargetState.intValue = -1
                }
            }
        }
    }
    // Keep all tab snapshots 100% GPU-resident via `pageLayers[tab]` (`CompositingStrategy.Offscreen`)
    // instead of calling `GraphicsLayer.toImageBitmap()` during cold start, which triggered a 138ms
    // synchronous HWUI GPU->CPU readback freeze at t=950ms right inside the real-human first-tap window.
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainTabsStageContent(
    viewModel: AppViewModel,
    palette: AppPalette,
    style: ReadingStyle,
    shelves: List<String>,
    fonts: List<ImportedFont>,
    cloudSync: CloudSyncSettings,
    storageStats: StorageStats,
    isSyncing: Boolean,
    syncFeedbackMessage: String?,
    displayTabBooks: List<BookEntry>,
    recentImportArrival: BookImportArrival = BookImportArrival(),
    isBooksLoading: Boolean,
    todaySeconds: Int,
    weekSeconds: Int,
    monthSeconds: Int,
    weekDailySeconds: List<Int>,
    displayTabDailyTotals: Map<String, Int>,
    displayTabStats: Map<String, Map<String, Int>>,
    readerFullyOpaque: Boolean,
    readerFullyOpaqueState: State<Boolean>,
    isHomeWaterfallActive: Boolean = true,
    isHomeWaterfallActiveState: State<Boolean>? = null,
    pageLayers: List<GraphicsLayer>,
    tabLayerCaches: Array<TabPageLayerCache>,
    selectedTabState: MutableIntState,
    settledDisplayTabState: IntState,
    prewarmTabTargetState: MutableIntState,
    prewarmPassState: MutableIntState,
    captureSnapshotTabTargetState: MutableIntState,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionPreparingState: State<Boolean>,
    activeTransitionSlidingState: State<Boolean>,
    activeTransitionFromTabState: IntState,
    activeTransitionToTabState: IntState,
    activeTransitionProgress: Animatable<Float, AnimationVector1D>,
    stageVisualInteractionTickState: MutableIntState,
    shelfVisualVersionState: MutableIntState,
    settingsVisualVersionState: MutableIntState,
    shelfTransitionRunningState: MutableState<Boolean>,
    statsTransitionRunningState: MutableState<Boolean>,
    settingsTransitionRunningState: MutableState<Boolean>,
    isRecentRowInteractingState: MutableState<Boolean>,
    tabEpochProviderRef: Array<(Int) -> Int>,
    liveTabEpochProviderRef: Array<(Int) -> Int>,
    tabTransitionCoordinator: TabTransitionCoordinator,
    isThemeRevealingState: State<Boolean>,
    showAddBookMenuState: State<Boolean>,
    addPopoverPresentingState: State<Boolean>,
    showCreateShelfFromDockState: State<Boolean>,
    showStatsDetailState: MutableState<Boolean>,
    showImportPageState: State<Boolean>,
    launchedFromSeriesSheetState: State<Boolean>,
    retainedReaderBookIdState: State<String?>,
    activeReaderBookIdState: State<String?>,
    shelfEnterBatchTokenState: IntState,
    shelfSelectionModeState: MutableState<Boolean>,
    shelfBatchAllSelectedState: MutableState<Boolean>,
    shelfBatchHasSelectionState: MutableState<Boolean>,
    shelfBatchSingleSelectedState: MutableState<Boolean>,
    shelfBatchDeleteArmedState: MutableState<Boolean>,
    shelfBatchActionsState: MutableState<ShelfBatchActions?>,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    shelfDismissSeriesRef: Array<(() -> Unit)?>,
    shelfBookBoundsResolverState: MutableState<((String) -> Rect?)?>,
    shelfClosingAlphaResolverState: MutableState<((String) -> Float)?>,
    shelfClipBoundsResolverState: MutableState<((String) -> Rect?)?>,
    shelfSeriesLeadBookResolverState: MutableState<((String) -> BookEntry?)?>,
    shelfIsGrid3State: MutableState<Boolean>,
    settingsSubPageOpenState: MutableState<Boolean>,
    sharedFlowSecondsState: FloatState,
    homeTabBackdrop: GlassBackdrop,
    shelfTabBackdrop: GlassBackdrop,
    tab1SuspendChromeBlurState: State<Boolean>,
    statsTabBackdrop: GlassBackdrop,
    settingsTabBackdrop: GlassBackdrop,
    stableOpenBook: (BookEntry) -> Unit,
    stableOpenAnnotation: ((BookEntry, Int, Int, Rect?) -> Unit)? = null,
    stableToggleBrightness: (Offset) -> Unit,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    onPickFontFile: () -> Unit,
    onSaveImageToGallery: (ByteArray, String) -> Unit = { _, _ -> },
    isStartupPrewarmReady: Boolean = false,
    isRobolectric: Boolean = false,
) {
    // Scheme B (Staggered): Pre-bake all 4 tabs' GPU Offscreen `pageLayers` & compile Vulkan/Skia/AGSL
    // shaders 1 tab per frame right after cold launch (aborting immediately on any user tap/slide).
    // Never flips `tab2IsVisibleState` / `tab3IsVisibleState` so offscreen pre-bake cannot leak
    // Stats status-bar/dock overrides or trigger Settings sub-page recompositions!
    val coldSplashPrebakeDoneState = remember { mutableStateOf(isRobolectric) }
    val coldSplashPrebakeTabState = remember { mutableIntStateOf(-1) }
    val coldSplashPrebakePassState = remember { mutableIntStateOf(0) }
    LaunchedEffect(isStartupPrewarmReady, isBooksLoading, isRobolectric) {
        if (isRobolectric || coldSplashPrebakeDoneState.value || isBooksLoading || !isStartupPrewarmReady) {
            return@LaunchedEffect
        }
        val canContinue = {
            settledDisplayTabState.intValue == 0 &&
                selectedTabState.intValue == 0 &&
                !isTabPagerTransitioningState.value &&
                !isThemeRevealingState.value
        }
        try {
            // Frame 0: capture active Tab 0 (Home) into pageLayers[0] while already drawing on screen.
            if (canContinue()) {
                coldSplashPrebakeTabState.intValue = 0
                coldSplashPrebakePassState.intValue = 1
                withFrameNanos { }
            }
            // Stagger offscreen Tabs 1 -> 2 -> 3 across individual frames (Pass 0 composes fresh snapshot
            // + real chrome blur state; Pass 1 records & submits GPU FBO clipped to 1x1 behind Tab 0's
            // opaque bottom edge, with 1 breathing frame between tabs to avoid vsyncD cascades).
            for (t in listOf(1, 2, 3)) {
                if (!canContinue()) break
                coldSplashPrebakeTabState.intValue = t
                coldSplashPrebakePassState.intValue = 0
                withFrameNanos { }
                if (!canContinue()) break
                coldSplashPrebakePassState.intValue = 1
                withFrameNanos { }
                if (t == 3 && canContinue()) {
                    // Let Tab 3 Hero crystal card complete its 2nd Vitro pass cleanly.
                    coldSplashPrebakePassState.intValue = 2
                    withFrameNanos { }
                }
                if (t != 3 && canContinue()) {
                    coldSplashPrebakeTabState.intValue = -1
                    coldSplashPrebakePassState.intValue = 0
                    withFrameNanos { }
                }
            }
        } finally {
            coldSplashPrebakeTabState.intValue = -1
            coldSplashPrebakePassState.intValue = 0
            coldSplashPrebakeDoneState.value = true
        }
    }
    val buttonFadeProgress = 1f
    val requireTabDockBackdrop = false
    val lastTab0CaptureFlowSecRef = remember { floatArrayOf(-1f) }
        // 4-Tab 常驻预热：4-Tab 常驻静止坐标系 (0,0)，切页使用双 Tab 硬件位图 / 离线层平滑平移，零 onGloballyPositioned 与零重组
    val seriesDrawerGridModeState = viewModel.seriesDrawerGridModeFlow.collectAsState()
    val recentTransientBooksForStats by viewModel.recentTransientBooks.collectAsState()
    // 统计墙同时纳入书架书籍与未加书架的在线阅读记录（按 book.id 去重，书架条目优先）
    val statsMergedBooks = remember(displayTabBooks, recentTransientBooksForStats) {
        if (recentTransientBooksForStats.isEmpty()) {
            displayTabBooks
        } else {
            val shelfIds = displayTabBooks.mapTo(HashSet(displayTabBooks.size * 2)) { it.id }
            val extra = recentTransientBooksForStats.filter { it.id !in shelfIds }
            if (extra.isEmpty()) displayTabBooks else displayTabBooks + extra
        }
    }
    val latestBooks by rememberUpdatedState(displayTabBooks)
    val latestStatsBooks by rememberUpdatedState(statsMergedBooks)
    val latestRecentImportArrival by rememberUpdatedState(recentImportArrival)
    val latestIsBooksLoading by rememberUpdatedState(isBooksLoading)
    val latestShelves by rememberUpdatedState(shelves)
    val latestTodaySeconds by rememberUpdatedState(todaySeconds)
    val latestWeekSeconds by rememberUpdatedState(weekSeconds)
    val latestMonthSeconds by rememberUpdatedState(monthSeconds)
    val latestWeekDailySeconds by rememberUpdatedState(weekDailySeconds)
    val latestDailyTotals by rememberUpdatedState(displayTabDailyTotals)
    val latestStats by rememberUpdatedState(displayTabStats)
    val latestPalette by rememberUpdatedState(palette)
    val latestStyle by rememberUpdatedState(style)
    val latestFonts by rememberUpdatedState(fonts)
    val latestCloudSync by rememberUpdatedState(cloudSync)
    val latestStorageStats by rememberUpdatedState(storageStats)
    val latestIsSyncing by rememberUpdatedState(isSyncing)
    val latestSyncFeedbackMessage by rememberUpdatedState(syncFeedbackMessage)
    val latestIsHomeWaterfallActive by rememberUpdatedState(isHomeWaterfallActive)
    val latestRequireTabDockBackdrop by rememberUpdatedState(requireTabDockBackdrop)
    val latestButtonFadeProgress by rememberUpdatedState(buttonFadeProgress)
    val latestPickBookFiles by rememberUpdatedState(onPickBookFiles)
    val latestPickBookFolder by rememberUpdatedState(onPickBookFolder)
    val latestPickFontFile by rememberUpdatedState(onPickFontFile)

    // Invalidate cached Tab 0 (Home stats card) & Tab 2 (Stats poster wall) bitmaps whenever
    // reading stats, daily totals, or book snapshots change (deferring while pager is sliding or
    // Hero/Series overlays are active so fast exit -> series close -> tab switch keeps warm GPU bitmaps!).
    val statsInvalidationInitRef = remember { booleanArrayOf(false) }
    val pendingStatsCacheInvalidateState = remember { mutableStateOf(false) }
    val isCacheInvalidationBusyState = remember {
        derivedStateOf {
            isTabPagerTransitioningState.value ||
                retainedReaderBookIdState.value != null ||
                shelfSeriesSheetRenderedState.value
        }
    }
    LaunchedEffect(
        displayTabStats,
        displayTabDailyTotals,
        todaySeconds,
        weekSeconds,
        monthSeconds,
        displayTabBooks,
        statsMergedBooks,
    ) {
        if (!statsInvalidationInitRef[0]) {
            statsInvalidationInitRef[0] = true
            return@LaunchedEffect
        }
        if (isCacheInvalidationBusyState.value) {
            pendingStatsCacheInvalidateState.value = true
        } else {
            tabLayerCaches[2].dirtyRevision++
            tabLayerCaches[2].bitmap = null
            tabLayerCaches[0].dirtyRevision++
            tabLayerCaches[0].bitmap = null
            val settled = settledDisplayTabState.intValue
            if (settled == 0 || settled == 2) {
                stageVisualInteractionTickState.intValue++
            }
        }
    }
    LaunchedEffect(isCacheInvalidationBusyState.value, pendingStatsCacheInvalidateState.value) {
        if (!isCacheInvalidationBusyState.value && pendingStatsCacheInvalidateState.value) {
            pendingStatsCacheInvalidateState.value = false
            tabLayerCaches[2].dirtyRevision++
            tabLayerCaches[2].bitmap = null
            tabLayerCaches[0].dirtyRevision++
            tabLayerCaches[0].bitmap = null
            val settled = settledDisplayTabState.intValue
            if (settled == 0 || settled == 2) {
                stageVisualInteractionTickState.intValue++
            }
        }
    }

    val tab0LastData = remember { arrayOfNulls<HomeTabSnapshot>(1) }
    val tab0RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 0 ||
                activeTransitionToTabState.intValue == 0 ||
                prewarmTabTargetState.intValue == 0
            val prev = tab0LastData[0]
            val initialBooksArrived = prev != null && prev.books.isEmpty() && latestBooks.isNotEmpty()
            if (prev != null && !active && !initialBooksArrived && prev.isBooksLoading == latestIsBooksLoading) {
                prev
            } else if (
                prev != null &&
                prev.books === latestBooks &&
                prev.isBooksLoading == latestIsBooksLoading &&
                prev.todaySeconds == latestTodaySeconds &&
                prev.weekSeconds == latestWeekSeconds &&
                prev.monthSeconds == latestMonthSeconds &&
                prev.weekDailySeconds == latestWeekDailySeconds &&
                prev.bookStats === latestStats &&
                prev.palette == latestPalette &&
                prev.themeRevealButtonProgress == latestButtonFadeProgress
            ) {
                prev
            } else {
                HomeTabSnapshot(
                    books = latestBooks,
                    isBooksLoading = latestIsBooksLoading,
                    todaySeconds = latestTodaySeconds,
                    weekSeconds = latestWeekSeconds,
                    monthSeconds = latestMonthSeconds,
                    weekDailySeconds = latestWeekDailySeconds,
                    bookStats = latestStats,
                    palette = latestPalette,
                    themeRevealButtonProgress = latestButtonFadeProgress,
                ).also { tab0LastData[0] = it }
            }
        }
    }
    val tab0IsActiveState = remember(isHomeWaterfallActiveState) {
        derivedStateOf {
            (selectedTabState.intValue == 0 ||
                activeTransitionToTabState.intValue == 0 ||
                activeTransitionFromTabState.intValue == 0) &&
                (isHomeWaterfallActiveState?.value ?: latestIsHomeWaterfallActive) &&
                !isTabPagerTransitioningState.value &&
                !isThemeRevealingState.value &&
                !showAddBookMenuState.value &&
                !addPopoverPresentingState.value &&
                !showCreateShelfFromDockState.value
        }
    }
    val tab0IsVisibleState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 0 ||
                activeTransitionToTabState.intValue == 0 ||
                activeTransitionFromTabState.intValue == 0) &&
                !readerFullyOpaqueState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value
        }
    }
    val tab2LastData = remember { arrayOfNulls<StatsTabSnapshot>(1) }
    val tab2RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 2 ||
                activeTransitionToTabState.intValue == 2 ||
                prewarmTabTargetState.intValue == 2 ||
                coldSplashPrebakeTabState.intValue == 2
            val prev = tab2LastData[0]
            val initialBooksArrived = prev != null && prev.books.isEmpty() && latestStatsBooks.isNotEmpty()
            if (prev != null && !active && !initialBooksArrived) {
                prev
            } else if (
                prev != null &&
                prev.books === latestStatsBooks &&
                prev.dailyTotals === latestDailyTotals &&
                prev.bookStats === latestStats &&
                prev.palette == latestPalette
            ) {
                prev
            } else {
                StatsTabSnapshot(
                    books = latestStatsBooks,
                    dailyTotals = latestDailyTotals,
                    bookStats = latestStats,
                    palette = latestPalette,
                    requireDockBackdrop = false,
                ).also { tab2LastData[0] = it }
            }
        }
    }
    val tab2IsVisibleState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 2 ||
                activeTransitionToTabState.intValue == 2 ||
                activeTransitionFromTabState.intValue == 2) &&
                !readerFullyOpaqueState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value
        }
    }
    val tab3LastData = remember { arrayOfNulls<SettingsTabSnapshot>(1) }
    val tab3RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 3 ||
                activeTransitionToTabState.intValue == 3 ||
                prewarmTabTargetState.intValue == 3 ||
                coldSplashPrebakeTabState.intValue == 3
            val prev = tab3LastData[0]
            if (prev != null && !active) {
                prev
            } else if (
                prev != null &&
                prev.style == latestStyle &&
                prev.fonts === latestFonts &&
                prev.cloudSync == latestCloudSync &&
                prev.storageStats == latestStorageStats &&
                prev.palette == latestPalette &&
                prev.isSyncing == latestIsSyncing &&
                prev.syncFeedbackMessage == latestSyncFeedbackMessage &&
                prev.themeRevealButtonProgress == latestButtonFadeProgress
            ) {
                prev
            } else {
                SettingsTabSnapshot(
                    style = latestStyle,
                    fonts = latestFonts,
                    cloudSync = latestCloudSync,
                    storageStats = latestStorageStats,
                    palette = latestPalette,
                    isSyncing = latestIsSyncing,
                    syncFeedbackMessage = latestSyncFeedbackMessage,
                    themeRevealButtonProgress = latestButtonFadeProgress,
                    requireDockBackdrop = false,
                ).also { tab3LastData[0] = it }
            }
        }
    }
    val tab3IsVisibleState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 3 ||
                activeTransitionToTabState.intValue == 3 ||
                activeTransitionFromTabState.intValue == 3) &&
                !readerFullyOpaqueState.value &&
                !showStatsDetailState.value &&
                !showImportPageState.value
        }
    }
    val tab1LastData = remember { arrayOfNulls<ShelfTabSnapshot>(1) }
    val tab1RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 1 ||
                activeTransitionToTabState.intValue == 1 ||
                prewarmTabTargetState.intValue == 1 ||
                coldSplashPrebakeTabState.intValue == 1
            val prev = tab1LastData[0]
            val initialBooksArrived = prev != null && prev.books.isEmpty() && latestBooks.isNotEmpty()
            if (prev != null && !active && !initialBooksArrived && prev.isBooksLoading == latestIsBooksLoading) {
                prev
            } else if (
                prev != null &&
                prev.books === latestBooks &&
                prev.recentImportArrival == latestRecentImportArrival &&
                prev.isBooksLoading == latestIsBooksLoading &&
                prev.shelves === latestShelves &&
                prev.palette == latestPalette &&
                prev.externalEnterBatchToken == shelfEnterBatchTokenState.intValue
            ) {
                prev
            } else {
                ShelfTabSnapshot(
                    books = latestBooks,
                    recentImportArrival = latestRecentImportArrival,
                    isBooksLoading = latestIsBooksLoading,
                    shelves = latestShelves,
                    palette = latestPalette,
                    externalEnterBatchToken = shelfEnterBatchTokenState.intValue,
                ).also { tab1LastData[0] = it }
            }
        }
    }
    val tab1IsActiveState = remember {
        derivedStateOf {
            selectedTabState.intValue == 1 &&
                !showStatsDetailState.value &&
                !showImportPageState.value
        }
    }
    val tab1AccelerateSeriesCloseState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 1 ||
                activeTransitionToTabState.intValue == 1 ||
                activeTransitionFromTabState.intValue == 1) &&
                launchedFromSeriesSheetState.value &&
                retainedReaderBookIdState.value != null &&
                activeReaderBookIdState.value == null
        }
    }
    val tab1IsReaderOverlayActiveState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 1 ||
                activeTransitionToTabState.intValue == 1 ||
                activeTransitionFromTabState.intValue == 1) &&
                retainedReaderBookIdState.value != null
        }
    }
    val tab1IsVisibleState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 1 ||
                activeTransitionToTabState.intValue == 1 ||
                activeTransitionFromTabState.intValue == 1) &&
                !showStatsDetailState.value &&
                !showImportPageState.value
        }
    }
    val tab1RequireDockBackdropState = remember {
        derivedStateOf {
            false
        }
    }

    val homeTabCallbacks = remember(stableOpenBook, stableToggleBrightness, viewModel) {
        HomeTabCallbacks(
            onOpenBook = stableOpenBook,
            onOpenShelf = { selectedTabState.intValue = 1 },
            onOpenStats = {},
            onToggleBrightness = stableToggleBrightness,
            onSelectWaterfallFilter = viewModel::updateWaterfallFilter,
            onSelectWaterfallTransitionStyle = viewModel::updateWaterfallTransitionStyle,
            onScrolledOverDockChanged = {},
            onRecentRowDragLockChanged = { isRecentRowInteractingState.value = it },
            onVisualStateChanged = {
                val cache = tabLayerCaches[0]
                cache.dirtyRevision++
                cache.bitmap = null
                if (settledDisplayTabState.intValue == 0) {
                    stageVisualInteractionTickState.intValue++
                }
            },
        )
    }
    val latestSaveImageToGallery by rememberUpdatedState(onSaveImageToGallery)
    val latestOpenAnnotation by rememberUpdatedState(stableOpenAnnotation)
    val statsTabCallbacks = remember(viewModel, stableOpenBook) {
        StatsTabCallbacks(
            onOpenBook = stableOpenBook,
            onOpenAnnotation = { book, chapterIndex, charOffset, sourceRect ->
                val handler = latestOpenAnnotation
                if (handler != null) {
                    handler(book, chapterIndex, charOffset, sourceRect)
                } else {
                    stableOpenBook(book)
                }
            },
            onDeleteBookmark = { bookId, bookmarkId ->
                viewModel.removeBookmark(bookId, bookmarkId)
                tabLayerCaches[2].dirtyRevision++
                tabLayerCaches[2].bitmap = null
                if (settledDisplayTabState.intValue == 2) {
                    stageVisualInteractionTickState.intValue++
                }
            },
            onDeleteAnnotation = { bookId, annotationId ->
                viewModel.deleteBookAnnotation(bookId, annotationId)
                tabLayerCaches[2].dirtyRevision++
                tabLayerCaches[2].bitmap = null
                if (settledDisplayTabState.intValue == 2) {
                    stageVisualInteractionTickState.intValue++
                }
            },
            onOpenDetail = { showStatsDetailState.value = true },
            onSavePosterImage = { bytes, name -> latestSaveImageToGallery(bytes, name) },
            onUpdateStatsGroupBySeries = viewModel::updateStatsGroupBySeries,
            onTransitionRunningChanged = { running ->
                statsTransitionRunningState.value = running
                if (!running && settledDisplayTabState.intValue == 2) {
                    stageVisualInteractionTickState.intValue++
                }
            },
        )
    }
    val settingsTabCallbacks = remember(viewModel, stableToggleBrightness) {
        SettingsTabCallbacks(
            onDismissSyncFeedback = viewModel::clearSyncFeedback,
            onUpdateStyle = viewModel::updateStyle,
            onToggleBrightness = stableToggleBrightness,
            onImportFontClick = { latestPickFontFile() },
            onDeleteFont = viewModel::deleteFont,
            onUpdateCloudSync = viewModel::updateCloudSyncSettings,
            onSyncSmart = viewModel::syncBidirectional,
            onSyncUpload = viewModel::syncToCloud,
            onSyncDownload = viewModel::syncFromCloud,
            onClearCache = viewModel::clearCache,
            onSubPageActiveChanged = { settingsSubPageOpenState.value = it },
            onVisualStateChanged = {
                val cache = tabLayerCaches[3]
                cache.dirtyRevision++
                cache.bitmap = null
                settingsVisualVersionState.intValue++
                if (settledDisplayTabState.intValue == 3) {
                    stageVisualInteractionTickState.intValue++
                }
            },
            onTransitionRunningChanged = { running ->
                settingsTransitionRunningState.value = running
                if (!running && settledDisplayTabState.intValue == 3) {
                    stageVisualInteractionTickState.intValue++
                }
            },
        )
    }
    val shelfTabCallbacks = remember(viewModel, stableOpenBook) {
        ShelfTabCallbacks(
            onOpenBook = stableOpenBook,
            onImportFilesClick = { latestPickBookFiles() },
            onImportFolderClick = { latestPickBookFolder() },
            onDeleteBooks = viewModel::deleteBooks,
            onMoveBooksToShelf = viewModel::moveBooksToShelf,
            onGroupSeries = viewModel::groupBooksAsSeries,
            onReorderSeriesBooks = viewModel::reorderSeriesBooks,
            onRemoveFromSeries = viewModel::removeBookFromSeries,
            onRestartReading = viewModel::restartReadingBook,
            onMarkBookFinished = viewModel::markBookFinished,
            onUpdateBookMeta = { id, title, author, coverFile ->
                viewModel.updateBookMeta(id, title, author, coverFile)
            },
            onAddShelf = viewModel::addShelf,
            onRenameShelf = viewModel::renameShelf,
            onDeleteShelf = viewModel::deleteShelf,
            onActiveShelfChanged = viewModel::setActiveImportCustomShelf,
            onSelectionModeChanged = { shelfSelectionModeState.value = it },
            onBatchStateChanged = { active, allSelected, hasSelection, singleSelected, deleteArmed ->
                shelfSelectionModeState.value = active
                shelfBatchAllSelectedState.value = allSelected
                shelfBatchHasSelectionState.value = hasSelection
                shelfBatchSingleSelectedState.value = singleSelected
                shelfBatchDeleteArmedState.value = deleteArmed
            },
            onRegisterBatchActions = { actions -> shelfBatchActionsState.value = actions },
            onSeriesSheetOpenChanged = { shelfSeriesSheetOpenState.value = it },
            onSeriesSheetRenderedChanged = { shelfSeriesSheetRenderedState.value = it },
            onRegisterSeriesDismiss = { dismiss -> shelfDismissSeriesRef[0] = dismiss },
            onRegisterBoundsResolver = { resolver -> shelfBookBoundsResolverState.value = resolver },
            onRegisterClosingAlphaResolver = { resolver -> shelfClosingAlphaResolverState.value = resolver },
            onRegisterClipBoundsResolver = { resolver -> shelfClipBoundsResolverState.value = resolver },
            onRegisterSeriesLeadBookResolver = { resolver -> shelfSeriesLeadBookResolverState.value = resolver },
            onVisualStateChanged = {
                val cache = tabLayerCaches[1]
                cache.dirtyRevision++
                cache.bitmap = null
                shelfVisualVersionState.intValue++
                if (settledDisplayTabState.intValue == 1) {
                    stageVisualInteractionTickState.intValue++
                }
            },
            onGridModeChanged = { isGrid3 ->
                shelfIsGrid3State.value = isGrid3
            },
            onUpdateShelfViewMode = viewModel::updateShelfViewMode,
            onUpdateShelfBrowseMode = viewModel::updateShelfBrowseMode,
            onUpdateSeriesDrawerGridMode = viewModel::updateSeriesDrawerGridMode,
            onTransitionRunningChanged = { running ->
                shelfTransitionRunningState.value = running
                if (!running && settledDisplayTabState.intValue == 1) {
                    stageVisualInteractionTickState.intValue++
                }
            },
        )
    }
    val latestSelectedTabState = selectedTabState
    val activeTransitionProgressState = activeTransitionProgress.asState()
    val shouldDrawTabProvider = remember {
        { tab: Int ->
            !readerFullyOpaqueState.value && (
                prewarmTabTargetState.intValue == tab ||
                    captureSnapshotTabTargetState.intValue == tab ||
                    tab == settledDisplayTabState.intValue ||
                    tab == activeTransitionFromTabState.intValue ||
                    tab == activeTransitionToTabState.intValue
                )
        }
    }
    val statsAdaptiveChromeHost = com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost.current
    LaunchedEffect(statsAdaptiveChromeHost) {
        if (statsAdaptiveChromeHost != null) {
            snapshotFlow { statsAdaptiveChromeHost.wallFlipTickState.intValue }.collectLatest { tick ->
                if (tick > 0) {
                    delay(460L)
                    tabLayerCaches[2].dirtyRevision++
                    tabLayerCaches[2].bitmap = null
                    if (settledDisplayTabState.intValue == 2) {
                        stageVisualInteractionTickState.intValue++
                    }
                }
            }
        }
    }
    val liveTabEpochProvider = remember(statsAdaptiveChromeHost) {
        { tab: Int ->
            val snapHash = when (tab) {
                0 -> System.identityHashCode(tab0RenderState.value)
                1 -> System.identityHashCode(tab1RenderState.value)
                2 -> System.identityHashCode(tab2RenderState.value)
                else -> System.identityHashCode(tab3RenderState.value)
            }
            val materialSig = latestStyle.surfaceMaterialMode.ordinal * 31 +
                (latestStyle.glassBlurLevel * 100f).roundToInt()
            val base = when (tab) {
                0 -> snapHash * 31 + CoverAssetCache.homeVersionTick
                1 -> (snapHash * 31 + CoverAssetCache.versionTick) * 31 + shelfVisualVersionState.intValue
                3 -> snapHash * 31 + settingsVisualVersionState.intValue
                else -> (snapHash * 31 + CoverAssetCache.versionTick) * 31 +
                    (statsAdaptiveChromeHost?.wallFlipTickState?.intValue ?: 0)
            }
            base * 31 + materialSig
        }
    }
    // 切页期间返回冻结 epoch（不读取 CoverAssetCache.versionTick/homeVersionTick），
    // 彻底防止后台封面解码在滑动中段令 useBitmap / canReuseExisting 失效而闪帧或重录。
    val tabEpochProvider = remember(tabTransitionCoordinator) {
        { tab: Int ->
            val frozen = tabTransitionCoordinator.resolveFrozenEpoch(tab)
            if (frozen != -1) frozen else liveTabEpochProvider(tab)
        }
    }
    liveTabEpochProviderRef[0] = liveTabEpochProvider
    tabEpochProviderRef[0] = tabEpochProvider
    val onStageUserInteraction = remember {
        { tab: Int ->
            if (tab in 0..3 &&
                !isTabPagerTransitioningState.value &&
                !(tab == 3 && settingsSubPageOpenState.value)
            ) {
                tabLayerCaches[tab].dirtyRevision++
                tabLayerCaches[tab].bitmap = null
                stageVisualInteractionTickState.intValue++
            }
        }
    }
    val homeShelfMorphState = LocalHomeShelfMorphState.current
    val morphDensity = LocalDensity.current
    val morphWindowSize = LocalWindowInfo.current.containerSize
    val morphTopInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val fallbackTab0PlateauYPx = morphWindowSize.height.toFloat() * 0.56f
    val fallbackTab1PlateauYPx = with(morphDensity) {
        (morphTopInset + 10.dp + 44.dp + 16.dp + 44.dp + 14.dp).toPx()
    }

    MainTabsPagerHost(
        pageLayers = pageLayers,
        tabLayerCaches = tabLayerCaches,
        latestSelectedTabState = latestSelectedTabState,
        settledDisplayTabState = settledDisplayTabState,
        prewarmTabTargetState = prewarmTabTargetState,
        prewarmPassState = prewarmPassState,
        coldSplashPrebakeTabState = coldSplashPrebakeTabState,
        coldSplashPrebakePassState = coldSplashPrebakePassState,
        captureSnapshotTabTargetState = captureSnapshotTabTargetState,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        activeTransitionPreparingState = activeTransitionPreparingState,
        activeTransitionSlidingState = activeTransitionSlidingState,
        activeTransitionFromTabState = activeTransitionFromTabState,
        activeTransitionToTabState = activeTransitionToTabState,
        activeTransitionProgressState = activeTransitionProgressState,
        shouldDrawTabProvider = shouldDrawTabProvider,
        tabEpochProvider = tabEpochProvider,
        onStageUserInteraction = onStageUserInteraction,
        isThemeRevealingState = rememberUpdatedState(isThemeRevealingState.value),
        tab0RenderState = tab0RenderState,
        tab0IsActiveState = tab0IsActiveState,
        tab0IsVisibleState = tab0IsVisibleState,
        tab1RenderState = tab1RenderState,
        tab1IsActiveState = tab1IsActiveState,
        tab1AccelerateSeriesCloseState = tab1AccelerateSeriesCloseState,
        tab1IsReaderOverlayActiveState = tab1IsReaderOverlayActiveState,
        tab1IsVisibleState = tab1IsVisibleState,
        tab1RequireDockBackdropState = tab1RequireDockBackdropState,
        tab1SuspendChromeBlurState = tab1SuspendChromeBlurState,
        seriesDrawerGridModeState = seriesDrawerGridModeState,
        tab2RenderState = tab2RenderState,
        tab2IsVisibleState = tab2IsVisibleState,
        tab3RenderState = tab3RenderState,
        tab3IsVisibleState = tab3IsVisibleState,
        homeTabCallbacks = homeTabCallbacks,
        shelfTabCallbacks = shelfTabCallbacks,
        statsTabCallbacks = statsTabCallbacks,
        settingsTabCallbacks = settingsTabCallbacks,
        homeTabBackdrop = homeTabBackdrop,
        shelfTabBackdrop = shelfTabBackdrop,
        statsTabBackdrop = statsTabBackdrop,
        settingsTabBackdrop = settingsTabBackdrop,
        onTabRecorded = { recordedTab ->
            if (recordedTab == 0) {
                val curFlow = sharedFlowSecondsState.floatValue
                lastTab0CaptureFlowSecRef[0] = curFlow
                tabLayerCaches[0].recordedFlowSec = curFlow
                tabLayerCaches[0].recordedSignalState.intValue++
            } else if (recordedTab in 1..3) {
                tabLayerCaches[recordedTab].recordedSignalState.intValue++
            }
        },
    )

    if (homeShelfMorphState != null) {
        MainHomeShelfMorphArchSlot(
            morphState = homeShelfMorphState,
            palette = palette,
            fallbackTab0PlateauYPx = fallbackTab0PlateauYPx,
            fallbackTab1PlateauYPx = fallbackTab1PlateauYPx,
        )
    }
}

@Composable
private fun MainHomeShelfMorphArchSlot(
    morphState: HomeShelfMorphState,
    palette: AppPalette,
    fallbackTab0PlateauYPx: Float,
    fallbackTab1PlateauYPx: Float,
) {
    if (morphState.isActiveState.value) {
        HomeShelfMorphArchContour(
            morphState = morphState,
            palette = palette,
            fallbackTab0PlateauYPx = fallbackTab0PlateauYPx,
            fallbackTab1PlateauYPx = fallbackTab1PlateauYPx,
            modifier = Modifier.zIndex(1.4f),
        )
    }
}

@Immutable
private data class HomeTabSnapshot(
    val books: List<BookEntry>,
    val isBooksLoading: Boolean,
    val todaySeconds: Int,
    val weekSeconds: Int,
    val monthSeconds: Int,
    val weekDailySeconds: List<Int>,
    val bookStats: Map<String, Map<String, Int>> = emptyMap(),
    val palette: AppPalette,
    val themeRevealButtonProgress: Float,
)

@Immutable
private data class ShelfTabSnapshot(
    val books: List<BookEntry>,
    val recentImportArrival: BookImportArrival = BookImportArrival(),
    val isBooksLoading: Boolean,
    val shelves: List<String>,
    val palette: AppPalette,
    val externalEnterBatchToken: Int,
)

@Immutable
private data class StatsTabSnapshot(
    val books: List<BookEntry>,
    val dailyTotals: Map<String, Int>,
    val bookStats: Map<String, Map<String, Int>>,
    val palette: AppPalette,
    val requireDockBackdrop: Boolean,
)

@Immutable
private data class SettingsTabSnapshot(
    val style: ReadingStyle,
    val fonts: List<ImportedFont>,
    val cloudSync: CloudSyncSettings,
    val storageStats: StorageStats,
    val palette: AppPalette,
    val isSyncing: Boolean,
    val syncFeedbackMessage: String?,
    val themeRevealButtonProgress: Float,
    val requireDockBackdrop: Boolean,
)

@Stable
private class HomeTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onOpenShelf: () -> Unit,
    val onOpenStats: () -> Unit,
    val onToggleBrightness: (Offset) -> Unit,
    val onSelectWaterfallFilter: (Boolean, LightWaterfallFilter) -> Unit,
    val onSelectWaterfallTransitionStyle: (Boolean, LightWaterfallTransitionStyle) -> Unit,
    val onScrolledOverDockChanged: (Boolean) -> Unit,
    val onRecentRowDragLockChanged: (Boolean) -> Unit,
    val onVisualStateChanged: () -> Unit,
)

@Stable
private class StatsTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onOpenAnnotation: (BookEntry, Int, Int, Rect?) -> Unit,
    val onDeleteBookmark: (String, String) -> Unit,
    val onDeleteAnnotation: (String, String) -> Unit,
    val onOpenDetail: () -> Unit,
    val onSavePosterImage: (ByteArray, String) -> Unit,
    val onUpdateStatsGroupBySeries: (Boolean) -> Unit = {},
    val onTransitionRunningChanged: (Boolean) -> Unit = {},
)

@Stable
private class SettingsTabCallbacks(
    val onDismissSyncFeedback: () -> Unit,
    val onUpdateStyle: (ReadingStyle) -> Unit,
    val onToggleBrightness: (Offset) -> Unit,
    val onImportFontClick: () -> Unit,
    val onDeleteFont: (ImportedFont) -> Unit,
    val onUpdateCloudSync: (CloudSyncSettings) -> Unit,
    val onSyncSmart: () -> Unit,
    val onSyncUpload: () -> Unit,
    val onSyncDownload: () -> Unit,
    val onClearCache: () -> Unit,
    val onSubPageActiveChanged: (Boolean) -> Unit,
    val onVisualStateChanged: () -> Unit,
    val onTransitionRunningChanged: (Boolean) -> Unit,
)

@Stable
private class ShelfTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onImportFilesClick: () -> Unit,
    val onImportFolderClick: () -> Unit,
    val onDeleteBooks: (Set<String>) -> Unit,
    val onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    val onGroupSeries: (Set<String>, String) -> Unit,
    val onReorderSeriesBooks: (List<String>) -> Unit,
    val onRemoveFromSeries: (String) -> Unit,
    val onRestartReading: (String) -> Unit,
    val onMarkBookFinished: (String) -> Unit,
    val onUpdateBookMeta: (String, String, String, java.io.File?) -> Unit,
    val onAddShelf: (String) -> Unit,
    val onRenameShelf: (String, String) -> Unit,
    val onDeleteShelf: (String) -> Unit,
    val onActiveShelfChanged: (String?) -> Unit,
    val onSelectionModeChanged: (Boolean) -> Unit,
    val onBatchStateChanged: (Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    val onRegisterBatchActions: (ShelfBatchActions?) -> Unit,
    val onSeriesSheetOpenChanged: (Boolean) -> Unit,
    val onSeriesSheetRenderedChanged: (Boolean) -> Unit,
    val onRegisterSeriesDismiss: ((() -> Unit)?) -> Unit,
    val onRegisterBoundsResolver: (((String) -> Rect?) -> Unit),
    val onRegisterClosingAlphaResolver: (((String) -> Float) -> Unit),
    val onRegisterClipBoundsResolver: (((String) -> Rect?) -> Unit),
    val onRegisterSeriesLeadBookResolver: (((String) -> BookEntry?) -> Unit),
    val onVisualStateChanged: () -> Unit,
    val onGridModeChanged: (Boolean) -> Unit,
    val onUpdateShelfViewMode: (String) -> Unit,
    val onUpdateShelfBrowseMode: (String) -> Unit,
    val onUpdateSeriesDrawerGridMode: (Boolean) -> Unit,
    val onTransitionRunningChanged: (Boolean) -> Unit,
)

internal class TabPageLayerCache {
    var hasRecorded: Boolean = false
    var recordedSize: IntSize = IntSize.Zero
    var recordedEpoch: Int = -1
    var recordedFlowSec: Float = Float.NaN
    val recordedSignalState: MutableIntState = mutableIntStateOf(0)
    var bitmap: ImageBitmap? = null
    var bitmapSize: IntSize = IntSize.Zero
    var bitmapEpoch: Int = -1
    var bitmapFlowSec: Float = Float.NaN
    var dirtyRevision: Int = 0
    var recordedRevision: Int = -1
    var bitmapRevision: Int = -1
}

@Composable
private fun MainTabsPagerHost(
    pageLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    tabLayerCaches: Array<TabPageLayerCache>,
    latestSelectedTabState: State<Int>,
    settledDisplayTabState: State<Int>,
    prewarmTabTargetState: State<Int>,
    prewarmPassState: State<Int>,
    coldSplashPrebakeTabState: State<Int>,
    coldSplashPrebakePassState: State<Int>,
    captureSnapshotTabTargetState: State<Int>,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionPreparingState: State<Boolean>,
    activeTransitionSlidingState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgressState: State<Float>,
    shouldDrawTabProvider: (Int) -> Boolean,
    tabEpochProvider: (Int) -> Int,
    onStageUserInteraction: (Int) -> Unit,
    isThemeRevealingState: State<Boolean>,
    tab0RenderState: State<HomeTabSnapshot>,
    tab0IsActiveState: State<Boolean>,
    tab0IsVisibleState: State<Boolean>,
    tab1RenderState: State<ShelfTabSnapshot>,
    tab1IsActiveState: State<Boolean>,
    tab1AccelerateSeriesCloseState: State<Boolean>,
    tab1IsReaderOverlayActiveState: State<Boolean>,
    tab1IsVisibleState: State<Boolean>,
    tab1RequireDockBackdropState: State<Boolean>,
    tab1SuspendChromeBlurState: State<Boolean>,
    seriesDrawerGridModeState: State<Boolean>,
    tab2RenderState: State<StatsTabSnapshot>,
    tab2IsVisibleState: State<Boolean>,
    tab3RenderState: State<SettingsTabSnapshot>,
    tab3IsVisibleState: State<Boolean>,
    homeTabCallbacks: HomeTabCallbacks,
    shelfTabCallbacks: ShelfTabCallbacks,
    statsTabCallbacks: StatsTabCallbacks,
    settingsTabCallbacks: SettingsTabCallbacks,
    homeTabBackdrop: GlassBackdrop,
    shelfTabBackdrop: GlassBackdrop,
    statsTabBackdrop: GlassBackdrop,
    settingsTabBackdrop: GlassBackdrop,
    onTabRecorded: (Int) -> Unit = {},
) {
    val defaultOverscrollFactory = LocalOverscrollFactory.current
    val stageContainerModifier = remember {
        Modifier
            .fillMaxSize()
            .clipToBounds()
    }
    val stageScrollObserver = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed != Offset.Zero) {
                    onStageUserInteraction(settledDisplayTabState.value)
                }
                return Offset.Zero
            }
        }
    }
    val pageHostModifier = remember {
        Modifier
            .fillMaxSize()
            .clipToBounds()
    }
    CompositionLocalProvider(
        LocalOverscrollFactory provides null,
        LocalPagerTransitioningState provides isTabPagerTransitioningState,
    ) {
        Box(modifier = stageContainerModifier.nestedScroll(stageScrollObserver)) {
            for (tab in 0..3) {
                val pageLayer = pageLayers[tab]
                val layerCache = tabLayerCaches[tab]
                // All 4 tabs slide via zero-child TabTransitionOverlay GPU layers, so live subtrees
                // never translate or fire per-frame onGloballyPositioned / overshoot RenderNode dirties.
                CompositionLocalProvider(
                    LocalOverscrollFactory provides defaultOverscrollFactory,
                    LocalTabOvershootFractionState provides null,
                ) {
                    Box(
                        modifier = pageHostModifier
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    val activeTab = settledDisplayTabState.value
                                    val isTrans = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                                    val fromT = activeTransitionFromTabState.value
                                    val toT = activeTransitionToTabState.value
                                    val z = when {
                                        isTrans && tab == toT -> 1.1f
                                        isTrans && tab == fromT -> 1.0f
                                        tab == activeTab -> 1f
                                        else -> 0f
                                    }
                                    placeable.place(0, 0, zIndex = z)
                                }
                            }
                            .pointerInput(tab) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (tab != settledDisplayTabState.value || isTabPagerTransitioningState.value) {
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            }
                            .then(
                                ClearHiddenTabSemanticsElement(
                                    tab = tab,
                                    settledTabState = settledDisplayTabState,
                                    transitioningState = isTabPagerTransitioningState,
                                ),
                            )
                            .drawWithContent {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx <= 0 || hPx <= 0) return@drawWithContent
                                val sizeInt = IntSize(wPx, hPx)
                                val epoch = tabEpochProvider(tab)
                                val isThemeReveal = isThemeRevealingState.value
                                val isTransitioning = isTabPagerTransitioningState.value && !isThemeReveal
                                val coldPrebakeTab = if (!isTransitioning && !isThemeReveal) {
                                    coldSplashPrebakeTabState.value
                                } else {
                                    -1
                                }
                                val coldPrebakePass = coldSplashPrebakePassState.value
                                val isColdSplashPrebakingTab = coldPrebakeTab == tab &&
                                    tab != settledDisplayTabState.value &&
                                    coldPrebakePass >= 1 && (
                                        !layerCache.hasRecorded ||
                                            layerCache.recordedSize != sizeInt ||
                                            (tab == 3 && coldPrebakePass >= 2)
                                        )
                                val isPrewarming = !isTransitioning &&
                                    prewarmTabTargetState.value == tab &&
                                    tab != settledDisplayTabState.value &&
                                    prewarmPassState.value >= 1
                                val isCapturingSnapshot = !isTransitioning &&
                                    captureSnapshotTabTargetState.value == tab &&
                                    tab == settledDisplayTabState.value
                                val isSettledActive = !isTransitioning && tab == settledDisplayTabState.value

                                if (isSettledActive) {
                                    if (layerCache.recordedEpoch != epoch) {
                                        layerCache.dirtyRevision++
                                        layerCache.bitmap = null
                                    }
                                    // Tab 1..3 首屏及闲置均捕获快照；Tab 0 在冷启动开屏首帧及闲置按需捕获且严格检查 needsFreshLayer，
                                    // 避免任何状态下连续重复录制 pageLayer 导致 Android 16 HWUI 嵌套离屏层异常。
                                    val needsFreshLayer = !layerCache.hasRecorded ||
                                        layerCache.recordedSize != sizeInt ||
                                        layerCache.recordedEpoch != epoch ||
                                        layerCache.recordedRevision != layerCache.dirtyRevision
                                    val shouldCaptureLayer = !isThemeReveal && (
                                        (isCapturingSnapshot && needsFreshLayer) ||
                                            (coldPrebakeTab == tab && needsFreshLayer) ||
                                            (tab in 1..3 && (!layerCache.hasRecorded || layerCache.recordedSize != sizeInt))
                                        )
                                    if (shouldCaptureLayer) {
                                        pageLayer.alpha = 1f
                                        pageLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        pageLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        layerCache.hasRecorded = true
                                        layerCache.recordedSize = sizeInt
                                        layerCache.recordedEpoch = epoch
                                        layerCache.recordedRevision = layerCache.dirtyRevision
                                        onTabRecorded(tab)
                                        drawLayer(pageLayer)
                                    } else {
                                        // 落位帧不立即把 pageLayer 切回 Auto 销毁 FBO（由 MainTabLayerPrewarmEffects 进阅读器 2s 后统一释放），
                                        // 杜绝 180ms 高频连续切页反复销毁/重栅格化全屏 GPU FBO 纹理。
                                        this@drawWithContent.drawContent()
                                    }
                                } else if (isColdSplashPrebakingTab || isPrewarming) {
                                    pageLayer.alpha = 1f
                                    pageLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    pageLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    layerCache.hasRecorded = true
                                    layerCache.recordedSize = sizeInt
                                    layerCache.recordedEpoch = epoch
                                    layerCache.recordedRevision = layerCache.dirtyRevision
                                    onTabRecorded(tab)
                                    // Submit to HWUI/RenderThread so the Offscreen FBO allocates, uploads cover textures,
                                    // and compiles shaders, while clipping compositing strictly to the 1x1 bottom-left
                                    // pixel behind Tab 0's opaque lower canvas (so Tab 1/2/3 can NEVER flash through
                                    // Tab 0's transparent top waterfall zone!).
                                    clipRect(
                                        left = 0f,
                                        top = (size.height - 1f).coerceAtLeast(0f),
                                        right = 1f.coerceAtMost(size.width),
                                        bottom = size.height,
                                    ) {
                                        drawLayer(pageLayer)
                                    }
                                } else if (
                                    isTransitioning &&
                                    activeTransitionPreparingState.value &&
                                    (tab == activeTransitionFromTabState.value || tab == activeTransitionToTabState.value) &&
                                    shouldDrawTabProvider(tab)
                                ) {
                                    val canReuseExisting = layerCache.hasRecorded &&
                                        layerCache.recordedSize == sizeInt &&
                                        layerCache.recordedEpoch == epoch &&
                                        layerCache.recordedRevision == layerCache.dirtyRevision
                                    if (!canReuseExisting) {
                                        pageLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        pageLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        layerCache.hasRecorded = true
                                        layerCache.recordedSize = sizeInt
                                        layerCache.recordedEpoch = epoch
                                        layerCache.recordedRevision = layerCache.dirtyRevision
                                        onTabRecorded(tab)
                                    } else if (pageLayer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                                        pageLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                    }
                                    // TabTransitionOverlay draws the preparing & sliding frames cleanly on top.
                                }
                            },
                    ) {
                        when (tab) {
                            0 -> Tab0HomeHost(
                                snapshotState = tab0RenderState,
                                isActiveState = tab0IsActiveState,
                                isVisibleState = tab0IsVisibleState,
                                callbacks = homeTabCallbacks,
                                sharedBackdrop = homeTabBackdrop,
                            )
                            1 -> {
                                val effectiveTab1SuspendChromeBlurState = remember(
                                    tab1SuspendChromeBlurState,
                                    prewarmTabTargetState,
                                    coldSplashPrebakeTabState,
                                    captureSnapshotTabTargetState,
                                    activeTransitionToTabState,
                                    activeTransitionFromTabState,
                                ) {
                                    derivedStateOf {
                                        tab1SuspendChromeBlurState.value &&
                                            prewarmTabTargetState.value != 1 &&
                                            coldSplashPrebakeTabState.value != 1 &&
                                            captureSnapshotTabTargetState.value != 1 &&
                                            activeTransitionToTabState.value != 1 &&
                                            activeTransitionFromTabState.value != 1
                                    }
                                }
                                Tab1ShelfHost(
                                    snapshotState = tab1RenderState,
                                    isActiveState = tab1IsActiveState,
                                    accelerateSeriesCloseState = tab1AccelerateSeriesCloseState,
                                    isReaderOverlayActiveState = tab1IsReaderOverlayActiveState,
                                    isVisibleState = tab1IsVisibleState,
                                    requireDockBackdropState = tab1RequireDockBackdropState,
                                    suspendChromeBlurState = effectiveTab1SuspendChromeBlurState,
                                    seriesDrawerGridModeState = seriesDrawerGridModeState,
                                    callbacks = shelfTabCallbacks,
                                    sharedBackdrop = shelfTabBackdrop,
                                )
                            }
                            2 -> Tab2StatsHost(
                                snapshotState = tab2RenderState,
                                isVisibleState = tab2IsVisibleState,
                                callbacks = statsTabCallbacks,
                                sharedBackdrop = statsTabBackdrop,
                            )
                            3 -> Tab3SettingsHost(
                                snapshotState = tab3RenderState,
                                isVisibleState = tab3IsVisibleState,
                                callbacks = settingsTabCallbacks,
                                sharedBackdrop = settingsTabBackdrop,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TabTransitionOverlay(
    pageLayers: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    tabLayerCaches: Array<TabPageLayerCache>,
    isTabPagerTransitioningState: State<Boolean>,
    activeTransitionPreparingState: State<Boolean>,
    activeTransitionSlidingState: State<Boolean>,
    activeTransitionFromTabState: State<Int>,
    activeTransitionToTabState: State<Int>,
    activeTransitionProgressState: State<Float>,
    tabEpochProvider: (Int) -> Int,
    isThemeRevealingState: State<Boolean>,
    isLightTheme: Boolean,
    backgroundColor: Color,
) {
    val cachedBrushHeightRef = remember { floatArrayOf(-1f) }
    val cachedTabFadeBrush = remember(backgroundColor, isLightTheme) { arrayOfNulls<Brush>(1) }

    fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrozenTab(
        tab: Int,
        trailingPadDir: Float = 0f,
    ) {
        if (tab !in 0..3) return
        val wPx = size.width.roundToInt()
        val hPx = size.height.roundToInt()
        if (wPx <= 0 || hPx <= 0) return
        val sizeInt = IntSize(wPx, hPx)
        if (kotlin.math.abs(size.height - cachedBrushHeightRef[0]) > 0.5f || cachedTabFadeBrush[0] == null) {
            cachedTabFadeBrush[0] = Brush.verticalGradient(
                0.00f to backgroundColor,
                0.47f to backgroundColor,
                0.56f to backgroundColor.copy(alpha = 0f),
                startY = 0f,
                endY = size.height,
            )
            cachedBrushHeightRef[0] = size.height
        }
        if (tab == 3) {
            cachedTabFadeBrush[0]?.let { fadeBrush ->
                // 仅在入场页尾随边扩展 8% 背景防回弹露缝，严禁向前导边延伸遮挡离场页形成残影
                val extra = size.width * 0.08f
                val left = if (trailingPadDir < 0f) -extra else 0f
                val width = size.width + if (trailingPadDir != 0f) extra else 0f
                drawRect(
                    brush = fadeBrush,
                    topLeft = Offset(left, 0f),
                    size = Size(width, size.height * 0.56f),
                )
            }
        }
        val cache = tabLayerCaches[tab]
        val epoch = tabEpochProvider(tab)
        val bmp = cache.bitmap
        val useBitmap = bmp != null &&
            cache.bitmapSize == sizeInt &&
            cache.bitmapEpoch == epoch &&
            cache.bitmapRevision == cache.dirtyRevision
        if (useBitmap) {
            drawImage(bmp)
        } else if (cache.hasRecorded && cache.recordedSize == sizeInt) {
            val layer = pageLayers[tab]
            if (layer.compositingStrategy != LayerCompositingStrategy.Offscreen) {
                layer.compositingStrategy = LayerCompositingStrategy.Offscreen
            }
            drawLayer(layer)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Isolate `from` and `to` tab snapshots in independent RenderNodes whose translationX updates
        // purely inside graphicsLayer without re-recording drawWithContent on intermediate frames.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isThemeRevealingState.value || !isTabPagerTransitioningState.value) {
                        alpha = 0f
                        translationX = 0f
                        return@graphicsLayer
                    }
                    val fromTab = activeTransitionFromTabState.value
                    val toTab = activeTransitionToTabState.value
                    if (fromTab !in 0..3 || toTab !in 0..3 || fromTab == toTab) {
                        alpha = 0f
                        translationX = 0f
                        return@graphicsLayer
                    }
                    if (activeTransitionPreparingState.value) {
                        alpha = 1f
                        translationX = 0f
                    } else if (activeTransitionSlidingState.value) {
                        val p = activeTransitionProgressState.value.coerceIn(0f, 1f)
                        val dir = if (toTab > fromTab) 1f else -1f
                        alpha = if (p < 0.9997f) 1f else 0f
                        translationX = -dir * size.width * p
                    } else {
                        alpha = 0f
                        translationX = 0f
                    }
                }
                .drawWithContent {
                    if (isThemeRevealingState.value || !isTabPagerTransitioningState.value) return@drawWithContent
                    val fromTab = activeTransitionFromTabState.value
                    val toTab = activeTransitionToTabState.value
                    if (fromTab !in 0..3 || toTab !in 0..3 || fromTab == toTab) return@drawWithContent
                    if (activeTransitionPreparingState.value || activeTransitionSlidingState.value) {
                        drawFrozenTab(fromTab)
                    }
                },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isThemeRevealingState.value || !isTabPagerTransitioningState.value) {
                        alpha = 0f
                        translationX = 0f
                        return@graphicsLayer
                    }
                    val fromTab = activeTransitionFromTabState.value
                    val toTab = activeTransitionToTabState.value
                    if (fromTab !in 0..3 || toTab !in 0..3 || fromTab == toTab || !activeTransitionSlidingState.value) {
                        alpha = 0f
                        translationX = 0f
                        return@graphicsLayer
                    }
                    val p = activeTransitionProgressState.value
                    val dir = if (toTab > fromTab) 1f else -1f
                    alpha = 1f
                    translationX = dir * size.width * (1f - p)
                }
                .drawWithContent {
                    if (isThemeRevealingState.value || !isTabPagerTransitioningState.value) return@drawWithContent
                    val fromTab = activeTransitionFromTabState.value
                    val toTab = activeTransitionToTabState.value
                    if (fromTab !in 0..3 || toTab !in 0..3 || fromTab == toTab) return@drawWithContent
                    if (activeTransitionSlidingState.value) {
                        val trailDir = if (toTab > fromTab) 1f else -1f
                        drawFrozenTab(toTab, trailingPadDir = trailDir)
                    }
                },
        )
    }
}

@Composable
private fun Tab0HomeHost(
    snapshotState: State<HomeTabSnapshot>,
    isActiveState: State<Boolean>,
    isVisibleState: State<Boolean>,
    callbacks: HomeTabCallbacks,
    sharedBackdrop: GlassBackdrop,
) {
    val snapshot = snapshotState.value
    ReadingNowScreen(
        books = snapshot.books,
        todaySeconds = snapshot.todaySeconds,
        weekSeconds = snapshot.weekSeconds,
        monthSeconds = snapshot.monthSeconds,
        weekDailySeconds = snapshot.weekDailySeconds,
        palette = snapshot.palette,
        onOpenBook = callbacks.onOpenBook,
        onOpenShelf = callbacks.onOpenShelf,
        onOpenStats = callbacks.onOpenStats,
        onToggleBrightness = callbacks.onToggleBrightness,
        onSelectWaterfallFilter = callbacks.onSelectWaterfallFilter,
        onSelectWaterfallTransitionStyle = callbacks.onSelectWaterfallTransitionStyle,
        themeRevealButtonProgress = snapshot.themeRevealButtonProgress,
        isActiveState = isActiveState,
        isVisibleState = isVisibleState,
        sharedBackdrop = sharedBackdrop,
        onScrolledOverDockChanged = callbacks.onScrolledOverDockChanged,
        onRecentRowDragLockChanged = callbacks.onRecentRowDragLockChanged,
        onVisualStateChanged = callbacks.onVisualStateChanged,
        isBooksLoading = snapshot.isBooksLoading,
        bookStats = snapshot.bookStats,
    )
}

@Composable
private fun Tab1ShelfHost(
    snapshotState: State<ShelfTabSnapshot>,
    isActiveState: State<Boolean>,
    accelerateSeriesCloseState: State<Boolean>,
    isReaderOverlayActiveState: State<Boolean>,
    isVisibleState: State<Boolean>,
    requireDockBackdropState: State<Boolean>,
    suspendChromeBlurState: State<Boolean>,
    seriesDrawerGridModeState: State<Boolean>,
    callbacks: ShelfTabCallbacks,
    sharedBackdrop: GlassBackdrop,
) {
    val snapshot = snapshotState.value
    ShelfScreen(
        books = snapshot.books,
        recentImportArrival = snapshot.recentImportArrival,
        shelves = snapshot.shelves,
        palette = snapshot.palette,
        onOpenBook = callbacks.onOpenBook,
        onImportFilesClick = callbacks.onImportFilesClick,
        onImportFolderClick = callbacks.onImportFolderClick,
        onDeleteBooks = callbacks.onDeleteBooks,
        onMoveBooksToShelf = callbacks.onMoveBooksToShelf,
        onGroupSeries = callbacks.onGroupSeries,
        onReorderSeriesBooks = callbacks.onReorderSeriesBooks,
        onRemoveFromSeries = callbacks.onRemoveFromSeries,
        onRestartReading = callbacks.onRestartReading,
        onMarkBookFinished = callbacks.onMarkBookFinished,
        onUpdateBookMeta = callbacks.onUpdateBookMeta,
        onAddShelf = callbacks.onAddShelf,
        onRenameShelf = callbacks.onRenameShelf,
        onDeleteShelf = callbacks.onDeleteShelf,
        onActiveShelfChanged = callbacks.onActiveShelfChanged,
        onSelectionModeChanged = callbacks.onSelectionModeChanged,
        onBatchStateChanged = callbacks.onBatchStateChanged,
        onRegisterBatchActions = callbacks.onRegisterBatchActions,
        onSeriesSheetOpenChanged = callbacks.onSeriesSheetOpenChanged,
        onSeriesSheetRenderedChanged = callbacks.onSeriesSheetRenderedChanged,
        accelerateSeriesCloseState = accelerateSeriesCloseState,
        isReaderOverlayActiveState = isReaderOverlayActiveState,
        suspendChromeBlurState = suspendChromeBlurState,
        onRegisterSeriesDismiss = callbacks.onRegisterSeriesDismiss,
        externalEnterBatchToken = snapshot.externalEnterBatchToken,
        isActiveState = isActiveState,
        isVisibleState = isVisibleState,
        sharedBackdrop = sharedBackdrop,
        requireDockBackdropState = requireDockBackdropState,
        onRegisterBoundsResolver = callbacks.onRegisterBoundsResolver,
        onRegisterClosingAlphaResolver = callbacks.onRegisterClosingAlphaResolver,
        onRegisterClipBoundsResolver = callbacks.onRegisterClipBoundsResolver,
        onRegisterSeriesLeadBookResolver = callbacks.onRegisterSeriesLeadBookResolver,
        isBooksLoading = snapshot.isBooksLoading,
        onVisualStateChanged = callbacks.onVisualStateChanged,
        onGridModeChanged = callbacks.onGridModeChanged,
        onPersistViewMode = callbacks.onUpdateShelfViewMode,
        onPersistBrowseMode = callbacks.onUpdateShelfBrowseMode,
        seriesDrawerGridModeState = seriesDrawerGridModeState,
        onPersistSeriesDrawerGridMode = callbacks.onUpdateSeriesDrawerGridMode,
        onTransitionRunningChanged = callbacks.onTransitionRunningChanged,
    )
}

@Composable
private fun Tab2StatsHost(
    snapshotState: State<StatsTabSnapshot>,
    isVisibleState: State<Boolean>,
    callbacks: StatsTabCallbacks,
    sharedBackdrop: GlassBackdrop,
) {
    val snapshot = snapshotState.value
    StatsScreen(
        books = snapshot.books,
        dailyTotals = snapshot.dailyTotals,
        bookStats = snapshot.bookStats,
        palette = snapshot.palette,
        onOpenBook = callbacks.onOpenBook,
        onOpenDetail = callbacks.onOpenDetail,
        onSavePosterImage = callbacks.onSavePosterImage,
        onOpenAnnotation = callbacks.onOpenAnnotation,
        onDeleteBookmark = callbacks.onDeleteBookmark,
        onDeleteAnnotation = callbacks.onDeleteAnnotation,
        onUpdateGroupBySeries = callbacks.onUpdateStatsGroupBySeries,
        sharedBackdrop = sharedBackdrop,
        requireDockBackdrop = snapshot.requireDockBackdrop,
        isVisibleState = isVisibleState,
        onTransitionRunningChanged = callbacks.onTransitionRunningChanged,
    )
}

@Composable
private fun Tab3SettingsHost(
    snapshotState: State<SettingsTabSnapshot>,
    isVisibleState: State<Boolean>,
    callbacks: SettingsTabCallbacks,
    sharedBackdrop: GlassBackdrop,
) {
    val snapshot = snapshotState.value
    SettingsScreen(
        style = snapshot.style,
        fonts = snapshot.fonts,
        cloudSync = snapshot.cloudSync,
        storageStats = snapshot.storageStats,
        palette = snapshot.palette,
        isSyncing = snapshot.isSyncing,
        syncFeedbackMessage = snapshot.syncFeedbackMessage,
        onDismissSyncFeedback = callbacks.onDismissSyncFeedback,
        onUpdateStyle = callbacks.onUpdateStyle,
        onToggleBrightness = callbacks.onToggleBrightness,
        themeRevealButtonProgress = snapshot.themeRevealButtonProgress,
        onImportFontClick = callbacks.onImportFontClick,
        onDeleteFont = callbacks.onDeleteFont,
        onUpdateCloudSync = callbacks.onUpdateCloudSync,
        onSyncSmart = callbacks.onSyncSmart,
        onSyncUpload = callbacks.onSyncUpload,
        onSyncDownload = callbacks.onSyncDownload,
        onClearCache = callbacks.onClearCache,
        onSubPageActiveChanged = callbacks.onSubPageActiveChanged,
        onVisualStateChanged = callbacks.onVisualStateChanged,
        onTransitionRunningChanged = callbacks.onTransitionRunningChanged,
        sharedBackdrop = sharedBackdrop,
        requireDockBackdrop = snapshot.requireDockBackdrop,
        isVisibleState = isVisibleState,
    )
}

/**
 * Atomic coordinator for root tab transitions (`0..3`).
 * Keeps `TransitionOverlayBox` active through `progress == 1f` until a single
 * `Snapshot.withMutableSnapshot` transfers ownership to `settledTabState`,
 * preventing any 1-frame flash of the previous tab on landing or mid-flight interrupts.
 */
@Stable
internal class TabTransitionCoordinator(initialTab: Int) {
    val fromTabState = mutableIntStateOf(-1)
    val toTabState = mutableIntStateOf(-1)
    val preparingState = mutableStateOf(false)
    val progress = Animatable(1f, visibilityThreshold = 0.001f)
    val settledTabState = mutableIntStateOf(initialTab)
    private val frozenEpochs = IntArray(4) { -1 }

    fun freezeTransitionEpochs(fromTab: Int, toTab: Int, liveEpochProvider: (Int) -> Int) {
        for (i in 0..3) frozenEpochs[i] = -1
        if (fromTab in 0..3) frozenEpochs[fromTab] = liveEpochProvider(fromTab)
        if (toTab in 0..3) frozenEpochs[toTab] = liveEpochProvider(toTab)
    }

    fun clearFrozenEpochs() {
        for (i in 0..3) frozenEpochs[i] = -1
    }

    fun resolveFrozenEpoch(tab: Int): Int = if (tab in 0..3) frozenEpochs[tab] else -1

    val isSlidingState: State<Boolean> = derivedStateOf {
        !preparingState.value &&
            fromTabState.intValue in 0..3 &&
            toTabState.intValue in 0..3 &&
            fromTabState.intValue != toTabState.intValue
    }

    val isTransitioningState: State<Boolean> = derivedStateOf {
        preparingState.value ||
            (
                fromTabState.intValue in 0..3 &&
                    toTabState.intValue in 0..3 &&
                    fromTabState.intValue != toTabState.intValue
                )
    }

    fun disposeTransitionFlags() {
        Snapshot.withMutableSnapshot {
            clearFrozenEpochs()
            preparingState.value = false
            fromTabState.intValue = -1
            toTabState.intValue = -1
        }
    }

    suspend fun driveTabSelection(
        selectedTabState: State<Int>,
        onBeforeStartTransition: (fromTab: Int, toTab: Int) -> Unit = { _, _ -> },
        needsPrepareProvider: (fromTab: Int, toTab: Int) -> Boolean = { _, _ -> false },
        isPrepareStillPending: (fromTab: Int, toTab: Int) -> Boolean = { _, _ -> false },
        onTransitionCompleted: suspend (fromTab: Int, toTab: Int) -> Unit = { _, _ -> },
    ) {
        val slideSpring = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 620f,
            visibilityThreshold = 0.0012f,
        )
        suspend fun runSlideToCompletion(from: Int, to: Int) {
            var completed = false
            try {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = slideSpring,
                )
                completed = true
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                if (completed) {
                    Snapshot.withMutableSnapshot {
                        clearFrozenEpochs()
                        settledTabState.intValue = to
                        preparingState.value = false
                        fromTabState.intValue = -1
                        toTabState.intValue = -1
                    }
                }
            }
            if (completed) {
                onTransitionCompleted(from, to)
            }
        }

        snapshotFlow { selectedTabState.value }.collectLatest { targetTab ->
            val curFrom = fromTabState.intValue
            val curTo = toTabState.intValue
            val curProgress = progress.value
            val isInFlight = curFrom in 0..3 && curTo in 0..3 && curFrom != curTo
            if (isInFlight) {
                if (targetTab == curFrom) {
                    if (preparingState.value) {
                        Snapshot.withMutableSnapshot {
                            clearFrozenEpochs()
                            settledTabState.intValue = curFrom
                            preparingState.value = false
                            fromTabState.intValue = -1
                            toTabState.intValue = -1
                        }
                        if (progress.value < 1f) {
                            progress.snapTo(1f)
                        }
                        return@collectLatest
                    }
                    // Smooth pixel-continuous interruption: reverse back to curFrom from exact current slide offset
                    // WITHOUT mutating `settledTabState` mid-flight (prevents 10+ taps/sec full-tree recomposition storm!).
                    val reversedProgress = (1f - curProgress).coerceIn(0f, 1f)
                    Snapshot.withMutableSnapshot {
                        fromTabState.intValue = curTo
                        toTabState.intValue = curFrom
                        preparingState.value = false
                    }
                    progress.snapTo(reversedProgress)
                    runSlideToCompletion(from = curTo, to = curFrom)
                    return@collectLatest
                }
                if (targetTab == curTo && !preparingState.value) {
                    runSlideToCompletion(from = curFrom, to = curTo)
                    return@collectLatest
                }
            }

            val fromTab = if (isInFlight) {
                if (preparingState.value || curProgress < 0.5f) curFrom else curTo
            } else {
                settledTabState.intValue
            }
            if (fromTab == targetTab) {
                Snapshot.withMutableSnapshot {
                    clearFrozenEpochs()
                    settledTabState.intValue = targetTab
                    preparingState.value = false
                    fromTabState.intValue = -1
                    toTabState.intValue = -1
                }
                if (progress.value < 1f) {
                    progress.snapTo(1f)
                }
                return@collectLatest
            }
            onBeforeStartTransition(fromTab, targetTab)
            val needPrepare = needsPrepareProvider(fromTab, targetTab)
            progress.snapTo(0f)
            Snapshot.withMutableSnapshot {
                settledTabState.intValue = fromTab
                fromTabState.intValue = fromTab
                toTabState.intValue = targetTab
                preparingState.value = needPrepare
            }
            if (needPrepare) {
                withFrameNanos { }
                if (isPrepareStillPending(fromTab, targetTab)) {
                    withFrameNanos { }
                }
                preparingState.value = false
            }
            runSlideToCompletion(from = fromTab, to = targetTab)
        }
    }
}

/**
 * Zero-recomposition Semantics pruner for off-screen / mid-slide root tabs:
 * clears descendant semantics (`shouldClearDescendantSemantics = true`) for the 3 inactive tabs and
 * during active slide frames so Accessibility services (TalkBack / GKD / Mika) skip walking 300+
 * hidden book cards in `getAllUncoveredSemanticsNodesToIntObjectMap`, while immediately restoring
 * full semantics on the visible settled tab.
 */
private data class ClearHiddenTabSemanticsElement(
    val tab: Int,
    val settledTabState: State<Int>,
    val transitioningState: State<Boolean>,
) : ModifierNodeElement<ClearHiddenTabSemanticsNode>() {
    override fun create() = ClearHiddenTabSemanticsNode(tab, settledTabState, transitioningState)
    override fun update(node: ClearHiddenTabSemanticsNode) {
        val changed = node.tab != tab ||
            node.settledTabState !== settledTabState ||
            node.transitioningState !== transitioningState
        node.tab = tab
        node.settledTabState = settledTabState
        node.transitioningState = transitioningState
        if (changed) node.refreshObservation()
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "clearHiddenTabSemantics"
        properties["tab"] = tab
    }
}

private class ClearHiddenTabSemanticsNode(
    var tab: Int,
    var settledTabState: State<Int>,
    var transitioningState: State<Boolean>,
) : Modifier.Node(), SemanticsModifierNode, ObserverModifierNode {
    private var cleared: Boolean = true
    override val shouldClearDescendantSemantics: Boolean get() = cleared
    override fun onAttach() {
        refreshObservation()
    }
    override fun onObservedReadsChanged() {
        refreshObservation()
    }
    fun refreshObservation() {
        var nextCleared = true
        observeReads {
            nextCleared = transitioningState.value || settledTabState.value != tab
        }
        if (nextCleared != cleared) {
            cleared = nextCleared
            invalidateSemantics()
        }
    }
    override fun SemanticsPropertyReceiver.applySemantics() {
        if (cleared) hideFromAccessibility()
    }
}
