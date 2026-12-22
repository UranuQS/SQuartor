package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.BookImportArrival
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.layer.GraphicsLayer

@Composable
internal fun MainTabLayerPrewarmEffects(
    isLight: Boolean,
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
    LaunchedEffect(isLight, blurBucket) {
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
                    if (t == 0 && !isWaterfallPreBlurBaked()) {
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
    LaunchedEffect(readyForInitialPrewarm, hasLoadedBooks, homeCoverBurstGen, isLight, blurBucket) {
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
            // Let cold-start Home settle and keep the initial ~2.4s window 100% free on the UI thread
            // so cold launch & the user's first tap never collide with off-screen Tab 3/1/2 prewarm sweeps!
            delay(if (homeCoverBurstGen <= 1) 2_400L else 360L)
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
                if (t == 0 && !isWaterfallPreBlurBaked()) {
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
    shelfSlotRestingAlphaResolverState: MutableState<((String) -> Float)?> = remember { mutableStateOf(null) },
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
                activeReaderBookIdState.value == null &&
                !isTabPagerTransitioningState.value &&
                !isThemeRevealingState.value
        }
        try {
            // Let Home's first two frames settle completely before beginning staggered offscreen prebake.
            withFrameNanos { }
            withFrameNanos { }
            // Frame 0: capture active Tab 0 (Home) into pageLayers[0] while already drawing on screen.
            if (canContinue()) {
                coldSplashPrebakeTabState.intValue = 0
                coldSplashPrebakePassState.intValue = 1
                withFrameNanos { }
            }
            // Stagger offscreen Tabs 1 -> 2 -> 3 across spaced frames (Pass 0 composes fresh snapshot
            // + real chrome blur state; Pass 1 records & submits GPU FBO clipped to 1x1 behind Tab 0's
            // opaque bottom edge, with breathing frames between tabs to avoid vsyncD cascades).
            for (t in listOf(1, 2, 3)) {
                if (!canContinue()) break
                withFrameNanos { }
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
    val hostHomeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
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
    // Keep Tab 1 active/visible gates free of transient overlays (Reader, Add-Book menu, tab
    // transitions, theme reveal): ShelfScreen resets activeSeriesBlockKeyState / search / menus
    // when `!isActive`, so toggling isActive on Reader launch would tear down ShelfSeriesModal on
    // Frame 0. Ink-Pet ticks are paused separately via `resolvedIsReaderOverlayActiveState`.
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
            onRenameBookmark = { bookId, bookmarkId, customTitle ->
                viewModel.renameBookmark(bookId, bookmarkId, customTitle)
                tabLayerCaches[2].dirtyRevision++
                tabLayerCaches[2].bitmap = null
                if (settledDisplayTabState.intValue == 2) {
                    stageVisualInteractionTickState.intValue++
                }
            },
            onUpdateAnnotation = { annotation ->
                viewModel.upsertBookAnnotation(annotation)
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
            onMoveBooksToShelves = viewModel::moveBooksToShelves,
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
            onRegisterSlotRestingAlphaResolver = { resolver -> shelfSlotRestingAlphaResolverState.value = resolver },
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
            val materialSig = (latestStyle.glassBlurLevel * 100f).roundToInt()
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
                tabLayerCaches[0].recordedComicFace = hostHomeSearchFlipHost?.isSearchFaceState?.value == true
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
