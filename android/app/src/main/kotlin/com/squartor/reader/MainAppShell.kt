package com.squartor.reader

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalAmbientFlowSeconds
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalDirectBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalDockOffscreenHiddenState
import com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalRootHandlesStatusBarScrim
import com.squartor.reader.ui.glass.LocalRootHandlesTopWaterfall
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalSharedWaterfallVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.RootModalOverlayHost
import com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp
import com.squartor.reader.ui.glass.drawHeroBackdropCoverPatches
import com.squartor.reader.ui.glass.rememberRootModalHostState
import com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop
import com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale
import com.squartor.reader.ui.reader.LocalAudiobookDockCompactState
import com.squartor.reader.ui.reader.LocalAudiobookHost
import com.squartor.reader.ui.screens.LocalScreenPointerGazeState
import com.squartor.reader.ui.screens.LocalSettingsHostBridge
import com.squartor.reader.ui.screens.LocalSharedPagerChevronHost
import com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.ScreenPointerGazeState
import com.squartor.reader.ui.screens.observeScreenPointerGaze
import com.squartor.reader.ui.screens.toOnlineComicSummary
import com.squartor.reader.ui.screens.toOnlineNovelSummary
import com.squartor.reader.ui.screens.toUnifiedFeedSummary
import com.squartor.reader.ui.state.AppViewModel
import com.squartor.reader.ui.state.FolderScanCandidate
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Top-level Squartor root shell orchestrator:
 * - Coordinates `SharedPreBlurredVitroBackdrop` (68% top waterfall crop, Tab 0 idle zero-rerecord
 *   composite, `1/6`-res tab slide downsample, and `172dp` bottom band when audiobook mini-bar is active).
 * - Mounts the 4-Tab stage (`MainTabsStageContent` + `TabTransitionOverlay`) and delegates isolated
 *   domains to `MainThemeAndAppearanceHost`, `MainChromeAndDockHost`, and `MainReaderHeroCoordinator`.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun SQuartorRootApp(
    viewModel: AppViewModel,
    onPickBookFiles: () -> Unit,
    onPickBookFolder: () -> Unit,
    onConfirmFolderImport: (List<FolderScanCandidate>) -> Unit = {},
    onPickFontFile: () -> Unit,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
    onStartupFirstFrameReady: () -> Unit = {},
) {
    val books by viewModel.books.collectAsState()
    val pendingChapterIndexByBookId by viewModel.pendingChapterIndexByBookId.collectAsState()
    val transientOnlineBook by viewModel.transientOnlineBook.collectAsState()
    val recentTransientBooks by viewModel.recentTransientBooks.collectAsState()
    val recentHiddenBookIds by viewModel.recentHiddenBookIds.collectAsState()
    val recentHiddenBeforeMillis by viewModel.recentHiddenBeforeMillis.collectAsState()
    val shelves by viewModel.shelves.collectAsState()
    val style by viewModel.style.collectAsState()
    val fonts by viewModel.fonts.collectAsState()
    val ttsSettings by viewModel.ttsSettings.collectAsState()
    val readingStats by viewModel.readingStats.collectAsState()
    val dailyTotals by viewModel.dailyReadingTotals.collectAsState()
    val cloudSync by viewModel.cloudSyncSettings.collectAsState()
    val storageStats by viewModel.storageStats.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val importActivity by viewModel.importActivity.collectAsState()
    val importInProgress by viewModel.importInProgress.collectAsState()
    val importProgress by viewModel.importProgress.collectAsState()
    val importJustCompleted by viewModel.importJustCompleted.collectAsState()
    val folderScanPreview by viewModel.folderScanPreview.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncFeedbackMessage by viewModel.syncFeedbackMessage.collectAsState()
    val storageFeedbackMessage by viewModel.storageFeedbackMessage.collectAsState()
    val recentImportArrival by viewModel.recentImportArrival.collectAsState()
    val isBooksLoading by viewModel.loading.collectAsState()
    val isStartupPrewarmReady by viewModel.startupPrewarmReady.collectAsState()

    val context = LocalContext.current
    val view = LocalView.current
    val baseDensity = LocalDensity.current
    val isSystemDark = isSystemInDarkTheme()
    val isLight = style.isEffectiveLight(isSystemDark)
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }

    // 1. Chrome, Dock, Tab & Modal State Host
    val chromeState = rememberMainChromeAndDockState(
        initialStatsGroupBySeries = style.statsGroupBySeries,
    )
    LaunchedEffect(style.statsGroupBySeries, isLight) {
        if (chromeState.sharedTopChromeHost.tab2GroupBySeries != style.statsGroupBySeries) {
            chromeState.sharedTopChromeHost.tab2GroupBySeries = style.statsGroupBySeries
        }
        if (chromeState.sharedTopChromeHost.tab2TopIsLight != isLight) {
            chromeState.sharedTopChromeHost.tab2TopIsLight = isLight
        }
        if (chromeState.sharedTopChromeHost.tab2BotIsLight != isLight) {
            chromeState.sharedTopChromeHost.tab2BotIsLight = isLight
        }
    }
    val tabCoord = chromeState.tabTransitionCoordinator
    val selectedTabState = chromeState.selectedTabState
    val isTabPagerTransitioningState = tabCoord.isTransitioningState
    val settledDisplayTabState = tabCoord.settledTabState

    // 2. Reader, Hero Flight & Audiobook Bridge Coordinator
    val heroState = rememberMainReaderHeroCoordinator(
        viewModel = viewModel,
        view = view,
        books = books,
        style = style,
        isLight = isLight,
        chromeState = chromeState,
    )
    val activeBookState = remember(books, transientOnlineBook, recentTransientBooks) {
        derivedStateOf {
            heroState.activeReaderBookIdState.value?.let { id ->
                books.firstOrNull { it.id == id }
                    ?: transientOnlineBook?.takeIf { it.id == id }
                    ?: recentTransientBooks.firstOrNull { it.id == id }
            }
        }
    }

    // 3. Frozen Background-Tab Snapshot (prevents lastReadAtMillis re-sort jumps during Hero/Retiring/Series close flights;
    // when Series modal is settled open after Hero lands, allow live progress/read-status updates while ShelfScreen preserves outer block order)
    val isSeriesClosingFlightState = remember {
        derivedStateOf {
            chromeState.shelfSeriesSheetRenderedState.value && !chromeState.shelfSeriesSheetOpenState.value
        }
    }
    val hasOpenDetailOverlayState = remember(chromeState.homeSearchFlipHost) {
        derivedStateOf {
            chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null
        }
    }
    val deferDetailRemovalHoldState = remember { mutableStateOf(false) }
    LaunchedEffect(chromeState.homeSearchFlipHost) {
        snapshotFlow { hasOpenDetailOverlayState.value }
            .distinctUntilChanged()
            .collect { detailOpen ->
                if (detailOpen) {
                    deferDetailRemovalHoldState.value = true
                } else if (deferDetailRemovalHoldState.value) {
                    // Let MainHeroUnifiedBlurFreezeContainer unfreeze onto the live 1:1 matching
                    // Shelf for 2 VSyncs before committing a Detail-triggered book removal so
                    // LazyVerticalGrid.animateItem visibly fades out Slot 0 and glides neighbors left!
                    androidx.compose.runtime.withFrameNanos { }
                    androidx.compose.runtime.withFrameNanos { }
                    deferDetailRemovalHoldState.value = false
                }
            }
    }
    val deferDetailRemovalEffectiveState = remember(hasOpenDetailOverlayState, deferDetailRemovalHoldState) {
        derivedStateOf {
            hasOpenDetailOverlayState.value || deferDetailRemovalHoldState.value
        }
    }
    val shouldFreezeBackgroundTabsState = remember {
        derivedStateOf {
            // Keep background tabs & root snapshot frozen across ALL active Hero flights (including
            // returning into a Series Modal), Online Detail overlays/flights, Series collapse flights,
            // and Tab pager slides so exiting after reading NEVER triggers Frame-0 root/Shelf/Stats
            // recomposition or prematurely shifts Shelf cards before Detail Hero lands!
            heroState.retainedReaderBookIdState.value != null ||
                heroState.retiringHeroFlights.isNotEmpty() ||
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.retiringDetailFlights.isNotEmpty() ||
                deferDetailRemovalHoldState.value ||
                (selectedTabState.intValue == 1 && isSeriesClosingFlightState.value) ||
                isTabPagerTransitioningState.value
        }
    }
    val heroOrSeriesBusyState = remember {
        derivedStateOf {
            heroState.readerActiveState.value ||
                heroState.retiringHeroFlights.isNotEmpty() ||
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.retiringDetailFlights.isNotEmpty() ||
                isSeriesClosingFlightState.value ||
                isTabPagerTransitioningState.value
        }
    }
    LaunchedEffect(heroOrSeriesBusyState, viewModel) {
        snapshotFlow { heroOrSeriesBusyState.value }
            .distinctUntilChanged()
            .collect { busy -> viewModel.setHeroOrSeriesTransitionBusy(busy) }
    }
    // Returning from Reader back into a settled-open Series Modal: flush pending progress right AFTER
    // Hero finishes landing (`retainedReaderBookId == null`) and only if the user is not already rapidly
    // closing the Series Modal or sliding tabs — zero Frame-0 close stutter while still updating badges promptly!
    LaunchedEffect(viewModel) {
        var wasReaderOpenInSeries = false
        snapshotFlow {
            val readerRetained = heroState.retainedReaderBookIdState.value != null
            val readerOpen = heroState.activeReaderBookIdState.value != null
            val seriesOpen = selectedTabState.intValue == 1 &&
                chromeState.shelfSeriesSheetOpenState.value
            val busy = isSeriesClosingFlightState.value || isTabPagerTransitioningState.value
            Triple(readerOpen, readerRetained, seriesOpen && !busy)
        }
            .distinctUntilChanged()
            .collect { (readerOpen, readerRetained, seriesSettledOpen) ->
                if (readerOpen && seriesSettledOpen) {
                    wasReaderOpenInSeries = true
                } else if (!readerRetained && seriesSettledOpen && wasReaderOpenInSeries) {
                    wasReaderOpenInSeries = false
                    viewModel.flushPendingBookProgress(bookId = null)
                } else if (!seriesSettledOpen && !readerRetained) {
                    wasReaderOpenInSeries = false
                }
            }
    }
    // Returning from Reader back into Recent Reading full-screen page: reorder flush is now
    // driven deterministically by RecentReadingFullScreenPage after its landing / in-place
    // dissolve beat so scrolled-down books dissolve smoothly before neighbors glide up!
    LaunchedEffect(selectedTabState, viewModel) {
        snapshotFlow {
            Triple(
                selectedTabState.intValue,
                isTabPagerTransitioningState.value,
                heroOrSeriesBusyState.value to chromeState.homeSearchFlipHost.showRecentReadingPageState.value,
            )
        }
            .distinctUntilChanged()
            .collect { (tab, tabSliding, busyAndRecent) ->
                val (busy, recentPageOpen) = busyAndRecent
                if (tabSliding || busy) {
                    viewModel.notifyUserInteractionForDeferredReorder()
                } else if (tab == 0 && !recentPageOpen) {
                    // Commit pending post-reading progress once settled on Home (`在读`) rather than on
                    // Frame 0 of the tab slide animation so switching tabs right after reading stays locked 144fps.
                    // When Recent Reading full-screen page is open, keep the 400ms deferred reorder settle
                    // beat (1:1 with Shelf) so the just-read book visibly glides to the top after Hero lands!
                    viewModel.flushPendingBookProgress(bookId = null)
                } else {
                    viewModel.notifyUserInteractionForDeferredReorder()
                }
            }
    }
    val frozenSnapshot = rememberMainFrozenTabSnapshot(
        books = books,
        readingStats = readingStats,
        dailyTotals = dailyTotals,
        shouldFreezeBackgroundTabs = false,
        shouldFreezeBackgroundTabsState = shouldFreezeBackgroundTabsState,
        deferRemovalWhileFrozenState = deferDetailRemovalEffectiveState,
    )
    val displayTabBooks = frozenSnapshot.displayTabBooks
    val displayTabStats = frozenSnapshot.displayTabStats
    val displayTabDailyTotals = frozenSnapshot.displayTabDailyTotals
    // Freeze ReadingStyle passed to hidden background tabs, TopChrome, BottomDock, and Waterfall
    // while Reader completely covers the screen, so toggling Reader Aa settings (e.g. ArtCNN SR
    // preset, font size, reading flow) causes 0 recompositions in background tabs!
    val frozenBackgroundStyleState = remember { mutableStateOf(style) }
    val localGlassReadingStyle = remember(style) { style.toChromeGlassStyle() }

    val overlayCoveringRootState = remember {
        derivedStateOf {
            heroState.readerActiveState.value ||
                heroState.retiringHeroFlights.isNotEmpty() ||
                chromeState.showStatsDetailState.value ||
                chromeState.showImportPageState.value ||
                chromeState.homeSearchFlipHost.showRecentReadingPageState.value ||
                chromeState.homeSearchFlipHost.showComicUpdatesPageState.value ||
                chromeState.homeSearchFlipHost.detailPageOverlayContentState.value != null ||
                chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value != null ||
                chromeState.homeSearchFlipHost.pendingOpenDetailSummaryState.value != null ||
                chromeState.homeSearchFlipHost.retiringDetailFlights.isNotEmpty() ||
                chromeState.homeSearchFlipHost.flipProgressState.floatValue >
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW ||
                (selectedTabState.intValue == 1 &&
                    (chromeState.shelfSeriesSheetOpenState.value || chromeState.shelfSeriesSheetRenderedState.value))
        }
    }
    val hideAmbientColorTransitionState = remember {
        derivedStateOf {
            overlayCoveringRootState.value ||
                (selectedTabState.intValue == 3 && chromeState.settingsSubPageOpenState.value)
        }
    }

    // Include recent transient online comics alongside non-hidden shelf books so ThemeColorSource.bookCover
    // ALWAYS extracts its global theme seed & ambient glow from the exact same book displayed in ReadingNow's center Hero Card!
    val themeSeedCandidateBooks = remember(
        displayTabBooks,
        recentTransientBooks,
        recentHiddenBookIds,
        recentHiddenBeforeMillis,
    ) {
        val visibleShelfRecent = AppViewModel.filterVisibleRecentBooks(
            books = displayTabBooks,
            hiddenBookIds = recentHiddenBookIds,
            hiddenBeforeMillis = recentHiddenBeforeMillis,
        )
        if (recentTransientBooks.isEmpty()) {
            visibleShelfRecent
        } else {
            val shelfIds = displayTabBooks.mapTo(HashSet()) { it.id }
            val extra = recentTransientBooks.filter { it.id !in shelfIds }
            if (extra.isEmpty()) visibleShelfRecent else visibleShelfRecent + extra
        }
    }
    val allBooksForCoverExtract = remember(books, recentTransientBooks) {
        if (recentTransientBooks.isEmpty()) {
            books
        } else {
            val shelfIds = books.mapTo(HashSet()) { it.id }
            val extra = recentTransientBooks.filter { it.id !in shelfIds }
            if (extra.isEmpty()) books else books + extra
        }
    }

    // 4. Theme, 400ms Book-Cover Transition, Ambient Glow, Circular Reveal & SettingsHostBridge
    val themeBundle = rememberMainThemeAndAppearance(
        viewModel = viewModel,
        view = view,
        books = allBooksForCoverExtract,
        displayTabBooks = themeSeedCandidateBooks,
        style = style,
        ttsSettings = ttsSettings,
        storageFeedbackMessage = storageFeedbackMessage,
        isRobolectric = isRobolectric,
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        selectedTabState = selectedTabState,
        shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
        shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
        overlayCoveringRootState = overlayCoveringRootState,
        hideAmbientColorTransitionState = hideAmbientColorTransitionState,
        onPickBookFiles = onPickBookFiles,
        onPickBookFolder = onPickBookFolder,
    )
    val palette = themeBundle.palette
    val glassReadingStyle = themeBundle.glassReadingStyle
    val revealState = themeBundle.revealState
    val isThemeRevealingState = themeBundle.isThemeRevealingState
    val isThemeRevealing by isThemeRevealingState

    // 5. Cold-Start Font/Cover Preload & Native Splash Release
    val startupPreload = rememberMainStartupPreload(
        style = style,
        displayTabBooks = displayTabBooks,
        isBooksLoading = isBooksLoading,
        isStartupPrewarmReady = isStartupPrewarmReady,
        isRobolectric = isRobolectric,
        onStartupFirstFrameReady = onStartupFirstFrameReady,
        isTabPagerTransitioningState = isTabPagerTransitioningState,
        isAnyInteractionBusyState = overlayCoveringRootState,
    )

    // 6. Unified Root & Waterfall Backdrops + SharedPreBlurredVitroBackdrop Pipeline
    // 统一单层共享 GraphicsLayer：rootBackdrop (Vitro) 与 rootKyantBackdrop (Kyant0) 共用同一张
    // 1080×2400 离屏层，彻底消除每帧重复录制两张全屏 FBO（sharedWaterfall 同理），显著降低 CPU Record & RenderThread 负载。
    val rootBackdrop = rememberGlassBackdrop()
    val rootBackdropCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val sharedRootLayer = remember(rootBackdrop) { extractVitroBackdropLayer(rootBackdrop) }
    val rootKyantBackdrop = remember(sharedRootLayer, rootBackdropCoordsState) {
        if (sharedRootLayer != null) {
            SharedLayerKyantBackdrop(sharedRootLayer, rootBackdropCoordsState)
        } else {
            com.kyant.backdrop.backdrops.emptyBackdrop()
        }
    }
    val sharedWaterfallVitroBackdrop = rememberGlassBackdrop()
    val sharedWaterfallCoordsState = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val sharedWaterfallLayer = remember(sharedWaterfallVitroBackdrop) {
        extractVitroBackdropLayer(sharedWaterfallVitroBackdrop)
    }
    val homeTabBackdrop = rememberGlassBackdrop()
    val shelfTabBackdrop = rememberGlassBackdrop()
    val statsTabBackdrop = rememberGlassBackdrop()
    val settingsTabBackdrop = rememberGlassBackdrop()

    LaunchedEffect(context) {
        com.squartor.reader.ui.glass.RenderPerfLabState.initOffMainThread(context)
    }
    val labPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale
    val labWaterfallEnabled = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
        com.squartor.reader.ui.glass.LabWaterfallMode.Off
    val sharedPreBlurDownsampleScale = resolvePreBlurDownsampleScale(
        blurLevel = glassReadingStyle.glassBlurLevel,
        liquidPreBlurScale = labPreBlurScale,
    )
    val sharedPreBlurFullResDp = computeSharedPreBlurFullResDp(
        blurLevel = glassReadingStyle.glassBlurLevel,
    )
    val useSharedPreBlur = !isRobolectric &&
        sharedPreBlurDownsampleScale > 0f &&
        sharedPreBlurFullResDp > 0.01f
    val rootPreBlur = rememberSharedPreBlurredVitroBackdrop(enabled = useSharedPreBlur)
    val waterfallPreBlur = rememberSharedPreBlurredVitroBackdrop(enabled = useSharedPreBlur)
    val activeRootGlassBackdrop = if (useSharedPreBlur && rootPreBlur.backdrop != null) {
        rootPreBlur.backdrop
    } else {
        rootBackdrop
    }
    val activeWaterfallGlassBackdrop = when {
        !labWaterfallEnabled -> null
        useSharedPreBlur && waterfallPreBlur.backdrop != null -> waterfallPreBlur.backdrop
        else -> sharedWaterfallVitroBackdrop
    }
    val preBlurredVitroLayers = remember(useSharedPreBlur, rootPreBlur, waterfallPreBlur) {
        if (useSharedPreBlur) {
            listOfNotNull(
                rootPreBlur.backdrop?.let { rootPreBlur.outputLayer },
                waterfallPreBlur.backdrop?.let { waterfallPreBlur.outputLayer },
            )
        } else {
            emptyList()
        }
    }
    val preBlurredVitroHolders = remember(useSharedPreBlur, rootPreBlur, waterfallPreBlur) {
        if (useSharedPreBlur) {
            listOfNotNull(
                rootPreBlur.takeIf { it.backdrop != null },
                waterfallPreBlur.takeIf { it.backdrop != null },
            )
        } else {
            emptyList()
        }
    }

    // 7. Tab Transition Layers, Waterfall Warm-Cache & Derived Shell States
    val pageLayer0 = rememberGraphicsLayer()
    val pageLayer1 = rememberGraphicsLayer()
    val pageLayer2 = rememberGraphicsLayer()
    val pageLayer3 = rememberGraphicsLayer()
    val pageLayers = remember(pageLayer0, pageLayer1, pageLayer2, pageLayer3) {
        listOf(pageLayer0, pageLayer1, pageLayer2, pageLayer3)
    }
    val tabLayerCaches = remember { Array(4) { TabPageLayerCache() } }
    val prewarmTabTargetState = remember { mutableIntStateOf(-1) }
    val prewarmPassState = remember { mutableIntStateOf(0) }
    val coldSplashPrebakeDoneState = remember { mutableStateOf(isRobolectric) }
    val captureSnapshotTabTargetState = remember { mutableIntStateOf(-1) }
    val stageVisualInteractionTickState = remember { mutableIntStateOf(0) }
    val lastBakedStageRefreshTickRef = remember { intArrayOf(-1) }
    val shelfVisualVersionState = remember { mutableIntStateOf(0) }
    val settingsVisualVersionState = remember { mutableIntStateOf(0) }
    val shelfTransitionRunningState = remember { mutableStateOf(false) }
    val statsTransitionRunningState = remember { mutableStateOf(false) }
    val settingsTransitionRunningState = remember { mutableStateOf(false) }
    val tabEpochProviderRef = remember { arrayOf<(Int) -> Int>({ 0 }) }
    val liveTabEpochProviderRef = remember { arrayOf<(Int) -> Int>({ 0 }) }
    val waterfallSlideLayer = rememberGraphicsLayer()
    val waterfallSlideCache = remember { MainWaterfallSlideCache() }

    val readerFullyOpaqueState = remember {
        derivedStateOf {
            val hasActiveHeroCover = heroState.launchSourceRectState.value?.let { it.width >= 8f && it.height >= 8f } == true &&
                heroState.retainedReaderBookIdState.value != null
            val expandedAllAxes = heroState.heroExpandX.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                heroState.heroExpandY.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
            val coverOpaque = if (hasActiveHeroCover) {
                heroState.readerExpandSettledState.value && expandedAllAxes
            } else {
                expandedAllAxes && heroState.readerContentReveal.value >= 0.995f
            }
            heroState.activeReaderBookIdState.value != null &&
                heroState.retainedReaderBookIdState.value != null &&
                coverOpaque &&
                !isThemeRevealingState.value
        }
    }
    if (!readerFullyOpaqueState.value || style.brightnessMode != frozenBackgroundStyleState.value.brightnessMode) {
        frozenBackgroundStyleState.value = style
    }
    val displayTabStyle = if (readerFullyOpaqueState.value) frozenBackgroundStyleState.value else style

    val hideDockState = remember {
        derivedStateOf {
            chromeState.showStatsDetailState.value ||
                chromeState.showImportPageState.value ||
                chromeState.homeSearchFlipHost.showRecentReadingPageState.value ||
                chromeState.homeSearchFlipHost.showComicUpdatesPageState.value ||
                (selectedTabState.intValue == 0 &&
                    chromeState.homeSearchFlipHost.isSearchFaceState.value &&
                    chromeState.homeSearchFlipHost.searchExpandedState.value) ||
                (selectedTabState.intValue == 3 && chromeState.settingsSubPageOpenState.value)
        }
    }
    val dockOffscreenSettledState = remember { mutableStateOf(hideDockState.value) }

    val sharedFlowSecondsState = rememberMainWaterfallFlowAndTabTransitionDriver(
        chromeState = chromeState,
        palette = palette,
        style = style,
        isLight = isLight,
        overlayCoveringRootState = overlayCoveringRootState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        readerFullyOpaqueState = readerFullyOpaqueState,
        isThemeRevealingState = isThemeRevealingState,
        tabLayerCaches = tabLayerCaches,
        tabEpochProviderRef = tabEpochProviderRef,
        liveTabEpochProviderRef = liveTabEpochProviderRef,
        isTabInternalTransitionRunning = { tab ->
            when (tab) {
                0 -> chromeState.homeSearchFlipHost.flipProgressState.floatValue in
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                1 -> shelfTransitionRunningState.value
                2 -> statsTransitionRunningState.value
                3 -> settingsTransitionRunningState.value
                else -> false
            }
        },
        sharedWaterfallLayer = sharedWaterfallLayer,
        waterfallSlideLayer = waterfallSlideLayer,
        waterfallSlideCache = waterfallSlideCache,
    )

    MainSystemBarsSyncEffects(
        view = view,
        isLight = isLight,
        statsAdaptiveChromeHost = chromeState.statsAdaptiveChromeHost,
        homeSearchFlipHost = chromeState.homeSearchFlipHost,
        sharedTopChromeHost = chromeState.sharedTopChromeHost,
        tabTransitionCoordinator = tabCoord,
        selectedTabState = selectedTabState,
        activeReaderBookIdState = heroState.activeReaderBookIdState,
        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
        showStatsDetailState = chromeState.showStatsDetailState,
        showImportPageState = chromeState.showImportPageState,
        settingsSubPageOpenState = chromeState.settingsSubPageOpenState,
        shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
        shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
        hideDockState = hideDockState,
        readerExpandSettledState = heroState.readerExpandSettledState,
        readerContentReveal = heroState.readerContentReveal,
        lightWaterfallUsesColorWash = style.activeWaterfallFilter(true).usesLightColorWashStage,
    )
    val rootModalHostState = rememberRootModalHostState()
    val latestOnlineComicEnabledState = androidx.compose.runtime.rememberUpdatedState(style.onlineComicExtensionEnabled)
    val latestOnlineNovelEnabledState = androidx.compose.runtime.rememberUpdatedState(style.onlineNovelExtensionEnabled)
    val latestPaletteForPrewarmState = androidx.compose.runtime.rememberUpdatedState(palette)
    val latestStyleForPrewarmState = androidx.compose.runtime.rememberUpdatedState(glassReadingStyle)
    val latestWindowSizeForPrewarmState = androidx.compose.runtime.rememberUpdatedState(
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize,
    )
    val prewarmTopInset = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
    )
    val latestTopInsetForPrewarmState = androidx.compose.runtime.rememberUpdatedState(prewarmTopInset)
    val prewarmDetailBackdropOnTap: (String, com.squartor.reader.model.BookEntry, android.graphics.Bitmap?) -> Unit =
        remember(baseDensity) {
            { summaryKey, book, initialBmp ->
                if (initialBmp != null && !initialBmp.isRecycled) {
                    val winSz = latestWindowSizeForPrewarmState.value
                    if (winSz.width > 0 && winSz.height > 0) {
                        val pal = latestPaletteForPrewarmState.value
                        val st = latestStyleForPrewarmState.value
                        val topIn = latestTopInsetForPrewarmState.value
                        val winWDp = with(baseDensity) { winSz.width.toDp() }
                        val winHDp = with(baseDensity) { winSz.height.toDp() }
                        val coverWDp = (winWDp * 0.347f).coerceIn(126.dp, 144.dp)
                        val metrics = com.squartor.reader.ui.screens.computeDetailLayout1HeaderMetrics(
                            windowHeightDp = winHDp,
                            topInset = topIn,
                            heroCoverWidthDp = coverWDp,
                        )
                        val backdropMetrics = com.squartor.reader.ui.screens.computeDetailBackdropAndWaveMetrics(
                            windowHeightDp = winHDp,
                            headerMetrics = metrics,
                            heroCoverWidthDp = coverWDp,
                        )
                        val fixedH = backdropMetrics.fixedBackdropHeightDp
                        val meltStartYDp = backdropMetrics.meltStartYDp
                        val floorEndYDp = backdropMetrics.floorEndYDp
                        val waveLayerHDp = backdropMetrics.waveCurtainHeightDp
                        val rawColor = com.squartor.reader.ui.screens.OnlineComicCoverAccentCache.peekOrSeed(
                            key = summaryKey,
                            seedColor = CoverAssetCache.getExtractedCoverColor(book),
                            bitmap = initialBmp,
                        )
                        val seedColor = com.squartor.reader.ui.screens.resolveOnlineComicAccentTokens(
                            rawCoverColor = rawColor,
                            palette = pal,
                        ).primarySolidBg
                        com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(
                            coverBitmap = initialBmp,
                            widthPx = winSz.width,
                            heightPx = with(baseDensity) { fixedH.roundToPx() },
                            waveAnchorPx = with(baseDensity) { metrics.waterfallBackdropHeightDp.toPx() },
                            density = baseDensity.density,
                            seedColor = seedColor,
                            canvasBg = pal.unifiedCanvasBackground,
                            isLight = pal.isLight,
                            filterMode = st.activeWaterfallFilter(pal.isLight),
                            glassBlurLevel = st.glassBlurLevel,
                            waveLayerHeightPx = with(baseDensity) { waveLayerHDp.roundToPx() },
                            meltStartYPx = with(baseDensity) { meltStartYDp.toPx() },
                            floorEndYPx = with(baseDensity) { floorEndYDp.toPx() },
                            glassDistortionLevel = st.glassDistortionLevel,
                            transitionStyle = st.activeWaterfallTransitionStyle(pal.isLight),
                        )
                    }
                }
            }
        }
    val rootDetailLaunchScope = androidx.compose.runtime.rememberCoroutineScope()
    val onlineComicDetailFirstLaunchTracker: (com.squartor.reader.model.BookEntry, androidx.compose.ui.geometry.Rect?, com.squartor.reader.ui.glass.HeroLandingSlotKind) -> Unit =
        remember(heroState, chromeState, context, prewarmDetailBackdropOnTap, rootDetailLaunchScope) {
        { book, sourceRect, slotKind ->
            if (book.remoteNovelMeta != null) {
                val novelSummary = book.toOnlineNovelSummary()
                if (novelSummary == null) {
                    heroState.stableOpenBookFromTracker(book, sourceRect, slotKind)
                } else if (!latestOnlineNovelEnabledState.value) {
                    android.widget.Toast.makeText(
                        context,
                        "已关闭在线轻小说扩展，请在「设置 → 扩展与书源」中开启",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    val host = chromeState.homeSearchFlipHost
                    val fromShelfTab = selectedTabState.intValue == 1 && !chromeState.shelfSeriesSheetOpenState.value
                    val fromRecentReading = slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingGrid ||
                        slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingList
                    val restingAlpha = if (fromShelfTab &&
                        (slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfGrid3 ||
                            slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfList)
                    ) {
                        (heroState.shelfSlotRestingAlphaResolverState.value?.invoke(book.id) ?: 1f).coerceIn(0.4f, 1f)
                    } else {
                        1f
                    }
                    val unifiedSummary = novelSummary.toUnifiedFeedSummary()
                    val initialBmp = CoverAssetCache.getThumb(book.id)?.asAndroidBitmap()
                        ?: book.coverPath?.takeIf { it.isNotBlank() }?.let {
                            com.squartor.reader.ui.screens.CoverBitmapCache.get(it)?.asAndroidBitmap()
                        }
                        ?: CoverAssetCache.getRawCoverBitmap(book.id)
                        ?: if (!book.coverPath.isNullOrBlank()) {
                            com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
                                .getCachedCoverBitmap(novelSummary.sourceUrl, novelSummary.coverUrl)
                        } else {
                            null
                        }
                    if (initialBmp != null && !initialBmp.isRecycled) {
                        val prewarmKey = "${unifiedSummary.sourceKey}::${unifiedSummary.id}"
                        prewarmDetailBackdropOnTap(prewarmKey, book, initialBmp)
                    }
                    val statsChromeSnap = if (slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.StatsPosterTile) {
                        host.pendingOpenDetailStatsChromeSnapshotState.value
                    } else {
                        null
                    }
                    host.pendingOpenDetailStatsChromeSnapshotState.value = null
                    val landingBottomFade = fromShelfTab || fromRecentReading
                    host.launchRootOnlineDetail(
                        rawLaunch = com.squartor.reader.ui.screens.ActiveOnlineComicLaunch(
                            summary = unifiedSummary,
                            originRect = sourceRect ?: androidx.compose.ui.geometry.Rect.Zero,
                            initialCoverBitmap = initialBmp,
                            skipOpenHeroAnimation = false,
                            sourceBookId = book.id,
                            sourceSlotKind = slotKind,
                            novelSummary = novelSummary,
                            landingBottomFadeActive = landingBottomFade,
                            landingBottomFadeUseShelfSpec = landingBottomFade,
                            landingBottomFadeMiniDockOnly = fromRecentReading,
                            landingMainDockVisible = landingBottomFade && !fromRecentReading,
                            restingSlotAlpha = restingAlpha,
                            statsChromeSnapshot = statsChromeSnap,
                        ),
                        scope = rootDetailLaunchScope,
                        density = baseDensity,
                    )
                }
            } else {
                val onlineSummary = book
                    .takeIf { it.remoteComicMeta != null }
                    ?.toOnlineComicSummary()
                if (onlineSummary == null) {
                    heroState.stableOpenBookFromTracker(book, sourceRect, slotKind)
                } else if (!latestOnlineComicEnabledState.value) {
                    android.widget.Toast.makeText(
                        context,
                        "已关闭在线漫画扩展，请在「设置 → 扩展与书源」中开启",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    val host = chromeState.homeSearchFlipHost
                    val fromShelfTab = selectedTabState.intValue == 1 && !chromeState.shelfSeriesSheetOpenState.value
                    val fromRecentReading = slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingGrid ||
                        slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.RecentReadingList
                    val restingAlpha = if (fromShelfTab &&
                        (slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfGrid3 ||
                            slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfList)
                    ) {
                        (heroState.shelfSlotRestingAlphaResolverState.value?.invoke(book.id) ?: 1f).coerceIn(0.4f, 1f)
                    } else {
                        1f
                    }
                    // Let OnlineComicDetailFullScreenContent arm detailHeroBookIdState once its
                    // Hero flight layer actually mounts at p=0f, avoiding a 1-2 frame blank cover flash on tap.
                    val initialBmp = CoverAssetCache.getThumb(book.id)?.asAndroidBitmap()
                        ?: book.coverPath?.takeIf { it.isNotBlank() }?.let {
                            com.squartor.reader.ui.screens.CoverBitmapCache.get(it)?.asAndroidBitmap()
                        }
                        ?: CoverAssetCache.getRawCoverBitmap(book.id)
                    if (initialBmp != null && !initialBmp.isRecycled) {
                        val prewarmKey = "${onlineSummary.sourceKey}::${onlineSummary.id}"
                        prewarmDetailBackdropOnTap(prewarmKey, book, initialBmp)
                    }
                    val statsChromeSnap = if (slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.StatsPosterTile) {
                        host.pendingOpenDetailStatsChromeSnapshotState.value
                    } else {
                        null
                    }
                    host.pendingOpenDetailStatsChromeSnapshotState.value = null
                    val landingBottomFade = fromShelfTab || fromRecentReading
                    host.launchRootOnlineDetail(
                        rawLaunch = com.squartor.reader.ui.screens.ActiveOnlineComicLaunch(
                            summary = onlineSummary,
                            originRect = sourceRect ?: androidx.compose.ui.geometry.Rect.Zero,
                            initialCoverBitmap = initialBmp,
                            skipOpenHeroAnimation = false,
                            sourceBookId = book.id,
                            sourceSlotKind = slotKind,
                            novelSummary = null,
                            landingBottomFadeActive = landingBottomFade,
                            landingBottomFadeUseShelfSpec = landingBottomFade,
                            landingBottomFadeMiniDockOnly = fromRecentReading,
                            landingMainDockVisible = landingBottomFade && !fromRecentReading,
                            restingSlotAlpha = restingAlpha,
                            statsChromeSnapshot = statsChromeSnap,
                        ),
                        scope = rootDetailLaunchScope,
                        density = baseDensity,
                    )
                }
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(
        style.onlineComicExtensionEnabled,
        style.onlineNovelExtensionEnabled,
        chromeState.homeSearchFlipHost,
    ) {
        chromeState.homeSearchFlipHost.syncExtensionEnabled(
            comicEnabled = style.onlineComicExtensionEnabled,
            novelEnabled = style.onlineNovelExtensionEnabled,
        )
    }
    androidx.compose.runtime.LaunchedEffect(heroState, chromeState.homeSearchFlipHost) {
        // Track `activeReaderBookIdState != null` (NOT `retainedReaderBookIdState`) so the exact frame
        // the user presses Back in Reader, Comic Detail Page re-mounts immediately with ZERO glimpse of the Explore Grid!
        androidx.compose.runtime.snapshotFlow {
            heroState.activeReaderBookIdState.value != null
        }.collect { isOpen ->
            chromeState.homeSearchFlipHost.isReaderOpenState.value = isOpen
        }
    }
    LaunchedEffect(viewModel, chromeState.homeSearchFlipHost) {
        viewModel.isSyncing.collect { syncing ->
            chromeState.homeSearchFlipHost.isSyncingState.value = syncing
        }
    }
    LaunchedEffect(viewModel, chromeState.homeSearchFlipHost) {
        viewModel.cloudSyncFailed.collect { failed ->
            chromeState.homeSearchFlipHost.isSyncFailedState.value = failed
            if (failed) chromeState.homeSearchFlipHost.isSyncSuccessState.value = false
        }
    }
    LaunchedEffect(viewModel, chromeState.homeSearchFlipHost) {
        viewModel.cloudSyncSuccessToken.collect { token ->
            if (token > 0L) {
                chromeState.homeSearchFlipHost.isSyncSuccessState.value = true
                kotlinx.coroutines.delay(4_000L)
                if (viewModel.cloudSyncSuccessToken.value == token) {
                    chromeState.homeSearchFlipHost.isSyncSuccessState.value = false
                }
            }
        }
    }
    androidx.compose.runtime.SideEffect {
        chromeState.homeSearchFlipHost.liveLibraryBooksState.value = books
        if (chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value != pendingChapterIndexByBookId) {
            chromeState.homeSearchFlipHost.pendingChapterIndexByBookIdState.value = pendingChapterIndexByBookId
        }
        chromeState.homeSearchFlipHost.availableShelvesState.value = shelves
        chromeState.homeSearchFlipHost.recentTransientBooksState.value = recentTransientBooks
        if (chromeState.homeSearchFlipHost.recentHiddenBookIdsState.value != recentHiddenBookIds) {
            chromeState.homeSearchFlipHost.recentHiddenBookIdsState.value = recentHiddenBookIds
        }
        if (chromeState.homeSearchFlipHost.recentHiddenBeforeMillisState.longValue != recentHiddenBeforeMillis) {
            chromeState.homeSearchFlipHost.recentHiddenBeforeMillisState.longValue = recentHiddenBeforeMillis
        }
        chromeState.homeSearchFlipHost.activeTransientOnlineBookState.value = transientOnlineBook
        chromeState.homeSearchFlipHost.isReaderOpenState.value =
            heroState.activeReaderBookIdState.value != null
        chromeState.homeSearchFlipHost.activeTabIndexProvider = { selectedTabState.intValue }
        chromeState.homeSearchFlipHost.isTabPagerTransitioningProvider = { isTabPagerTransitioningState.value }
        chromeState.homeSearchFlipHost.onSyncUpload = viewModel::syncBidirectional
        chromeState.homeSearchFlipHost.onSyncDownload = viewModel::syncFromCloud
        chromeState.homeSearchFlipHost.onToggleBlockedTag = { rawTag ->
            val cur = viewModel.style.value
            val (nextTags, nowBlocked) = com.squartor.reader.model.ContentBlockingFilter.toggleBlockedTag(
                current = cur.blockedTags,
                tag = rawTag,
            )
            if (nextTags !== cur.blockedTags) {
                viewModel.updateStyle(cur.copy(blockedTags = nextTags))
            }
            nowBlocked
        }
        chromeState.homeSearchFlipHost.onOpenComicSourcesSettings = {
            selectedTabState.intValue = 3
            chromeState.homeSearchFlipHost.pendingOpenComicSourcesTokenState.intValue += 1
        }
        chromeState.homeSearchFlipHost.onUpsertAndOpenComic = { details, chapterIndex, _ ->
            viewModel.prepareWebComicForReading(details, initialChapterIndex = chapterIndex)
        }
        chromeState.homeSearchFlipHost.onUpsertAndOpenNovel = { details, chapterIndex ->
            viewModel.prepareWebNovelForReading(details, initialChapterIndex = chapterIndex)
        }
        chromeState.homeSearchFlipHost.onSyncLoadedNovelDetails = { details ->
            viewModel.syncExistingWebNovelDetailsIfTracked(details)
        }
        chromeState.homeSearchFlipHost.onSyncLoadedComicDetails = { details ->
            viewModel.syncExistingWebComicDetailsIfTracked(details)
        }
        chromeState.homeSearchFlipHost.onPrepareNavigateToTagSearch = {
            chromeState.homeSearchFlipHost.showRecentReadingPageState.value = false
            chromeState.homeSearchFlipHost.showComicUpdatesPageState.value = false
            chromeState.showStatsDetailState.value = false
            chromeState.showImportPageState.value = false
            chromeState.shelfSeriesSheetOpenState.value = false
            chromeState.shelfSeriesSheetRenderedState.value = false
            chromeState.settingsSubPageOpenState.value = false
            chromeState.showAddBookMenuState.value = false
            chromeState.popoverHostState.dismissAndEvictAll()
            selectedTabState.intValue = 0
        }
        chromeState.homeSearchFlipHost.onToggleNovelShelf = { details, addToShelf ->
            val novelRepo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
            val existing = viewModel.books.value.firstOrNull {
                novelRepo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
            }
            if (!addToShelf) {
                if (existing != null) viewModel.deleteBooks(setOf(existing.id))
                null
            } else {
                viewModel.upsertWebNovelBook(details = details)
            }
        }
        chromeState.homeSearchFlipHost.onSaveNovelShelves = { details, includeDefaultShelf, customShelfNames ->
            val novelRepo = com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
            val existing = viewModel.books.value.firstOrNull {
                novelRepo.matchesBook(it.remoteNovelMeta, details.summary.sourceUrl, details.summary.bookUrl)
            }
            if (!includeDefaultShelf && customShelfNames.isEmpty()) {
                if (existing != null) viewModel.deleteBooks(setOf(existing.id))
                null
            } else {
                viewModel.upsertWebNovelBook(
                    details = details,
                    customShelfNames = customShelfNames,
                )
            }
        }
        chromeState.homeSearchFlipHost.onSaveComicShelves = { details, includeDefaultShelf, customShelfNames ->
            val existing = viewModel.books.value.firstOrNull {
                val meta = it.remoteComicMeta
                meta != null && meta.sourceKey == details.sourceKey && meta.comicId == details.id
            }
            if (!includeDefaultShelf && customShelfNames.isEmpty()) {
                if (existing != null) {
                    viewModel.deleteBooks(setOf(existing.id))
                }
                null
            } else {
                viewModel.upsertWebComicBook(
                    details = details,
                    customShelfNames = customShelfNames,
                )
            }
        }
        chromeState.homeSearchFlipHost.onCreateShelf = { name ->
            viewModel.addShelf(name)
        }
        chromeState.homeSearchFlipHost.onNavigateToComicDetailFromReader = { summary, coverRect, cardRect, fallbackCover ->
            // Exact Dec-6 (`888b3e4`) whole-card Hero morph above Reader (z=88f), unified 1:1
            // with Bookshelf open/close: expands from `cardRect` (28.dp rounded corners) with
            // flush cover overlay and never hides the underlying Book Info cover.
            val cachedCover = com.squartor.reader.comic.VeneraSourceRepository
                .getInstance(context)
                .getCachedCoverBitmap(summary.sourceKey, summary.cover)
                ?: fallbackCover?.takeIf { !it.isRecycled }
            val effectiveCardRect = cardRect.takeIf { it.width >= 32f && it.height >= 32f }
            val effectiveOriginRect = coverRect.takeIf { it.width >= 16f && it.height >= 16f }
                ?: effectiveCardRect
                ?: androidx.compose.ui.geometry.Rect.Zero
            chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value =
                com.squartor.reader.ui.screens.ActiveOnlineComicLaunch(
                    summary = summary,
                    originRect = effectiveOriginRect,
                    originContainerRect = effectiveCardRect,
                    initialCoverBitmap = cachedCover,
                    skipOpenHeroAnimation = false,
                    launchedOverReader = true,
                )
        }
        chromeState.homeSearchFlipHost.onNavigateToNovelDetailFromReader = { novelSummary, coverRect, cardRect, fallbackCover ->
            val unifiedSummary = novelSummary.toUnifiedFeedSummary()
            val cachedCover = com.squartor.reader.novel.LegadoSourceRepository
                .getInstance(context)
                .getCachedCoverBitmap(novelSummary.sourceUrl, novelSummary.coverUrl)
                ?: fallbackCover?.takeIf { !it.isRecycled }
            val effectiveCardRect = cardRect.takeIf { it.width >= 32f && it.height >= 32f }
            val effectiveOriginRect = coverRect.takeIf { it.width >= 16f && it.height >= 16f }
                ?: effectiveCardRect
                ?: androidx.compose.ui.geometry.Rect.Zero
            chromeState.homeSearchFlipHost.standaloneDetailLaunchState.value =
                com.squartor.reader.ui.screens.ActiveOnlineComicLaunch(
                    summary = unifiedSummary,
                    originRect = effectiveOriginRect,
                    originContainerRect = effectiveCardRect,
                    initialCoverBitmap = cachedCover,
                    skipOpenHeroAnimation = false,
                    launchedOverReader = true,
                    novelSummary = novelSummary,
                )
        }
        val expectedWaterfallFilterOrd =
            style.activeWaterfallFilter(isLight).ordinal * 16 +
                style.activeWaterfallTransitionStyle(isLight).ordinal
        val expectedWaterfallWashArgb = palette.primary.toArgb()
        chromeState.homeSearchFlipHost.sharpWaterfallLayerProvider = {
            @Suppress("UNUSED_EXPRESSION")
            waterfallSlideCache.sharedRecordTick.intValue
            if (waterfallSlideCache.sharedRecorded &&
                waterfallSlideCache.sharedLight == isLight &&
                waterfallSlideCache.sharedWashSeedArgb == expectedWaterfallWashArgb &&
                waterfallSlideCache.sharedFilterOrd == expectedWaterfallFilterOrd
            ) {
                sharedWaterfallLayer
            } else {
                null
            }
        }
    }

    val cloudBookTransferProgressState = viewModel.cloudBookTransferProgress.collectAsState()
    val cloudBookBatchStatusState = viewModel.cloudBookBatchStatus.collectAsState()
    val cloudStorageReportState = viewModel.cloudStorageReport.collectAsState()
    val cloudStorageBusyState = viewModel.cloudStorageBusy.collectAsState()
    val cloudBookActions = remember(viewModel) {
        com.squartor.reader.ui.glass.CloudBookActions(
            isConfigured = { viewModel.cloudSyncSettings.value.configured },
            onUploadBooks = viewModel::uploadBookFilesToCloud,
            onUploadAllPending = viewModel::uploadAllPendingCloudBookFiles,
            onDownloadBooks = viewModel::downloadCloudBooks,
            onEvictLocalCopies = viewModel::evictLocalBookCopies,
            onInspectCloudStorage = viewModel::inspectCloudStorageUsage,
            onCleanCloudOrphans = viewModel::cleanCloudStorageOrphans,
        )
    }

    CompositionLocalProvider(
        LocalDensity provides Density(density = baseDensity.density, fontScale = 1.0f),
        LocalHomeShelfMorphState provides chromeState.homeShelfMorphState,
        LocalSettingsHostBridge provides themeBundle.settingsHostBridge,
        LocalAudiobookHost provides heroState.audiobookHostBridge,
        LocalAudiobookDockCompactState provides chromeState.audiobookDockCompactState,
        LocalVitroBackdrop provides activeRootGlassBackdrop,
        LocalPreBlurredVitroLayers provides preBlurredVitroLayers,
        LocalPreBlurredVitroBackdrops provides preBlurredVitroHolders,
        LocalKyantBackdrop provides rootKyantBackdrop,
        LocalRootHandlesTopWaterfall provides true,
        LocalRootHandlesStatusBarScrim provides true,
        LocalSharedWaterfallVitroBackdrop provides activeWaterfallGlassBackdrop,
        LocalVitroPopoverHost provides chromeState.popoverHostState,
        LocalRootModalHost provides rootModalHostState,
        LocalReadingStyle provides localGlassReadingStyle,
        LocalAppBrightnessMode provides style.brightnessMode,
        LocalAmbientGlowColorsState provides themeBundle.ambientGlowColorsState,
        LocalAmbientFlowSeconds provides sharedFlowSecondsState,
        LocalDockCenterIconCenterXPxState provides chromeState.dockCenterIconCenterXPxState,
        LocalReadingNowRecentCoverBoundsPxState provides chromeState.readingNowRecentCoverBoundsPxState,
        LocalSharedPagerChevronHost provides chromeState.sharedPagerChevronHost,
        LocalStatsAdaptiveChromeHost provides chromeState.statsAdaptiveChromeHost,
        com.squartor.reader.ui.screens.LocalHomeSearchFlipHost provides chromeState.homeSearchFlipHost,
        LocalSharedTopChromeHost provides chromeState.sharedTopChromeHost,
        LocalGlassDarkTheme provides !isLight,
        LocalBookLaunchTracker provides onlineComicDetailFirstLaunchTracker,
        LocalDirectBookLaunchTracker provides heroState.stableOpenBookFromTracker,
        LocalHeroBookSlotAlpha provides heroState.heroSlotAlphaProvider,
        com.squartor.reader.ui.glass.LocalCloudBookTransferProgressState provides cloudBookTransferProgressState,
        com.squartor.reader.ui.glass.LocalCloudBookBatchStatusState provides cloudBookBatchStatusState,
        com.squartor.reader.ui.glass.LocalCloudStorageReportState provides cloudStorageReportState,
        com.squartor.reader.ui.glass.LocalCloudStorageBusyState provides cloudStorageBusyState,
        com.squartor.reader.ui.glass.LocalCloudBookActions provides cloudBookActions,
        LocalHeroAnnotationSlotAlpha provides heroState.heroAnnotationSlotAlphaProvider,
        LocalAnnotationHeroSpecRegistrar provides heroState.registerPendingAnnotationHeroSpec,
        LocalScreenPointerGazeState provides remember { ScreenPointerGazeState() },
    ) {
        val screenPointerGazeState = LocalScreenPointerGazeState.current
        val uiFontFamily = com.squartor.reader.ui.theme.rememberSquartorUiFontFamily(style.appFontPath)
        val squartorTypography = remember(uiFontFamily) {
            com.squartor.reader.ui.theme.buildSquartorMaterialTypography(uiFontFamily)
        }
        val rootUiTextStyle = remember(uiFontFamily) {
            androidx.compose.ui.text.TextStyle(fontFamily = uiFontFamily)
        }
        MaterialTheme(
            colorScheme = themeBundle.colorScheme,
            typography = squartorTypography,
        ) {
            CompositionLocalProvider(
                androidx.compose.material3.LocalTextStyle provides rootUiTextStyle,
                com.squartor.reader.ui.theme.LocalSquartorUiFontFamily provides uiFontFamily,
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (screenPointerGazeState != null) {
                            Modifier.observeScreenPointerGaze(screenPointerGazeState)
                        } else {
                            Modifier
                        },
                    )
                    .drawBehind {
                        if (heroState.audiobookExpandProgressState.floatValue > 0.001f) {
                            drawRect(Color.Black)
                        }
                    },
            ) {
                // Apple Music iOS receding depth: freeze underlying app into a single-frame Offscreen
                // GraphicsLayer during expand/dismiss transitions so GPU never redraws Reader/Vitro per frame!
                val audiobookFreezeLayer = rememberGraphicsLayer()
                val audiobookFreezeState = remember {
                    object {
                        var recorded: Boolean = false
                        var w: Int = 0
                        var h: Int = 0
                        var bookId: String? = null
                        var tab: Int = -1
                        var isLight: Boolean = false
                    }
                }
                val audiobookRecedeCornerShapes = remember {
                    Array(25) { dp -> RoundedCornerShape(dp.dp) }
                }
                DisposableEffect(audiobookFreezeLayer) {
                    onDispose {
                        audiobookFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = heroState.audiobookExpandProgressState.floatValue.coerceIn(0f, 1f)
                            if (p > 0.001f && p < 0.995f) {
                                val s = 1f - 0.06f * p
                                scaleX = s
                                scaleY = s
                                shape = audiobookRecedeCornerShapes[(24f * p).roundToInt().coerceIn(0, 24)]
                                clip = true
                            } else {
                                scaleX = 1f
                                scaleY = 1f
                                clip = false
                            }
                        }
                        .drawWithContent {
                            val p = heroState.audiobookExpandProgressState.floatValue.coerceIn(0f, 1f)
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            when {
                                p >= 0.995f -> {
                                    // Opaque full-screen audiobook player covers the entire viewport:
                                    // skip underlying draw & release freeze FBO immediately (0 GPU waste).
                                    if (audiobookFreezeState.recorded) {
                                        audiobookFreezeState.recorded = false
                                        audiobookFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                    }
                                }
                                p > 0.001f && wPx > 0 && hPx > 0 -> {
                                    val curBookId = activeBookState.value?.id
                                    val curTab = selectedTabState.intValue
                                    val needRecord = !audiobookFreezeState.recorded ||
                                        audiobookFreezeState.w != wPx ||
                                        audiobookFreezeState.h != hPx ||
                                        audiobookFreezeState.bookId != curBookId ||
                                        audiobookFreezeState.tab != curTab ||
                                        audiobookFreezeState.isLight != isLight
                                    if (needRecord) {
                                        audiobookFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        audiobookFreezeLayer.record(size = IntSize(wPx, hPx)) {
                                            this@drawWithContent.drawContent()
                                        }
                                        audiobookFreezeState.recorded = true
                                        audiobookFreezeState.w = wPx
                                        audiobookFreezeState.h = hPx
                                        audiobookFreezeState.bookId = curBookId
                                        audiobookFreezeState.tab = curTab
                                        audiobookFreezeState.isLight = isLight
                                    }
                                    drawLayer(audiobookFreezeLayer)
                                }
                                else -> {
                                    if (audiobookFreezeState.recorded) {
                                        audiobookFreezeState.recorded = false
                                        audiobookFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                                    }
                                    drawContent()
                                }
                            }
                        },
                ) {
                    // Capture wrapper for fallback circular theme reveal snapshot
                    Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val bgP = (rootModalHostState.activeFullScreenSheetBgProgress?.value ?: 0f).coerceIn(0f, 1f)
                            if (bgP > 0.0005f) {
                                drawRect(Color.Black)
                            }
                        }
                        .graphicsLayer()
                        .drawWithContent {
                            val captureSignal = revealState.pendingCaptureSignal
                            if (captureSignal != null) {
                                revealState.oldSnapshotLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(revealState.oldSnapshotLayer)
                                if (!captureSignal.isCompleted) {
                                    captureSignal.complete(Unit)
                                }
                            } else {
                                drawContent()
                            }
                        },
                ) {
                    val rootDensity = LocalDensity.current
                    val windowInfo = LocalWindowInfo.current
                    val rootConfiguration = LocalConfiguration.current
                    val measuredRootSizeState = remember { mutableStateOf(IntSize.Zero) }
                    fun resolveRootSizePx(): Pair<Float, Float> {
                        val measured = measuredRootSizeState.value
                        val winSize = windowInfo.containerSize
                        val effective = when {
                            measured.width > 0 && measured.height > 0 -> measured
                            winSize.width > 0 && winSize.height > 0 -> winSize
                            else -> with(rootDensity) {
                                IntSize(
                                    width = rootConfiguration.screenWidthDp.dp.roundToPx().coerceAtLeast(1),
                                    height = rootConfiguration.screenHeightDp.dp.roundToPx().coerceAtLeast(1),
                                )
                            }
                        }
                        return effective.width.toFloat().coerceAtLeast(1f) to effective.height.toFloat().coerceAtLeast(1f)
                    }

                    val sheetRecedeTopInset = maxOf(
                        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
                        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val bgP = (rootModalHostState.activeFullScreenSheetBgProgress?.value ?: 0f).coerceIn(0f, 1f)
                                if (bgP > 0.0005f) {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                                    val s = 1f - com.squartor.reader.ui.glass.CUPERTINO_SHEET_BG_SCALE_DROP * bgP
                                    scaleX = s
                                    scaleY = s
                                    translationY = sheetRecedeTopInset.toPx() * bgP
                                    clip = true
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape((16f * bgP).dp)
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationY = 0f
                                    clip = false
                                    shape = androidx.compose.ui.graphics.RectangleShape
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val bgP = (rootModalHostState.activeFullScreenSheetBgProgress?.value ?: 0f).coerceIn(0f, 1f)
                                if (bgP > 0.0005f) {
                                    // Exact Apple CupertinoSheetTransition receding-card veil:
                                    // light mode dims by 10% black; dark mode lifts by 10% cool-gray
                                    // so the receding card's rounded top ledge stays crisp over #000000.
                                    val veilColor = if (isLight) Color.Black else Color(0xFFC8C8C8)
                                    drawRect(veilColor.copy(alpha = 0.10f * bgP))
                                }
                            }
                            .onSizeChanged { newSize ->
                                if (newSize.width > 0 && newSize.height > 0 && newSize != measuredRootSizeState.value) {
                                    measuredRootSizeState.value = newSize
                                }
                            },
                    ) {
                        // 以 State<Boolean> 传递而非在 MainAppShell 根部 `by` 读取，彻底消除 {0,1} <-> {2,3} 切页触发整树根重组
                        val isHomeWaterfallActiveState = remember {
                            derivedStateOf {
                                (selectedTabState.intValue == 0 || selectedTabState.intValue == 1) &&
                                    !chromeState.showStatsDetailState.value &&
                                    !chromeState.showImportPageState.value &&
                                    !readerFullyOpaqueState.value
                            }
                        }
                        val tab1SuspendChromeBlurState = remember {
                            derivedStateOf {
                                settledDisplayTabState.intValue == 3 &&
                                    selectedTabState.intValue == 3 &&
                                    !isTabPagerTransitioningState.value &&
                                    heroState.retainedReaderBookIdState.value == null
                            }
                        }
                        val latestWaterfallWashArgbState = androidx.compose.runtime.rememberUpdatedState(palette.primary.toArgb())
                        val latestWaterfallLightState = androidx.compose.runtime.rememberUpdatedState(isLight)
                        val latestWaterfallFilterOrdState = androidx.compose.runtime.rememberUpdatedState(
                            style.activeWaterfallFilter(isLight).ordinal * 16 +
                                style.activeWaterfallTransitionStyle(isLight).ordinal,
                        )
                        val showSharedTopWaterfallState = remember {
                            derivedStateOf {
                                val isTrans = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                                val isSettledHome = !isTrans && settledDisplayTabState.intValue == 0
                                val isLeavingHome = isTrans && tabCoord.fromTabState.value == 0
                                val isEnteringHome = isTrans &&
                                    tabCoord.toTabState.value == 0 &&
                                    (tabCoord.preparingState.value || tabCoord.isSlidingState.value)
                                // Once t > DUAL_FACE_FLIP_REST_LOW, ReadingNowScreen covers the stage with an opaque
                                // stageBackdropBaseColor rect and draws sharedWaterfallLayer inside the
                                // T1 receding Front card, so skipping the occluded root waterfall eliminates
                                // wasted 1080x1620 waterfall + preBlur work AND the t=0.50f toggle spike!
                                // Exception: while flipping BACK from Online Browse (`!isSearchFace && flipT > DUAL_FACE_FLIP_REST_LOW`),
                                // if the active reading book/theme changed while on the Back face, allow 1 hidden frame
                                // to refresh `sharedWaterfallLayer` BEFORE Front swings past t=0.50f (zero color snap!).
                                val flipT = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                                @Suppress("UNUSED_EXPRESSION")
                                waterfallSlideCache.sharedRecordTick.intValue
                                val isReturningFromOnlineFlip =
                                    !chromeState.homeSearchFlipHost.isSearchFaceState.value &&
                                        flipT > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                                val sharedWaterfallStaleForFlipReturn = isReturningFromOnlineFlip && (
                                    !waterfallSlideCache.sharedRecorded ||
                                        waterfallSlideCache.sharedLight != latestWaterfallLightState.value ||
                                        waterfallSlideCache.sharedWashSeedArgb != latestWaterfallWashArgbState.value ||
                                        waterfallSlideCache.sharedFilterOrd != latestWaterfallFilterOrdState.value
                                    )
                                val homeSearchActiveOrFlipping =
                                    flipT > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW &&
                                        !sharedWaterfallStaleForFlipReturn
                                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                                    com.squartor.reader.ui.glass.LabWaterfallMode.Off &&
                                    !homeSearchActiveOrFlipping &&
                                    !chromeState.showStatsDetailState.value &&
                                    !chromeState.showImportPageState.value &&
                                    (isSettledHome || isLeavingHome || isEnteringHome)
                            }
                        }

                        // Refresh Tab layer caches ONLY when new post-Stage-1 cover bitmaps actually loaded
                        // (so Frame-0 Splash pre-baked pageLayers[0..2] are never falsely invalidated!).
                        LaunchedEffect(startupPreload.homeCoverRefreshGen) {
                            if (startupPreload.homeCoverRefreshGen <= 0) return@LaunchedEffect
                            if (isTabPagerTransitioningState.value) return@LaunchedEffect
                            for (t in listOf(0, 1, 2)) {
                                val cache = tabLayerCaches[t]
                                if (cache.bitmap != null || cache.hasRecorded) {
                                    cache.dirtyRevision++
                                    cache.bitmap = null
                                }
                            }
                            stageVisualInteractionTickState.intValue++
                        }
                        LaunchedEffect(startupPreload.shelfCoverBurstGen) {
                            if (startupPreload.shelfCoverBurstGen <= 0) return@LaunchedEffect
                            if (isTabPagerTransitioningState.value) return@LaunchedEffect
                            val shelfCache = tabLayerCaches[1]
                            if (shelfCache.bitmap != null || shelfCache.hasRecorded) {
                                shelfCache.dirtyRevision++
                                shelfCache.bitmap = null
                            }
                            if (settledDisplayTabState.intValue == 1) {
                                stageVisualInteractionTickState.intValue++
                            }
                        }
                        val labWaterfallPrevRef = remember { booleanArrayOf(labWaterfallEnabled) }
                        LaunchedEffect(useSharedPreBlur, labWaterfallEnabled) {
                            if (!useSharedPreBlur) {
                                rootPreBlur.releaseOffscreen()
                                waterfallPreBlur.releaseOffscreen()
                            } else if (!labWaterfallEnabled) {
                                waterfallPreBlur.releaseOffscreen()
                                rootPreBlur.requestGlassPaneRefresh()
                            }
                            if (labWaterfallPrevRef[0] != labWaterfallEnabled) {
                                labWaterfallPrevRef[0] = labWaterfallEnabled
                                for (t in listOf(0, 1)) {
                                    val cache = tabLayerCaches[t]
                                    if (cache.bitmap != null || cache.hasRecorded) {
                                        cache.dirtyRevision++
                                        cache.bitmap = null
                                    }
                                }
                                stageVisualInteractionTickState.intValue++
                            }
                        }

                        MainTabLayerPrewarmEffects(
                            isLight = isLight,
                            glassBlurLevel = glassReadingStyle.glassBlurLevel,
                            pageLayers = pageLayers,
                            tabLayerCaches = tabLayerCaches,
                            readyForInitialPrewarm = startupPreload.readyForInitialPrewarm,
                            hasLoadedBooks = startupPreload.hasLoadedBooks,
                            homeCoverBurstGen = startupPreload.homeCoverBurstGen,
                            shelfCoverBurstGen = startupPreload.shelfCoverBurstGen,
                            isThemeRevealingState = isThemeRevealingState,
                            isTabPagerTransitioningState = isTabPagerTransitioningState,
                            activeReaderBookIdState = heroState.activeReaderBookIdState,
                            showStatsDetailState = chromeState.showStatsDetailState,
                            showImportPageState = chromeState.showImportPageState,
                            selectedTabState = selectedTabState,
                            overlayCoveringRootState = overlayCoveringRootState,
                            tabEpochProviderRef = tabEpochProviderRef,
                            prewarmTabTargetState = prewarmTabTargetState,
                            prewarmPassState = prewarmPassState,
                            settledDisplayTabState = settledDisplayTabState,
                            stageVisualInteractionTickState = stageVisualInteractionTickState,
                            showAddBookMenuState = chromeState.showAddBookMenuState,
                            addPopoverPresentingState = chromeState.addPopoverPresentingState,
                            isTabInternalTransitionRunning = { tab ->
                                when (tab) {
                                    0 -> chromeState.homeSearchFlipHost.flipProgressState.floatValue in
                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                    1 -> shelfTransitionRunningState.value
                                    2 -> statsTransitionRunningState.value
                                    3 -> settingsTransitionRunningState.value
                                    else -> false
                                }
                            },
                            isRecentRowInteractingState = chromeState.isRecentRowInteractingState,
                            captureSnapshotTabTargetState = captureSnapshotTabTargetState,
                            readerFullyOpaqueState = readerFullyOpaqueState,
                            coldSplashPrebakeDoneState = coldSplashPrebakeDoneState,
                            isWaterfallPreBlurBaked = { !useSharedPreBlur || !labWaterfallEnabled || waterfallPreBlur.hasBaked },
                            prewarmTab2TypographicCovers = {
                                prewarmStatsTypographicCoversForBooks(
                                    books = displayTabBooks,
                                    bookStats = displayTabStats,
                                    palette = palette,
                                    convertToSimplified = displayTabStyle.convertAppTraditionalToSimplified,
                                )
                            },
                        )

                        val needRootBackdrop = true
                        val activeDockBackdrop = activeRootGlassBackdrop
                        chromeState.homeSearchFlipHost.shelfSlotRestingAlphaResolver =
                            heroState.shelfSlotRestingAlphaResolverState.value
                        chromeState.homeSearchFlipHost.shelfBookBoundsResolver =
                            heroState.shelfBookBoundsResolverState.value
                        chromeState.homeSearchFlipHost.shelfClipBoundsResolver =
                            heroState.shelfClipBoundsResolverState.value
                        chromeState.statsAdaptiveChromeHost.onBeforeToggleWallFace = {
                            tabCoord.snapSettleIfLandingInto(2)
                        }
                        LaunchedEffect(tabCoord, chromeState) {
                            snapshotFlow {
                                val sliding = tabCoord.isSlidingState.value
                                val toTab = tabCoord.toTabState.intValue
                                val statsFlipP = chromeState.statsAdaptiveChromeHost.wallFlipProgressState.floatValue
                                val homeFlipP = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                                val statsFlipInFlight = sliding && toTab == 2 &&
                                    statsFlipP in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                val homeFlipInFlight = sliding && toTab == 0 &&
                                    homeFlipP in com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                when {
                                    statsFlipInFlight -> 2
                                    homeFlipInFlight -> 0
                                    else -> -1
                                }
                            }.distinctUntilChanged().collect { snapTab ->
                                if (snapTab >= 0) {
                                    tabCoord.snapSettleIfLandingInto(snapTab)
                                }
                            }
                        }
                        val audiobookScrollCompactConnection = rememberAudiobookScrollCompactConnection(
                            audiobookDockCompactState = chromeState.audiobookDockCompactState,
                            selectedTabState = selectedTabState,
                            density = rootDensity,
                        )

                        val modalOverlayBakeTracker = remember {
                            object {
                                var wasSeriesOpen = false
                                var wasSeriesRendered = false
                                var wasFolderImportPresenting = false
                                var lastRootModalCount = 0
                                var lastPopoverCount = 0
                                var lastPanelCount = 0
                                var wasAddMenuOpen = false
                                var openGen = 0L
                                var wasHomeFlipping = false
                                var wasHomeFlipPastMidpoint = false
                                var wasHomeSearchFace = false
                                var wasStatsFlipping = false
                                var wasStatsFocusAnimating = false
                                var wasSettingsSubPageActive = false
                                var wasAnyMiddleOverlayOpen = false
                            }
                        }
                        val rootTopInset = maxOf(
                            WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
                            WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
                        )
                        val displayTabBooksVisualSig = remember(displayTabBooks) {
                            computeBooksVisualSignature(displayTabBooks)
                        }
                        val commonRootPreBlurSig = ((((if (isLight) 1L else 0L) * 31L +
                            palette.primary.toArgb().toLong()) * 31L +
                            (sharedPreBlurFullResDp * 100f).roundToInt().toLong()) * 31L +
                            displayTabBooksVisualSig.toLong()) * 31L +
                            startupPreload.homeCoverBurstGen.toLong()
                        val lastTab1StaticIdleRootSigRef = remember { longArrayOf(Long.MIN_VALUE) }
                        val isHeroBackdropFreezeActive = remember(heroState, chromeState, isTabPagerTransitioningState) {
                            {
                                val detailHost = chromeState.homeSearchFlipHost
                                val hasHero = heroState.retainedReaderBookIdState.value != null ||
                                    heroState.retiringHeroFlights.isNotEmpty() ||
                                    detailHost.detailPageOverlayContentState.value != null ||
                                    detailHost.detailHeroBookIdState.value != null ||
                                    detailHost.pendingOpenDetailSummaryState.value != null ||
                                    detailHost.activeDetailBackdropCoverPatchState.value != null ||
                                    detailHost.retiringDetailFlights.isNotEmpty() ||
                                    chromeState.sharedTopChromeHost.tab2AnnotationsZoomModalActive ||
                                    chromeState.sharedTopChromeHost.tab2AnnotationsZoomDepthState.floatValue > 0.002f ||
                                    chromeState.shelfSeriesSheetOpenState.value ||
                                    chromeState.shelfSeriesSheetRenderedState.value ||
                                    chromeState.sharedTopChromeHost.tab1SeriesModalDepthState.floatValue > 0.002f
                                val isDoubleBackSeriesClosing = heroState.retainedReaderBookIdState.value != null &&
                                    heroState.activeReaderBookIdState.value == null &&
                                    heroState.launchedFromSeriesSheetState.value &&
                                    !chromeState.shelfSeriesSheetOpenState.value
                                hasHero && !isTabPagerTransitioningState.value && !isDoubleBackSeriesClosing
                            }
                        }
                        val rootLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
                        val isIdleForRootBottomPromoteState = remember(
                            heroState,
                            chromeState,
                            isTabPagerTransitioningState,
                            settledDisplayTabState,
                            isThemeRevealingState,
                            readerFullyOpaqueState,
                        ) {
                            derivedStateOf {
                                if (isThemeRevealingState.value) return@derivedStateOf false
                                val detailHost = chromeState.homeSearchFlipHost
                                val hasOpenDetail = detailHost.detailPageOverlayContentState.value != null ||
                                    detailHost.standaloneDetailLaunchState.value != null
                                val detailOpaque = hasOpenDetail &&
                                    detailHost.detailHeroBackdropDepthState.floatValue >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                                if (readerFullyOpaqueState.value || detailOpaque) {
                                    return@derivedStateOf true
                                }
                                !isTabPagerTransitioningState.value &&
                                    settledDisplayTabState.intValue == 0 &&
                                    coldSplashPrebakeDoneState.value &&
                                    !chromeState.isRecentRowInteractingState.value &&
                                    !chromeState.showAddBookMenuState.value &&
                                    !chromeState.addPopoverPresentingState.value &&
                                    chromeState.popoverHostState.entries.isEmpty() &&
                                    chromeState.popoverHostState.panelEntries.isEmpty() &&
                                    !detailHost.showRecentReadingPageState.value &&
                                    !detailHost.showComicUpdatesPageState.value &&
                                    !isHeroBackdropFreezeActive() &&
                                    detailHost.flipProgressState.floatValue <=
                                        com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                            }
                        }
                        // Strictly idle-only HardwareBitmap promotion for Tab 0's 540x265 bottom Dock
                        // pre-blur strip: severs HWUI's RenderEffect cascade from Bottom Dock ->
                        // rootPreBlur -> rootBackdrop -> all 11 Home layers during Hero Open/Close!
                        LaunchedEffect(
                            useSharedPreBlur,
                            rootPreBlur,
                            rootDensity,
                            rootLayoutDirection,
                        ) {
                            if (!useSharedPreBlur) return@LaunchedEffect
                            snapshotFlow {
                                isIdleForRootBottomPromoteState.value to rootPreBlur.tab0BottomBakeTickState.intValue
                            }.collectLatest { (idle, _) ->
                                if (!idle ||
                                    !rootPreBlur.hasTab0DirectBottomBand ||
                                    rootPreBlur.bottomBakedHardwarePromoted
                                ) {
                                    return@collectLatest
                                }
                                kotlinx.coroutines.delay(340L)
                                AppInteractionQuietGate.awaitQuiet(
                                    extraReady = {
                                        isIdleForRootBottomPromoteState.value &&
                                            rootPreBlur.hasTab0DirectBottomBand &&
                                            !rootPreBlur.bottomBakedHardwarePromoted
                                    },
                                )
                                if (!isIdleForRootBottomPromoteState.value ||
                                    !rootPreBlur.hasTab0DirectBottomBand ||
                                    rootPreBlur.bottomBakedHardwarePromoted
                                ) {
                                    return@collectLatest
                                }
                                IdleGpuPromoteGate.withLockYieldingFrame(
                                    stillIdle = {
                                        isIdleForRootBottomPromoteState.value &&
                                            rootPreBlur.hasTab0DirectBottomBand &&
                                            !rootPreBlur.bottomBakedHardwarePromoted
                                    },
                                ) {
                                    rootPreBlur.promoteTab0BottomToHardwareBitmap(
                                        density = rootDensity,
                                        layoutDirection = rootLayoutDirection,
                                    ) { captured -> captured.toPreUploadedHardwareOrSelf() }
                                }
                            }
                        }
                        // Strictly idle-only HardwareBitmap promotion for static-backdrop `rootPreBlur`
                        // (Tab 1 Static/Off, Tab 0 Static/Off, and Tab 0 Online Browse which has no
                        // waterfall): severs Android 16 HWUI's per-frame `378x414 x2` / `378x572 x2`
                        // BlurEffect cascade during idle breathing AND across all 45 frames of Bottom
                        // Dock retreat on Detail/Reader Open (instantly re-bakes live on Frame 0 of
                        // any scroll/touch/content change).
                        val isIdleForTab1StaticRootPromoteState = remember(
                            heroState,
                            chromeState,
                            isTabPagerTransitioningState,
                            settledDisplayTabState,
                            isThemeRevealingState,
                            readerFullyOpaqueState,
                            shelfTransitionRunningState,
                        ) {
                            derivedStateOf {
                                val isDynamicWf = com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic
                                val tabNow = settledDisplayTabState.intValue
                                val flipHost = chromeState.homeSearchFlipHost
                                val isSearchFaceNow = flipHost.isSearchFaceState.value
                                val flipP = flipHost.flipProgressState.floatValue
                                val flipSettled = if (isSearchFaceNow) {
                                    flipP >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                } else {
                                    flipP <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                                }
                                val tabEligible = when (tabNow) {
                                    1 -> !isDynamicWf && !shelfTransitionRunningState.value
                                    0 -> flipSettled && (
                                        (isSearchFaceNow && flipHost.isUnderlyingComicFeedScrolling?.invoke() != true) ||
                                            (!isSearchFaceNow && !isDynamicWf && !chromeState.isRecentRowInteractingState.value)
                                        )
                                    else -> false
                                }
                                tabEligible &&
                                    !isThemeRevealingState.value &&
                                    !readerFullyOpaqueState.value &&
                                    !isTabPagerTransitioningState.value &&
                                    coldSplashPrebakeDoneState.value &&
                                    !chromeState.showAddBookMenuState.value &&
                                    !chromeState.addPopoverPresentingState.value &&
                                    !chromeState.shelfSeriesSheetOpenState.value &&
                                    !chromeState.shelfSeriesSheetRenderedState.value &&
                                    chromeState.popoverHostState.entries.isEmpty() &&
                                    chromeState.popoverHostState.panelEntries.isEmpty() &&
                                    !isHeroBackdropFreezeActive()
                            }
                        }
                        LaunchedEffect(
                            useSharedPreBlur,
                            rootPreBlur,
                            waterfallPreBlur,
                            rootDensity,
                            rootLayoutDirection,
                        ) {
                            if (!useSharedPreBlur) return@LaunchedEffect
                            snapshotFlow {
                                Triple(
                                    isIdleForTab1StaticRootPromoteState.value,
                                    rootPreBlur.bakedLayerBakeTickState.intValue,
                                    waterfallPreBlur.bakedLayerBakeTickState.intValue,
                                )
                            }.collectLatest { (idle, _, _) ->
                                if (!idle) return@collectLatest
                                val needWfPromote = settledDisplayTabState.intValue == 0 &&
                                    !chromeState.homeSearchFlipHost.isSearchFaceState.value &&
                                    com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                                        com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                                    waterfallPreBlur.hasBaked &&
                                    !waterfallPreBlur.bakedLayerHardwarePromoted
                                val needRootPromote = rootPreBlur.hasBaked && !rootPreBlur.bakedLayerHardwarePromoted
                                if (!needWfPromote && !needRootPromote) {
                                    return@collectLatest
                                }
                                kotlinx.coroutines.delay(240L)
                                AppInteractionQuietGate.awaitQuiet(
                                    extraReady = { isIdleForTab1StaticRootPromoteState.value },
                                )
                                if (!isIdleForTab1StaticRootPromoteState.value) return@collectLatest
                                if (needWfPromote && waterfallPreBlur.hasBaked && !waterfallPreBlur.bakedLayerHardwarePromoted) {
                                    IdleGpuPromoteGate.withLockYieldingFrame(
                                        stillIdle = {
                                            isIdleForTab1StaticRootPromoteState.value &&
                                                waterfallPreBlur.hasBaked &&
                                                !waterfallPreBlur.bakedLayerHardwarePromoted
                                        },
                                    ) {
                                        waterfallPreBlur.promoteBakedLayerToHardwareBitmap(
                                            density = rootDensity,
                                            layoutDirection = rootLayoutDirection,
                                        ) { captured -> captured.toPreUploadedHardwareOrSelf() }
                                    }
                                }
                                if (isIdleForTab1StaticRootPromoteState.value &&
                                    rootPreBlur.hasBaked &&
                                    !rootPreBlur.bakedLayerHardwarePromoted
                                ) {
                                    IdleGpuPromoteGate.withLockYieldingFrame(
                                        stillIdle = {
                                            isIdleForTab1StaticRootPromoteState.value &&
                                                rootPreBlur.hasBaked &&
                                                !rootPreBlur.bakedLayerHardwarePromoted
                                        },
                                    ) {
                                        rootPreBlur.promoteBakedLayerToHardwareBitmap(
                                            density = rootDensity,
                                            layoutDirection = rootLayoutDirection,
                                        ) { captured -> captured.toPreUploadedHardwareOrSelf() }
                                    }
                                }
                            }
                        }
                        val heroPatchScratchList = remember {
                            ArrayList<com.squartor.reader.ui.glass.HeroBackdropCoverPatch>(4)
                        }
                        val heroPatchDrawCache = remember {
                            com.squartor.reader.ui.glass.HeroBackdropPatchDrawCache()
                        }
                        val directFreezeBackdropVersionRef = remember { longArrayOf(0L) }
                        val subpageHeroBackdropVersionRef = remember { longArrayOf(0L) }
                        val navBottomInsetDp = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
                        fun resolveHeroBackdropThumb(bookId: String): androidx.compose.ui.graphics.ImageBitmap? {
                            CoverAssetCache.getThumb(bookId)?.let { return it }
                            val matchedBook = displayTabBooks.firstOrNull { it.id == bookId }
                                ?: transientOnlineBook?.takeIf { it.id == bookId }
                                ?: recentTransientBooks.firstOrNull { it.id == bookId }
                                ?: return null
                            matchedBook.coverPath?.takeIf { it.isNotBlank() }?.let { path ->
                                com.squartor.reader.ui.screens.CoverBitmapCache.get(path)?.let { return it }
                            }
                            return matchedBook.remoteComicMeta?.let { meta ->
                                com.squartor.reader.comic.VeneraSourceRepository.getInstance(context)
                                    .getCachedCoverBitmap(meta.sourceKey, meta.coverUrl)
                                    ?.asImageBitmap()
                            }
                        }
                        fun collectActiveHeroBackdropPatches(): List<com.squartor.reader.ui.glass.HeroBackdropCoverPatch> {
                            heroPatchScratchList.clear()
                            if (isTabPagerTransitioningState.value) return heroPatchScratchList
                            val detailHost = chromeState.homeSearchFlipHost
                            detailHost.activeDetailBackdropCoverPatchState.value?.let { patch ->
                                if (patch.rectInRoot.width >= 8f && patch.rectInRoot.height >= 8f) {
                                    heroPatchScratchList.add(patch)
                                }
                            }
                            val retiringDetails = detailHost.retiringDetailFlights
                            for (i in retiringDetails.indices) {
                                val f = retiringDetails[i]
                                val img = f.coverImageBitmap ?: continue
                                if (f.originRect.width >= 8f && f.originRect.height >= 8f) {
                                    heroPatchScratchList.add(
                                        com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                                            key = f.summaryKey,
                                            launchId = f.flightId,
                                            rectInRoot = f.originRect,
                                            imageBitmap = img,
                                            cornerRadiusPx = f.startCornerPx,
                                            restingAlpha = f.restingSlotAlpha.coerceIn(0.4f, 1f),
                                            isOnlineCard = f.sourceBookId == null,
                                        ),
                                    )
                                }
                            }
                            val retainedId = heroState.retainedReaderBookIdState.value
                            val launchRect = heroState.launchSourceRectState.value
                            val launchSlot = heroState.launchSlotKindState.value
                            if (retainedId != null &&
                                launchRect != null &&
                                launchRect.width >= 8f &&
                                launchRect.height >= 8f &&
                                launchSlot != com.squartor.reader.ui.glass.HeroLandingSlotKind.AnnotationCard &&
                                !heroState.isFadeClosingToDetailState.value &&
                                !heroState.launchedFromSeriesSheetState.value
                            ) {
                                val thumb = resolveHeroBackdropThumb(retainedId)
                                if (thumb != null) {
                                    val isSubpageActive = chromeState.homeSearchFlipHost.showRecentReadingPageState.value ||
                                        chromeState.homeSearchFlipHost.showComicUpdatesPageState.value
                                    val restA = if (settledDisplayTabState.intValue == 1 && !isSubpageActive) {
                                        (heroState.shelfSlotRestingAlphaResolverState.value?.invoke(retainedId) ?: 1f)
                                            .coerceIn(0.4f, 1f)
                                    } else {
                                        1f
                                    }
                                    heroPatchScratchList.add(
                                        com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                                            key = "reader:$retainedId",
                                            launchId = heroState.openSessionNonceState.intValue.toLong(),
                                            rectInRoot = launchRect,
                                            imageBitmap = thumb,
                                            cornerRadiusPx = HeroMotionSpec.resolveHeroStartCornerPx(launchSlot, launchRect, rootDensity),
                                            restingAlpha = restA,
                                            isOnlineCard = false,
                                        ),
                                    )
                                }
                            }
                            val retiringReaders = heroState.retiringHeroFlights
                            for (i in retiringReaders.indices) {
                                val f = retiringReaders[i]
                                if (f.slotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.AnnotationCard) continue
                                if (f.startRect.width < 8f || f.startRect.height < 8f) continue
                                val thumb = resolveHeroBackdropThumb(f.book.id) ?: continue
                                val restA = if (f.originTabIndex == 1) {
                                    (heroState.shelfSlotRestingAlphaResolverState.value?.invoke(f.book.id) ?: 1f)
                                        .coerceIn(0.4f, 1f)
                                } else {
                                    1f
                                }
                                heroPatchScratchList.add(
                                    com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                                        key = "retiringReader:${f.book.id}",
                                        launchId = f.flightId,
                                        rectInRoot = f.startRect,
                                        imageBitmap = thumb,
                                        cornerRadiusPx = f.startCornerPx,
                                        restingAlpha = restA,
                                        isOnlineCard = false,
                                    ),
                                )
                            }
                            return heroPatchScratchList
                        }
                        fun DrawScope.drawActiveHeroBackdropPatches(
                            patches: List<com.squartor.reader.ui.glass.HeroBackdropCoverPatch>,
                            rootCoords: LayoutCoordinates?,
                        ) {
                            if (patches.isEmpty()) return
                            val rootOrigin = rootCoords?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                            val rootH = rootCoords?.takeIf { it.isAttached }?.size?.height?.toFloat()
                                ?.takeIf { it > 1f }
                                ?: size.height
                            val tab = settledDisplayTabState.intValue
                            val isSubpageMiniDock = chromeState.homeSearchFlipHost.showRecentReadingPageState.value ||
                                chromeState.homeSearchFlipHost.showComicUpdatesPageState.value
                            val isSingleSearchDrill = tab == 0 &&
                                chromeState.homeSearchFlipHost.isSearchFaceState.value &&
                                chromeState.homeSearchFlipHost.isSingleSearchDrillDownState.value &&
                                !isSubpageMiniDock
                            val fadeEnabled = (!hideDockState.value || isSingleSearchDrill || isSubpageMiniDock) &&
                                !chromeState.showStatsDetailState.value &&
                                !chromeState.showImportPageState.value &&
                                !chromeState.settingsSubPageOpenState.value
                            val shelfBg = palette.unifiedCanvasBackground
                            val darkCoolEdgeBlack = Color(0xFF0C0C11)
                            val lightPeak = com.squartor.reader.ui.glass.VITRO_LIGHT_SCROLL_EDGE_STRENGTH
                            val (fadeColor, fadePeak) = if (!fadeEnabled) {
                                Color.Transparent to 0f
                            } else if (isSubpageMiniDock) {
                                (if (isLight) shelfBg else darkCoolEdgeBlack) to (if (isLight) lightPeak else 0.96f)
                            } else {
                                when (tab) {
                                    0 -> (if (isLight) Color.White else darkCoolEdgeBlack) to (if (isLight) lightPeak else 0.96f)
                                    1 -> (if (isLight) shelfBg else darkCoolEdgeBlack) to (if (isLight) lightPeak else 0.96f)
                                    2 -> {
                                        val flipP = chromeState.statsAdaptiveChromeHost.wallFlipProgressState.floatValue.coerceIn(0f, 1f)
                                        val landT = ((flipP - 0.72f) / 0.28f).coerceIn(0f, 1f)
                                        val smoothLand = landT * landT * (3f - 2f * landT)
                                        (if (isLight) palette.background else darkCoolEdgeBlack) to
                                            androidx.compose.ui.util.lerp(0f, if (isLight) lightPeak else 0.96f, smoothLand)
                                    }
                                    else -> Color.Transparent to 0f
                                }
                            }
                            val fadeHeightPx = with(rootDensity) {
                                val hasMiniDockNow = (tab == 0 && chromeState.homeSearchFlipHost.isSearchFaceState.value) ||
                                    (tab == 1 && chromeState.sharedTopChromeHost.tab1MiniDockVisible) ||
                                    tab == 2
                                val extraDp = when {
                                    isSingleSearchDrill || isSubpageMiniDock -> if (isLight) {
                                        com.squartor.reader.ui.glass.VITRO_LIGHT_MINI_DOCK_ONLY_EXTRA_DP.dp
                                    } else {
                                        136.dp
                                    }
                                    isLight -> if (hasMiniDockNow) {
                                        com.squartor.reader.ui.glass.VITRO_LIGHT_WITH_MINI_DOCK_EXTRA_DP.dp
                                    } else {
                                        com.squartor.reader.ui.glass.VITRO_LIGHT_MAIN_DOCK_EXTRA_DP.dp
                                    }
                                    else -> 188.dp
                                }
                                (navBottomInsetDp + extraDp).toPx()
                            }
                            val rimWidthPx = with(rootDensity) { 0.7.dp.toPx() }
                            drawHeroBackdropCoverPatches(
                                patches = patches,
                                cache = heroPatchDrawCache,
                                rootOriginOffset = rootOrigin,
                                rootHeightPx = rootH,
                                canvasBgColor = shelfBg,
                                isLight = isLight,
                                bottomFadeColor = fadeColor,
                                bottomFadePeakAlpha = fadePeak,
                                bottomFadeHeightPx = fadeHeightPx,
                                rimWidthPx = rimWidthPx,
                            )
                        }
                        val subpageBottomMiniDockHost =
                            com.squartor.reader.ui.screens.rememberSubpageBottomMiniDockHost()
                        val frameHeroPatchSigRef = remember { longArrayOf(Long.MIN_VALUE) }
                        val heroBackdropPatchOverlayHost = remember(isHeroBackdropFreezeActive) {
                            com.squartor.reader.ui.glass.HeroBackdropPatchOverlayHost(
                                isFreezeActive = isHeroBackdropFreezeActive,
                                patchSignature = {
                                    com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
                                        collectActiveHeroBackdropPatches(),
                                    )
                                },
                                drawPatches = { targetCoords ->
                                    val patches = collectActiveHeroBackdropPatches()
                                    if (patches.isNotEmpty()) {
                                        drawActiveHeroBackdropPatches(patches, targetCoords)
                                    }
                                },
                                onBackdropRecorded = {
                                    subpageHeroBackdropVersionRef[0]++
                                },
                            )
                        }
                        CompositionLocalProvider(
                            LocalDockOffscreenHiddenState provides chromeState.dockOffscreenHiddenState,
                            LocalRootHandlesBottomAmbient provides true,
                            com.squartor.reader.ui.screens.LocalSubpageBottomMiniDockHost provides subpageBottomMiniDockHost,
                            com.squartor.reader.ui.glass.LocalHeroBackdropPatchOverlayHost provides heroBackdropPatchOverlayHost,
                        ) {
                            val heroIdleFilterAndBlurSig = (
                                glassReadingStyle.activeWaterfallFilter(isLight).ordinal * 31 +
                                    glassReadingStyle.activeWaterfallTransitionStyle(isLight).ordinal
                                ) * 101 + (glassReadingStyle.glassBlurLevel * 100f).roundToInt()
                            MainHeroUnifiedBlurFreezeContainer(
                                heroState = heroState,
                                chromeState = chromeState,
                                palette = palette,
                                isLight = isLight,
                                rootDensity = rootDensity,
                                displayTabBooks = displayTabBooks,
                                readerFullyOpaque = false,
                                readerFullyOpaqueState = readerFullyOpaqueState,
                                isThemeRevealing = isThemeRevealing,
                                settledDisplayTabState = settledDisplayTabState,
                                isTabPagerTransitioningState = isTabPagerTransitioningState,
                                overlayCoveringRootState = overlayCoveringRootState,
                                stageVisualInteractionTickState = stageVisualInteractionTickState,
                                sharedFlowSecondsState = sharedFlowSecondsState,
                                coldSplashPrebakeDoneState = coldSplashPrebakeDoneState,
                                idleFilterAndBlurSig = heroIdleFilterAndBlurSig,
                                innerFrozenContent = {
                                    IsolatedAmbientGlassContainer(
                                        backdrop = if (needRootBackdrop) rootBackdrop else null,
                                        paletteBackgroundColor = palette.background,
                                        isolateBottomGlow = false,
                                        skipCornerGlowAndIsolation = false,
                                        transparentBottomOnPagerTransition = false,
                                        renderAmbientBackground = true,
                                        recordBackdropProvider = {
                                            val isTabTransitioning = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                                            val isHomeSearchActiveOrFlipping =
                                                chromeState.homeSearchFlipHost.flipProgressState.floatValue >
                                                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                                            val isSettledTab0 = !isTabTransitioning &&
                                                settledDisplayTabState.intValue == 0 &&
                                                !isThemeRevealingState.value &&
                                                !isHomeSearchActiveOrFlipping
                                            val isSettledTab3 = !isTabTransitioning &&
                                                settledDisplayTabState.intValue == 3 &&
                                                !isThemeRevealingState.value
                                            val anyMiddleOverlayOpen = chromeState.showAddBookMenuState.value ||
                                                chromeState.addPopoverPresentingState.value ||
                                                chromeState.showCreateShelfFromDockState.value ||
                                                chromeState.shelfSeriesSheetOpenState.value ||
                                                chromeState.shelfSeriesSheetRenderedState.value ||
                                                chromeState.folderImportPresentingState.value ||
                                                folderScanPreview != null ||
                                                chromeState.popoverHostState.entries.isNotEmpty() ||
                                                chromeState.popoverHostState.panelEntries.isNotEmpty() ||
                                                rootModalHostState.entries.isNotEmpty() ||
                                                heroState.audiobookSourceCapsuleAlphaState.floatValue < 0.99f
                                            val skipForSettingsSub = isSettledTab3 &&
                                                useSharedPreBlur &&
                                                rootPreBlur.hasBaked &&
                                                !anyMiddleOverlayOpen &&
                                                (settingsTransitionRunningState.value || chromeState.settingsSubPageOpenState.value)
                                            // Settled Tab 0 reuses `waterfallPreBlur` (top 68%) + signature-cached
                                            // bottom Dock strip: skipping redundant `rootBackdrop` recording once
                                            // bottom strip is cached prevents HWUI from dirty-cascading and
                                            // re-blurring the bottom Dock strip on every 36Hz waterfall tick!
                                            val curHeroPatchSig = com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
                                                collectActiveHeroBackdropPatches(),
                                            )
                                            frameHeroPatchSigRef[0] = curHeroPatchSig
                                            val tab0StaticBaseSig = commonRootPreBlurSig * 31L +
                                                stageVisualInteractionTickState.intValue.toLong()
                                            val tab0RestBottomStillValid = isSettledTab0 &&
                                                isHeroBackdropFreezeActive() &&
                                                !anyMiddleOverlayOpen &&
                                                rootPreBlur.matchesTab0RestBottomCache(tab0StaticBaseSig)
                                            val heroPatchDirty = curHeroPatchSig != rootPreBlur.bakedHeroPatchSignature &&
                                                !tab0RestBottomStillValid
                                            val tab0BottomSig = tab0StaticBaseSig * 31L +
                                                curHeroPatchSig
                                            val skipForTab0CachedBottom = isSettledTab0 &&
                                                useSharedPreBlur &&
                                                !anyMiddleOverlayOpen &&
                                                !chromeState.isRecentRowInteractingState.value &&
                                                !heroPatchDirty &&
                                                rootPreBlur.isTab0BottomCached(tab0BottomSig)
                                            val sharedRootHasContent = sharedRootLayer == null ||
                                                (sharedRootLayer.size.width > 1 && sharedRootLayer.size.height > 1)
                                            val skipForHeroFreeze = isHeroBackdropFreezeActive() &&
                                                useSharedPreBlur &&
                                                rootPreBlur.hasBaked &&
                                                sharedRootHasContent &&
                                                !heroPatchDirty
                                            val dualBandsStatsFocusAnimating = !isTabTransitioning &&
                                                settledDisplayTabState.intValue == 2 &&
                                                chromeState.statsAdaptiveChromeHost.focusTransitionActiveState.value
                                            val curTab1StaticIdleSig = (commonRootPreBlurSig * 31L +
                                                shelfVisualVersionState.intValue.toLong()) * 31L +
                                                stageVisualInteractionTickState.intValue.toLong()
                                            val isTab1StaticIdleFrozenNow = !isTabTransitioning &&
                                                settledDisplayTabState.intValue == 1 &&
                                                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                                                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                                                !AppInteractionQuietGate.isInteractionBusy() &&
                                                !shelfTransitionRunningState.value &&
                                                !anyMiddleOverlayOpen &&
                                                !heroPatchDirty &&
                                                !modalOverlayBakeTracker.wasAnyMiddleOverlayOpen &&
                                                !modalOverlayBakeTracker.wasSettingsSubPageActive &&
                                                rootPreBlur.bakedLayerHardwarePromoted &&
                                                lastTab1StaticIdleRootSigRef[0] == curTab1StaticIdleSig
                                            val hasPendingDualBandsSettleRefresh =
                                                modalOverlayBakeTracker.wasAnyMiddleOverlayOpen ||
                                                    modalOverlayBakeTracker.wasSettingsSubPageActive ||
                                                    modalOverlayBakeTracker.wasStatsFlipping ||
                                                    modalOverlayBakeTracker.wasStatsFocusAnimating ||
                                                    modalOverlayBakeTracker.wasHomeFlipping ||
                                                    stageVisualInteractionTickState.intValue != lastBakedStageRefreshTickRef[0]
                                            val dualBandsMinIntervalMs = when {
                                                isTab1StaticIdleFrozenNow -> 60_000L
                                                isTabTransitioning -> 48L
                                                dualBandsStatsFocusAnimating -> 32L
                                                !isSettledTab0 &&
                                                    !hasPendingDualBandsSettleRefresh &&
                                                    !chromeState.settingsSubPageOpenState.value &&
                                                    !(settledDisplayTabState.intValue == 2 && statsTransitionRunningState.value) -> {
                                                    if (com.squartor.reader.ui.glass.RenderPerfLabState.throttlePreBlurDuringScroll) {
                                                        52L
                                                    } else {
                                                        28L
                                                    }
                                                }
                                                else -> 0L
                                            }
                                            val rootSizeNow = rootBackdropCoordsState.value?.takeIf { it.isAttached }?.size
                                            val skipForDualBandsThrottle = if (
                                                dualBandsMinIntervalMs > 0L &&
                                                useSharedPreBlur &&
                                                !isSettledTab0 &&
                                                !isThemeRevealingState.value &&
                                                !anyMiddleOverlayOpen &&
                                                !heroPatchDirty &&
                                                rootPreBlur.hasBaked &&
                                                rootSizeNow != null &&
                                                rootSizeNow.width > 4 &&
                                                rootSizeNow.height > 4
                                            ) {
                                                val topBandPx = with(rootDensity) {
                                                    if (!isTabTransitioning &&
                                                        (settledDisplayTabState.intValue == 1 ||
                                                            (settledDisplayTabState.intValue == 0 &&
                                                                chromeState.homeSearchFlipHost.isSearchFaceState.value))
                                                    ) {
                                                        224.dp.toPx()
                                                    } else {
                                                        156.dp.toPx()
                                                    }
                                                }
                                                val botBandPx = with(rootDensity) {
                                                    if (chromeState.audiobookDockCompactState.isAudiobookMiniVisibleState.value) {
                                                        208.dp.toPx()
                                                    } else {
                                                        188.dp.toPx()
                                                    }
                                                }
                                                rootPreBlur.willSkipBakeForThrottle(
                                                    widthPx = rootSizeNow.width,
                                                    heightPx = rootSizeNow.height,
                                                    fullResBlurPx = with(rootDensity) { sharedPreBlurFullResDp.dp.toPx() },
                                                    downsampleScale = sharedPreBlurDownsampleScale,
                                                    minBakeIntervalMs = dualBandsMinIntervalMs,
                                                    heroPatchSignature = curHeroPatchSig,
                                                    expectedRegionHeightPx = topBandPx.roundToInt().coerceIn(8, rootSizeNow.height) +
                                                        botBandPx.roundToInt().coerceIn(8, rootSizeNow.height),
                                                    requireFullFrame = false,
                                                )
                                            } else {
                                                false
                                            }
                                            !skipForSettingsSub && !skipForTab0CachedBottom && !skipForHeroFreeze && !skipForDualBandsThrottle
                                        },
                                        freezeDirectBackdropOffscreenProvider = {
                                            !useSharedPreBlur && isHeroBackdropFreezeActive()
                                        },
                                        freezeDirectBackdropPatchSigProvider = {
                                            val cached = frameHeroPatchSigRef[0]
                                            if (cached != Long.MIN_VALUE) {
                                                cached
                                            } else {
                                                com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
                                                    collectActiveHeroBackdropPatches(),
                                                ).also { frameHeroPatchSigRef[0] = it }
                                            }
                                        },
                                        onDrawFrozenDirectBackdropOverlay = {
                                            val patches = if (frameHeroPatchSigRef[0] != Long.MIN_VALUE) {
                                                heroPatchScratchList
                                            } else {
                                                collectActiveHeroBackdropPatches()
                                            }
                                            if (patches.isNotEmpty()) {
                                                drawActiveHeroBackdropPatches(patches, rootBackdropCoordsState.value)
                                            }
                                        },
                                        onFrozenDirectBackdropRecorded = {
                                            directFreezeBackdropVersionRef[0]++
                                        },
                                        modifier = Modifier
                                            .onGloballyPositioned { coords ->
                                                if (rootBackdropCoordsState.value !== coords) {
                                                    rootBackdropCoordsState.value = coords
                                                }
                                            }
                                            .drawWithContent {
                                                frameHeroPatchSigRef[0] = Long.MIN_VALUE
                                                this@drawWithContent.drawContent()
                                                val heroFreezeCapturing = isHeroBackdropFreezeActive()
                                                val cachedSig = frameHeroPatchSigRef[0]
                                                val activeHeroPatches = if (cachedSig != Long.MIN_VALUE) {
                                                    heroPatchScratchList
                                                } else {
                                                    collectActiveHeroBackdropPatches()
                                                }
                                                val curHeroPatchSig = if (cachedSig != Long.MIN_VALUE) {
                                                    cachedSig
                                                } else {
                                                    com.squartor.reader.ui.glass.computeHeroBackdropPatchSignature(
                                                        activeHeroPatches,
                                                    )
                                                }
                                                val tab0StaticBaseSigForBake = commonRootPreBlurSig * 31L +
                                                    stageVisualInteractionTickState.intValue.toLong()
                                                val isSettledTab0ForPatchSkip = !isTabPagerTransitioningState.value &&
                                                    settledDisplayTabState.intValue == 0 &&
                                                    !isThemeRevealingState.value &&
                                                    chromeState.homeSearchFlipHost.flipProgressState.floatValue <=
                                                        com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                                                val tab0RestBottomStillValidForBake = isSettledTab0ForPatchSkip &&
                                                    heroFreezeCapturing &&
                                                    rootPreBlur.matchesTab0RestBottomCache(tab0StaticBaseSigForBake)
                                                val heroPatchDirty = curHeroPatchSig != rootPreBlur.bakedHeroPatchSignature &&
                                                    !tab0RestBottomStillValidForBake
                                                val fullBlurPx = sharedPreBlurFullResDp.dp.toPx()
                                                val curFolderImportPresenting = chromeState.folderImportPresentingState.value ||
                                                    folderScanPreview != null
                                                val anyMiddleOverlayOpen = chromeState.showAddBookMenuState.value ||
                                                    chromeState.addPopoverPresentingState.value ||
                                                    chromeState.showCreateShelfFromDockState.value ||
                                                    chromeState.shelfSeriesSheetOpenState.value ||
                                                    chromeState.shelfSeriesSheetRenderedState.value ||
                                                    curFolderImportPresenting ||
                                                    chromeState.popoverHostState.entries.isNotEmpty() ||
                                                    chromeState.popoverHostState.panelEntries.isNotEmpty() ||
                                                    rootModalHostState.entries.isNotEmpty() ||
                                                    heroState.audiobookSourceCapsuleAlphaState.floatValue < 0.99f
                                                val blurConfigMatches = rootPreBlur.matchesBlurConfig(
                                                    fullResBlurPx = fullBlurPx,
                                                    downsampleScale = sharedPreBlurDownsampleScale,
                                                )
                                                val needsFullFramePreBlur = anyMiddleOverlayOpen &&
                                                    (!rootPreBlur.isFullFrameBaked || !blurConfigMatches)
                                                if (com.squartor.reader.ui.glass.shouldRunRootSharedPreBlurBake(
                                                        useSharedPreBlur = useSharedPreBlur,
                                                        needRootBackdrop = needRootBackdrop,
                                                        heroFreezeCapturing = heroFreezeCapturing,
                                                        hasBaked = rootPreBlur.hasBaked,
                                                        isFullFrameBaked = rootPreBlur.isFullFrameBaked,
                                                        matchesBlurConfig = blurConfigMatches,
                                                        heroPatchDirty = heroPatchDirty,
                                                        anyMiddleOverlayOpen = anyMiddleOverlayOpen,
                                                    )
                                                ) {
                                                    val isTabTransitioning = isTabPagerTransitioningState.value && !isThemeRevealingState.value
                                                    val homeFlipTPre = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                                                    val isHomeFlipInFlight = !isTabTransitioning &&
                                                        settledDisplayTabState.intValue == 0 &&
                                                        !isThemeRevealingState.value &&
                                                        homeFlipTPre in
                                                            com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                                    val isHomeSearchActiveOrFlipping =
                                                        homeFlipTPre > com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW
                                                    val isSettledTab0 = !isTabTransitioning &&
                                                        settledDisplayTabState.intValue == 0 &&
                                                        !isThemeRevealingState.value &&
                                                        !isHomeSearchActiveOrFlipping
                                                    val isSettledTab2 = !isTabTransitioning &&
                                                        settledDisplayTabState.intValue == 2 &&
                                                        !isThemeRevealingState.value
                                                    val isSettledTab3 = !isTabTransitioning &&
                                                        settledDisplayTabState.intValue == 3 &&
                                                        !isThemeRevealingState.value
                                                    // When a Settings subpage covers Tab 3 with root chrome parked offscreen,
                                                    // NEVER poison `rootPreBlur` with in-subpage modal scrims (e.g. WebView
                                                    // login sheets); those modals already sample Settings' local pre-blur.
                                                    val isSettingsSubPageHiddenChrome = isSettledTab3 &&
                                                        chromeState.settingsSubPageOpenState.value &&
                                                        dockOffscreenSettledState.value
                                                    val isSettingsSubPageTransition = isSettledTab3 &&
                                                        (settingsTransitionRunningState.value || chromeState.settingsSubPageOpenState.value) &&
                                                        !anyMiddleOverlayOpen
                                                    if (isSettingsSubPageHiddenChrome ||
                                                        (isSettingsSubPageTransition && rootPreBlur.hasBaked)
                                                    ) {
                                                        modalOverlayBakeTracker.wasSettingsSubPageActive = true
                                                        return@drawWithContent
                                                    }
                                                    val justExitedSettingsSubPage =
                                                        modalOverlayBakeTracker.wasSettingsSubPageActive &&
                                                            !chromeState.settingsSubPageOpenState.value &&
                                                            !settingsTransitionRunningState.value
                                                    val justClosedMiddleOverlay =
                                                        modalOverlayBakeTracker.wasAnyMiddleOverlayOpen &&
                                                            !anyMiddleOverlayOpen
                                                    modalOverlayBakeTracker.wasSettingsSubPageActive = isSettledTab3 &&
                                                        (chromeState.settingsSubPageOpenState.value || settingsTransitionRunningState.value)
                                                    modalOverlayBakeTracker.wasAnyMiddleOverlayOpen = anyMiddleOverlayOpen
                                                    val stageRefreshTick = stageVisualInteractionTickState.intValue
                                                    if (stageRefreshTick != lastBakedStageRefreshTickRef[0]) {
                                                        lastBakedStageRefreshTickRef[0] = stageRefreshTick
                                                        if (isSettledTab2 ||
                                                            (settledDisplayTabState.intValue == 0 &&
                                                                chromeState.homeSearchFlipHost.isSearchFaceState.value)
                                                        ) {
                                                            rootPreBlur.requestGlassPaneRefresh()
                                                        }
                                                    }
                                                    val rootCoords = rootBackdropCoordsState.value
                                                    val commonSig = commonRootPreBlurSig
                                                    val curSeriesOpen = chromeState.shelfSeriesSheetOpenState.value
                                                    val curSeriesRendered = chromeState.shelfSeriesSheetRenderedState.value
                                                    val curRootModalCount = rootModalHostState.entries.size
                                                    val curPopoverCount = chromeState.popoverHostState.entries.size
                                                    val curPanelCount = chromeState.popoverHostState.panelEntries.size
                                                    val curAddMenuOpen = chromeState.showAddBookMenuState.value ||
                                                        chromeState.addPopoverPresentingState.value
                                                    // While SeriesModal is rendered, the underlying Bookshelf is 100%
                                                    // static and `rootPreBlur` is already full-frame baked; opening or
                                                    // closing an in-Series popover must NEVER trigger a redundant
                                                    // full-screen `rootPreBlur.bakeFrom` + Frame-2 outerBakeVer re-capture!
                                                    val popoverCountTriggersRebake = curPopoverCount != modalOverlayBakeTracker.lastPopoverCount &&
                                                        !curSeriesRendered
                                                    val panelCountTriggersRebake = curPanelCount != modalOverlayBakeTracker.lastPanelCount &&
                                                        !curSeriesRendered
                                                    if ((curSeriesOpen && !modalOverlayBakeTracker.wasSeriesOpen) ||
                                                        (curSeriesRendered && !modalOverlayBakeTracker.wasSeriesRendered) ||
                                                        (curFolderImportPresenting && !modalOverlayBakeTracker.wasFolderImportPresenting) ||
                                                        curRootModalCount != modalOverlayBakeTracker.lastRootModalCount ||
                                                        popoverCountTriggersRebake ||
                                                        panelCountTriggersRebake ||
                                                        (curAddMenuOpen && !modalOverlayBakeTracker.wasAddMenuOpen)
                                                    ) {
                                                        modalOverlayBakeTracker.openGen++
                                                    }
                                                    modalOverlayBakeTracker.wasSeriesOpen = curSeriesOpen
                                                    modalOverlayBakeTracker.wasSeriesRendered = curSeriesRendered
                                                    modalOverlayBakeTracker.wasFolderImportPresenting = curFolderImportPresenting
                                                    modalOverlayBakeTracker.lastRootModalCount = curRootModalCount
                                                    modalOverlayBakeTracker.lastPopoverCount = curPopoverCount
                                                    modalOverlayBakeTracker.lastPanelCount = curPanelCount
                                                    modalOverlayBakeTracker.wasAddMenuOpen = curAddMenuOpen
                                                    val heroPatchOverlay: (DrawScope.() -> Unit)? = if (activeHeroPatches.isNotEmpty()) {
                                                        { drawActiveHeroBackdropPatches(activeHeroPatches, rootCoords) }
                                                    } else {
                                                        null
                                                    }
                                                    when {
                                                        anyMiddleOverlayOpen -> {
                                                            // Freeze static background blur once while SeriesSheet or scrimmed
                                                            // modal/dropdown popover is open (0 re-bakes across spring frames;
                                                            // modalOverlaySig includes `openGen` + `commonSig` so every new
                                                            // open/filter/theme change bakes a fresh Frame-0 blur immediately).
                                                            val isNonFlowingModalPopover = !isSettledTab0 &&
                                                                (curRootModalCount > 0 || curPopoverCount > 0 || curAddMenuOpen)
                                                            val freezeStaticModalBg =
                                                                curSeriesRendered ||
                                                                    curFolderImportPresenting ||
                                                                    chromeState.showCreateShelfFromDockState.value ||
                                                                    isNonFlowingModalPopover
                                                            val modalOverlaySig = ((commonSig * 31L +
                                                                settledDisplayTabState.intValue.toLong() * 131L +
                                                                shelfVisualVersionState.intValue.toLong()) * 31L) +
                                                                modalOverlayBakeTracker.openGen
                                                            val tab0TopReuseSource = if (isSettledTab0 &&
                                                                labWaterfallEnabled &&
                                                                waterfallPreBlur.hasBaked &&
                                                                waterfallPreBlur.matchesBlurConfig(fullBlurPx, sharedPreBlurDownsampleScale)
                                                            ) {
                                                                waterfallPreBlur
                                                            } else {
                                                                null
                                                            }
                                                            rootPreBlur.bakeFrom(
                                                                drawScope = this,
                                                                sourceBackdrop = rootBackdrop,
                                                                fullResBlurPx = fullBlurPx,
                                                                downsampleScale = sharedPreBlurDownsampleScale,
                                                                sourceCoords = rootCoords,
                                                                minBakeIntervalMs = when {
                                                                    heroPatchDirty || needsFullFramePreBlur -> 0L
                                                                    freezeStaticModalBg -> 60_000L
                                                                    isSettledTab0 -> WATERFALL_MIN_BAKE_INTERVAL_MS
                                                                    else -> 48L
                                                                },
                                                                contentSignature = modalOverlaySig,
                                                                heroPatchSignature = curHeroPatchSig,
                                                                bottomBandOverlay = heroPatchOverlay,
                                                                topReuseSource = tab0TopReuseSource,
                                                                topReuseHeightPx = if (tab0TopReuseSource != null) {
                                                                    (rootTopInset + 60.dp).toPx()
                                                                } else {
                                                                    0f
                                                                },
                                                                topReuseFeatherPx = if (tab0TopReuseSource != null) {
                                                                    22.dp.toPx()
                                                                } else {
                                                                    0f
                                                                },
                                                            )
                                                        }
                                                        (isSettledTab0 || isHomeFlipInFlight) &&
                                                            labWaterfallEnabled &&
                                                            waterfallPreBlur.hasBaked &&
                                                            waterfallPreBlur.matchesBlurConfig(fullBlurPx, sharedPreBlurDownsampleScale) -> {
                                                            // Keep Front `在读` top capsules locked to pure live `waterfallPreBlur`
                                                            // throughout T1 vertical sheet glide (0 rising-sheet white bleed!) while
                                                            // `forceRefreshBottom = isHomeFlipInFlight` keeps Bottom Docks refracting
                                                            // the rising Back sheet live on every frame!
                                                            if (isHomeFlipInFlight) {
                                                                modalOverlayBakeTracker.wasHomeFlipping = true
                                                            }
                                                            val staticBottomBaseSig = commonSig * 31L +
                                                                stageVisualInteractionTickState.intValue.toLong()
                                                            val bottomSig = staticBottomBaseSig * 31L +
                                                                curHeroPatchSig
                                                            rootPreBlur.bakeTab0Composite(
                                                                drawScope = this,
                                                                sourceBackdrop = rootBackdrop,
                                                                waterfallSource = waterfallPreBlur,
                                                                fullResBlurPx = fullBlurPx,
                                                                downsampleScale = sharedPreBlurDownsampleScale,
                                                                bottomBandPx = if (chromeState.audiobookDockCompactState.isAudiobookMiniVisibleState.value) {
                                                                    208.dp.toPx()
                                                                } else {
                                                                    188.dp.toPx()
                                                                },
                                                                bottomStripSignature = bottomSig,
                                                                staticBottomBaseSignature = staticBottomBaseSig,
                                                                forceRefreshBottom = isHomeFlipInFlight ||
                                                                    chromeState.isRecentRowInteractingState.value ||
                                                                    heroPatchDirty,
                                                                sourceCoords = rootCoords,
                                                                heroPatchSignature = curHeroPatchSig,
                                                                bottomBandOverlay = heroPatchOverlay,
                                                            )
                                                        }
                                                        (isTabTransitioning || !isSettledTab0 || !labWaterfallEnabled || !waterfallPreBlur.hasBaked) &&
                                                            !chromeState.sharedTopChromeHost.tab1MiniDockFlightActive -> {
                                                            // Continuous 185Hz single-atlas top+bottom dual-band hardware blur across
                                                            // both scrolling and tab slides (zero blur jump on tab landing!);
                                                            // during Stats T1 vertical sheet-deck glide, pace dual-band re-bakes to ~40Hz
                                                            // so the sheet itself runs full 144/185Hz with zero redundant wall replays.
                                                            val statsFlipTNow = chromeState.statsAdaptiveChromeHost.wallFlipProgressState.floatValue
                                                            val statsFlipInFlight = !isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 2 &&
                                                                statsFlipTNow in
                                                                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                                            val statsFlipActive = statsFlipInFlight ||
                                                                (!isTabTransitioning && settledDisplayTabState.intValue == 2 && statsTransitionRunningState.value)
                                                            val statsFlipJustSettled = modalOverlayBakeTracker.wasStatsFlipping && !statsFlipInFlight
                                                            modalOverlayBakeTracker.wasStatsFlipping = statsFlipInFlight
                                                            val statsFocusAnimating = !isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 2 &&
                                                                chromeState.statsAdaptiveChromeHost.focusTransitionActiveState.value
                                                            val statsFocusJustSettled = modalOverlayBakeTracker.wasStatsFocusAnimating && !statsFocusAnimating
                                                            modalOverlayBakeTracker.wasStatsFocusAnimating = statsFocusAnimating
                                                            val homeFlipTNow = chromeState.homeSearchFlipHost.flipProgressState.floatValue
                                                            val homeFlipActive = !isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 0 &&
                                                                homeFlipTNow in
                                                                    com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
                                                            val homeSearchFaceNow = settledDisplayTabState.intValue == 0 &&
                                                                chromeState.homeSearchFlipHost.isSearchFaceState.value
                                                            val homeFlipPastMidpoint = homeFlipActive && homeFlipTNow >= 0.50f
                                                            val homeFlipJustCrossedMidpoint = homeFlipPastMidpoint &&
                                                                !modalOverlayBakeTracker.wasHomeFlipPastMidpoint
                                                            val homeFlipJustSettled = modalOverlayBakeTracker.wasHomeFlipping && !homeFlipActive
                                                            val homeSearchFaceChanged = homeSearchFaceNow != modalOverlayBakeTracker.wasHomeSearchFace
                                                            modalOverlayBakeTracker.wasHomeFlipping = homeFlipActive
                                                            modalOverlayBakeTracker.wasHomeFlipPastMidpoint = homeFlipPastMidpoint
                                                            modalOverlayBakeTracker.wasHomeSearchFace = homeSearchFaceNow
                                                            if (homeFlipJustCrossedMidpoint ||
                                                                homeFlipJustSettled ||
                                                                homeSearchFaceChanged ||
                                                                statsFlipJustSettled ||
                                                                statsFocusJustSettled ||
                                                                justExitedSettingsSubPage ||
                                                                justClosedMiddleOverlay
                                                            ) {
                                                                rootPreBlur.requestGlassPaneRefresh()
                                                            }
                                                            val curTab1StaticRootSig = (commonSig * 31L +
                                                                shelfVisualVersionState.intValue.toLong()) * 31L +
                                                                stageVisualInteractionTickState.intValue.toLong()
                                                            val tab1StaticSigChanged = !isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 1 &&
                                                                lastTab1StaticIdleRootSigRef[0] != curTab1StaticRootSig
                                                            val isTab1StaticIdleNow = !isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 1 &&
                                                                com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode !=
                                                                    com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                                                                !AppInteractionQuietGate.isInteractionBusy() &&
                                                                !shelfTransitionRunningState.value &&
                                                                !tab1StaticSigChanged &&
                                                                rootPreBlur.bakedLayerHardwarePromoted
                                                            val dualBandsPrevBakeVer = rootPreBlur.bakeVersion
                                                            rootPreBlur.bakeDualBands(
                                                                drawScope = this,
                                                                sourceBackdrop = rootBackdrop,
                                                                fullResBlurPx = fullBlurPx,
                                                                downsampleScale = sharedPreBlurDownsampleScale,
                                                                topBandPx = if (!isTabTransitioning &&
                                                                    (
                                                                        settledDisplayTabState.intValue == 1 ||
                                                                            (settledDisplayTabState.intValue == 0 &&
                                                                                (chromeState.homeSearchFlipHost.isSearchFaceState.value || homeFlipPastMidpoint))
                                                                        )
                                                                ) {
                                                                    224.dp.toPx()
                                                                } else {
                                                                    156.dp.toPx()
                                                                },
                                                                bottomBandPx = if (chromeState.audiobookDockCompactState.isAudiobookMiniVisibleState.value) {
                                                                    208.dp.toPx()
                                                                } else {
                                                                    188.dp.toPx()
                                                                },
                                                                sourceCoords = rootCoords,
                                                                skipBlurForFastSlide = false,
                                                                minBakeIntervalMs = when {
                                                                    heroPatchDirty ||
                                                                        tab1StaticSigChanged ||
                                                                        homeFlipJustCrossedMidpoint ||
                                                                        homeFlipJustSettled ||
                                                                        homeSearchFaceChanged ||
                                                                        statsFlipJustSettled ||
                                                                        statsFocusJustSettled ||
                                                                        justExitedSettingsSubPage ||
                                                                        justClosedMiddleOverlay -> 0L
                                                                    isTab1StaticIdleNow -> 60_000L
                                                                    homeFlipActive || isTabTransitioning -> 48L
                                                                    statsFlipActive || statsFocusAnimating -> 32L
                                                                    else -> if (com.squartor.reader.ui.glass.RenderPerfLabState.throttlePreBlurDuringScroll) {
                                                                        52L
                                                                    } else {
                                                                        28L
                                                                    }
                                                                },
                                                                topBandSourceLayerOverride = if (statsFlipInFlight) {
                                                                    chromeState.statsAdaptiveChromeHost.frontFaceSnapshotLayer
                                                                } else {
                                                                    null
                                                                },
                                                                heroPatchSignature = curHeroPatchSig,
                                                                bottomBandOverlay = heroPatchOverlay,
                                                            )
                                                            if (!isTabTransitioning &&
                                                                settledDisplayTabState.intValue == 1 &&
                                                                rootPreBlur.bakeVersion != dualBandsPrevBakeVer
                                                            ) {
                                                                lastTab1StaticIdleRootSigRef[0] = curTab1StaticRootSig
                                                            }
                                                        }
                                                        else -> {
                                                            rootPreBlur.bakeFrom(
                                                                drawScope = this,
                                                                sourceBackdrop = rootBackdrop,
                                                                fullResBlurPx = fullBlurPx,
                                                                downsampleScale = sharedPreBlurDownsampleScale,
                                                                sourceCoords = rootCoords,
                                                                heroPatchSignature = curHeroPatchSig,
                                                                bottomBandOverlay = heroPatchOverlay,
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                        ambientBackground = {
                                            MainSharedTopWaterfallAmbientProducer(
                                                displayTabBooks = displayTabBooks,
                                                palette = palette,
                                                style = displayTabStyle,
                                                useSharedPreBlur = useSharedPreBlur,
                                                sharedPreBlurFullResDp = sharedPreBlurFullResDp,
                                                sharedPreBlurDownsampleScale = sharedPreBlurDownsampleScale,
                                                sharedWaterfallVitroBackdrop = sharedWaterfallVitroBackdrop,
                                                sharedWaterfallLayer = sharedWaterfallLayer,
                                                sharedWaterfallCoordsState = sharedWaterfallCoordsState,
                                                waterfallPreBlur = waterfallPreBlur,
                                                waterfallSlideLayer = waterfallSlideLayer,
                                                waterfallSlideCache = waterfallSlideCache,
                                                tabCoord = tabCoord,
                                                ambientGlowColorsState = themeBundle.ambientGlowColorsState,
                                                sharedFlowSecondsState = sharedFlowSecondsState,
                                                showSharedTopWaterfallState = showSharedTopWaterfallState,
                                                readerFullyOpaqueState = readerFullyOpaqueState,
                                                retainedReaderBookIdState = heroState.retainedReaderBookIdState,
                                                isDetailActiveProvider = {
                                                    val dh = chromeState.homeSearchFlipHost
                                                    dh.detailPageOverlayContentState.value != null ||
                                                        dh.standaloneDetailLaunchState.value != null ||
                                                        dh.detailHeroBookIdState.value != null ||
                                                        dh.retiringDetailFlights.isNotEmpty()
                                                },
                                                isThemeRevealingState = isThemeRevealingState,
                                                onForceRefreshTab0LayerCache = {
                                                    tabLayerCaches[0].dirtyRevision++
                                                    tabLayerCaches[0].bitmap = null
                                                },
                                            )
                                        },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .nestedScroll(audiobookScrollCompactConnection),
                                        ) {
                                            MainTabsStageContent(
                                                viewModel = viewModel,
                                                palette = palette,
                                                style = displayTabStyle,
                                                shelves = shelves,
                                                fonts = fonts,
                                                cloudSync = cloudSync,
                                                storageStats = storageStats,
                                                isSyncing = isSyncing,
                                                syncFeedbackMessage = syncFeedbackMessage,
                                                displayTabBooks = displayTabBooks,
                                                recentImportArrival = recentImportArrival,
                                                isBooksLoading = isBooksLoading,
                                                todaySeconds = frozenSnapshot.todaySeconds,
                                                weekSeconds = frozenSnapshot.weekSeconds,
                                                monthSeconds = frozenSnapshot.monthSeconds,
                                                weekDailySeconds = frozenSnapshot.weekDailySeconds,
                                                displayTabDailyTotals = displayTabDailyTotals,
                                                displayTabStats = displayTabStats,
                                                readerFullyOpaque = false,
                                                readerFullyOpaqueState = readerFullyOpaqueState,
                                                isHomeWaterfallActiveState = isHomeWaterfallActiveState,
                                                pageLayers = pageLayers,
                                                tabLayerCaches = tabLayerCaches,
                                                selectedTabState = selectedTabState,
                                                settledDisplayTabState = settledDisplayTabState,
                                                prewarmTabTargetState = prewarmTabTargetState,
                                                prewarmPassState = prewarmPassState,
                                                captureSnapshotTabTargetState = captureSnapshotTabTargetState,
                                                isTabPagerTransitioningState = isTabPagerTransitioningState,
                                                activeTransitionPreparingState = tabCoord.preparingState,
                                                activeTransitionSlidingState = tabCoord.isSlidingState,
                                                activeTransitionFromTabState = tabCoord.fromTabState,
                                                activeTransitionToTabState = tabCoord.toTabState,
                                                activeTransitionProgress = tabCoord.progress,
                                                stageVisualInteractionTickState = stageVisualInteractionTickState,
                                                shelfVisualVersionState = shelfVisualVersionState,
                                                settingsVisualVersionState = settingsVisualVersionState,
                                                shelfTransitionRunningState = shelfTransitionRunningState,
                                                statsTransitionRunningState = statsTransitionRunningState,
                                                settingsTransitionRunningState = settingsTransitionRunningState,
                                                isRecentRowInteractingState = chromeState.isRecentRowInteractingState,
                                                tabEpochProviderRef = tabEpochProviderRef,
                                                liveTabEpochProviderRef = liveTabEpochProviderRef,
                                                tabTransitionCoordinator = tabCoord,
                                                isThemeRevealingState = isThemeRevealingState,
                                                showAddBookMenuState = chromeState.showAddBookMenuState,
                                                addPopoverPresentingState = chromeState.addPopoverPresentingState,
                                                showCreateShelfFromDockState = chromeState.showCreateShelfFromDockState,
                                                showStatsDetailState = chromeState.showStatsDetailState,
                                                showImportPageState = chromeState.showImportPageState,
                                                launchedFromSeriesSheetState = heroState.launchedFromSeriesSheetState,
                                                retainedReaderBookIdState = heroState.retainedReaderBookIdState,
                                                activeReaderBookIdState = heroState.activeReaderBookIdState,
                                                shelfEnterBatchTokenState = chromeState.shelfEnterBatchTokenState,
                                                shelfSelectionModeState = chromeState.shelfSelectionModeState,
                                                shelfBatchAllSelectedState = chromeState.shelfBatchAllSelectedState,
                                                shelfBatchHasSelectionState = chromeState.shelfBatchHasSelectionState,
                                                shelfBatchSingleSelectedState = chromeState.shelfBatchSingleSelectedState,
                                                shelfBatchDeleteArmedState = chromeState.shelfBatchDeleteArmedState,
                                                shelfBatchActionsState = chromeState.shelfBatchActionsState,
                                                shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
                                                shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
                                                shelfDismissSeriesRef = chromeState.shelfDismissSeriesRef,
                                                shelfBookBoundsResolverState = heroState.shelfBookBoundsResolverState,
                                                shelfClosingAlphaResolverState = heroState.shelfClosingAlphaResolverState,
                                                shelfSlotRestingAlphaResolverState = heroState.shelfSlotRestingAlphaResolverState,
                                                shelfClipBoundsResolverState = heroState.shelfClipBoundsResolverState,
                                                shelfSeriesLeadBookResolverState = heroState.shelfSeriesLeadBookResolverState,
                                                shelfIsGrid3State = heroState.shelfIsGrid3State,
                                                settingsSubPageOpenState = chromeState.settingsSubPageOpenState,
                                                sharedFlowSecondsState = sharedFlowSecondsState,
                                                homeTabBackdrop = homeTabBackdrop,
                                                shelfTabBackdrop = shelfTabBackdrop,
                                                tab1SuspendChromeBlurState = tab1SuspendChromeBlurState,
                                                statsTabBackdrop = statsTabBackdrop,
                                                settingsTabBackdrop = settingsTabBackdrop,
                                                stableOpenBook = heroState.stableOpenBook,
                                                stableOpenAnnotation = heroState.stableOpenAnnotation,
                                                stableToggleBrightness = themeBundle.stableToggleBrightness,
                                                onPickBookFiles = onPickBookFiles,
                                                onPickBookFolder = onPickBookFolder,
                                                onPickFontFile = onPickFontFile,
                                                onSaveImageToGallery = onSaveImageToGallery,
                                                isStartupPrewarmReady = isStartupPrewarmReady,
                                                isRobolectric = isRobolectric,
                                                coldSplashPrebakeDoneState = coldSplashPrebakeDoneState,
                                            )
                                        }

                                        // 切页滑动舞台置于 rootBackdrop 内部：让顶栏胶囊、筛选栏与底部 Dock 在切页每一帧都实时折射真实滑动页面
                                        MainTabSlideOverlayLayer(
                                            pageLayers = pageLayers,
                                            tabLayerCaches = tabLayerCaches,
                                            tabCoord = tabCoord,
                                            tabEpochProviderRef = tabEpochProviderRef,
                                            waterfallSlideLayer = waterfallSlideLayer,
                                            waterfallSlideCache = waterfallSlideCache,
                                            showSharedTopWaterfallState = showSharedTopWaterfallState,
                                            isThemeRevealingState = isThemeRevealingState,
                                            palette = palette,
                                        )

                                        // iOS 26 顶边与底边内容软边缘渐隐（置于 rootBackdrop 内部，均使用常假不透明状态，
                                        // 保证阅读器覆盖期间若触发 heroUnifiedSharpLayer 重录，退场定格底幕始终包含完整冷黑/亮白边缘渐隐，绝不消失后闪现）
                                        val edgeVeilNeverOpaqueState = remember { mutableStateOf(false) }
                                        MainUnifiedStatusBarEdgeVeilHost(
                                            palette = palette,
                                            isLight = isLight,
                                            tabCoord = tabCoord,
                                            statsAdaptiveChromeHost = chromeState.statsAdaptiveChromeHost,
                                            readerFullyOpaqueState = edgeVeilNeverOpaqueState,
                                            showStatsDetailState = chromeState.showStatsDetailState,
                                            showImportPageState = chromeState.showImportPageState,
                                            settingsSubPageOpenState = chromeState.settingsSubPageOpenState,
                                            sharedTopChromeHost = chromeState.sharedTopChromeHost,
                                            homeSearchFlipHost = chromeState.homeSearchFlipHost,
                                            modifier = Modifier.align(Alignment.TopCenter),
                                        )

                                        // iOS 26 列表场景底边内容渐隐（置于 rootBackdrop 内部，位于 Dock 下方，全屏海报墙自动为 0）
                                        MainListBottomScrollEdgeFadeHost(
                                            palette = palette,
                                            isLight = isLight,
                                            tabCoord = tabCoord,
                                            statsAdaptiveChromeHost = chromeState.statsAdaptiveChromeHost,
                                            hideDockState = hideDockState,
                                            readerFullyOpaqueState = edgeVeilNeverOpaqueState,
                                            showStatsDetailState = chromeState.showStatsDetailState,
                                            showImportPageState = chromeState.showImportPageState,
                                            settingsSubPageOpenState = chromeState.settingsSubPageOpenState,
                                            homeSearchFlipHost = chromeState.homeSearchFlipHost,
                                            sharedTopChromeHost = chromeState.sharedTopChromeHost,
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                        )
                                    }
                                },
                                chromeAndSubpagesContent = {
                                    MainChromeAndSubpagesHost(
                                        viewModel = viewModel,
                                        chromeState = chromeState,
                                        heroState = heroState,
                                        style = displayTabStyle,
                                        palette = palette,
                                        isLight = isLight,
                                        needRootBackdrop = needRootBackdrop,
                                        rootBackdrop = rootBackdrop,
                                        activeDockBackdrop = activeDockBackdrop,
                                        shelves = shelves,
                                        displayTabBooks = displayTabBooks,
                                        displayTabDailyTotals = displayTabDailyTotals,
                                        displayTabStats = displayTabStats,
                                        importActivity = importActivity,
                                        importInProgress = importInProgress,
                                        importProgress = importProgress,
                                        importJustCompleted = importJustCompleted,
                                        errorMessage = errorMessage,
                                        hideDockState = hideDockState,
                                        dockOffscreenSettledState = dockOffscreenSettledState,
                                        stableOpenBook = heroState.stableOpenBook,
                                        onPickBookFiles = onPickBookFiles,
                                        onPickBookFolder = onPickBookFolder,
                                        folderScanPreview = folderScanPreview,
                                        onConfirmFolderImport = onConfirmFolderImport,
                                        renderTopChromeAndSubpages = true,
                                        renderBottomDocksAndPopovers = false,
                                    )
                                },
                            )

                            // 在线漫画详情页槽位（zIndex = 65f）：位于统一模糊景深容器之上、底部真实物理浮层 Dock (66f) 之下，
                            // 使底排书卡 100% 实心完整从主 Dock / Mini-Dock 背后自然滑出，同时 Dock 顺势下滑让位，零透洞、零裁切、零突变！
                            val detailIosPushParallaxProvider = remember(heroState) {
                                {
                                    val hasRetainedReader = heroState.retainedReaderBookIdState.value != null
                                    val launchRect = heroState.launchSourceRectState.value
                                    val isIosPush = hasRetainedReader &&
                                        (launchRect == null || launchRect.width < 8f || launchRect.height < 8f) &&
                                        heroState.launchSlotKindState.value != com.squartor.reader.ui.glass.HeroLandingSlotKind.AnnotationCard &&
                                        !heroState.isFadeClosingToDetailState.value
                                    if (isIosPush) {
                                        heroState.heroExpandX.value.coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                }
                            }
                            MainOnlineComicDetailSlot(
                                homeSearchFlipHost = chromeState.homeSearchFlipHost,
                                heroState = heroState,
                                palette = palette,
                                libraryBooks = books,
                                availableShelves = shelves,
                                selectedTabState = chromeState.selectedTabState,
                                readerFullyOpaqueState = readerFullyOpaqueState,
                                iosPushParallaxProgressProvider = detailIosPushParallaxProvider,
                            )

                            // 真实物理前置底部 Dock (z=66f) + Popover 叠加宿主 (z=69f)：严格高于 Detail (65f)、低于阅读器 Hero (70f)，
                            // 同步直读 activeDetailHeroProgressProvider（0 帧延迟），且与上方舞台共享 LocalDockOffscreenHiddenState！
                            val heroDockRetreatDepthProvider = remember(chromeState.homeSearchFlipHost, heroState) {
                                {
                                    val detailHost = chromeState.homeSearchFlipHost
                                    val hasOpenDetail = detailHost.detailPageOverlayContentState.value != null ||
                                        detailHost.standaloneDetailLaunchState.value != null
                                    val primaryDetailDepth = if (hasOpenDetail) {
                                        (detailHost.activeDetailHeroProgressProvider?.invoke()
                                            ?: detailHost.detailHeroBackdropDepthState.floatValue).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    var retiringDetailDepth = 0f
                                    val retiringDetails = detailHost.retiringDetailFlights
                                    for (i in retiringDetails.indices) {
                                        val d = retiringDetails[i].progress.value.coerceIn(0f, 1f)
                                        if (d > retiringDetailDepth) retiringDetailDepth = d
                                    }
                                    val readerDepth = if (heroState.retainedReaderBookIdState.value != null) {
                                        ((heroState.heroExpandX.value + heroState.heroExpandY.value) * 0.5f).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    var retiringReaderDepth = 0f
                                    val retiringReaders = heroState.retiringHeroFlights
                                    for (i in retiringReaders.indices) {
                                        val d = retiringReaders[i].backdropDepth.value.coerceIn(0f, 1f)
                                        if (d > retiringReaderDepth) retiringReaderDepth = d
                                    }
                                    // Annotation Zoom drives its own dedicated physical ease-out dock retreat spring
                                    // inside MainSubpagesAndDockLayer so its underdamped close spring (dampingRatio=0.72f)
                                    // never compresses the 176dp dock rise into a stiff 45ms hard-clamped slam.
                                    maxOf(primaryDetailDepth, retiringDetailDepth, readerDepth, retiringReaderDepth).coerceIn(0f, 1f)
                                }
                            }
                            val heroOverlayOpenTargetProvider = remember(chromeState.homeSearchFlipHost, heroState) {
                                {
                                    val detailHost = chromeState.homeSearchFlipHost
                                    val detailOpeningOrOpen = (
                                        detailHost.detailPageOverlayContentState.value != null ||
                                            detailHost.standaloneDetailLaunchState.value != null
                                        ) && detailHost.detailPageBackEnabledState.value
                                    val readerOpeningOrOpen = heroState.activeReaderBookIdState.value != null
                                    detailOpeningOrOpen || readerOpeningOrOpen
                                }
                            }
                            MainChromeAndSubpagesHost(
                                viewModel = viewModel,
                                chromeState = chromeState,
                                heroState = heroState,
                                style = displayTabStyle,
                                palette = palette,
                                isLight = isLight,
                                needRootBackdrop = needRootBackdrop,
                                rootBackdrop = rootBackdrop,
                                activeDockBackdrop = activeDockBackdrop,
                                shelves = shelves,
                                displayTabBooks = displayTabBooks,
                                displayTabDailyTotals = displayTabDailyTotals,
                                displayTabStats = displayTabStats,
                                importActivity = importActivity,
                                importInProgress = importInProgress,
                                importProgress = importProgress,
                                importJustCompleted = importJustCompleted,
                                errorMessage = errorMessage,
                                hideDockState = hideDockState,
                                dockOffscreenSettledState = dockOffscreenSettledState,
                                stableOpenBook = heroState.stableOpenBook,
                                onPickBookFiles = onPickBookFiles,
                                onPickBookFolder = onPickBookFolder,
                                folderScanPreview = folderScanPreview,
                                onConfirmFolderImport = onConfirmFolderImport,
                                renderTopChromeAndSubpages = false,
                                renderBottomDocksAndPopovers = true,
                                heroDockRetreatDepthProvider = heroDockRetreatDepthProvider,
                                heroOverlayOpenTargetProvider = heroOverlayOpenTargetProvider,
                                isHeroDockFreezeActiveProvider = isHeroBackdropFreezeActive,
                                dockBackdropVersionProvider = {
                                    val baseVer = if (useSharedPreBlur) rootPreBlur.bakeVersion else directFreezeBackdropVersionRef[0]
                                    baseVer * 31L + subpageHeroBackdropVersionRef[0]
                                },
                            )

                            // 书架系列合集一镜到底浮层（z=67.5f：高于统一 3 级高斯模糊景深容器与底部 Dock (66f)，
                            // 与标注页书卡展开浮层 (68f) 同源引擎，低于 Popover 宿主 (69f) 与阅读器 Hero (70f)）
                            MainShelfSeriesModalSlot(
                                sharedTopChromeHost = chromeState.sharedTopChromeHost,
                                shelfSeriesSheetOpenState = chromeState.shelfSeriesSheetOpenState,
                                shelfSeriesSheetRenderedState = chromeState.shelfSeriesSheetRenderedState,
                            )

                            // 标注页 App Store Today 风格一镜到底书卡展开浮层（z=68f：高于统一模糊景深容器与底部 Dock (66f)，
                            // 低于 Popover 宿主 (69f) 与阅读器 Hero (70f)）
                            MainStatsAnnotationsZoomModalSlot(
                                sharedTopChromeHost = chromeState.sharedTopChromeHost,
                            )
                        }

                        // Reader Hero Overlay: z=65.5f (> Detail 65f, < Dock/Mini-Dock 66f) so Reader covers
                        // glide cleanly behind the sliding Dock/Mini-Dock 1:1 with Online Detail; stays at
                        // z=70f (> SeriesModal 67.5f, AnnotationsZoomModal 68f & Popover 69f) when launched
                        // from an AnnotationCard or Shelf Series Modal.
                        val launchSlotKind = heroState.launchSlotKindState.value
                        val readerHeroZIndex = if (
                            launchSlotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.AnnotationCard ||
                            launchSlotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.SeriesGrid ||
                            launchSlotKind == com.squartor.reader.ui.glass.HeroLandingSlotKind.SeriesList ||
                            heroState.launchedFromSeriesSheetState.value
                        ) {
                            70f
                        } else {
                            65.5f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(readerHeroZIndex),
                        ) {
                            MainReaderHeroOverlayHost(
                                viewModel = viewModel,
                                heroState = heroState,
                                chromeState = chromeState,
                                tabCoord = tabCoord,
                                books = books,
                                style = style,
                                glassReadingStyle = glassReadingStyle,
                                palette = palette,
                                isLight = isLight,
                                dynamicSeed = themeBundle.dynamicSeed,
                                rootDensity = rootDensity,
                                context = context,
                                isRobolectric = isRobolectric,
                                readyForInitialPrewarm = startupPreload.readyForInitialPrewarm,
                                ambientHeroBook = themeBundle.ambientHeroBook,
                                isThemeRevealingState = isThemeRevealingState,
                                isTabPagerTransitioningState = isTabPagerTransitioningState,
                                resolveRootSizePx = { resolveRootSizePx() },
                                onSaveImageToGallery = onSaveImageToGallery,
                                onPickFontFile = onPickFontFile,
                            )
                        }

                        // Reader-launched Online Comic Detail Overlay (z=88f, ABOVE Reader!)
                        // Morphs directly from ReaderBookInfoSheet + Hero cover, and pressing Back returns cleanly to Reader!
                        MainReaderComicDetailOverlaySlot(
                            homeSearchFlipHost = chromeState.homeSearchFlipHost,
                            palette = palette,
                            libraryBooks = books,
                            availableShelves = shelves,
                            selectedTabState = selectedTabState,
                            onDismissReaderForTagSearch = {
                                heroState.suppressCloseHeroOnceState.value = true
                                val dismissCb = chromeState.homeSearchFlipHost.onDismissOpenReaderForTagSearch
                                if (dismissCb != null) {
                                    dismissCb()
                                } else {
                                    val openId = heroState.activeReaderBookIdState.value
                                    if (openId != null) {
                                        viewModel.closeActiveBook(openId)
                                        heroState.activeReaderBookIdState.value = null
                                    }
                                }
                                chromeState.shelfSeriesSheetOpenState.value = false
                                chromeState.showStatsDetailState.value = false
                            },
                        )
                    }
                }

                // zIndex order preserved 100%: Pager -> Top/Dock -> MiniBar (72f) -> RootModal (85f) -> AudiobookOverlay (92f) -> ThemeReveal -> Splash
                if (com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED) {
                    MainGlobalAudiobookMiniBarHost(
                        viewModel = viewModel,
                        activeBook = null,
                        activeBookState = activeBookState,
                        retainedReaderBookIdState = heroState.retainedReaderBookIdState,
                        palette = palette,
                        chromeState = chromeState,
                        sourceCapsuleAlphaState = heroState.audiobookSourceCapsuleAlphaState,
                        backdrop = activeRootGlassBackdrop,
                        onCoverBoundsChanged = { heroState.audiobookAnchorCoverBoundsState.value = it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(72f),
                    )
                }
                }
                RootModalOverlayHost(
                    hostState = rootModalHostState,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(85f),
                )
                if (com.squartor.reader.data.SQUARTOR_AUDIOBOOK_FEATURE_ENABLED) {
                    MainAudiobookFullScreenHost(
                        viewModel = viewModel,
                        activeBook = null,
                        activeBookState = activeBookState,
                        heroState = heroState,
                        palette = palette,
                        activeRootGlassBackdrop = activeRootGlassBackdrop,
                        modifier = Modifier.zIndex(92f),
                    )
                }
                MainThemeCircularRevealOverlay(revealState = revealState)
                com.squartor.reader.ui.glass.RenderPerfFpsHudOverlay(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(98f),
                )
            }
            }
        }
    }
}
