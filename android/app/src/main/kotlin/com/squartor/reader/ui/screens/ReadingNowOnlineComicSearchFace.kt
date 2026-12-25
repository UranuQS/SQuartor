package com.squartor.reader.ui.screens

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingNowOnlineComicSearchFace(
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    onOpenBook: (BookEntry, Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val flipHost = LocalHomeSearchFlipHost.current
    val readingStyle = LocalReadingStyle.current
    val repo = remember(context) { VeneraSourceRepository.getInstance(context) }

    // CRITICAL: Do NOT sample `LocalVitroBackdrop.current` here — `ReadingNowScreen` overrides it with Tab 0's
    // front-face diagonal waterfall! Use the Comic face's own `popoverBackdrop` (wrapping Layer 1 + Layer 2)
    // so popovers refract ONLY the Comic face with ZERO front-waterfall bleed-through!
    val localWallBackdrop = rememberGlassSceneBackdrop()
    val popoverBackdrop = rememberGlassSceneBackdrop()
    // CRITICAL: Keep as State (do NOT delegate `by`) so toggling flip state NEVER recomposes this
    // 2595-line composable on Frame 1 or settle; read `.value` strictly inside draw phase / fallback.
    val isFlippingNowState = remember(flipHost) {
        derivedStateOf {
            flipHost != null && flipHost.flipProgressState.floatValue in
                com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    val sharedTopChromeHostTop = com.squartor.reader.LocalSharedTopChromeHost.current
    var categoryPanelPresenting by remember { mutableStateOf(false) }
    var pageJumpPopoverPresenting by remember { mutableStateOf(false) }

    LaunchedEffect(repo) {
        repo.seedBuiltinSourcesIfNeeded()
    }

    val allSources by repo.sources.collectAsState()
    val enabledSources = remember(allSources) { allSources.filter { it.enabled && it.hasSearch } }
    val browseMode = flipHost?.browseModeState?.value ?: OnlineBrowseMode.Comic
    val viewMode = flipHost?.viewModeState?.value ?: OnlineComicViewMode.Grid3
    val searchExpanded = flipHost?.searchExpandedState?.value == true
    val searchQuery = flipHost?.searchQueryState?.value ?: ""
    val isReaderOpen = flipHost?.isReaderOpenState?.value == true

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val dockBottom = computeMainDockBottomDp(navBottom)
    val dockPillTopFromBottom = dockBottom + 62.dp + 12.dp + 44.dp

    val canvasBg = palette.unifiedCanvasBackground
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val accentOnGlass = if (palette.isLight) palette.accentText else palette.primarySoft
    val ctaInk = if (palette.isLight) lerpColor(palette.primary, Color.Black, 0.24f) else palette.primarySoft
    val isDark = !palette.isLight

    var selectedSourceKey by remember { mutableStateOf<String?>(loadSavedComicSourceKey(context)) }
    var searchHistory by remember { mutableStateOf(loadOnlineSearchHistory(context)) }
    LaunchedEffect(context) {
        OnlineBrowsePrefsSyncBus.version.collect { ver ->
            if (ver > 0L) {
                val syncedSourceKey = loadSavedComicSourceKey(context)
                if (!syncedSourceKey.isNullOrBlank() && syncedSourceKey != selectedSourceKey) {
                    selectedSourceKey = syncedSourceKey
                }
                val syncedHistory = loadOnlineSearchHistory(context)
                if (syncedHistory != searchHistory) {
                    searchHistory = syncedHistory
                }
            }
        }
    }
    var activeComicLaunch by remember { mutableStateOf<ActiveOnlineComicLaunch?>(null) }
    // Draw-phase-only airborne slot state (1:1 LocalHeroBookSlotAlpha for local books):
    // NEVER read in composition so Open landing, Close Frame 0, and Close flight cause ZERO
    // ReadingNowOnlineComicSearchFace recompositions and ZERO heroUnifiedSharpLayer FBO dirtying!
    val localHeroAirborneKeyState = remember { mutableStateOf<String?>(null) }
    val heroAirborneKeyState = flipHost?.heroAirborneOnlineComicKeyState ?: localHeroAirborneKeyState
    val heroSlotAlphaProvider: (String) -> Float = remember(flipHost) {
        { comicKey ->
            val suppressRetiring = flipHost?.suppressRetiringHideDuringFreezeRef?.get(0) == true
            val airborne = heroAirborneKeyState.value == comicKey ||
                (!suppressRetiring && flipHost?.retiringDetailFlights?.any { it.summaryKey == comicKey } == true)
            if (airborne) 0f else 1f
        }
    }
    // Plain non-State live cover bounds registry (ZERO recomposition on scroll) so closing Hero
    // flights track scrolled grid/list cells pixel-for-pixel at 144Hz.
    val liveComicCoverRects = remember { java.util.HashMap<String, Pair<Any, Rect>>() }
    val activeFeedScrollCheckRef = remember { arrayOf<(() -> Boolean)?>(null) }
    DisposableEffect(flipHost) {
        val rectResolver: (String) -> Rect? = { key ->
            if (flipHost?.isSearchFaceState?.value != true) {
                null
            } else {
                val fromCoords = flipHost.liveOnlineCoverCoords[key]?.second
                    ?.takeIf { it.isAttached }
                    ?.unclippedVisibleBoundsInRoot()
                    ?.takeUnless { it.isEmpty }
                (fromCoords ?: liveComicCoverRects[key]?.second)?.takeIf {
                    it.width >= 8f &&
                        it.height >= 8f &&
                        it.right > -4f &&
                        it.left < 5000f &&
                        it.bottom > -4f &&
                        it.top < 5000f
                }
            }
        }
        val scrollChecker: () -> Boolean = {
            flipHost?.isSearchFaceState?.value == true && activeFeedScrollCheckRef[0]?.invoke() == true
        }
        flipHost?.liveComicCoverRectResolver = rectResolver
        flipHost?.isUnderlyingComicFeedScrolling = scrollChecker
        onDispose {
            if (flipHost?.liveComicCoverRectResolver === rectResolver) {
                flipHost.liveComicCoverRectResolver = null
            }
            if (flipHost?.isUnderlyingComicFeedScrolling === scrollChecker) {
                flipHost.isUnderlyingComicFeedScrolling = null
            }
        }
    }

    val latestWindowSizeState = androidx.compose.runtime.rememberUpdatedState(androidx.compose.ui.platform.LocalWindowInfo.current.containerSize)
    val latestPaletteState = androidx.compose.runtime.rememberUpdatedState(palette)
    val latestReadingStyleState = androidx.compose.runtime.rememberUpdatedState(readingStyle)
    val latestTopInsetState = androidx.compose.runtime.rememberUpdatedState(topInset)
    val latestLibraryBooksState = androidx.compose.runtime.rememberUpdatedState(libraryBooks)

    fun launchOnlineComicDetail(rawLaunch: ActiveOnlineComicLaunch) {
        val nextKey = "${rawLaunch.summary.sourceKey}::${rawLaunch.summary.id}"
        // Pre-warm the tiny 72px header blur & full GPU waterfall backdrop + static wave immediately
        // on Frame 0 BEFORE Detail composes/measures so brand-new cold books hit HardwareBitmaps on Draw Frame 1!
        rawLaunch.initialCoverBitmap?.takeIf { !it.isRecycled }?.let { prewarmBmp ->
            val winSz = latestWindowSizeState.value
            if (winSz.width > 0 && winSz.height > 0) {
                val pal = latestPaletteState.value
                val st = latestReadingStyleState.value
                val topIn = latestTopInsetState.value
                val winWDp = with(density) { winSz.width.toDp() }
                val winHDp = with(density) { winSz.height.toDp() }
                val coverWDp = (winWDp * 0.347f).coerceIn(126.dp, 144.dp)
                val metrics = computeDetailLayout1HeaderMetrics(
                    windowHeightDp = winHDp,
                    topInset = topIn,
                    heroCoverWidthDp = coverWDp,
                )
                val backdropMetrics = computeDetailBackdropAndWaveMetrics(
                    windowHeightDp = winHDp,
                    headerMetrics = metrics,
                    heroCoverWidthDp = coverWDp,
                )
                val fixedH = backdropMetrics.fixedBackdropHeightDp
                val meltStartYDp = backdropMetrics.meltStartYDp
                val floorEndYDp = backdropMetrics.floorEndYDp
                val waveLayerHDp = backdropMetrics.waveCurtainHeightDp
                val matchedShelfBook = rawLaunch.sourceBookId?.let { srcId ->
                    latestLibraryBooksState.value.firstOrNull { it.id == srcId }
                        ?: flipHost?.activeTransientOnlineBookState?.value?.takeIf { it.id == srcId }
                        ?: flipHost?.recentTransientBooksState?.value?.firstOrNull { it.id == srcId }
                } ?: latestLibraryBooksState.value.firstOrNull { b ->
                    if (rawLaunch.novelSummary != null) {
                        val m = b.remoteNovelMeta
                        m != null && m.sourceUrl == rawLaunch.summary.sourceKey && m.bookUrl == rawLaunch.summary.id
                    } else {
                        val m = b.remoteComicMeta
                        m != null && m.sourceKey == rawLaunch.summary.sourceKey && m.comicId == rawLaunch.summary.id
                    }
                }
                val shelfSeedColor = com.squartor.reader.ui.glass.CoverAssetCache.getExtractedCoverColor(matchedShelfBook)
                val rawColor = OnlineComicCoverAccentCache.peekOrSeed(nextKey, shelfSeedColor, prewarmBmp)
                    ?: if (prewarmBmp.config != android.graphics.Bitmap.Config.HARDWARE) {
                        com.squartor.reader.ui.glass.CoverAssetCache.extractVibrantColorPair(prewarmBmp)?.first?.also { extracted ->
                            OnlineComicCoverAccentCache.seed(nextKey, extracted)
                            OnlineComicCoverAccentCache.seedByBitmap(prewarmBmp, extracted)
                        }
                    } else {
                        null
                    }
                val seedColor = resolveOnlineComicAccentTokens(rawColor, pal).primarySolidBg
                com.squartor.reader.ui.glass.prewarmDetailWaterfallBackdrop(
                    coverBitmap = prewarmBmp,
                    widthPx = winSz.width,
                    heightPx = with(density) { fixedH.roundToPx() },
                    waveAnchorPx = with(density) { metrics.waterfallBackdropHeightDp.toPx() },
                    density = density.density,
                    seedColor = seedColor,
                    canvasBg = pal.unifiedCanvasBackground,
                    isLight = pal.isLight,
                    filterMode = st.activeWaterfallFilter(pal.isLight),
                    glassBlurLevel = st.glassBlurLevel,
                    waveLayerHeightPx = with(density) { waveLayerHDp.roundToPx() },
                    meltStartYPx = with(density) { meltStartYDp.toPx() },
                    floorEndYPx = with(density) { floorEndYDp.toPx() },
                    glassDistortionLevel = st.glassDistortionLevel,
                    transitionStyle = st.activeWaterfallTransitionStyle(pal.isLight),
                )
            }
            if (OnlineComicBlurredHeaderCache.get(nextKey) == null) {
                scope.launch(Dispatchers.Default) {
                    OnlineComicBlurredHeaderCache.getOrCreate(nextKey, prewarmBmp)
                }
            }
        }
        if (flipHost != null) {
            flipHost.launchRootOnlineDetail(
                rawLaunch = rawLaunch,
                scope = scope,
                density = density,
            )
            return
        }
        val prevLaunch = activeComicLaunch
        val prevKey = prevLaunch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
        if (prevLaunch != null && prevKey != nextKey) {
            heroAirborneKeyState.value = null
        }
        activeComicLaunch = rawLaunch
    }

    // Search execution state (Scheme A: per-source streaming horizontal carousels + live direct-ID resolution!)
    var submittedQuery by remember { mutableStateOf("") }
    var searchSections by remember { mutableStateOf<List<OnlineSearchSourceSection>>(emptyList()) }
    var expandedSearchSourceKey by remember { mutableStateOf<String?>(null) }
    var comicSearchOptionsBySource by remember { mutableStateOf<Map<String, List<String?>>>(emptyMap()) }
    // Reset single-source search drill-down whenever switching between Comic & Light Novel modes
    LaunchedEffect(browseMode) {
        expandedSearchSourceKey = null
        comicSearchOptionsBySource = emptyMap()
    }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var directMatches by remember { mutableStateOf<List<VeneraComicSummary>>(emptyList()) }
    var directMatchLoading by remember { mutableStateOf(false) }

    // Explore wall state (single active source switched via top-left capsule + Scheme 3A top pagination bar!)
    var exploreComics by remember { mutableStateOf<List<VeneraComicSummary>>(emptyList()) }
    var exploreLoading by remember { mutableStateOf(false) }
    var exploreLoadingMore by remember { mutableStateOf(false) }
    var exploreError by remember { mutableStateOf<String?>(null) }
    var explorePage by remember { mutableIntStateOf(1) }
    var exploreBundledEndPage by remember { mutableIntStateOf(1) }
    var explorePageBoundaries by remember { mutableStateOf<List<ContinuousPageBoundary>>(emptyList()) }
    var exploreVisiblePage by remember { mutableIntStateOf(1) }
    var tagPageBoundaries by remember { mutableStateOf<List<ContinuousPageBoundary>>(emptyList()) }
    var tagVisiblePage by remember { mutableIntStateOf(1) }
    var continuousScrollCommand by remember { mutableStateOf<ContinuousScrollCommand?>(null) }
    var continuousScrollTokenSeq by remember { mutableIntStateOf(0) }
    var isContinuousScrollResetting by remember { mutableStateOf(false) }
    var pendingContinuousJumpTargetPage by remember { mutableStateOf<Int?>(null) }
    var exploreContinuousAnchorPage by remember { mutableIntStateOf(1) }
    var tagContinuousAnchorPage by remember { mutableIntStateOf(1) }
    fun requestContinuousScroll(
        targetIndex: Int,
        animate: Boolean,
        isReset: Boolean = false,
        targetPage: Int? = null,
    ) {
        continuousScrollTokenSeq += 1
        if (isReset) {
            isContinuousScrollResetting = true
        }
        continuousScrollCommand = ContinuousScrollCommand(
            token = continuousScrollTokenSeq,
            targetIndex = targetIndex.coerceAtLeast(0),
            animate = animate,
            targetPage = targetPage,
            isReset = isReset,
        )
    }
    var exploreMaxPage by remember { mutableStateOf<Int?>(null) }
    var exploreHasMore by remember { mutableStateOf(false) }
    var exploreJob by remember { mutableStateOf<Job?>(null) }
    var exploreMoreJob by remember { mutableStateOf<Job?>(null) }
    var explorePrefetchJob by remember { mutableStateOf<Job?>(null) }
    var tagPrefetchJob by remember { mutableStateOf<Job?>(null) }
    var tagMoreJob by remember { mutableStateOf<Job?>(null) }
    val isFeedSlideTransitioningState = remember { mutableStateOf(false) }
    // Immutable per-page snapshots keyed by `target.tabId` so AnimatedContent's outgoing page
    // (e.g. Page 4) stays frozen while incoming Page 5 slides in — eliminating the 41.6ms Frame-0
    // double-LazyVerticalGrid rebuild caused by sharing one mutable `exploreComics` list!
    val exploreSnapshotsByTabId = remember { mutableStateMapOf<String, List<VeneraComicSummary>>() }
    val tagSnapshotsByTabId = remember { mutableStateMapOf<String, List<VeneraComicSummary>>() }
    // Native Venera Category / Ranking / Tag browse state
    var activeTagCategory by remember { mutableStateOf<ActiveTagCategoryState?>(null) }
    var tagCategoryJob by remember { mutableStateOf<Job?>(null) }
    var categorySchema by remember { mutableStateOf<VeneraCategorySchema?>(null) }
    var categorySchemaLoading by remember { mutableStateOf(false) }
    var showCategoryPanel by remember { mutableStateOf(false) }
    var categoryAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var rawCategoryAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var categoryAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var showPageJumpMenu by remember { mutableStateOf(false) }
    var pageJumpAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var rawPageJumpAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var pageJumpAnchorVisibility by remember { mutableFloatStateOf(1f) }

    // 1-frame atomic open handoff (matching StatsScreen / MainTopLeftCapsule): wait for VitroPopoverOverlayHost
    // to paint its Frame-0 glass pill BEFORE hiding UnifiedFloatingBottomMiniDock (eliminates 2-frame open blink).
    LaunchedEffect(Unit) {
        snapshotFlow { rawCategoryAnchorVisibility }.collect { rawVis ->
            if (rawVis < 0.99f && categoryAnchorVisibility >= 0.99f) {
                androidx.compose.runtime.withFrameNanos { }
            }
            if (rawCategoryAnchorVisibility < 0.99f || rawVis >= 0.99f) {
                categoryAnchorVisibility = rawCategoryAnchorVisibility
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { rawPageJumpAnchorVisibility }.collect { rawVis ->
            if (rawVis < 0.99f && pageJumpAnchorVisibility >= 0.99f) {
                androidx.compose.runtime.withFrameNanos { }
            }
            if (rawPageJumpAnchorVisibility < 0.99f || rawVis >= 0.99f) {
                pageJumpAnchorVisibility = rawPageJumpAnchorVisibility
            }
        }
    }

    val selectedSource = remember(selectedSourceKey, enabledSources) {
        enabledSources.firstOrNull { it.key == selectedSourceKey }
    }

    // Ensure installed sources inspect their `explorePages` once when Comic face settles on screen.
    // Require `flipProgressState >= DUAL_FACE_FLIP_REST_HIGH` on cold initial mount as well so tapping
    // Explore before the 1.85s pre-mount NEVER fires `ensureSourceLoaded` / `loadExplorePage` /
    // `getCategorySchema` (and the resulting 119ms Mark-Compact GC + full-tree recompose) mid-glide!
    var isFaceVisible by remember(flipHost) {
        mutableStateOf(
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                flipHost != null &&
                    flipHost.isSearchFaceState.value &&
                    flipHost.flipProgressState.floatValue >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
            },
        )
    }
    LaunchedEffect(flipHost) {
        if (flipHost == null) {
            isFaceVisible = false
            return@LaunchedEffect
        }
        androidx.compose.runtime.snapshotFlow {
            val target = flipHost.isSearchFaceState.value
            val t = flipHost.flipProgressState.floatValue
            when {
                target && t >= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH -> true
                !target && t <= com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW -> false
                else -> null
            }
        }.collect { settledVisible ->
            if (settledVisible != null && isFaceVisible != settledVisible) {
                isFaceVisible = settledVisible
            }
        }
    }
    val (novelController, enabledNovelSources) = rememberOnlineLightNovelBrowseController(
        isActive = isFaceVisible && browseMode == OnlineBrowseMode.LightNovel,
        searchExpanded = searchExpanded && browseMode == OnlineBrowseMode.LightNovel,
        searchQuery = searchQuery,
    )
    val explorableNovelSources = remember(enabledNovelSources) { enabledNovelSources.filter { it.hasExplore } }
    val searchableNovelSources = remember(enabledNovelSources) { enabledNovelSources.filter { it.hasSearch } }
    val activeNovelSource = remember(novelController.selectedSourceUrl, explorableNovelSources, enabledNovelSources) {
        enabledNovelSources.firstOrNull { it.bookSourceUrl == novelController.selectedSourceUrl }
            ?: explorableNovelSources.firstOrNull()
            ?: enabledNovelSources.firstOrNull()
    }
    var novelLoginDialogSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    var novelLoginSheetPresenting by remember { mutableStateOf(false) }
    LaunchedEffect(novelLoginDialogSource) {
        if (novelLoginDialogSource != null) {
            novelLoginSheetPresenting = true
        } else if (novelLoginSheetPresenting) {
            delay(380)
            novelLoginSheetPresenting = false
        }
    }
    var prevObservedBrowseMode by remember { mutableStateOf(browseMode) }
    LaunchedEffect(browseMode) {
        showCategoryPanel = false
        showPageJumpMenu = false
        if (prevObservedBrowseMode != browseMode) {
            prevObservedBrowseMode = browseMode
            expandedSearchSourceKey = null
            tagCategoryJob?.cancel()
            activeTagCategory = null
            explorePage = 1
            exploreBundledEndPage = 1
            exploreContinuousAnchorPage = 1
            tagContinuousAnchorPage = 1
            exploreVisiblePage = 1
            explorePageBoundaries = emptyList()
            requestContinuousScroll(targetIndex = 0, animate = false, isReset = true, targetPage = 1)
            if (browseMode == OnlineBrowseMode.LightNovel) {
                novelController.resetToFirstPage(activeNovelSource)
            }
        }
    }
    LaunchedEffect(isFaceVisible, enabledSources.map { it.key }, selectedSourceKey) {
        if (!isFaceVisible || enabledSources.isEmpty()) return@LaunchedEffect
        val needsInspect = enabledSources
            .filter { it.explorePages.isEmpty() }
            .sortedByDescending { it.key == selectedSourceKey }
        needsInspect.forEach { src ->
            runCatching { repo.ensureSourceLoaded(src.key) }
        }
    }

    val explorableSources = remember(enabledSources) {
        val userFirst = enabledSources.filter { it.explorePages.isNotEmpty() && it.repoUrl != "builtin://squartor" }
        val builtin = enabledSources.filter { it.explorePages.isNotEmpty() && it.repoUrl == "builtin://squartor" }
        userFirst + builtin
    }

    val activeExploreSource = remember(selectedSource, explorableSources) {
        selectedSource?.takeIf { it.explorePages.isNotEmpty() } ?: explorableSources.firstOrNull()
    }

    val isShowingSearch = searchExpanded && submittedQuery.isNotBlank()

    // Smooth Shelf-parity search bar expansion + true 3-layer iOS Push/Predictive-Back presence
    val searchExpandAnim = remember { Animatable(if (searchExpanded) 1f else 0f) }
    val searchPresence = remember { Animatable(if (searchExpanded) 1f else 0f) }
    var searchPushBackMode by remember { mutableStateOf(false) }
    var searchExitCommitting by remember { mutableStateOf(false) }
    var retainedSingleSearchKey by remember { mutableStateOf(expandedSearchSourceKey) }
    val singleSearchPresence = remember { Animatable(if (expandedSearchSourceKey != null) 1f else 0f) }
    var singleSearchBackCommitting by remember { mutableStateOf(false) }
    var searchBackReboundJob by remember { mutableStateOf<Job?>(null) }
    var searchBackCommitJob by remember { mutableStateOf<Job?>(null) }
    var singleSearchBackReboundJob by remember { mutableStateOf<Job?>(null) }
    var singleSearchBackCommitJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            searchBackReboundJob?.cancel()
            searchBackReboundJob = null
            searchBackCommitJob?.cancel()
            searchBackCommitJob = null
            searchExitCommitting = false
            searchPushBackMode = false
            coroutineScope {
                launch {
                    searchPresence.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = 380f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                    )
                }
                searchExpandAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                )
            }
            activeTagCategory = null
            tagCategoryJob?.cancel()
            delay(50)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else if (!searchExitCommitting) {
            searchBackReboundJob?.cancel()
            searchBackReboundJob = null
            searchBackCommitJob?.cancel()
            searchBackCommitJob = null
            singleSearchBackReboundJob?.cancel()
            singleSearchBackReboundJob = null
            singleSearchBackCommitJob?.cancel()
            singleSearchBackCommitJob = null
            singleSearchBackCommitting = false
            searchPushBackMode = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            coroutineScope {
                launch {
                    searchPresence.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 1.0f,
                            stiffness = 420f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                    )
                }
                searchExpandAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                )
            }
            flipHost?.searchQueryState?.value = ""
            novelController.clearSearch()
            searchJob?.cancel()
            submittedQuery = ""
            searchSections = emptyList()
            expandedSearchSourceKey = null
            retainedSingleSearchKey = null
            singleSearchPresence.snapTo(0f)
        }
    }

    LaunchedEffect(expandedSearchSourceKey) {
        val key = expandedSearchSourceKey
        if (key != null) {
            singleSearchBackReboundJob?.cancel()
            singleSearchBackReboundJob = null
            singleSearchBackCommitJob?.cancel()
            singleSearchBackCommitJob = null
            singleSearchBackCommitting = false
            val wasOpen = retainedSingleSearchKey != null && singleSearchPresence.value > 0.5f
            retainedSingleSearchKey = key
            if (!wasOpen) {
                singleSearchPresence.snapTo(0f)
            }
            singleSearchPresence.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 380f,
                    visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                ),
            )
        } else if (!singleSearchBackCommitting && retainedSingleSearchKey != null) {
            singleSearchBackReboundJob?.cancel()
            singleSearchBackReboundJob = null
            singleSearchBackCommitJob?.cancel()
            singleSearchBackCommitJob = null
            singleSearchPresence.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 1.0f,
                    stiffness = 420f,
                    visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                ),
            )
            retainedSingleSearchKey = null
        }
    }

    val hasActiveDetailForBack by remember(flipHost) {
        derivedStateOf {
            activeComicLaunch != null || flipHost?.activeRootDetailLaunchState?.value != null
        }
    }

    BackHandler(
        enabled = isFaceVisible &&
            !hasActiveDetailForBack &&
            (showCategoryPanel || showPageJumpMenu || (activeTagCategory != null && !searchExpanded)),
    ) {
        when {
            showCategoryPanel -> showCategoryPanel = false
            showPageJumpMenu -> showPageJumpMenu = false
            activeTagCategory != null -> {
                tagCategoryJob?.cancel()
                activeTagCategory = null
            }
        }
    }

    PredictiveBackHandler(
        enabled = isFaceVisible &&
            !hasActiveDetailForBack &&
            !showCategoryPanel &&
            !showPageJumpMenu &&
            searchExpanded &&
            expandedSearchSourceKey == null &&
            retainedSingleSearchKey == null &&
            searchPresence.value >= com.squartor.reader.ui.theme.SquartorMotion.PredictiveBackEnterSettleThreshold &&
            searchExpandAnim.value >= com.squartor.reader.ui.theme.SquartorMotion.PredictiveBackEnterSettleThreshold,
    ) { progress: kotlinx.coroutines.flow.Flow<BackEventCompat> ->
        searchBackReboundJob?.cancel()
        searchBackReboundJob = null
        searchPushBackMode = true
        val tracker = com.squartor.reader.ui.components.PredictiveBackSpringTracker(
            initialPosition = (1f - searchPresence.value).coerceIn(0f, 1f),
            omega = com.squartor.reader.ui.components.PREDICTIVE_BACK_SMOOTH_OMEGA,
        )
        val smootherJob = com.squartor.reader.ui.components.launchPredictiveBackSmoother(
            scope = scope,
            tracker = tracker,
        ) { smoothP ->
            searchPresence.snapTo((1f - smoothP).coerceIn(0f, 1f))
        }
        var committed = false
        try {
            progress.collect { backEvent ->
                tracker.target = com.squartor.reader.ui.components.computePredictiveBackVisualProgress(backEvent.progress)
            }
            committed = true
            smootherJob.cancel()
            val exitVelocity = -tracker.velocity.coerceAtLeast(0f)
            searchExitCommitting = true
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            // Flip top-right `× -> 🔍` and Discover Mini-Dock immediately on commit release,
            // and run the exit glide on the parent composition scope so `enabled = false` never
            // cancels `animateTo(0f)` into the cancel-rebound catch block!
            flipHost?.searchExpandedState?.value = false
            searchBackReboundJob?.cancel()
            searchBackReboundJob = null
            searchBackCommitJob?.cancel()
            searchBackCommitJob = scope.launch {
                try {
                    searchPresence.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 1.0f,
                            stiffness = 420f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                        initialVelocity = exitVelocity,
                    )
                    if (flipHost?.searchExpandedState?.value != true) {
                        searchExpandAnim.snapTo(0f)
                        flipHost?.searchQueryState?.value = ""
                        novelController.clearSearch()
                        searchJob?.cancel()
                        submittedQuery = ""
                        searchSections = emptyList()
                        expandedSearchSourceKey = null
                        retainedSingleSearchKey = null
                        singleSearchPresence.snapTo(0f)
                    }
                } finally {
                    if (flipHost?.searchExpandedState?.value != true) {
                        searchPushBackMode = false
                        searchExitCommitting = false
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            smootherJob.cancel()
            if (shouldReboundPredictiveBackOnCancellation(
                    committed = committed,
                    alreadyCommitting = searchExitCommitting,
                    layerStillActive = flipHost?.searchExpandedState?.value == true,
                )
            ) {
                // Launch cancel rebound on the parent composition scope: this PredictiveBackHandler's
                // own coroutine is already cancelled, so calling animateTo() directly here would abort
                // immediately and leave the page frozen at the release offset!
                val releaseVel = (-tracker.velocity).coerceIn(-2.0f, 6.0f)
                searchBackReboundJob?.cancel()
                searchBackReboundJob = scope.launch {
                    searchPresence.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.86f,
                            stiffness = 460f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                        initialVelocity = releaseVel,
                    )
                    searchPushBackMode = false
                }
            }
            throw e
        } finally {
            smootherJob.cancel()
        }
    }

    PredictiveBackHandler(
        enabled = isFaceVisible &&
            !hasActiveDetailForBack &&
            !showCategoryPanel &&
            !showPageJumpMenu &&
            expandedSearchSourceKey != null &&
            singleSearchPresence.value >= com.squartor.reader.ui.theme.SquartorMotion.PredictiveBackEnterSettleThreshold,
    ) { progress: kotlinx.coroutines.flow.Flow<BackEventCompat> ->
        singleSearchBackReboundJob?.cancel()
        singleSearchBackReboundJob = null
        val tracker = com.squartor.reader.ui.components.PredictiveBackSpringTracker(
            initialPosition = (1f - singleSearchPresence.value).coerceIn(0f, 1f),
            omega = com.squartor.reader.ui.components.PREDICTIVE_BACK_SMOOTH_OMEGA,
        )
        val smootherJob = com.squartor.reader.ui.components.launchPredictiveBackSmoother(
            scope = scope,
            tracker = tracker,
        ) { smoothP ->
            singleSearchPresence.snapTo((1f - smoothP).coerceIn(0f, 1f))
        }
        var committed = false
        try {
            progress.collect { backEvent ->
                tracker.target = com.squartor.reader.ui.components.computePredictiveBackVisualProgress(backEvent.progress)
            }
            committed = true
            smootherJob.cancel()
            val exitVelocity = -tracker.velocity.coerceAtLeast(0f)
            singleSearchBackCommitting = true
            // Clear drill-down state immediately on commit release so Top Bar (`<` + `[× | ···]`)
            // transitions right away, and run the exit glide on the parent composition scope so
            // `enabled = false` never cancels `animateTo(0f)` and rebounds Layer 2 over Layer 1!
            flipHost?.resetSingleSearchRefine()
            expandedSearchSourceKey = null
            singleSearchBackReboundJob?.cancel()
            singleSearchBackReboundJob = null
            singleSearchBackCommitJob?.cancel()
            singleSearchBackCommitJob = scope.launch {
                try {
                    singleSearchPresence.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 1.0f,
                            stiffness = 420f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                        initialVelocity = exitVelocity,
                    )
                    if (expandedSearchSourceKey == null) {
                        retainedSingleSearchKey = null
                    }
                } finally {
                    if (expandedSearchSourceKey == null) {
                        singleSearchBackCommitting = false
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            smootherJob.cancel()
            if (shouldReboundPredictiveBackOnCancellation(
                    committed = committed,
                    alreadyCommitting = singleSearchBackCommitting,
                    layerStillActive = expandedSearchSourceKey != null,
                )
            ) {
                val releaseVel = (-tracker.velocity).coerceIn(-2.0f, 6.0f)
                singleSearchBackReboundJob?.cancel()
                singleSearchBackReboundJob = scope.launch {
                    singleSearchPresence.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.86f,
                            stiffness = 460f,
                            visibilityThreshold = com.squartor.reader.ui.theme.SquartorMotion.HeroCloseVisibilityThreshold,
                        ),
                        initialVelocity = releaseVel,
                    )
                }
            }
            throw e
        } finally {
            smootherJob.cancel()
        }
    }

    // Publish Scheme 5B Top-Left Drill-Down Pill (`‹ Komiic | 8本` / `‹ 轻小说机翻 | 20本`, 1:1 Stats Series Capsule!)
    val t2sEnabled = readingStyle.convertAppTraditionalToSimplified
    val activeSingleSearchForPill = remember(
        browseMode,
        isShowingSearch,
        searchExpanded,
        novelController.submittedSearch,
        expandedSearchSourceKey,
        searchSections,
        novelController.searchSections,
    ) {
        if (expandedSearchSourceKey == null) {
            null
        } else if (browseMode == OnlineBrowseMode.LightNovel) {
            if (searchExpanded && novelController.submittedSearch.isNotBlank()) {
                novelController.searchSections.firstOrNull { it.sourceKey == expandedSearchSourceKey }
            } else {
                null
            }
        } else if (isShowingSearch) {
            searchSections.firstOrNull { it.sourceKey == expandedSearchSourceKey }
        } else {
            null
        }
    }
    LaunchedEffect(isFaceVisible, browseMode, activeSingleSearchForPill, activeTagCategory, t2sEnabled) {
        if (flipHost == null) return@LaunchedEffect
        if (!isFaceVisible) {
            flipHost.drillDownTitleState.value = null
            flipHost.drillDownCountState.intValue = 0
            flipHost.drillDownSubtitleState.value = null
            flipHost.isSingleSearchDrillDownState.value = false
            flipHost.resetSingleSearchRefine()
            flipHost.onExitDrillDown = null
            return@LaunchedEffect
        }
        when {
            activeSingleSearchForPill != null -> {
                flipHost.drillDownTitleState.value = activeSingleSearchForPill.sourceName.displayAppZh(t2sEnabled)
                // Omit book-count badge (`| N本`) in single-source search drill-down for cleaner chrome.
                flipHost.drillDownCountState.intValue = 0
                flipHost.drillDownSubtitleState.value = null
                flipHost.isSingleSearchDrillDownState.value = true
                flipHost.onExitDrillDown = {
                    flipHost.resetSingleSearchRefine()
                    expandedSearchSourceKey = null
                }
            }
            browseMode == OnlineBrowseMode.Comic && activeTagCategory != null && !activeTagCategory!!.fromCategoryPanel -> {
                val cat = activeTagCategory!!
                flipHost.drillDownTitleState.value = cat.displayLabel.displayAppZh(t2sEnabled)
                flipHost.drillDownCountState.intValue = cat.comics.size
                flipHost.drillDownSubtitleState.value = cat.sourceName.displayAppZh(t2sEnabled)
                flipHost.isSingleSearchDrillDownState.value = false
                flipHost.resetSingleSearchRefine()
                flipHost.onExitDrillDown = {
                    tagCategoryJob?.cancel()
                    activeTagCategory = null
                }
            }
            else -> {
                flipHost.drillDownTitleState.value = null
                flipHost.drillDownCountState.intValue = 0
                flipHost.drillDownSubtitleState.value = null
                flipHost.isSingleSearchDrillDownState.value = false
                flipHost.resetSingleSearchRefine()
                flipHost.onExitDrillDown = null
            }
        }
    }

    LaunchedEffect(browseMode, allSources, enabledSources, selectedSource, activeExploreSource, enabledNovelSources, activeNovelSource) {
        // Wait until sources finish loading before clearing an unavailable saved source key
        // so cold-start restoration never wipes the persisted selection on Frame 0.
        if (allSources.isNotEmpty() && selectedSourceKey != null && selectedSource == null) {
            selectedSourceKey = null
        }
        flipHost?.selectedSourceLabelState?.value = when (browseMode) {
            OnlineBrowseMode.LightNovel -> when {
                enabledNovelSources.isEmpty() -> "未启用轻小说源"
                activeNovelSource != null -> activeNovelSource.bookSourceName
                else -> enabledNovelSources.firstOrNull()?.bookSourceName ?: "轻小说源"
            }
            OnlineBrowseMode.Comic -> when {
                enabledSources.isEmpty() -> "未启用书源"
                selectedSource != null -> selectedSource.name
                else -> activeExploreSource?.name ?: enabledSources.firstOrNull()?.name ?: "书源"
            }
        }
    }

    fun recordHistory(kw: String) {
        val clean = kw.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + searchHistory.filterNot { it.equals(clean, ignoreCase = true) }).take(12)
        searchHistory = next
        saveOnlineSearchHistory(context, next)
    }

    fun isDirectComicCodeOrUrl(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 3) return false
        return t.startsWith("http://", ignoreCase = true) ||
            t.startsWith("https://", ignoreCase = true) ||
            Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(t)
    }

    fun runSearch(rawQuery: String = searchQuery, sourceKeyOverride: String? = null) {
        val kw = rawQuery.trim()
        if (kw.isEmpty()) return
        flipHost?.searchQueryState?.value = kw
        recordHistory(kw)
        focusManager.clearFocus()
        keyboardController?.hide()
        // Numeric JM/nhentai codes & direct comic URLs: resolve directly via login-free `loadInfo`
        // ("直达漫画") instead of hitting JM's login-gated `/search` endpoint ("Not logged in")!
        if (sourceKeyOverride == null && isDirectComicCodeOrUrl(kw)) {
            searchJob?.cancel()
            submittedQuery = ""
            expandedSearchSourceKey = null
            searchSections = emptyList()
            return
        }
        submittedQuery = kw
        expandedSearchSourceKey = null
        comicSearchOptionsBySource = emptyMap()
        searchJob?.cancel()

        val targetSources = (if (sourceKeyOverride != null) {
            enabledSources.filter { it.key == sourceKeyOverride }
        } else {
            val userFirst = enabledSources.filter { it.repoUrl != "builtin://squartor" }
            val builtin = enabledSources.filter { it.repoUrl == "builtin://squartor" }
            userFirst + builtin
        }).distinctBy { it.key }
        searchSections = targetSources.map { src ->
            OnlineSearchSourceSection(
                sourceKey = src.key,
                sourceName = src.name,
                loading = true,
            )
        }
        if (targetSources.isEmpty()) return

        // Streaming concurrent search: fast sources render immediately as they return!
        searchJob = scope.launch {
            coroutineScope {
                targetSources.forEach { src ->
                    launch(Dispatchers.IO) {
                        val attempt = runCatching { repo.searchSource(src.key, kw, page = 1) }
                        val res = attempt.getOrNull()
                        val errMsg = attempt.exceptionOrNull()?.message ?: res?.error
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            searchSections = searchSections.map { sec ->
                                if (sec.sourceKey == src.key) {
                                    val comics = res?.comics.orEmpty()
                                    val hasNextCursor = !res?.nextToken.isNullOrBlank()
                                    sec.copy(
                                        comics = comics,
                                        loading = false,
                                        hasMore = ((res?.maxPage ?: 1) > 1 || hasNextCursor) && comics.isNotEmpty(),
                                        currentPage = 1,
                                        nextToken = res?.nextToken,
                                        error = errMsg,
                                    )
                                } else {
                                    sec
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Switching Comic <-> Light Novel while a search keyword is already entered immediately
    // executes the search in the target mode instead of leaving a blank typing screen!
    var prevSearchSwitchMode by remember { mutableStateOf(browseMode) }
    LaunchedEffect(browseMode) {
        if (prevSearchSwitchMode != browseMode) {
            prevSearchSwitchMode = browseMode
            val activeKw = searchQuery.trim()
            if (searchExpanded && activeKw.isNotEmpty()) {
                expandedSearchSourceKey = null
                flipHost.resetSingleSearchRefine()
                if (browseMode == OnlineBrowseMode.LightNovel) {
                    val targets = searchableNovelSources.ifEmpty { enabledNovelSources }
                    if (novelController.submittedSearch != activeKw || novelController.searchSections.isEmpty()) {
                        novelController.runSearch(activeKw, targets)
                    }
                } else {
                    if (submittedQuery != activeKw || searchSections.isEmpty()) {
                        runSearch(activeKw)
                    }
                }
            }
        }
    }

    fun reloadSingleComicSearchWithOptions(sourceKey: String, options: List<String?>) {
        if (submittedQuery.isBlank()) return
        comicSearchOptionsBySource = comicSearchOptionsBySource + (sourceKey to options)
        searchJob?.cancel()
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceKey) sec.copy(loading = true, loadingMore = false, error = null) else sec
        }
        searchJob = scope.launch {
            val attempt = withContext(Dispatchers.IO) {
                runCatching {
                    repo.searchSource(
                        sourceKey = sourceKey,
                        keyword = submittedQuery,
                        options = options,
                        page = 1,
                    )
                }
            }
            val res = attempt.getOrNull()
            val errMsg = attempt.exceptionOrNull()?.message ?: res?.error
            searchSections = searchSections.map { sec ->
                if (sec.sourceKey == sourceKey) {
                    if (res != null && errMsg == null) {
                        val comics = res.comics
                        val hasNextCursor = !res.nextToken.isNullOrBlank()
                        sec.copy(
                            comics = comics,
                            loading = false,
                            loadingMore = false,
                            nextToken = res.nextToken,
                            hasMore = ((res.maxPage ?: 1) > 1 || hasNextCursor) && comics.isNotEmpty(),
                            currentPage = 1,
                            error = null,
                        )
                    } else {
                        sec.copy(loading = false, loadingMore = false, error = errMsg ?: "筛选失败，请重试")
                    }
                } else {
                    sec
                }
            }
        }
    }

    fun loadMoreSourceSearch(sourceKey: String) {
        val target = searchSections.firstOrNull { it.sourceKey == sourceKey } ?: return
        if (target.loadingMore || !target.hasMore || submittedQuery.isBlank()) return
        val nextPage = target.currentPage + 1
        val activeOpts = comicSearchOptionsBySource[sourceKey].orEmpty()
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceKey) sec.copy(loadingMore = true) else sec
        }
        scope.launch {
            val res = runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    repo.searchSource(
                        sourceKey = sourceKey,
                        keyword = submittedQuery,
                        options = activeOpts,
                        page = nextPage,
                        nextToken = target.nextToken,
                    )
                }
            }.getOrNull()
            searchSections = searchSections.map { sec ->
                if (sec.sourceKey == sourceKey) {
                    if (res == null || res.comics.isEmpty()) {
                        sec.copy(loadingMore = false, hasMore = false, nextToken = null)
                    } else {
                        val existingIds = sec.comics.map { it.id }.toHashSet()
                        val appended = res.comics.filter { it.id !in existingIds }
                        val merged = sec.comics + appended
                        val hasNextCursor = !res.nextToken.isNullOrBlank()
                        sec.copy(
                            comics = merged,
                            loadingMore = false,
                            currentPage = nextPage,
                            nextToken = res.nextToken,
                            hasMore = ((res.maxPage ?: nextPage) > nextPage || hasNextCursor) && appended.isNotEmpty(),
                        )
                    }
                } else {
                    sec
                }
            }
        }
    }

    fun scheduleExploreNextPagePrefetch(src: VeneraSourceRecord, currentPage: Int, hasNext: Boolean) {
        explorePrefetchJob?.cancel()
        if (!hasNext) return
        explorePrefetchJob = launchExploreNextPagePrefetch(scope, repo, src, currentPage)
    }

    fun scheduleTagNextPagePrefetch(
        sourceKey: String,
        category: String,
        param: String?,
        options: List<String>,
        currentPage: Int,
        hasNext: Boolean,
        isDedicatedRanking: Boolean,
    ) {
        tagPrefetchJob?.cancel()
        if (!hasNext || isDedicatedRanking) return
        tagPrefetchJob = launchTagNextPagePrefetch(scope, repo, sourceKey, category, param, options, currentPage)
    }

    val exploreCarryoverByKey = remember { HashMap<String, List<VeneraComicSummary>>() }
    val tagCarryoverByKey = remember { HashMap<String, List<VeneraComicSummary>>() }

    fun loadExplorePage(src: VeneraSourceRecord?, targetPage: Int, forceRefresh: Boolean = false) {
        if (src == null || src.explorePages.isEmpty()) {
            exploreComics = emptyList()
            exploreBundledEndPage = 1
            explorePageBoundaries = emptyList()
            exploreVisiblePage = 1
            exploreError = null
            exploreLoading = false
            exploreHasMore = false
            exploreMaxPage = null
            return
        }
        val safePage = targetPage.coerceAtLeast(1)
        val tabId = "${src.key}_p$safePage"
        val isPagedNow = flipHost?.feedBrowseFlowState?.value != OnlineFeedBrowseFlow.ContinuousScroll
        val isGrid3Now = flipHost?.viewModeState?.value != OnlineComicViewMode.List
        if (safePage == 1 || forceRefresh) {
            exploreCarryoverByKey.keys.removeIf { it.startsWith("${src.key}::") }
        }
        val carryIn = if (safePage > 1) exploreCarryoverByKey["${src.key}::$safePage"].orEmpty() else emptyList()
        fun alignComicExplore(
            raw: List<VeneraComicSummary>,
            hasMore: Boolean,
            endPage: Int = safePage,
        ): List<VeneraComicSummary> {
            if (!isPagedNow || raw.isEmpty()) return raw
            val aligned = alignPagedFeedSlice(
                rawItems = raw,
                carryoverIn = carryIn,
                hasMore = hasMore,
                pageUnit = if (isGrid3Now) 9 else 3,
                keyOf = { "${it.sourceKey}::${it.id}" },
                trimFullPagesWhenNoMore = true,
                reserveNextSlot = false,
            )
            if (aligned.carryoverOut.isNotEmpty()) {
                exploreCarryoverByKey["${src.key}::${endPage + 1}"] = aligned.carryoverOut
            } else {
                exploreCarryoverByKey.remove("${src.key}::${endPage + 1}")
            }
            return aligned.displayed
        }
        exploreJob?.cancel()
        exploreMoreJob?.cancel()
        explorePrefetchJob?.cancel()
        exploreLoadingMore = false
        val prevExploreTabId = "${src.key}_p$explorePage"
        val prevContExploreTabId = "${src.key}_cont_p$exploreContinuousAnchorPage"
        val contExploreTabId = "${src.key}_cont_p$safePage"
        if (exploreComics.isNotEmpty() && (prevExploreTabId != tabId || prevContExploreTabId != contExploreTabId)) {
            if (exploreSnapshotsByTabId[prevExploreTabId].isNullOrEmpty()) {
                exploreSnapshotsByTabId[prevExploreTabId] = exploreComics
            }
            exploreSnapshotsByTabId[prevContExploreTabId] = exploreComics
        }
        suspend fun extendExploreGrid3BundleIfNeeded(
            initialRaw: List<VeneraComicSummary>,
            initialShown: List<VeneraComicSummary>,
            initialHasMore: Boolean,
            initialReportedMax: Int?,
        ) {
            if (!shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedNow,
                    isGrid3 = isGrid3Now,
                    currentItemCount = initialShown.size,
                    hasMore = initialHasMore,
                    extraPagesFetched = 0,
                )
            ) {
                scheduleExploreNextPagePrefetch(src, safePage, initialHasMore)
                return
            }
            val accumRaw = ArrayList<VeneraComicSummary>(initialRaw.size + 32).apply { addAll(initialRaw) }
            val seenKeys = initialRaw.mapTo(HashSet(initialRaw.size + 32)) { "${it.sourceKey}::${it.id}" }
            var curShown = initialShown
            var endPage = safePage
            var reportedMaxNow = initialReportedMax
            var hasMoreNow = initialHasMore
            var extraFetched = 0
            while (shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedNow,
                    isGrid3 = isGrid3Now,
                    currentItemCount = curShown.size,
                    hasMore = hasMoreNow,
                    extraPagesFetched = extraFetched,
                )
            ) {
                val nextP = endPage + 1
                val extraRes = repo.peekCachedExplore(src.key, 0, nextP)
                    ?: repo.loadExplore(src.key, 0, page = nextP, forceRefresh = forceRefresh)
                if (activeExploreSource?.key != src.key || explorePage != safePage) return
                extraFetched += 1
                val newlyAdded = extraRes.comics.filter { seenKeys.add("${it.sourceKey}::${it.id}") }
                val nextMax = extraRes.maxPage?.takeIf { it > 0 } ?: reportedMaxNow
                if (newlyAdded.isEmpty()) {
                    if (extraRes.error == null) {
                        reportedMaxNow = nextMax
                        hasMoreNow = false
                        exploreMaxPage = reportedMaxNow
                        exploreHasMore = false
                    }
                    break
                }
                exploreCarryoverByKey.remove("${src.key}::$nextP")
                accumRaw.addAll(newlyAdded)
                endPage = nextP
                reportedMaxNow = nextMax
                hasMoreNow = if (reportedMaxNow != null) {
                    endPage < reportedMaxNow
                } else {
                    true
                }
                curShown = alignComicExplore(accumRaw, hasMoreNow, endPage)
                exploreSnapshotsByTabId[tabId] = curShown
                exploreSnapshotsByTabId[contExploreTabId] = curShown
                exploreComics = curShown
                exploreBundledEndPage = endPage
                exploreMaxPage = reportedMaxNow
                exploreHasMore = hasMoreNow
            }
            scheduleExploreNextPagePrefetch(src, endPage, hasMoreNow)
        }
        val cached = if (!forceRefresh) repo.peekCachedExplore(src.key, 0, safePage) else null
        if (cached != null && cached.comics.isNotEmpty()) {
            val reportedMax = cached.maxPage?.takeIf { it > 0 }
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && cached.comics.isNotEmpty()
            } else {
                cached.comics.isNotEmpty()
            }
            val shown = alignComicExplore(cached.comics, nextHasMore, safePage)
            if (exploreSnapshotsByTabId.size > 16) {
                val oldestKey = exploreSnapshotsByTabId.keys.firstOrNull { it != tabId && it != contExploreTabId }
                if (oldestKey != null) exploreSnapshotsByTabId.remove(oldestKey)
            }
            exploreSnapshotsByTabId[tabId] = shown
            exploreSnapshotsByTabId[contExploreTabId] = shown
            exploreComics = shown
            explorePageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            exploreContinuousAnchorPage = safePage
            exploreVisiblePage = safePage
            exploreError = cached.error
            exploreMaxPage = reportedMax
            exploreHasMore = nextHasMore
            exploreLoading = false
            explorePage = safePage
            exploreBundledEndPage = safePage
            if (shouldExtendGrid3PagedBundle(isPagedNow, isGrid3Now, shown.size, nextHasMore, 0)) {
                exploreJob = scope.launch {
                    extendExploreGrid3BundleIfNeeded(cached.comics, shown, nextHasMore, reportedMax)
                }
            } else {
                scheduleExploreNextPagePrefetch(src, safePage, nextHasMore)
            }
            return
        }
        if (forceRefresh) {
            exploreSnapshotsByTabId.remove(tabId)
            exploreSnapshotsByTabId.remove(contExploreTabId)
        }
        explorePage = safePage
        exploreBundledEndPage = safePage
        exploreContinuousAnchorPage = safePage
        exploreVisiblePage = safePage
        exploreComics = emptyList()
        explorePageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
        exploreLoading = true
        exploreError = null
        exploreJob = scope.launch {
            val res = repo.loadExplore(src.key, 0, page = safePage, forceRefresh = forceRefresh)
            if (activeExploreSource?.key != src.key) return@launch
            val reportedMax = res.maxPage?.takeIf { it > 0 }
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && res.comics.isNotEmpty()
            } else {
                res.comics.isNotEmpty()
            }
            val shown = alignComicExplore(res.comics, nextHasMore, safePage)
            if (shown.isNotEmpty()) {
                // Start warming top covers immediately on IO; if the 240ms horizontal page-turn
                // slide is still mid-flight, wait for it to land before swapping skeletons -> real
                // cards so the spring slide NEVER suffers a mid-air Offscreen FBO re-raster spike!
                val earlyWarm = shown.take(6)
                if (earlyWarm.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        val gate = kotlinx.coroutines.sync.Semaphore(3)
                        coroutineScope {
                            earlyWarm.map { item ->
                                async(Dispatchers.IO) {
                                    if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                                        gate.withPermit {
                                            runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
                if (isFeedSlideTransitioningState.value) {
                    withTimeoutOrNull(260L) {
                        snapshotFlow { !isFeedSlideTransitioningState.value }.first { it }
                    }
                }
                if (exploreSnapshotsByTabId.size > 16) {
                    val oldestKey = exploreSnapshotsByTabId.keys.firstOrNull { it != tabId && it != contExploreTabId }
                    if (oldestKey != null) exploreSnapshotsByTabId.remove(oldestKey)
                }
                exploreSnapshotsByTabId[tabId] = shown
                exploreSnapshotsByTabId[contExploreTabId] = shown
            }
            exploreComics = shown
            explorePageBoundaries = if (shown.isNotEmpty()) {
                listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            } else {
                emptyList()
            }
            exploreVisiblePage = safePage
            exploreBundledEndPage = safePage
            exploreError = res.error
            exploreMaxPage = reportedMax
            exploreHasMore = nextHasMore
            exploreLoading = false
            extendExploreGrid3BundleIfNeeded(res.comics, shown, nextHasMore, reportedMax)
        }
    }

    fun loadMoreExplorePage(src: VeneraSourceRecord?) {
        if (src == null || src.explorePages.isEmpty() || exploreLoading || exploreLoadingMore || !exploreHasMore) return
        val nextPage = explorePage + 1
        val expectedSourceKey = src.key
        exploreMoreJob?.cancel()
        exploreLoadingMore = true
        exploreMoreJob = scope.launch {
            val res = repo.peekCachedExplore(expectedSourceKey, 0, nextPage)
                ?: repo.loadExplore(expectedSourceKey, 0, page = nextPage, forceRefresh = false)
            if (activeExploreSource?.key != expectedSourceKey) {
                exploreLoadingMore = false
                return@launch
            }
            val existingIds = exploreComics.mapTo(HashSet()) { it.id }
            val appended = res.comics.filter { existingIds.add(it.id) }
            if (res.comics.isNotEmpty()) {
                exploreSnapshotsByTabId["${expectedSourceKey}_p$nextPage"] = res.comics
            }
            if (appended.isNotEmpty()) {
                val prevSize = exploreComics.size
                exploreComics = exploreComics + appended
                explorePage = nextPage
                exploreBundledEndPage = nextPage
                val baseBoundaries = explorePageBoundaries.ifEmpty {
                    listOf(ContinuousPageBoundary(page = (nextPage - 1).coerceAtLeast(1), startIndex = 0))
                }
                explorePageBoundaries = if (baseBoundaries.any { it.page == nextPage }) {
                    baseBoundaries
                } else {
                    baseBoundaries + ContinuousPageBoundary(page = nextPage, startIndex = prevSize)
                }
            }
            val reportedMax = res.maxPage?.takeIf { it > 0 } ?: exploreMaxPage
            exploreMaxPage = reportedMax
            exploreHasMore = if (reportedMax != null) {
                nextPage < reportedMax && appended.isNotEmpty()
            } else {
                appended.isNotEmpty()
            }
            exploreLoadingMore = false
            scheduleExploreNextPagePrefetch(src, nextPage, exploreHasMore)
        }
    }

    fun loadTagCategoryPage(
        sourceKey: String,
        sourceName: String,
        displayLabel: String,
        category: String,
        param: String?,
        targetPage: Int,
        isDedicatedRanking: Boolean = false,
        optionsOverride: List<String>? = null,
        fromCategoryPanel: Boolean = false,
    ) {
        val safePage = targetPage.coerceAtLeast(1)
        tagCategoryJob?.cancel()
        tagMoreJob?.cancel()
        tagPrefetchJob?.cancel()
        val prevSame = activeTagCategory?.takeIf {
            it.sourceKey == sourceKey &&
                it.category == category &&
                it.isDedicatedRanking == isDedicatedRanking
        }
        val cachedSchema = categorySchema?.takeIf { it.sourceKey == sourceKey }
        val immediateGroups = prevSame?.optionGroups?.takeIf { it.isNotEmpty() }
            ?: cachedSchema?.let { sch ->
                if (isDedicatedRanking) {
                    if (sch.rankingOptions.isNotEmpty()) listOf(VeneraCategoryOptionGroup(options = sch.rankingOptions)) else emptyList()
                } else {
                    sch.activeOptionGroupsFor(category)
                }
            }.orEmpty()
        val immediateSelected = optionsOverride
            ?: prevSame?.selectedOptions?.takeIf { it.size == immediateGroups.size }
            ?: immediateGroups.map { it.options.firstOrNull()?.value.orEmpty() }
        val cachedTagRes = if (!isDedicatedRanking) {
            repo.peekCachedCategoryComics(sourceKey, category, param, immediateSelected, safePage)
        } else {
            null
        }
        val tagStreamKey = "${sourceKey}::${category}::${immediateSelected.joinToString(",")}"
        val isPagedTagNow = flipHost?.feedBrowseFlowState?.value != OnlineFeedBrowseFlow.ContinuousScroll
        val isGrid3TagNow = flipHost?.viewModeState?.value != OnlineComicViewMode.List
        if (safePage == 1) {
            tagCarryoverByKey.keys.removeIf { it.startsWith("$tagStreamKey::") }
        }
        fun alignTagComics(
            raw: List<VeneraComicSummary>,
            hasMore: Boolean,
            streamKey: String,
            carryIn: List<VeneraComicSummary>,
            endPage: Int = safePage,
        ): List<VeneraComicSummary> {
            if (!isPagedTagNow || raw.isEmpty()) return raw
            val aligned = alignPagedFeedSlice(
                rawItems = raw,
                carryoverIn = carryIn,
                hasMore = hasMore,
                pageUnit = if (isGrid3TagNow) 9 else 3,
                keyOf = { "${it.sourceKey}::${it.id}" },
                trimFullPagesWhenNoMore = true,
                reserveNextSlot = false,
            )
            if (aligned.carryoverOut.isNotEmpty()) {
                tagCarryoverByKey["$streamKey::${endPage + 1}"] = aligned.carryoverOut
            } else {
                tagCarryoverByKey.remove("$streamKey::${endPage + 1}")
            }
            return aligned.displayed
        }
        suspend fun extendTagGrid3BundleIfNeeded(
            initialRaw: List<VeneraComicSummary>,
            initialShown: List<VeneraComicSummary>,
            initialHasMore: Boolean,
            initialReportedMax: Int?,
            finalSelected: List<String>,
            finalStreamKey: String,
            carryIn: List<VeneraComicSummary>,
            tagTabId: String,
            contTagId: String?,
        ) {
            if (!shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedTagNow,
                    isGrid3 = isGrid3TagNow,
                    currentItemCount = initialShown.size,
                    hasMore = initialHasMore,
                    extraPagesFetched = 0,
                )
            ) {
                scheduleTagNextPagePrefetch(sourceKey, category, param, finalSelected, safePage, initialHasMore, isDedicatedRanking)
                return
            }
            val accumRaw = ArrayList<VeneraComicSummary>(initialRaw.size + 32).apply { addAll(initialRaw) }
            val seenKeys = initialRaw.mapTo(HashSet(initialRaw.size + 32)) { "${it.sourceKey}::${it.id}" }
            var curShown = initialShown
            var endPage = safePage
            var reportedMaxNow = initialReportedMax
            var hasMoreNow = initialHasMore
            var extraFetched = 0
            while (shouldExtendGrid3PagedBundle(
                    isPagedMode = isPagedTagNow,
                    isGrid3 = isGrid3TagNow,
                    currentItemCount = curShown.size,
                    hasMore = hasMoreNow,
                    extraPagesFetched = extraFetched,
                )
            ) {
                val nextP = endPage + 1
                val extraRes = withContext(Dispatchers.IO) {
                    if (isDedicatedRanking) {
                        repo.loadRankingComics(
                            sourceKey = sourceKey,
                            optionValue = finalSelected.firstOrNull().orEmpty(),
                            page = nextP,
                        )
                    } else {
                        repo.peekCachedCategoryComics(sourceKey, category, param, finalSelected, nextP)
                            ?: repo.loadCategoryComics(
                                sourceKey = sourceKey,
                                category = category,
                                param = param,
                                options = finalSelected,
                                page = nextP,
                            )
                    }
                }
                val curCat = activeTagCategory ?: return
                if (curCat.sourceKey != sourceKey || curCat.category != category || curCat.page != safePage) return
                extraFetched += 1
                val newlyAdded = extraRes.comics.filter { seenKeys.add("${it.sourceKey}::${it.id}") }
                val nextMax = extraRes.maxPage?.takeIf { it > 0 } ?: reportedMaxNow
                if (newlyAdded.isEmpty()) {
                    if (extraRes.error == null) {
                        reportedMaxNow = nextMax
                        hasMoreNow = false
                        activeTagCategory = curCat.copy(maxPage = reportedMaxNow, hasMore = false)
                    }
                    break
                }
                tagCarryoverByKey.remove("$finalStreamKey::$nextP")
                accumRaw.addAll(newlyAdded)
                endPage = nextP
                reportedMaxNow = nextMax
                hasMoreNow = if (reportedMaxNow != null) endPage < reportedMaxNow else true
                curShown = alignTagComics(accumRaw, hasMoreNow, finalStreamKey, carryIn, endPage)
                tagSnapshotsByTabId[tagTabId] = curShown
                if (contTagId != null) {
                    tagSnapshotsByTabId[contTagId] = curShown
                }
                activeTagCategory = curCat.copy(
                    comics = curShown,
                    bundledEndPage = endPage,
                    maxPage = reportedMaxNow,
                    hasMore = hasMoreNow,
                )
            }
            scheduleTagNextPagePrefetch(sourceKey, category, param, finalSelected, endPage, hasMoreNow, isDedicatedRanking)
        }
        if (cachedTagRes != null && cachedTagRes.comics.isNotEmpty()) {
            val tagTabId = "tag_${sourceKey}_${category}_p$safePage"
            val reportedMax = cachedTagRes.maxPage?.takeIf { it > 0 }
            val hasMore = if (reportedMax != null) {
                safePage < reportedMax && cachedTagRes.comics.isNotEmpty()
            } else {
                cachedTagRes.comics.isNotEmpty()
            }
            val cachedCarryIn = if (safePage > 1) tagCarryoverByKey["$tagStreamKey::$safePage"].orEmpty() else emptyList()
            val shown = alignTagComics(cachedTagRes.comics, hasMore, tagStreamKey, cachedCarryIn, safePage)
            if (tagSnapshotsByTabId.size > 16) {
                val oldestKey = tagSnapshotsByTabId.keys.firstOrNull { it != tagTabId }
                if (oldestKey != null) tagSnapshotsByTabId.remove(oldestKey)
            }
            tagSnapshotsByTabId[tagTabId] = shown
            tagPageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            tagVisiblePage = safePage
            activeTagCategory = ActiveTagCategoryState(
                sourceKey = sourceKey,
                sourceName = sourceName,
                displayLabel = displayLabel,
                category = category,
                param = param,
                isDedicatedRanking = isDedicatedRanking,
                optionGroups = immediateGroups,
                selectedOptions = immediateSelected,
                fromCategoryPanel = fromCategoryPanel,
                comics = shown,
                loading = false,
                page = safePage,
                bundledEndPage = safePage,
                maxPage = reportedMax,
                hasMore = hasMore,
                error = cachedTagRes.error,
            )
            if (shouldExtendGrid3PagedBundle(isPagedTagNow, isGrid3TagNow, shown.size, hasMore, 0)) {
                tagCategoryJob = scope.launch {
                    extendTagGrid3BundleIfNeeded(
                        initialRaw = cachedTagRes.comics,
                        initialShown = shown,
                        initialHasMore = hasMore,
                        initialReportedMax = reportedMax,
                        finalSelected = immediateSelected,
                        finalStreamKey = tagStreamKey,
                        carryIn = cachedCarryIn,
                        tagTabId = tagTabId,
                        contTagId = null,
                    )
                }
            } else {
                scheduleTagNextPagePrefetch(sourceKey, category, param, immediateSelected, safePage, hasMore, isDedicatedRanking)
            }
            return
        }
        val prevTagSame = activeTagCategory?.takeIf { it.sourceKey == sourceKey && it.category == category }
        val prevTagContId = "tag_${sourceKey}_${category}_cont_p$tagContinuousAnchorPage"
        val nextTagContId = "tag_${sourceKey}_${category}_cont_p$safePage"
        if (prevTagSame != null && prevTagSame.comics.isNotEmpty() && prevTagContId != nextTagContId) {
            val prevTagPagedId = "tag_${sourceKey}_${category}_p${prevTagSame.page}"
            if (tagSnapshotsByTabId[prevTagPagedId].isNullOrEmpty()) {
                tagSnapshotsByTabId[prevTagPagedId] = prevTagSame.comics
            }
            tagSnapshotsByTabId[prevTagContId] = prevTagSame.comics
        }
        tagContinuousAnchorPage = safePage
        tagVisiblePage = safePage
        activeTagCategory = ActiveTagCategoryState(
            sourceKey = sourceKey,
            sourceName = sourceName,
            displayLabel = displayLabel,
            category = category,
            param = param,
            isDedicatedRanking = isDedicatedRanking,
            optionGroups = immediateGroups,
            selectedOptions = immediateSelected,
            fromCategoryPanel = fromCategoryPanel,
            comics = emptyList(),
            loading = true,
            page = safePage,
            maxPage = if (optionsOverride == null || optionsOverride == prevSame?.selectedOptions) prevSame?.maxPage else null,
            hasMore = false,
            error = null,
        )
        tagCategoryJob = scope.launch {
            val resolvedSchema = cachedSchema ?: withContext(Dispatchers.IO) {
                repo.getCategorySchema(sourceKey)
            }
            if (resolvedSchema.sourceKey == activeExploreSource?.key) {
                categorySchema = resolvedSchema
            }
            val finalGroups = if (isDedicatedRanking) {
                if (resolvedSchema.rankingOptions.isNotEmpty()) {
                    listOf(VeneraCategoryOptionGroup(options = resolvedSchema.rankingOptions))
                } else {
                    emptyList()
                }
            } else {
                resolvedSchema.activeOptionGroupsFor(category)
            }
            val finalSelected = when {
                optionsOverride != null && optionsOverride.size == finalGroups.size -> optionsOverride
                immediateSelected.size == finalGroups.size -> immediateSelected
                else -> finalGroups.map { it.options.firstOrNull()?.value.orEmpty() }
            }
            if (finalGroups != immediateGroups || finalSelected != immediateSelected) {
                activeTagCategory = activeTagCategory?.copy(
                    optionGroups = finalGroups,
                    selectedOptions = finalSelected,
                )
            }
            val res = withContext(Dispatchers.IO) {
                if (isDedicatedRanking) {
                    repo.loadRankingComics(
                        sourceKey = sourceKey,
                        optionValue = finalSelected.firstOrNull().orEmpty(),
                        page = safePage,
                    )
                } else {
                    repo.loadCategoryComics(
                        sourceKey = sourceKey,
                        category = category,
                        param = param,
                        options = finalSelected,
                        page = safePage,
                    )
                }
            }
            val reportedMax = res.maxPage?.takeIf { it > 0 }
            val hasMore = if (reportedMax != null) {
                safePage < reportedMax && res.comics.isNotEmpty()
            } else {
                res.comics.isNotEmpty()
            }
            val finalTagStreamKey = "${sourceKey}::${category}::${finalSelected.joinToString(",")}"
            val finalTagCarryIn = if (safePage > 1) tagCarryoverByKey["$finalTagStreamKey::$safePage"].orEmpty() else emptyList()
            val shown = alignTagComics(res.comics, hasMore, finalTagStreamKey, finalTagCarryIn, safePage)
            val tagTabId = "tag_${sourceKey}_${category}_p$safePage"
            if (shown.isNotEmpty()) {
                val earlyWarm = shown.take(6)
                if (earlyWarm.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        val gate = kotlinx.coroutines.sync.Semaphore(3)
                        coroutineScope {
                            earlyWarm.map { item ->
                                async(Dispatchers.IO) {
                                    if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                                        gate.withPermit {
                                            runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }
                if (isFeedSlideTransitioningState.value) {
                    withTimeoutOrNull(260L) {
                        snapshotFlow { !isFeedSlideTransitioningState.value }.first { it }
                    }
                }
                if (tagSnapshotsByTabId.size > 16) {
                    val oldestKey = tagSnapshotsByTabId.keys.firstOrNull { it != tagTabId && it != nextTagContId }
                    if (oldestKey != null) tagSnapshotsByTabId.remove(oldestKey)
                }
                tagSnapshotsByTabId[tagTabId] = shown
                tagSnapshotsByTabId[nextTagContId] = shown
            }
            activeTagCategory = ActiveTagCategoryState(
                sourceKey = sourceKey,
                sourceName = sourceName,
                displayLabel = displayLabel,
                category = category,
                param = param,
                isDedicatedRanking = isDedicatedRanking,
                optionGroups = finalGroups,
                selectedOptions = finalSelected,
                fromCategoryPanel = fromCategoryPanel,
                comics = shown,
                loading = false,
                page = safePage,
                bundledEndPage = safePage,
                maxPage = reportedMax,
                hasMore = hasMore,
                error = res.error,
            )
            tagPageBoundaries = if (shown.isNotEmpty()) {
                listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
            } else {
                emptyList()
            }
            tagVisiblePage = safePage
            extendTagGrid3BundleIfNeeded(
                initialRaw = res.comics,
                initialShown = shown,
                initialHasMore = hasMore,
                initialReportedMax = reportedMax,
                finalSelected = finalSelected,
                finalStreamKey = finalTagStreamKey,
                carryIn = finalTagCarryIn,
                tagTabId = tagTabId,
                contTagId = nextTagContId,
            )
        }
    }

    fun loadMoreTagCategoryPage(cat: ActiveTagCategoryState?) {
        if (cat == null || cat.loading || cat.loadingMore || !cat.hasMore) return
        val nextPage = cat.page + 1
        tagMoreJob?.cancel()
        activeTagCategory = cat.copy(loadingMore = true)
        tagMoreJob = scope.launch {
            val res = withContext(Dispatchers.IO) {
                if (cat.isDedicatedRanking) {
                    repo.loadRankingComics(
                        sourceKey = cat.sourceKey,
                        optionValue = cat.selectedOptions.firstOrNull().orEmpty(),
                        page = nextPage,
                    )
                } else {
                    repo.peekCachedCategoryComics(cat.sourceKey, cat.category, cat.param, cat.selectedOptions, nextPage)
                        ?: repo.loadCategoryComics(
                            sourceKey = cat.sourceKey,
                            category = cat.category,
                            param = cat.param,
                            options = cat.selectedOptions,
                            page = nextPage,
                        )
                }
            }
            val cur = activeTagCategory ?: return@launch
            if (cur.sourceKey != cat.sourceKey || cur.category != cat.category) return@launch
            val existingIds = cur.comics.mapTo(HashSet()) { it.id }
            val appended = res.comics.filter { existingIds.add(it.id) }
            if (res.comics.isNotEmpty()) {
                tagSnapshotsByTabId["tag_${cat.sourceKey}_${cat.category}_p$nextPage"] = res.comics
            }
            val reportedMax = res.maxPage?.takeIf { it > 0 } ?: cur.maxPage
            val nextHasMore = if (reportedMax != null) {
                nextPage < reportedMax && appended.isNotEmpty()
            } else {
                appended.isNotEmpty()
            }
            val prevTagSize = cur.comics.size
            activeTagCategory = cur.copy(
                comics = if (appended.isNotEmpty()) cur.comics + appended else cur.comics,
                loadingMore = false,
                page = if (appended.isNotEmpty()) nextPage else cur.page,
                bundledEndPage = if (appended.isNotEmpty()) nextPage else cur.bundledEndPage,
                maxPage = reportedMax,
                hasMore = nextHasMore,
            )
            if (appended.isNotEmpty()) {
                val baseBoundaries = tagPageBoundaries.ifEmpty {
                    listOf(ContinuousPageBoundary(page = cur.page, startIndex = 0))
                }
                tagPageBoundaries = if (baseBoundaries.any { it.page == nextPage }) {
                    baseBoundaries
                } else {
                    baseBoundaries + ContinuousPageBoundary(page = nextPage, startIndex = prevTagSize)
                }
            }
            scheduleTagNextPagePrefetch(
                cur.sourceKey,
                cur.category,
                cur.param,
                cur.selectedOptions,
                nextPage,
                nextHasMore,
                cur.isDedicatedRanking,
            )
        }
    }

    var loadedExploreSourceKey by remember { mutableStateOf<String?>(null) }
    var loadedSchemaSourceKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isFaceVisible, browseMode, activeExploreSource?.key) {
        if (!isFaceVisible || browseMode != OnlineBrowseMode.Comic) return@LaunchedEffect
        showPageJumpMenu = false
        showCategoryPanel = false
        val src = activeExploreSource
        val srcKey = src?.key
        val isContinuousNow = flipHost?.feedBrowseFlowState?.value == OnlineFeedBrowseFlow.ContinuousScroll
        val needsExploreLoad = src == null ||
            loadedExploreSourceKey != srcKey ||
            exploreComics.isEmpty() ||
            (isContinuousNow && explorePageBoundaries.isEmpty()) ||
            exploreError != null
        if (needsExploreLoad) {
            loadedExploreSourceKey = srcKey
            loadExplorePage(src, targetPage = 1, forceRefresh = false)
        }
        if (src != null) {
            if (loadedSchemaSourceKey != src.key || categorySchema == null) {
                categorySchemaLoading = true
                val loadedSchema = withContext(Dispatchers.IO) {
                    repo.getCategorySchema(src.key)
                }
                if (activeExploreSource.key == src.key) {
                    categorySchema = loadedSchema
                    loadedSchemaSourceKey = src.key
                    categorySchemaLoading = false
                }
            }
        } else {
            categorySchema = null
            loadedSchemaSourceKey = null
            categorySchemaLoading = false
        }
    }

    OnlineBrowsePendingRequestsEffects(
        flipHost = flipHost,
        repo = repo,
        novelController = novelController,
        browseMode = browseMode,
        searchExpanded = searchExpanded,
        isShowingSearch = isShowingSearch,
        searchQuery = searchQuery,
        enabledSources = enabledSources,
        allSources = allSources,
        searchableNovelSources = searchableNovelSources,
        onDismissActiveDetail = {
            activeComicLaunch = null
            if (flipHost != null) {
                flipHost.dismissActiveRootDetail()
            } else {
                heroAirborneKeyState.value = null
            }
        },
        onClearTagCategory = {
            activeTagCategory = null
            tagCategoryJob?.cancel()
        },
        onClearExpandedSearchSource = { expandedSearchSourceKey = null },
        onHidePageJumpMenu = { showPageJumpMenu = false },
        recordHistory = ::recordHistory,
        onLoadTagCategory = { sourceKey, sourceName, displayLabel, category, param ->
            loadTagCategoryPage(
                sourceKey = sourceKey,
                sourceName = sourceName,
                displayLabel = displayLabel,
                category = category,
                param = param,
                targetPage = 1,
            )
        },
        onRunSearch = { kw -> runSearch(kw, sourceKeyOverride = null) },
        directMatches = directMatches,
        onDirectMatchesChanged = { directMatches = it },
        onDirectMatchLoadingChanged = { directMatchLoading = it },
    )

    // Scheme 3A: Show 44dp Liquid Glass Pagination Bar in Explore OR Tag-Category browse (BOTH Comic & LightNovel!); collapse cleanly whenever Search is open!
    val showPaginationBar = !searchExpanded && (
        (browseMode == OnlineBrowseMode.Comic && (activeTagCategory != null || activeExploreSource != null)) ||
            (browseMode == OnlineBrowseMode.LightNovel && activeNovelSource != null)
        )
    val paginationBarExpandAnim = remember { Animatable(if (showPaginationBar) 1f else 0f) }
    LaunchedEffect(showPaginationBar) {
        val target = if (showPaginationBar) 1f else 0f
        paginationBarExpandAnim.animateTo(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        )
    }

    // Recent searches now live inside the `search_typing` FlowRow wall below the search bar (never a cramped 1-row strip!)
    val showRecentStrip = false
    val recentStripExpandAnim = remember { Animatable(0f) }

    val headerBaseTop = topInset + 10.dp + 44.dp
    // Uniform 12.dp vertical rhythm across Top Capsule -> Search Bar -> Recent Chips -> Segmented Track -> Content!
    val searchSlotFullHeightDp = 56.dp   // 12.dp top gap + 44.dp search pill
    val recentStripFullHeightDp = 42.dp  // 12.dp top gap + 30.dp chip row
    val paginationBarFullHeightDp = 56.dp // 12.dp top gap + 44.dp pagination pill (1:1 Shelf segmented bar!)
    // Baseline clearance matches Shelf `topEdgeClearance` 1:1 (pagination bar lives in Bottom Floating Mini-Dock!)
    val exploreTopEdgeClearance = headerBaseTop + 12.dp
    val dynamicChromeBottomDp = headerBaseTop +
        searchSlotFullHeightDp * searchExpandAnim.value.coerceIn(0f, 1f) +
        recentStripFullHeightDp * recentStripExpandAnim.value.coerceIn(0f, 1f) +
        12.dp
    val searchShiftDp = searchSlotFullHeightDp * searchExpandAnim.value.coerceIn(0f, 1f) +
        recentStripFullHeightDp * recentStripExpandAnim.value.coerceIn(0f, 1f)

    val savedWebComicsByKey = remember(browseMode, libraryBooks) {
        if (browseMode != OnlineBrowseMode.Comic) {
            emptyMap()
        } else {
            libraryBooks.asSequence()
                .filter { it.format == BookFormat.webComic }
                .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
                .mapNotNull { book ->
                    val meta = book.remoteComicMeta ?: return@mapNotNull null
                    "${meta.sourceKey}::${meta.comicId}" to book
                }
                .toMap()
        }
    }
    val savedWebNovelsByKey = remember(browseMode, libraryBooks, enabledNovelSources) {
        if (browseMode != OnlineBrowseMode.LightNovel) {
            emptyMap()
        } else {
            buildMap {
                libraryBooks.forEach { book ->
                    val meta = book.remoteNovelMeta ?: return@forEach
                    novelController.repo.shelfLookupKeys(meta).forEach { key ->
                        put(key, book)
                    }
                }
            }
        }
    }

    val rootPreBlurredHoldersForPopovers = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
    // Only attach a local full-screen Vitro offscreen FBO + opaque canvas backdrop when standalone
    // (no root SharedPreBlurredVitroBackdrop): inside MainAppShell, popovers already sample rootPreBlur,
    // so painting an opaque `canvasBg` here would needlessly cover root `DitheredDockBottomThemeGlow`
    // while a popover is open and snap the bottom ambient glow back on dismiss!
    val anyPopoverBackdropActive by remember(
        flipHost,
        rootPreBlurredHoldersForPopovers,
    ) {
        derivedStateOf {
            rootPreBlurredHoldersForPopovers.isEmpty() && (
                showCategoryPanel ||
                    categoryPanelPresenting ||
                    showPageJumpMenu ||
                    pageJumpPopoverPresenting ||
                    categoryAnchorVisibility < 0.995f ||
                    pageJumpAnchorVisibility < 0.995f ||
                    flipHost?.showSourceMenuState?.value == true ||
                    flipHost?.sourceMenuPresentingState?.value == true ||
                    flipHost?.showModeMenuState?.value == true ||
                    flipHost?.showMoreMenuState?.value == true ||
                    flipHost?.showSearchSortMenuState?.value == true ||
                    flipHost?.showSearchFilterMenuState?.value == true ||
                    flipHost?.rightActionMenuPresentingState?.value == true ||
                    novelLoginDialogSource != null ||
                    novelLoginSheetPresenting
                )
        }
    }
    val needLocalWallBackdrop by remember(
        sharedTopChromeHostTop,
        searchExpanded,
    ) {
        derivedStateOf {
            sharedTopChromeHostTop == null ||
                searchExpanded ||
                searchExpandAnim.value > 0.001f ||
                recentStripExpandAnim.value > 0.001f
        }
    }

    val feedBrowseFlow = flipHost?.feedBrowseFlowState?.value ?: OnlineFeedBrowseFlow.ContinuousScroll
    val isContinuousScrollFlow = feedBrowseFlow == OnlineFeedBrowseFlow.ContinuousScroll
    SideEffect {
        novelController.isPagedBrowseFlow = !isContinuousScrollFlow
        novelController.isListViewMode = viewMode == OnlineComicViewMode.List
    }
    var lastObservedBrowseFlow by remember { mutableStateOf(feedBrowseFlow) }
    LaunchedEffect(feedBrowseFlow) {
        if (lastObservedBrowseFlow != feedBrowseFlow) {
            lastObservedBrowseFlow = feedBrowseFlow
            novelController.isPagedBrowseFlow = !isContinuousScrollFlow
            novelController.isListViewMode = viewMode == OnlineComicViewMode.List
            if (browseMode == OnlineBrowseMode.LightNovel) {
                if (activeNovelSource != null && novelController.activeKind != null) {
                    novelController.loadExplore(activeNovelSource, novelController.activeKind, page = 1, forceRefresh = false)
                }
            } else {
                val catNow = activeTagCategory
                if (catNow != null) {
                    loadTagCategoryPage(
                        sourceKey = catNow.sourceKey,
                        sourceName = catNow.sourceName,
                        displayLabel = catNow.displayLabel,
                        category = catNow.category,
                        param = catNow.param,
                        targetPage = 1,
                        isDedicatedRanking = catNow.isDedicatedRanking,
                        optionsOverride = catNow.selectedOptions,
                        fromCategoryPanel = catNow.fromCategoryPanel,
                    )
                } else if (activeExploreSource != null) {
                    loadExplorePage(activeExploreSource, targetPage = 1, forceRefresh = false)
                }
            }
        }
    }

    LaunchedEffect(
        browseMode,
        activeExploreSource?.key,
        activeTagCategory?.sourceKey,
        activeTagCategory?.category,
        activeNovelSource?.bookSourceUrl,
        novelController.selectedKindIdx,
        feedBrowseFlow,
    ) {
        pendingContinuousJumpTargetPage = null
    }
    LaunchedEffect(
        isContinuousScrollFlow,
        browseMode,
        activeTagCategory?.category,
        novelController.explorePageBoundaries,
        tagPageBoundaries,
        explorePageBoundaries,
        pendingContinuousJumpTargetPage,
    ) {
        val targetJumpPage = pendingContinuousJumpTargetPage ?: return@LaunchedEffect
        if (!isContinuousScrollFlow) {
            pendingContinuousJumpTargetPage = null
            return@LaunchedEffect
        }
        val boundaries = when {
            browseMode == OnlineBrowseMode.LightNovel -> novelController.explorePageBoundaries
            !searchExpanded && activeTagCategory != null -> tagPageBoundaries
            else -> explorePageBoundaries
        }
        val startIdx = findContinuousPageStartIndex(targetJumpPage, boundaries) ?: return@LaunchedEffect
        pendingContinuousJumpTargetPage = null
        when {
            browseMode == OnlineBrowseMode.LightNovel -> novelController.continuousVisiblePage = targetJumpPage
            !searchExpanded && activeTagCategory != null -> tagVisiblePage = targetJumpPage
            else -> exploreVisiblePage = targetJumpPage
        }
        requestContinuousScroll(targetIndex = startIdx, animate = true, isReset = false, targetPage = targetJumpPage)
    }

    fun goToActiveExplorePage(targetP: Int) {
        val safeTarget = targetP.coerceAtLeast(1)
        if (browseMode == OnlineBrowseMode.LightNovel) {
            if (isContinuousScrollFlow) {
                val loadedIdx = findContinuousPageStartIndex(safeTarget, novelController.explorePageBoundaries)
                if (loadedIdx != null) {
                    pendingContinuousJumpTargetPage = null
                    novelController.continuousVisiblePage = safeTarget
                    requestContinuousScroll(targetIndex = loadedIdx, animate = true, isReset = false, targetPage = safeTarget)
                } else {
                    // Immediately start the horizontal page-turn slide animation on Frame 0
                    // instead of waiting on the old page until the network response arrives.
                    pendingContinuousJumpTargetPage = null
                    novelController.loadExplore(activeNovelSource, novelController.activeKind, safeTarget)
                }
            } else {
                pendingContinuousJumpTargetPage = null
                novelController.loadExplore(activeNovelSource, novelController.activeKind, safeTarget)
            }
        } else {
            val catNow = if (!searchExpanded) activeTagCategory else null
            if (catNow != null) {
                if (isContinuousScrollFlow) {
                    val loadedIdx = findContinuousPageStartIndex(safeTarget, tagPageBoundaries)
                    if (loadedIdx != null) {
                        pendingContinuousJumpTargetPage = null
                        tagVisiblePage = safeTarget
                        requestContinuousScroll(targetIndex = loadedIdx, animate = true, isReset = false, targetPage = safeTarget)
                    } else {
                        pendingContinuousJumpTargetPage = null
                        loadTagCategoryPage(
                            sourceKey = catNow.sourceKey,
                            sourceName = catNow.sourceName,
                            displayLabel = catNow.displayLabel,
                            category = catNow.category,
                            param = catNow.param,
                            targetPage = safeTarget,
                            isDedicatedRanking = catNow.isDedicatedRanking,
                            optionsOverride = catNow.selectedOptions,
                            fromCategoryPanel = catNow.fromCategoryPanel,
                        )
                    }
                } else {
                    pendingContinuousJumpTargetPage = null
                    loadTagCategoryPage(
                        sourceKey = catNow.sourceKey,
                        sourceName = catNow.sourceName,
                        displayLabel = catNow.displayLabel,
                        category = catNow.category,
                        param = catNow.param,
                        targetPage = safeTarget,
                        isDedicatedRanking = catNow.isDedicatedRanking,
                        optionsOverride = catNow.selectedOptions,
                        fromCategoryPanel = catNow.fromCategoryPanel,
                    )
                }
            } else {
                if (isContinuousScrollFlow) {
                    val loadedIdx = findContinuousPageStartIndex(safeTarget, explorePageBoundaries)
                    if (loadedIdx != null) {
                        pendingContinuousJumpTargetPage = null
                        exploreVisiblePage = safeTarget
                        requestContinuousScroll(targetIndex = loadedIdx, animate = true, isReset = false, targetPage = safeTarget)
                    } else {
                        pendingContinuousJumpTargetPage = null
                        loadExplorePage(activeExploreSource, safeTarget)
                    }
                } else {
                    pendingContinuousJumpTargetPage = null
                    loadExplorePage(activeExploreSource, safeTarget)
                }
            }
        }
    }

    fun goToSingleSourceSearchPage(targetP: Int) {
        val srcKey = expandedSearchSourceKey
        if (srcKey.isNullOrBlank()) return
        if (browseMode == OnlineBrowseMode.LightNovel) {
            novelController.goToSingleSourceSearchPage(srcKey, targetP)
        } else {
            val safeP = targetP.coerceAtLeast(1)
            val activeOpts = comicSearchOptionsBySource[srcKey].orEmpty()
            searchJob?.cancel()
            searchSections = searchSections.map { sec ->
                if (sec.sourceKey == srcKey) {
                    sec.copy(
                        comics = emptyList(),
                        loading = true,
                        loadingMore = false,
                        currentPage = safeP,
                        error = null,
                    )
                } else {
                    sec
                }
            }
            searchJob = scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching { repo.searchSource(srcKey, submittedQuery, options = activeOpts, page = safeP) }.getOrNull()
                }
                searchSections = searchSections.map { sec ->
                    if (sec.sourceKey == srcKey) {
                        if (res != null) {
                            sec.copy(
                                comics = res.comics,
                                loading = false,
                                loadingMore = false,
                                nextToken = res.nextToken,
                                hasMore = ((res.maxPage ?: safeP) > safeP || !res.nextToken.isNullOrBlank()) && res.comics.isNotEmpty(),
                                currentPage = safeP,
                                error = null,
                            )
                        } else {
                            sec.copy(loading = false, loadingMore = false, error = "翻页失败，请重试")
                        }
                    } else {
                        sec
                    }
                }
            }
        }
    }

    val darkTopCoolBlackHeightPx = with(density) { (topInset + 148.dp).toPx() }
    val darkTopCoolBlackBrush = remember(palette.isLight, darkTopCoolBlackHeightPx) {
        if (palette.isLight || darkTopCoolBlackHeightPx <= 1f) {
            null
        } else {
            val coolBlack = Color(0xFF0C0C11)
            Brush.verticalGradient(
                0.00f to coolBlack,
                0.42f to coolBlack.copy(alpha = 0.94f),
                0.72f to coolBlack.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = darkTopCoolBlackHeightPx,
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (anyPopoverBackdropActive) Modifier.glassSceneBackdrop(popoverBackdrop) else Modifier)
            .drawBehind {
                if (anyPopoverBackdropActive) {
                    drawRect(canvasBg)
                    if (darkTopCoolBlackBrush != null) {
                        // Keep top cool-black (#0C0C11) behind top Liquid Glass capsules & popovers
                        // when popoverBackdrop paints an opaque canvas backing.
                        drawRect(
                            brush = darkTopCoolBlackBrush,
                            size = Size(size.width, darkTopCoolBlackHeightPx),
                        )
                    }
                }
            },
    ) {
        val containerWidthDp = maxWidth
        val containerHeightDp = maxHeight

        val gridMetrics = computeOnlineBrowseFeedGridMetrics(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            exploreTopEdgeClearance = exploreTopEdgeClearance,
            dockBottom = dockBottom,
            dockPillTopFromBottom = dockPillTopFromBottom,
            topInset = topInset,
            searchShiftDp = searchShiftDp,
            viewMode = viewMode,
            palette = palette,
        )
        SideEffect {
            novelController.coverlessAvailStageHeightDp = gridMetrics.listAvailStageHeightDp.value
        }

        // ── Layer 1: Scrollable Open-Canvas Content captured by localWallBackdrop
        //    CRITICAL: glassBackdrop MUST precede background(canvasBg) so canvasBg is recorded inside the backdrop!
        //    Attach a local SharedPreBlurredVitroBackdrop ONLY when `needLocalWallBackdrop` is active (e.g. search bar open)
        //    so the Online Search Bar renders via the exact same single-pass AGSL glass & Fresnel contact shadow as Top/Shelf capsules
        //    with ZERO RenderNode cycles and ZERO overhead during normal Explore browsing. ──
        val onlineIsRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
        val onlinePreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
            blurLevel = readingStyle.glassBlurLevel,
            liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
        )
        val onlinePreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
            blurLevel = readingStyle.glassBlurLevel,
        )
        val useOnlineTopPreBlur = needLocalWallBackdrop &&
            !onlineIsRobolectric &&
            onlinePreBlurScale > 0f &&
            onlinePreBlurDp > 0.01f
        val onlineTopPreBlur = com.squartor.reader.ui.glass.rememberSharedPreBlurredVitroBackdrop(
            enabled = useOnlineTopPreBlur,
        )
        val onlineWallCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val parentPreBlurredHolders = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
        val parentPreBlurredLayers = com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers.current
        val onlineChromeVitroBackdrop = when {
            useOnlineTopPreBlur && onlineTopPreBlur.backdrop != null -> onlineTopPreBlur.backdrop
            needLocalWallBackdrop -> localWallBackdrop
            else -> null
        }
        val onlinePreBlurredHolders = remember(useOnlineTopPreBlur, onlineTopPreBlur, parentPreBlurredHolders) {
            if (useOnlineTopPreBlur && onlineTopPreBlur.backdrop != null) {
                parentPreBlurredHolders + onlineTopPreBlur
            } else {
                parentPreBlurredHolders
            }
        }
        val onlinePreBlurredLayers = remember(useOnlineTopPreBlur, onlineTopPreBlur, parentPreBlurredLayers) {
            if (useOnlineTopPreBlur && onlineTopPreBlur.backdrop != null) {
                parentPreBlurredLayers + onlineTopPreBlur.outputLayer
            } else {
                parentPreBlurredLayers
            }
        }

        // Show clean shimmer skeleton cards while the Explore sheet is rising before `isFaceVisible`
        // triggers `loadExplorePage` on settle, preventing any brief empty-state flash on the sheet.
        val awaitingInitialExploreLoad = browseMode == OnlineBrowseMode.Comic &&
            activeExploreSource != null &&
            loadedExploreSourceKey != activeExploreSource.key &&
            exploreComics.isEmpty() &&
            exploreError == null
        OnlineBrowseFeedStageLayer(
            onlineWallCoordsRef = onlineWallCoordsRef,
            useOnlineTopPreBlur = useOnlineTopPreBlur,
            isFlippingNowState = isFlippingNowState,
            searchExpandAnim = searchExpandAnim,
            palette = palette,
            onlinePreBlurDp = onlinePreBlurDp,
            onlinePreBlurScale = onlinePreBlurScale,
            onlineTopPreBlur = onlineTopPreBlur,
            localWallBackdrop = localWallBackdrop,
            needLocalWallBackdrop = needLocalWallBackdrop,
            canvasBg = canvasBg,
            browseMode = browseMode,
            enabledSources = enabledSources,
            enabledNovelSources = enabledNovelSources,
            searchableNovelSources = searchableNovelSources,
            metrics = gridMetrics,
            accent = accent,
            accentOnGlass = accentOnGlass,
            ctaInk = ctaInk,
            flipHost = flipHost,
            searchExpanded = searchExpanded,
            novelController = novelController,
            isShowingSearch = isShowingSearch,
            expandedSearchSourceKey = expandedSearchSourceKey,
            retainedSingleSearchKey = retainedSingleSearchKey,
            onExpandedSearchSourceKeyChanged = { expandedSearchSourceKey = it },
            searchPresenceProvider = { searchPresence.value },
            searchPushBackModeProvider = { searchPushBackMode },
            singleSearchPresenceProvider = { singleSearchPresence.value },
            activeTagCategory = activeTagCategory,
            activeExploreSource = activeExploreSource,
            activeNovelSource = activeNovelSource,
            explorePage = explorePage,
            exploreContinuousAnchorPage = exploreContinuousAnchorPage,
            tagContinuousAnchorPage = tagContinuousAnchorPage,
            viewMode = viewMode,
            feedBrowseFlow = feedBrowseFlow,
            isContinuousScrollFlow = isContinuousScrollFlow,
            searchQuery = searchQuery,
            searchHistory = searchHistory,
            onClearSearchHistory = { searchHistory = emptyList() },
            directMatches = directMatches,
            directMatchLoading = directMatchLoading,
            savedWebComicsByKey = savedWebComicsByKey,
            savedWebNovelsByKey = savedWebNovelsByKey,
            dynamicChromeBottomDp = dynamicChromeBottomDp,
            repo = repo,
            heroSlotAlphaProvider = heroSlotAlphaProvider,
            liveComicCoverRects = liveComicCoverRects,
            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
            context = context,
            focusManager = focusManager,
            keyboardController = keyboardController,
            recordHistory = ::recordHistory,
            runSearch = { kw -> runSearch(kw) },
            launchOnlineComicDetail = ::launchOnlineComicDetail,
            searchSections = searchSections,
            exploreComics = exploreComics,
            exploreLoading = exploreLoading || awaitingInitialExploreLoad,
            exploreLoadingMore = exploreLoadingMore,
            exploreError = exploreError,
            exploreHasMore = exploreHasMore,
            exploreSnapshotsByTabId = exploreSnapshotsByTabId,
            tagSnapshotsByTabId = tagSnapshotsByTabId,
            isFeedSlideTransitioningState = isFeedSlideTransitioningState,
            onRetryExplore = { loadExplorePage(activeExploreSource, explorePage, forceRefresh = true) },
            onRetryTagCategory = { cat ->
                loadTagCategoryPage(
                    sourceKey = cat.sourceKey,
                    sourceName = cat.sourceName,
                    displayLabel = cat.displayLabel,
                    category = cat.category,
                    param = cat.param,
                    targetPage = cat.page,
                    isDedicatedRanking = cat.isDedicatedRanking,
                    optionsOverride = cat.selectedOptions,
                    fromCategoryPanel = cat.fromCategoryPanel,
                )
            },
            onLoadNextExplorePage = {
                loadExplorePage(
                    activeExploreSource,
                    resolveNextExploreRemotePage(explorePage, exploreBundledEndPage, isContinuousScrollFlow),
                )
            },
            onLoadMoreExplorePage = { loadMoreExplorePage(activeExploreSource) },
            onLoadNextTagCategoryPage = { cat ->
                loadTagCategoryPage(
                    sourceKey = cat.sourceKey,
                    sourceName = cat.sourceName,
                    displayLabel = cat.displayLabel,
                    category = cat.category,
                    param = cat.param,
                    targetPage = resolveNextExploreRemotePage(cat.page, cat.bundledEndPage, isContinuousScrollFlow),
                    isDedicatedRanking = cat.isDedicatedRanking,
                    optionsOverride = cat.selectedOptions,
                    fromCategoryPanel = cat.fromCategoryPanel,
                )
            },
            onLoadMoreTagCategoryPage = ::loadMoreTagCategoryPage,
            onLoadMoreSourceSearch = ::loadMoreSourceSearch,
            onOpenNovelLogin = { src -> novelLoginDialogSource = src },
            tagPageBoundaries = tagPageBoundaries,
            explorePageBoundaries = explorePageBoundaries,
            continuousScrollCommand = continuousScrollCommand,
            isContinuousScrollResetting = isContinuousScrollResetting,
            onContinuousScrollCommandHandled = { handledToken ->
                if (continuousScrollCommand?.token == handledToken) {
                    isContinuousScrollResetting = false
                }
            },
            onContinuousVisiblePageChanged = { modeTag, visibleP ->
                when {
                    modeTag.startsWith("novel_") -> {
                        if (novelController.continuousVisiblePage != visibleP) {
                            novelController.continuousVisiblePage = visibleP
                        }
                    }
                    modeTag.startsWith("tag_cat_") -> {
                        if (tagVisiblePage != visibleP) {
                            tagVisiblePage = visibleP
                        }
                    }
                    else -> {
                        if (exploreVisiblePage != visibleP) {
                            exploreVisiblePage = visibleP
                        }
                    }
                }
            },
        )

        // ── Layer 1.5 + Layer 2: StatusBarEdgeVeil + Floating Liquid Glass Secondary Chrome ──
        CompositionLocalProvider(
            com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops provides onlinePreBlurredHolders,
            com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers provides onlinePreBlurredLayers,
        ) {
        OnlineBrowseSecondaryChromeOverlay(
            topInset = topInset,
            headerBaseTop = headerBaseTop,
            canvasBg = canvasBg,
            accentOnGlass = accentOnGlass,
            palette = palette,
            browseMode = browseMode,
            searchExpanded = searchExpanded,
            searchQuery = searchQuery,
            searchHistory = searchHistory,
            showRecentStrip = showRecentStrip,
            showPaginationBar = showPaginationBar,
            searchExpandAnim = searchExpandAnim,
            recentStripExpandAnim = recentStripExpandAnim,
            paginationBarExpandAnim = paginationBarExpandAnim,
            searchSlotFullHeightDp = searchSlotFullHeightDp,
            recentStripFullHeightDp = recentStripFullHeightDp,
            focusRequester = focusRequester,
            effectiveWallBackdrop = onlineChromeVitroBackdrop,
            // When backed by our single-pass AGSL pre-blur pipeline, keep live pre-blurred
            // 2D blit + optical rim active during 3D flip (zero RuntimeShader -> zero HWUI
            // dark truncation, seamless handoff on settle); only suspend when falling back.
            suspendLocalGlass = if (useOnlineTopPreBlur && onlineTopPreBlur.backdrop != null) {
                false
            } else {
                isFlippingNowState.value
            },
            t2sEnabled = t2sEnabled,
            activeExploreSource = activeExploreSource,
            activeTagCategory = activeTagCategory,
            explorePage = if (isContinuousScrollFlow) exploreVisiblePage else explorePage,
            exploreLoadedMaxPage = explorePage,
            exploreBundledEndPage = exploreBundledEndPage,
            exploreMaxPage = exploreMaxPage,
            exploreHasMore = exploreHasMore,
            exploreLoading = exploreLoading,
            activeNovelSource = activeNovelSource,
            novelController = novelController,
            isContinuousScrollFlow = isContinuousScrollFlow,
            continuousTagPage = tagVisiblePage,
            categoryAnchorVisibilityProvider = { categoryAnchorVisibility },
            pageJumpAnchorVisibilityProvider = { pageJumpAnchorVisibility },
            onCategoryAnchorRectPlaced = { rect ->
                val prev = categoryAnchorRect
                if (prev == null || abs(prev.left - rect.left) > 1f || abs(prev.top - rect.top) > 1f || abs(prev.width - rect.width) > 1f) {
                    categoryAnchorRect = rect
                }
            },
            onPageJumpAnchorRectPlaced = { rect ->
                val prev = pageJumpAnchorRect
                if (prev == null || abs(prev.left - rect.left) > 1f || abs(prev.top - rect.top) > 1f || abs(prev.width - rect.width) > 1f) {
                    pageJumpAnchorRect = rect
                }
            },
            onSearchQueryChanged = { next ->
                flipHost?.searchQueryState?.value = next
                if (next.isBlank()) {
                    expandedSearchSourceKey = null
                    if (browseMode == OnlineBrowseMode.LightNovel) {
                        novelController.clearSearch()
                    } else {
                        searchJob?.cancel()
                        submittedQuery = ""
                        searchSections = emptyList()
                    }
                }
            },
            onSubmitSearch = {
                if (browseMode == OnlineBrowseMode.LightNovel) {
                    val kw = searchQuery.trim()
                    if (kw.isNotEmpty()) {
                        recordHistory(kw)
                        flipHost?.resetSingleSearchRefine()
                        expandedSearchSourceKey = null
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        novelController.runSearch(kw, searchableNovelSources)
                    }
                } else {
                    runSearch()
                }
            },
            onRunHistorySearch = { kw -> runSearch(kw) },
            onClearHistory = {
                searchHistory = emptyList()
                saveOnlineSearchHistory(context, emptyList())
            },
            onCategoryClick = {
                showPageJumpMenu = false
                showCategoryPanel = !showCategoryPanel
            },
            onPageJumpClick = {
                showCategoryPanel = false
                showPageJumpMenu = !showPageJumpMenu
            },
            onGoToPage = { targetP -> goToActiveExplorePage(targetP) },
            isSingleSearchDrill = flipHost?.isSingleSearchDrillDownState?.value == true,
            singleSearchFilterLabel = run {
                val fh = flipHost
                val hasActive = fh != null && (fh.singleSearchServerFilterActiveState.value || fh.singleSearchServerSortActiveState.value)
                if (hasActive) {
                    fh.singleSearchServerFilterLabelState.value?.takeIf { it.isNotBlank() } ?: "已筛选"
                } else {
                    "筛选"
                }
            },
            singleSearchFilterActive = flipHost?.singleSearchServerFilterActiveState?.value == true ||
                flipHost?.singleSearchServerSortActiveState?.value == true,
            singleSearchPage = activeSingleSearchForPill?.currentPage ?: 1,
            singleSearchHasMore = activeSingleSearchForPill?.hasMore == true,
            singleSearchLoading = activeSingleSearchForPill?.loading == true || activeSingleSearchForPill?.loadingMore == true,
            onSingleSearchFilterClick = {
                showPageJumpMenu = false
                flipHost?.openSearchFilterMenu()
            },
            onSingleSearchGoToPage = { targetP -> goToSingleSourceSearchPage(targetP) },
            onSingleSearchPageJumpClick = {
                flipHost?.showSearchFilterMenuState?.value = false
                showPageJumpMenu = !showPageJumpMenu
            },
            searchPresenceProvider = { searchPresence.value },
            searchPushBackModeProvider = { searchPushBackMode },
            singleSearchRetainedActive = retainedSingleSearchKey != null,
            singleSearchPresenceProvider = { singleSearchPresence.value },
        )
        }
    }

    // ── Popovers (Page-Jump, Category/Ranking Morphing Panel, Source, Mode, More) + Legado Login Sheet ──
    // Lazily mount the 7-popover + login-dialog layer only once any popover or dialog is actually
    // opened, keeping cold Explore Frame-0 composition lean while preserving zero-lag dismissal tails.
    val anyBrowsePopoverActiveNow = showPageJumpMenu ||
        pageJumpPopoverPresenting ||
        showCategoryPanel ||
        categoryPanelPresenting ||
        novelLoginDialogSource != null ||
        novelLoginSheetPresenting ||
        flipHost?.showSourceMenuState?.value == true ||
        flipHost?.sourceMenuPresentingState?.value == true ||
        flipHost?.showModeMenuState?.value == true ||
        flipHost?.showMoreMenuState?.value == true ||
        flipHost?.showSearchSortMenuState?.value == true ||
        flipHost?.showSearchFilterMenuState?.value == true ||
        flipHost?.rightActionMenuPresentingState?.value == true
    var hasEverOpenedBrowsePopover by remember { mutableStateOf(anyBrowsePopoverActiveNow) }
    if (anyBrowsePopoverActiveNow && !hasEverOpenedBrowsePopover) {
        hasEverOpenedBrowsePopover = true
    }
    if (hasEverOpenedBrowsePopover) {
        // Prefer the root pre-blurred backdrop (same holder driving Top Capsules & Mini-Dock) so Discovery
        // Stretch popovers (`分类` / `页码`) run the true single-pass AGSL liquid-neck shader with zero
        // redundant full-screen Vitro FBO pass; fall back to local `popoverBackdrop` when standalone.
        val resolvedPopoverBackdrop = rootPreBlurredHoldersForPopovers.firstOrNull()?.backdrop ?: popoverBackdrop
        OnlineBrowsePopoversLayer(
        palette = palette,
        accentOnGlass = accentOnGlass,
        t2sEnabled = t2sEnabled,
        browseMode = browseMode,
        viewMode = viewMode,
        searchExpanded = searchExpanded,
        isShowingSearch = isShowingSearch,
        submittedQuery = submittedQuery,
        flipHost = flipHost,
        effectivePopoverBackdrop = resolvedPopoverBackdrop,
        enabledSources = enabledSources,
        explorableSources = explorableSources,
        selectedSourceKey = selectedSourceKey,
        selectedSource = selectedSource,
        activeExploreSource = activeExploreSource,
        activeTagCategory = activeTagCategory,
        explorePage = if (isContinuousScrollFlow) exploreVisiblePage else explorePage,
        exploreLoadedMaxPage = explorePage,
        exploreBundledEndPage = exploreBundledEndPage,
        exploreMaxPage = exploreMaxPage,
        isContinuousScrollFlow = isContinuousScrollFlow,
        continuousTagPage = tagVisiblePage,
        categorySchema = categorySchema,
        categorySchemaLoading = categorySchemaLoading,
        enabledNovelSources = enabledNovelSources,
        explorableNovelSources = explorableNovelSources,
        activeNovelSource = activeNovelSource,
        novelController = novelController,
        expandedSearchSourceKey = expandedSearchSourceKey,
        singleSearchPage = activeSingleSearchForPill?.currentPage ?: 1,
        singleSearchHasMore = activeSingleSearchForPill?.hasMore == true,
        onSingleSearchGoToPage = { targetP -> goToSingleSourceSearchPage(targetP) },
        activeComicSearchOptions = expandedSearchSourceKey?.let { comicSearchOptionsBySource[it] }.orEmpty(),
        onApplyComicSearchOptions = { srcKey, options, isDefault ->
            flipHost?.singleSearchServerFilterActiveState?.value = !isDefault
            reloadSingleComicSearchWithOptions(srcKey, options)
        },
        showPageJumpMenu = showPageJumpMenu,
        pageJumpAnchorRect = pageJumpAnchorRect,
        onDismissPageJumpMenu = { showPageJumpMenu = false },
        onPageJumpPresentingChanged = { pageJumpPopoverPresenting = it },
        onPageJumpAnchorVisibilityChanged = { vis ->
            rawPageJumpAnchorVisibility = vis
            if (vis >= 0.99f) {
                pageJumpAnchorVisibility = 1f
            }
        },
        showCategoryPanel = showCategoryPanel,
        categoryAnchorRect = categoryAnchorRect,
        onDismissCategoryPanel = { showCategoryPanel = false },
        onCategoryPanelPresentingChanged = { categoryPanelPresenting = it },
        onCategoryAnchorVisibilityChanged = { vis ->
            rawCategoryAnchorVisibility = vis
            if (vis >= 0.99f) {
                categoryAnchorVisibility = 1f
            }
        },
        novelLoginDialogSource = novelLoginDialogSource,
        onOpenNovelLoginDialog = { src -> novelLoginDialogSource = src },
        onDismissNovelLoginDialog = { novelLoginDialogSource = null },
        onGoToPage = { targetP -> goToActiveExplorePage(targetP) },
        onSelectComicSource = { src ->
            selectedSourceKey = src.key
            saveComicSourceKey(context, src.key)
            expandedSearchSourceKey = null
            activeTagCategory = null
            tagCategoryJob?.cancel()
            explorePage = 1
            exploreBundledEndPage = 1
            exploreContinuousAnchorPage = 1
            tagContinuousAnchorPage = 1
            exploreVisiblePage = 1
            explorePageBoundaries = emptyList()
            requestContinuousScroll(targetIndex = 0, animate = false, isReset = true, targetPage = 1)
            if (isShowingSearch) {
                runSearch(submittedQuery, sourceKeyOverride = null)
            } else {
                searchSections = emptyList()
                loadExplorePage(src, targetPage = 1, forceRefresh = false)
            }
        },
        onNovelSourceOrKindResetToFirstPage = {
            requestContinuousScroll(targetIndex = 0, animate = false, isReset = true, targetPage = 1)
        },
        onSelectDefaultExplore = {
            tagCategoryJob?.cancel()
            activeTagCategory = null
        },
        onSelectRankingWithOptions = { src, rankingItem, isDedicated, selectedOpts ->
            loadTagCategoryPage(
                sourceKey = src.key,
                sourceName = src.name,
                displayLabel = rankingItem?.displayLabel ?: "排行",
                category = rankingItem?.label ?: "排行",
                param = rankingItem?.param,
                targetPage = 1,
                isDedicatedRanking = isDedicated,
                optionsOverride = selectedOpts,
                fromCategoryPanel = true,
            )
        },
        onSelectCategoryItem = { src, item, selectedOpts ->
            if (item.itemType == "search") {
                activeTagCategory = null
                tagCategoryJob?.cancel()
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = item.label
                runSearch(item.label, sourceKeyOverride = src.key)
            } else {
                loadTagCategoryPage(
                    sourceKey = src.key,
                    sourceName = src.name,
                    displayLabel = item.displayLabel,
                    category = item.label,
                    param = item.param,
                    targetPage = 1,
                    isDedicatedRanking = false,
                    optionsOverride = selectedOpts,
                    fromCategoryPanel = true,
                )
            }
        },
        activeSingleSearchComics = activeSingleSearchForPill?.comics.orEmpty(),
        )
    }

    // ── Standalone fallback Detail Host (when embedded inside MainAppShell, MainOnlineComicDetailSlot owns Detail at z=65f) ──
    if (flipHost == null) {
        OnlineBrowseDetailOverlayHostBridge(
            activeComicLaunch = activeComicLaunch,
            isReaderOpen = isReaderOpen,
            flipHost = null,
            repo = repo,
            novelController = novelController,
            palette = palette,
            libraryBooks = libraryBooks,
            heroAirborneKeyState = heroAirborneKeyState,
            onOpenBook = onOpenBook,
            onDismissFinished = {
                activeComicLaunch = null
                heroAirborneKeyState.value = null
            },
        )
    }
}

/**
 * Guards against `PredictiveBackHandler` self-cancellation: mutating the state that controls
 * `enabled` on commit cancels the handler's own coroutine with `CancellationException`. Only an
 * uncommitted cancellation while the layer is still active should launch a cancel-rebound back to
 * `1.0f`.
 */
internal fun shouldReboundPredictiveBackOnCancellation(
    committed: Boolean,
    alreadyCommitting: Boolean,
    layerStillActive: Boolean,
): Boolean = !committed && !alreadyCommitting && layerStillActive
