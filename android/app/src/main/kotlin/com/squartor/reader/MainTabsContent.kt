package com.squartor.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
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
import com.squartor.reader.ui.state.BookImportArrival
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.MutableIntState
import androidx.compose.ui.graphics.layer.GraphicsLayer

@Composable
internal fun MainHomeShelfMorphArchSlot(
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
internal data class HomeTabSnapshot(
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
internal data class ShelfTabSnapshot(
    val books: List<BookEntry>,
    val recentImportArrival: BookImportArrival = BookImportArrival(),
    val isBooksLoading: Boolean,
    val shelves: List<String>,
    val palette: AppPalette,
    val externalEnterBatchToken: Int,
)

@Immutable
internal data class StatsTabSnapshot(
    val books: List<BookEntry>,
    val dailyTotals: Map<String, Int>,
    val bookStats: Map<String, Map<String, Int>>,
    val palette: AppPalette,
    val requireDockBackdrop: Boolean,
)

@Immutable
internal data class SettingsTabSnapshot(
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
internal class HomeTabCallbacks(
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
internal class StatsTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onOpenAnnotation: (BookEntry, Int, Int, Rect?) -> Unit,
    val onDeleteBookmark: (String, String) -> Unit,
    val onDeleteAnnotation: (String, String) -> Unit,
    val onRenameBookmark: (String, String, String?) -> Unit = { _, _, _ -> },
    val onUpdateAnnotation: (com.squartor.reader.model.ReaderAnnotation) -> Unit = {},
    val onOpenDetail: () -> Unit,
    val onSavePosterImage: (ByteArray, String) -> Unit,
    val onUpdateStatsGroupBySeries: (Boolean) -> Unit = {},
    val onTransitionRunningChanged: (Boolean) -> Unit = {},
)

@Stable
internal class SettingsTabCallbacks(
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
internal class ShelfTabCallbacks(
    val onOpenBook: (BookEntry) -> Unit,
    val onImportFilesClick: () -> Unit,
    val onImportFolderClick: () -> Unit,
    val onDeleteBooks: (Set<String>) -> Unit,
    val onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    val onMoveBooksToShelves: ((Set<String>, Set<String>) -> Unit)? = null,
    val onGroupSeries: (Set<String>, String) -> Unit,
    val onReorderSeriesBooks: (List<String>) -> Unit,
    val onRemoveFromSeries: (String) -> Unit,
    val onRestartReading: (String) -> Unit,
    val onRestartReadingBooks: (Set<String>) -> Unit = {},
    val onMarkBookFinished: (String) -> Unit,
    val onMarkBooksFinished: (Set<String>) -> Unit = {},
    val onSetBooksShelved: (Set<String>, Boolean) -> Unit = { _, _ -> },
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
    val onRegisterSlotRestingAlphaResolver: (((String) -> Float) -> Unit) = {},
    val onRegisterClipBoundsResolver: (((String) -> Rect?) -> Unit),
    val onRegisterSeriesLeadBookResolver: (((String) -> BookEntry?) -> Unit),
    val onVisualStateChanged: () -> Unit,
    val onGridModeChanged: (Boolean) -> Unit,
    val onUpdateShelfViewMode: (String) -> Unit,
    val onUpdateShelfBrowseMode: (String) -> Unit,
    val onUpdateShelfSort: (String, Boolean) -> Unit,
    val onUpdateShelfManualOrder: (String, List<String>) -> Unit,
    val onUpdateSeriesDrawerGridMode: (Boolean) -> Unit,
    val onTransitionRunningChanged: (Boolean) -> Unit,
)

internal class TabPageLayerCache {
    var hasRecorded: Boolean = false
    var recordedSize: IntSize = IntSize.Zero
    var recordedEpoch: Int = -1
    var recordedFlowSec: Float = Float.NaN
    var recordedWaterfallBakeVersion: Long = -1L
    var recordedComicFace: Boolean = false
    val recordedSignalState: MutableIntState = mutableIntStateOf(0)
    var bitmap: ImageBitmap? = null
    var bitmapSize: IntSize = IntSize.Zero
    var bitmapEpoch: Int = -1
    var bitmapFlowSec: Float = Float.NaN
    var bitmapWaterfallBakeVersion: Long = -1L
    var dirtyRevision: Int = 0
    var recordedRevision: Int = -1
    var bitmapRevision: Int = -1
}

@Composable
internal fun MainTabsPagerHost(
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
    overlayCoveringRootState: State<Boolean>,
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
    val hostHomeSearchFlipHost = com.squartor.reader.ui.screens.LocalHomeSearchFlipHost.current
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
    val preBlurredBackdrops = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
    val tab0WaterfallPreBlur = remember(preBlurredBackdrops, homeTabBackdrop) {
        preBlurredBackdrops.firstOrNull { it.backdrop === homeTabBackdrop }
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
                                    overlayCoveringRootState = overlayCoveringRootState,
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
                                        if (tab == 0) {
                                            layerCache.recordedWaterfallBakeVersion = tab0WaterfallPreBlur?.bakeVersion ?: -1L
                                        }
                                        onTabRecorded(tab)
                                        drawLayer(pageLayer)
                                    } else {
                                        // When `MainHeroUnifiedBlurFreezeContainer` captures Frame 0 into
                                        // `heroUnifiedSharpLayer`, blit Tab 0's already-promoted zero-RenderEffect
                                        // `HardwareBitmap` ONLY when NO Tab 0 cover slot needs to be hidden for
                                        // the active Detail/Reader Hero flight (blitting the idle Tab 0 bitmap
                                        // while a book is airborne bakes its static cover into the frozen backdrop,
                                        // causing a double-cover ghost during Close!) and when its frosted glass
                                        // matches the live `waterfallPreBlur.bakeVersion`.
                                        val isHeroFreezeCapture = hostHomeSearchFlipHost?.suppressRetiringHideDuringFreezeRef?.get(0) == true
                                        val hasHiddenHeroSlotOnTab0 = hostHomeSearchFlipHost != null && (
                                            hostHomeSearchFlipHost.detailHeroBookIdState.value != null ||
                                                hostHomeSearchFlipHost.heroAirborneOnlineComicKeyState.value != null ||
                                                hostHomeSearchFlipHost.isReaderOpenState.value
                                            )
                                        val isDynamicWaterfall =
                                            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                                                com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                                        val curTab0WaterfallBakeVer = tab0WaterfallPreBlur?.bakeVersion ?: -1L
                                        val warmTab0WaterfallMatches = !isDynamicWaterfall || (
                                            curTab0WaterfallBakeVer > 0L &&
                                                layerCache.bitmapWaterfallBakeVersion == curTab0WaterfallBakeVer
                                            )
                                        val warmTab0Bmp = if (
                                            isHeroFreezeCapture &&
                                            !hasHiddenHeroSlotOnTab0 &&
                                            tab == 0 &&
                                            !hostHomeSearchFlipHost.isSearchFaceState.value &&
                                            hostHomeSearchFlipHost.flipProgressState.floatValue < 0.01f &&
                                            !layerCache.recordedComicFace &&
                                            layerCache.bitmapSize == sizeInt &&
                                            layerCache.bitmapEpoch == epoch &&
                                            layerCache.bitmapRevision == layerCache.dirtyRevision &&
                                            warmTab0WaterfallMatches
                                        ) {
                                            layerCache.bitmap
                                        } else {
                                            null
                                        }
                                        if (warmTab0Bmp != null) {
                                            drawImage(
                                                image = warmTab0Bmp,
                                                dstSize = sizeInt,
                                                filterQuality = FilterQuality.Low,
                                            )
                                        } else {
                                            // 落位帧不立即把 pageLayer 切回 Auto 销毁 FBO（由 MainTabLayerPrewarmEffects 进阅读器 2s 后统一释放），
                                            // 杜绝 180ms 高频连续切页反复销毁/重栅格化全屏 GPU FBO 纹理。
                                            this@drawWithContent.drawContent()
                                        }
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
                                    if (tab == 0) {
                                        layerCache.recordedWaterfallBakeVersion = tab0WaterfallPreBlur?.bakeVersion ?: -1L
                                    }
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
                                        if (tab == 0) {
                                            layerCache.recordedWaterfallBakeVersion = tab0WaterfallPreBlur?.bakeVersion ?: -1L
                                        }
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
                                val tab1SettledForReorderState = remember(
                                    settledDisplayTabState,
                                    isTabPagerTransitioningState,
                                ) {
                                    derivedStateOf {
                                        settledDisplayTabState.value == 1 && !isTabPagerTransitioningState.value
                                    }
                                }
                                Tab1ShelfHost(
                                    snapshotState = tab1RenderState,
                                    isActiveState = tab1IsActiveState,
                                    isSettledActiveTabState = tab1SettledForReorderState,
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
    isSettledActiveTabState: State<Boolean>,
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
        onMoveBooksToShelves = callbacks.onMoveBooksToShelves,
        onGroupSeries = callbacks.onGroupSeries,
        onReorderSeriesBooks = callbacks.onReorderSeriesBooks,
        onRemoveFromSeries = callbacks.onRemoveFromSeries,
        onRestartReading = callbacks.onRestartReading,
        onRestartReadingBooks = callbacks.onRestartReadingBooks,
        onMarkBookFinished = callbacks.onMarkBookFinished,
        onMarkBooksFinished = callbacks.onMarkBooksFinished,
        onSetBooksShelved = callbacks.onSetBooksShelved,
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
        isSettledActiveTabState = isSettledActiveTabState,
        isVisibleState = isVisibleState,
        sharedBackdrop = sharedBackdrop,
        requireDockBackdropState = requireDockBackdropState,
        onRegisterBoundsResolver = callbacks.onRegisterBoundsResolver,
        onRegisterClosingAlphaResolver = callbacks.onRegisterClosingAlphaResolver,
        onRegisterSlotRestingAlphaResolver = callbacks.onRegisterSlotRestingAlphaResolver,
        onRegisterClipBoundsResolver = callbacks.onRegisterClipBoundsResolver,
        onRegisterSeriesLeadBookResolver = callbacks.onRegisterSeriesLeadBookResolver,
        isBooksLoading = snapshot.isBooksLoading,
        onVisualStateChanged = callbacks.onVisualStateChanged,
        onGridModeChanged = callbacks.onGridModeChanged,
        onPersistViewMode = callbacks.onUpdateShelfViewMode,
        onPersistBrowseMode = callbacks.onUpdateShelfBrowseMode,
        onPersistSort = callbacks.onUpdateShelfSort,
        onPersistManualOrder = callbacks.onUpdateShelfManualOrder,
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
        onRenameBookmark = callbacks.onRenameBookmark,
        onUpdateAnnotation = callbacks.onUpdateAnnotation,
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
    private val snapSettleTokenState = mutableIntStateOf(0)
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

    /**
     * Immediately settles a lingering horizontal slide tail when the user initiates an in-tab
     * dual-face transition (e.g. Tab 2 PosterWall -> AnnotationsWall or Tab 0 Home -> Discover)
     * on the destination tab, so `TabTransitionOverlay` unmounts on Frame 0 instead of occluding
     * the incoming back sheet during the final sub-pixel spring tail.
     */
    fun snapSettleIfLandingInto(targetTab: Int): Boolean {
        if (targetTab !in 0..3) return false
        if (preparingState.value || toTabState.intValue != targetTab || fromTabState.intValue !in 0..3) {
            return false
        }
        Snapshot.withMutableSnapshot {
            clearFrozenEpochs()
            settledTabState.intValue = targetTab
            preparingState.value = false
            fromTabState.intValue = -1
            toTabState.intValue = -1
            snapSettleTokenState.intValue += 1
        }
        return true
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
            visibilityThreshold = 0.0025f,
        )
        suspend fun runSlideToCompletion(from: Int, to: Int) {
            var completed = false
            val startSnapToken = snapSettleTokenState.intValue
            try {
                coroutineScope {
                    val animJob = launch {
                        progress.animateTo(
                            targetValue = 1f,
                            animationSpec = slideSpring,
                        )
                    }
                    val snapWatcher = launch {
                        snapshotFlow { snapSettleTokenState.intValue }
                            .first { token -> token != startSnapToken }
                        animJob.cancel()
                    }
                    animJob.join()
                    snapWatcher.cancel()
                }
                if (progress.value < 1f) {
                    progress.snapTo(1f)
                }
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
    val overlayCoveringRootState: State<Boolean>,
) : ModifierNodeElement<ClearHiddenTabSemanticsNode>() {
    override fun create() = ClearHiddenTabSemanticsNode(tab, settledTabState, transitioningState, overlayCoveringRootState)
    override fun update(node: ClearHiddenTabSemanticsNode) {
        val changed = node.tab != tab ||
            node.settledTabState !== settledTabState ||
            node.transitioningState !== transitioningState ||
            node.overlayCoveringRootState !== overlayCoveringRootState
        node.tab = tab
        node.settledTabState = settledTabState
        node.transitioningState = transitioningState
        node.overlayCoveringRootState = overlayCoveringRootState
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
    var overlayCoveringRootState: State<Boolean>,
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
            nextCleared = transitioningState.value ||
                overlayCoveringRootState.value ||
                settledTabState.value != tab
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
