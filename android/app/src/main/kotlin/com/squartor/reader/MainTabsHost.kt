package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GeminiCornerAmbientCanvas
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import com.squartor.reader.ui.screens.ShelfBatchActions
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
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
    tabTransitionCoordinator: TabTransitionCoordinator,
) {
    var lastPrewarmedIsLight by remember { mutableStateOf(isLight) }
    LaunchedEffect(isLight) {
        for (t in 0..3) {
            pageLayers[t].compositingStrategy = LayerCompositingStrategy.Auto
            tabLayerCaches[t].dirtyRevision++
            tabLayerCaches[t].bitmap = null
        }
    }
    LaunchedEffect(readyForInitialPrewarm, hasLoadedBooks, homeCoverBurstGen, shelfCoverBurstGen, isLight) {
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
            delay(if (homeCoverBurstGen <= 1) 60L else 120L)
            if (isThemeRevealingState.value) {
                snapshotFlow { !isThemeRevealingState.value }.first { it }
                delay(240L)
            }
        }
        if (activeReaderBookIdState.value == null && !showStatsDetailState.value && !showImportPageState.value && !isTabPagerTransitioningState.value && !isThemeRevealingState.value) {
            for (t in listOf(1, 2, 3)) {
                if (isTabPagerTransitioningState.value || overlayCoveringRootState.value || isThemeRevealingState.value) break
                if (selectedTabState.intValue == t) continue
                val cache = tabLayerCaches[t]
                val epoch = tabEpochProviderRef[0](t)
                if (cache.hasRecorded &&
                    cache.recordedEpoch == epoch &&
                    cache.recordedRevision == cache.dirtyRevision
                ) {
                    continue
                }
                prewarmTabTargetState.intValue = t
                prewarmPassState.intValue = 0
                withFrameNanos { }
                prewarmPassState.intValue = 1
                withFrameNanos { }
                prewarmTabTargetState.intValue = -1
                delay(24L)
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
            if (blocked || tab !in 1..3) return@collectLatest
            val cache = tabLayerCaches[tab]
            if (cache.hasRecorded &&
                cache.recordedRevision == cache.dirtyRevision &&
                cache.recordedEpoch == tabEpochProviderRef[0](tab)
            ) return@collectLatest
            delay(450L)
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
                captureSnapshotTabTargetState.intValue = tab
                withFrameNanos { }
                captureSnapshotTabTargetState.intValue = -1
            }
        }
    }
    LaunchedEffect(selectedTabState, tabTransitionCoordinator) {
        snapshotFlow {
            Triple(
                settledDisplayTabState.intValue,
                isTabPagerTransitioningState.value,
                isThemeRevealingState.value,
            )
        }.collectLatest { (settled, transitioning, revealing) ->
            if (settled == 0 || transitioning || revealing) return@collectLatest
            val cache = tabLayerCaches[0]
            val curEpoch = tabEpochProviderRef[0](0)
            if (!cache.hasRecorded ||
                cache.recordedSize == IntSize.Zero ||
                cache.recordedEpoch != curEpoch ||
                cache.recordedRevision != cache.dirtyRevision
            ) return@collectLatest
            val validBitmap = cache.bitmap != null &&
                cache.bitmapSize == cache.recordedSize &&
                cache.bitmapEpoch == curEpoch &&
                cache.bitmapRevision == cache.dirtyRevision
            if (validBitmap) return@collectLatest
            val targetRev = cache.dirtyRevision
            val targetSize = cache.recordedSize
            // Wait past Dock's ~240ms landing tail so GPU readback never competes with Tab 1..3 settling.
            delay(260L)
            if (isTabPagerTransitioningState.value ||
                isThemeRevealingState.value ||
                settledDisplayTabState.intValue == 0 ||
                tabLayerCaches[0].dirtyRevision != targetRev ||
                tabEpochProviderRef[0](0) != curEpoch
            ) return@collectLatest
            val captured = runCatching { pageLayers[0].toImageBitmap() }.getOrNull() ?: return@collectLatest
            if (captured.width <= 0 || captured.height <= 0) return@collectLatest
            captured.asAndroidBitmap().prepareToDraw()
            if (!isThemeRevealingState.value &&
                tabLayerCaches[0].dirtyRevision == targetRev &&
                tabEpochProviderRef[0](0) == curEpoch
            ) {
                cache.bitmap = captured
                cache.bitmapSize = targetSize
                cache.bitmapEpoch = curEpoch
                cache.bitmapRevision = targetRev
            }
            if (settledDisplayTabState.intValue != 0 &&
                !isTabPagerTransitioningState.value &&
                pageLayers[0].compositingStrategy != LayerCompositingStrategy.Auto
            ) {
                pageLayers[0].compositingStrategy = LayerCompositingStrategy.Auto
            }
        }
    }
}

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
    isBooksLoading: Boolean,
    todaySeconds: Int,
    weekSeconds: Int,
    monthSeconds: Int,
    weekDailySeconds: List<Int>,
    displayTabDailyTotals: Map<String, Int>,
    displayTabStats: Map<String, Map<String, Int>>,
    readerFullyOpaque: Boolean,
    readerFullyOpaqueState: State<Boolean>,
    isHomeWaterfallActive: Boolean,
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
    settingsTransitionRunningState: MutableState<Boolean>,
    isRecentRowInteractingState: MutableState<Boolean>,
    tabEpochProviderRef: Array<(Int) -> Int>,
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
    shelfBatchActionsState: MutableState<ShelfBatchActions?>,
    shelfSeriesSheetOpenState: MutableState<Boolean>,
    shelfSeriesSheetRenderedState: MutableState<Boolean>,
    shelfDismissSeriesRef: Array<(() -> Unit)?>,
    shelfBookBoundsResolverState: MutableState<((String) -> Rect?)?>,
    shelfClosingAlphaResolverState: MutableState<((String) -> Float)?>,
    shelfClipBoundsResolverState: MutableState<((String) -> Rect?)?>,
    settingsSubPageOpenState: MutableState<Boolean>,
    sharedFlowSecondsState: FloatState,
    homeTabBackdrop: GlassBackdrop,
    shelfTabBackdrop: GlassBackdrop,
    tab1SuspendChromeBlurState: State<Boolean>,
    statsTabBackdrop: GlassBackdrop,
    settingsTabBackdrop: GlassBackdrop,
    stableOpenBook: (BookEntry) -> Unit,
    stableToggleBrightness: (Offset) -> Unit,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    onPickFontFile: () -> Unit,
) {
    val buttonFadeProgress = 1f
    val requireTabDockBackdrop = false
    val lastTab0CaptureFlowSecRef = remember { floatArrayOf(-1f) }
        // 4-Tab 常驻预热：4-Tab 常驻静止坐标系 (0,0)，切页使用双 Tab 硬件位图 / 离线层平滑平移，零 onGloballyPositioned 与零重组
    val latestBooks by rememberUpdatedState(displayTabBooks)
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
    val latestReaderFullyOpaque by rememberUpdatedState(readerFullyOpaque)
    val latestShowStatsDetail by rememberUpdatedState(showStatsDetailState.value)
    val latestShowImportPage by rememberUpdatedState(showImportPageState.value)
    val latestIsHomeWaterfallActive by rememberUpdatedState(isHomeWaterfallActive)
    val latestRequireTabDockBackdrop by rememberUpdatedState(requireTabDockBackdrop)
    val latestButtonFadeProgress by rememberUpdatedState(buttonFadeProgress)
    val latestLaunchedFromSeriesSheet by rememberUpdatedState(launchedFromSeriesSheetState.value)
    val latestRetainedReaderBookId by rememberUpdatedState(retainedReaderBookIdState.value)
    val latestActiveReaderBookId by rememberUpdatedState(activeReaderBookIdState.value)
    val latestShelfEnterBatchToken by rememberUpdatedState(shelfEnterBatchTokenState.intValue)
    val latestPickBookFiles by rememberUpdatedState(onPickBookFiles)
    val latestPickBookFolder by rememberUpdatedState(onPickBookFolder)
    val latestPickFontFile by rememberUpdatedState(onPickFontFile)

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
    val tab0IsActiveState = remember {
        derivedStateOf {
            (selectedTabState.intValue == 0 ||
                activeTransitionToTabState.intValue == 0 ||
                activeTransitionFromTabState.intValue == 0) &&
                latestIsHomeWaterfallActive &&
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
                !latestReaderFullyOpaque &&
                !latestShowStatsDetail &&
                !latestShowImportPage
        }
    }
    val tab2LastData = remember { arrayOfNulls<StatsTabSnapshot>(1) }
    val tab2RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 2 ||
                activeTransitionToTabState.intValue == 2 ||
                prewarmTabTargetState.intValue == 2
            val prev = tab2LastData[0]
            val initialBooksArrived = prev != null && prev.books.isEmpty() && latestBooks.isNotEmpty()
            if (prev != null && !active && !initialBooksArrived) {
                prev
            } else if (
                prev != null &&
                prev.books === latestBooks &&
                prev.dailyTotals === latestDailyTotals &&
                prev.bookStats === latestStats &&
                prev.palette == latestPalette
            ) {
                prev
            } else {
                StatsTabSnapshot(
                    books = latestBooks,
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
                !latestReaderFullyOpaque &&
                !latestShowStatsDetail &&
                !latestShowImportPage
        }
    }
    val tab3LastData = remember { arrayOfNulls<SettingsTabSnapshot>(1) }
    val tab3RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 3 ||
                activeTransitionToTabState.intValue == 3 ||
                prewarmTabTargetState.intValue == 3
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
                !latestReaderFullyOpaque &&
                !latestShowStatsDetail &&
                !latestShowImportPage
        }
    }
    val tab1LastData = remember { arrayOfNulls<ShelfTabSnapshot>(1) }
    val tab1RenderState = remember {
        derivedStateOf {
            val active = selectedTabState.intValue == 1 ||
                activeTransitionToTabState.intValue == 1 ||
                prewarmTabTargetState.intValue == 1
            val prev = tab1LastData[0]
            val initialBooksArrived = prev != null && prev.books.isEmpty() && latestBooks.isNotEmpty()
            if (prev != null && !active && !initialBooksArrived && prev.isBooksLoading == latestIsBooksLoading) {
                prev
            } else if (
                prev != null &&
                prev.books === latestBooks &&
                prev.isBooksLoading == latestIsBooksLoading &&
                prev.shelves === latestShelves &&
                prev.palette == latestPalette &&
                prev.externalEnterBatchToken == latestShelfEnterBatchToken
            ) {
                prev
            } else {
                ShelfTabSnapshot(
                    books = latestBooks,
                    isBooksLoading = latestIsBooksLoading,
                    shelves = latestShelves,
                    palette = latestPalette,
                    externalEnterBatchToken = latestShelfEnterBatchToken,
                ).also { tab1LastData[0] = it }
            }
        }
    }
    val tab1IsActiveState = remember {
        derivedStateOf {
            selectedTabState.intValue == 1 &&
                !latestShowStatsDetail &&
                !latestShowImportPage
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
                !latestShowStatsDetail &&
                !latestShowImportPage
        }
    }
    val tab1RequireDockBackdropState = remember {
        derivedStateOf {
            false
        }
    }

    val homeTabCallbacks = remember(stableOpenBook, stableToggleBrightness) {
        HomeTabCallbacks(
            onOpenBook = stableOpenBook,
            onOpenShelf = { selectedTabState.intValue = 1 },
            onOpenStats = {},
            onToggleBrightness = stableToggleBrightness,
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
    val statsTabCallbacks = remember(stableOpenBook) {
        StatsTabCallbacks(
            onOpenBook = stableOpenBook,
            onOpenDetail = { showStatsDetailState.value = true },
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
            onUpdateBookMeta = { id, title, author ->
                viewModel.updateBookMeta(id, title, author, null)
            },
            onAddShelf = viewModel::addShelf,
            onDeleteShelf = viewModel::deleteShelf,
            onSelectionModeChanged = { shelfSelectionModeState.value = it },
            onBatchStateChanged = { active, allSelected, hasSelection ->
                shelfSelectionModeState.value = active
                shelfBatchAllSelectedState.value = allSelected
                shelfBatchHasSelectionState.value = hasSelection
            },
            onRegisterBatchActions = { actions -> shelfBatchActionsState.value = actions },
            onSeriesSheetOpenChanged = { shelfSeriesSheetOpenState.value = it },
            onSeriesSheetRenderedChanged = { shelfSeriesSheetRenderedState.value = it },
            onRegisterSeriesDismiss = { dismiss -> shelfDismissSeriesRef[0] = dismiss },
            onRegisterBoundsResolver = { resolver -> shelfBookBoundsResolverState.value = resolver },
            onRegisterClosingAlphaResolver = { resolver -> shelfClosingAlphaResolverState.value = resolver },
            onRegisterClipBoundsResolver = { resolver -> shelfClipBoundsResolverState.value = resolver },
            onVisualStateChanged = {
                val cache = tabLayerCaches[1]
                cache.dirtyRevision++
                cache.bitmap = null
                shelfVisualVersionState.intValue++
                if (settledDisplayTabState.intValue == 1) {
                    stageVisualInteractionTickState.intValue++
                }
            },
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
    val tabEpochProvider = remember {
        { tab: Int ->
            val snapHash = when (tab) {
                0 -> System.identityHashCode(tab0RenderState.value)
                1 -> System.identityHashCode(tab1RenderState.value)
                2 -> System.identityHashCode(tab2RenderState.value)
                else -> System.identityHashCode(tab3RenderState.value)
            }
            when (tab) {
                0 -> snapHash * 31 + CoverAssetCache.homeVersionTick
                1 -> (snapHash * 31 + CoverAssetCache.versionTick) * 31 + shelfVisualVersionState.intValue
                3 -> snapHash * 31 + settingsVisualVersionState.intValue
                else -> snapHash * 31 + CoverAssetCache.versionTick
            }
        }
    }
    tabEpochProviderRef[0] = tabEpochProvider
    val onStageUserInteraction = remember {
        { tab: Int ->
            if (tab in 0..3 && !isTabPagerTransitioningState.value) {
                tabLayerCaches[tab].dirtyRevision++
                tabLayerCaches[tab].bitmap = null
                stageVisualInteractionTickState.intValue++
            }
        }
    }
    MainTabsPagerHost(
        pageLayers = pageLayers,
        tabLayerCaches = tabLayerCaches,
        latestSelectedTabState = latestSelectedTabState,
        settledDisplayTabState = settledDisplayTabState,
        prewarmTabTargetState = prewarmTabTargetState,
        prewarmPassState = prewarmPassState,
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
                lastTab0CaptureFlowSecRef[0] = sharedFlowSecondsState.floatValue
            }
        },
    )

    // Keep sliding tab transition inside rootBackdrop so Dock continuously refracts
    // moving cards/covers + GeminiCornerAmbientCanvas without opaque-to-transparent popping.
    TabTransitionOverlay(
        pageLayers = pageLayers,
        tabLayerCaches = tabLayerCaches,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        activeTransitionPreparingState = activeTransitionPreparingState,
        activeTransitionSlidingState = activeTransitionSlidingState,
        activeTransitionFromTabState = activeTransitionFromTabState,
        activeTransitionToTabState = activeTransitionToTabState,
        activeTransitionProgressState = remember(activeTransitionProgress) {
            activeTransitionProgress.asState()
        },
        tabEpochProvider = remember(tabEpochProviderRef) {
            { tab -> tabEpochProviderRef[0](tab) }
        },
        isThemeRevealingState = rememberUpdatedState(isThemeRevealingState.value),
        isLightTheme = palette.isLight,
        backgroundColor = palette.background,
    )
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
    val onScrolledOverDockChanged: (Boolean) -> Unit,
    val onRecentRowDragLockChanged: (Boolean) -> Unit,
    val onVisualStateChanged: () -> Unit,
)

@Stable
private class StatsTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onOpenDetail: () -> Unit,
)

@Stable
private class SettingsTabCallbacks(
    val onDismissSyncFeedback: () -> Unit,
    val onUpdateStyle: (ReadingStyle) -> Unit,
    val onToggleBrightness: (Offset) -> Unit,
    val onImportFontClick: () -> Unit,
    val onDeleteFont: (ImportedFont) -> Unit,
    val onUpdateCloudSync: (CloudSyncSettings) -> Unit,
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
    val onUpdateBookMeta: (String, String, String) -> Unit,
    val onAddShelf: (String) -> Unit,
    val onDeleteShelf: (String) -> Unit,
    val onSelectionModeChanged: (Boolean) -> Unit,
    val onBatchStateChanged: (Boolean, Boolean, Boolean) -> Unit,
    val onRegisterBatchActions: (ShelfBatchActions?) -> Unit,
    val onSeriesSheetOpenChanged: (Boolean) -> Unit,
    val onSeriesSheetRenderedChanged: (Boolean) -> Unit,
    val onRegisterSeriesDismiss: ((() -> Unit)?) -> Unit,
    val onRegisterBoundsResolver: (((String) -> Rect?) -> Unit),
    val onRegisterClosingAlphaResolver: (((String) -> Float) -> Unit),
    val onRegisterClipBoundsResolver: (((String) -> Rect?) -> Unit),
    val onVisualStateChanged: () -> Unit,
    val onTransitionRunningChanged: (Boolean) -> Unit,
)

internal class TabPageLayerCache {
    var hasRecorded: Boolean = false
    var recordedSize: IntSize = IntSize.Zero
    var recordedEpoch: Int = -1
    var bitmap: ImageBitmap? = null
    var bitmapSize: IntSize = IntSize.Zero
    var bitmapEpoch: Int = -1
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
                CompositionLocalProvider(LocalOverscrollFactory provides defaultOverscrollFactory) {
                    Box(
                        modifier = pageHostModifier
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    val activeTab = settledDisplayTabState.value
                                    placeable.place(0, 0, zIndex = if (tab == activeTab) 1f else 0f)
                                }
                            }
                            .semantics {
                                if (settledDisplayTabState.value != tab) {
                                    hideFromAccessibility()
                                }
                            }
                            .drawWithContent {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx <= 0 || hPx <= 0) return@drawWithContent
                                val sizeInt = IntSize(wPx, hPx)
                                val epoch = tabEpochProvider(tab)
                                val isThemeReveal = isThemeRevealingState.value
                                val isTransitioning = isTabPagerTransitioningState.value && !isThemeReveal
                                val isPrewarming = !isTransitioning &&
                                    prewarmTabTargetState.value == tab &&
                                    tab != settledDisplayTabState.value &&
                                    prewarmPassState.value >= 0
                                val isCapturingSnapshot = !isTransitioning &&
                                    captureSnapshotTabTargetState.value == tab &&
                                    tab == settledDisplayTabState.value
                                val isSettledActive = !isTransitioning && tab == settledDisplayTabState.value

                                val transitionLayerStrategy = if (tab == 0) {
                                    LayerCompositingStrategy.Offscreen
                                } else {
                                    LayerCompositingStrategy.Auto
                                }
                                if (isSettledActive) {
                                    if (layerCache.recordedEpoch != epoch) {
                                        layerCache.dirtyRevision++
                                        layerCache.bitmap = null
                                    }
                                    val shouldCaptureLayer = tab != 0 && !isThemeReveal && (
                                        isCapturingSnapshot ||
                                            !layerCache.hasRecorded ||
                                            layerCache.recordedSize != sizeInt
                                        )
                                    if (shouldCaptureLayer) {
                                        pageLayer.compositingStrategy = LayerCompositingStrategy.Auto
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
                                        if (tab == 0 && pageLayer.compositingStrategy != LayerCompositingStrategy.Auto) {
                                            pageLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                        }
                                        this@drawWithContent.drawContent()
                                    }
                                } else if (isPrewarming) {
                                    pageLayer.compositingStrategy = transitionLayerStrategy
                                    pageLayer.record(size = sizeInt) {
                                        this@drawWithContent.drawContent()
                                    }
                                    layerCache.hasRecorded = true
                                    layerCache.recordedSize = sizeInt
                                    layerCache.recordedEpoch = epoch
                                    layerCache.recordedRevision = layerCache.dirtyRevision
                                    onTabRecorded(tab)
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
                                        pageLayer.compositingStrategy = transitionLayerStrategy
                                        pageLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        layerCache.hasRecorded = true
                                        layerCache.recordedSize = sizeInt
                                        layerCache.recordedEpoch = epoch
                                        layerCache.recordedRevision = layerCache.dirtyRevision
                                        onTabRecorded(tab)
                                    }
                                    // TransitionOverlayBox draws the preparing frame cleanly on top.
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
                            1 -> Tab1ShelfHost(
                                snapshotState = tab1RenderState,
                                isActiveState = tab1IsActiveState,
                                accelerateSeriesCloseState = tab1AccelerateSeriesCloseState,
                                isReaderOverlayActiveState = tab1IsReaderOverlayActiveState,
                                isVisibleState = tab1IsVisibleState,
                                requireDockBackdropState = tab1RequireDockBackdropState,
                                suspendChromeBlurState = tab1SuspendChromeBlurState,
                                callbacks = shelfTabCallbacks,
                                sharedBackdrop = shelfTabBackdrop,
                            )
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
private fun TabTransitionOverlay(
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

    fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrozenTab(tab: Int) {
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
        if (tab in 1..3) {
            cachedTabFadeBrush[0]?.let { fadeBrush ->
                drawRect(brush = fadeBrush, size = Size(size.width, size.height * 0.56f))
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
            layer.compositingStrategy = if (tab == 0) {
                LayerCompositingStrategy.Offscreen
            } else {
                LayerCompositingStrategy.Auto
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
                        alpha = if (p < 0.999f) 1f else 0f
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
                    val p = activeTransitionProgressState.value.coerceIn(0f, 1f)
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
                        drawFrozenTab(toTab)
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
    callbacks: ShelfTabCallbacks,
    sharedBackdrop: GlassBackdrop,
) {
    val snapshot = snapshotState.value
    ShelfScreen(
        books = snapshot.books,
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
        onUpdateBookMeta = callbacks.onUpdateBookMeta,
        onAddShelf = callbacks.onAddShelf,
        onDeleteShelf = callbacks.onDeleteShelf,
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
        isBooksLoading = snapshot.isBooksLoading,
        onVisualStateChanged = callbacks.onVisualStateChanged,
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
        sharedBackdrop = sharedBackdrop,
        requireDockBackdrop = snapshot.requireDockBackdrop,
        isVisibleState = isVisibleState,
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
    val progress = Animatable(1f)
    val settledTabState = mutableIntStateOf(initialTab)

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
            dampingRatio = 0.94f,
            stiffness = 520f,
            visibilityThreshold = 0.005f,
        )
        suspend fun runSlideToCompletion(from: Int, to: Int) {
            var completed = false
            try {
                progress.animateTo(targetValue = 1f, animationSpec = slideSpring)
                completed = true
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                if (completed) {
                    Snapshot.withMutableSnapshot {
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
                    val reversedProgress = (1f - curProgress).coerceIn(0f, 1f)
                    Snapshot.withMutableSnapshot {
                        settledTabState.intValue = curTo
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
