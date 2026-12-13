package com.squartor.reader.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.comic.VeneraCategoryItem
import com.squartor.reader.comic.VeneraCategoryOptionGroup
import com.squartor.reader.comic.VeneraCategorySchema
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.computeMainDockBottomDp
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIsolatedVitroBackdrop
import com.squartor.reader.ui.glass.syncVitroBackdropCoordinates
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingNowOnlineComicSearchFace(
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    onOpenBook: (BookEntry, Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val flipHost = LocalHomeSearchFlipHost.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val repo = remember(context) { VeneraSourceRepository.getInstance(context) }

    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave
    // CRITICAL: Do NOT sample `LocalVitroBackdrop.current` here — `ReadingNowScreen` overrides it with Tab 0's
    // front-face diagonal waterfall! Use the Comic face's own `popoverBackdrop` (wrapping Layer 1 + Layer 2)
    // so popovers refract ONLY the Comic face with ZERO front-waterfall bleed-through!
    val localWallBackdrop = rememberGlassBackdrop()
    val popoverBackdrop = rememberGlassBackdrop()
    // CRITICAL: Keep as State (do NOT delegate `by`) so toggling flip state NEVER recomposes this
    // 2595-line composable on Frame 1 or settle; read `.value` strictly inside draw phase / fallback.
    val isFlippingNowState = remember(flipHost) {
        derivedStateOf {
            flipHost != null && flipHost.flipProgressState.floatValue in
                com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_LOW..com.squartor.reader.ui.glass.DUAL_FACE_FLIP_REST_HIGH
        }
    }
    val effectiveWallBackdrop = if (useRealtimeBackdrop) localWallBackdrop else null
    val effectivePopoverBackdrop = if (useRealtimeBackdrop) popoverBackdrop else null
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
    var activeComicLaunch by remember { mutableStateOf<ActiveOnlineComicLaunch?>(null) }
    // Draw-phase-only airborne slot state (1:1 LocalHeroBookSlotAlpha for local books):
    // NEVER read in composition so Open landing, Close Frame 0, and Close flight cause ZERO
    // ReadingNowOnlineComicSearchFace recompositions and ZERO heroUnifiedSharpLayer FBO dirtying!
    val heroAirborneKeyState = remember { mutableStateOf<String?>(null) }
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
                liveComicCoverRects[key]?.second?.takeIf {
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

    fun launchOnlineComicDetail(rawLaunch: ActiveOnlineComicLaunch) {
        val nextKey = "${rawLaunch.summary.sourceKey}::${rawLaunch.summary.id}"
        val prevLaunch = activeComicLaunch
        val prevKey = prevLaunch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
        // Switching to a different comic while the current Detail is open or closing:
        // hand off the old comic to the parallel retiring flight pool so it keeps landing smoothly.
        if (prevLaunch != null && prevKey != nextKey) {
            val snap = flipHost?.activeDetailFlightSnapshotProvider?.invoke()
            if (snap != null && snap.summaryKey == prevKey) {
                flipHost.spawnRetiringDetailFlight(snap, scope)
            }
        }
        // If the newly tapped comic is itself mid-flight in the retiring pool, reclaim its live
        // progress & velocity so it reverses smoothly from mid-air with zero duplicate cover.
        val reclaimed = flipHost?.reclaimRetiringDetailFlight(nextKey)
        val effectiveLaunch = if (reclaimed != null && !rawLaunch.skipOpenHeroAnimation) {
            rawLaunch.copy(
                initialProgress = reclaimed.first,
                initialVelocity = maxOf(reclaimed.second, com.squartor.reader.HeroMotionSpec.OPEN_X_INITIAL_VELOCITY),
            )
        } else {
            rawLaunch
        }
        // Pre-warm the tiny 72px header blur immediately on Default before Detail's first frame
        // composes so the blurred cover backdrop is already cached with zero mid-flight swap!
        effectiveLaunch.initialCoverBitmap?.takeIf { !it.isRecycled }?.let { prewarmBmp ->
            if (OnlineComicBlurredHeaderCache.get(nextKey) == null) {
                scope.launch(Dispatchers.Default) {
                    OnlineComicBlurredHeaderCache.getOrCreate(nextKey, prewarmBmp)
                }
            }
        }
        // Only mark airborne eagerly when reclaiming an already-flying retiring cover;
        // for fresh taps, OnlineComicDetailFullScreenContent's Frame-1 SideEffect hides the
        // underlying slot in the exact draw pass where the overlay preview first renders
        // (eliminating the 1-frame empty-hole blink caused by SideEffect mount latency!).
        if (reclaimed != null) {
            heroAirborneKeyState.value = nextKey
        }
        flipHost?.activeDetailLaunchIdState?.longValue = effectiveLaunch.launchId
        activeComicLaunch = effectiveLaunch
    }

    // Search execution state (Scheme A: per-source streaming horizontal carousels + live direct-ID resolution!)
    var submittedQuery by remember { mutableStateOf("") }
    var searchSections by remember { mutableStateOf<List<OnlineSearchSourceSection>>(emptyList()) }
    var expandedSearchSourceKey by remember { mutableStateOf<String?>(null) }
    // Reset single-source search drill-down whenever switching between Comic & Light Novel modes
    LaunchedEffect(browseMode) {
        expandedSearchSourceKey = null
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
    var categoryAnchorVisibility by remember { mutableFloatStateOf(1f) }
    var showPageJumpMenu by remember { mutableStateOf(false) }
    var pageJumpAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var pageJumpAnchorVisibility by remember { mutableFloatStateOf(1f) }

    val selectedSource = remember(selectedSourceKey, enabledSources) {
        enabledSources.firstOrNull { it.key == selectedSourceKey }
    }

    // Ensure installed sources inspect their `explorePages` once when Comic face is opened.
    // Defer visibility flip until the 3D card flip settles so toggling `isSearchFaceState` on Frame 0
    // NEVER triggers a synchronous 14-15ms recomposition of this 2595-line composable during takeoff!
    var isFaceVisible by remember(flipHost) {
        mutableStateOf(
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                flipHost?.isSearchFaceState?.value == true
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

    // Smooth Shelf-parity search bar expansion Animatable
    val searchExpandAnim = remember { Animatable(if (searchExpanded) 1f else 0f) }
    LaunchedEffect(searchExpanded, powerSave) {
        val target = if (searchExpanded) 1f else 0f
        if (powerSave) {
            searchExpandAnim.snapTo(target)
        } else {
            searchExpandAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
            )
        }
        if (searchExpanded) {
            activeTagCategory = null
            tagCategoryJob?.cancel()
            delay(50)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            searchJob?.cancel()
            submittedQuery = ""
            searchSections = emptyList()
            expandedSearchSourceKey = null
        }
    }

    BackHandler(enabled = isFaceVisible && (showCategoryPanel || showPageJumpMenu || searchExpanded || activeTagCategory != null) && activeComicLaunch == null) {
        when {
            showCategoryPanel -> showCategoryPanel = false
            showPageJumpMenu -> showPageJumpMenu = false
            expandedSearchSourceKey != null -> expandedSearchSourceKey = null
            searchExpanded -> flipHost.collapseSearch()
            activeTagCategory != null -> {
                tagCategoryJob?.cancel()
                activeTagCategory = null
            }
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

    fun loadMoreSourceSearch(sourceKey: String) {
        val target = searchSections.firstOrNull { it.sourceKey == sourceKey } ?: return
        if (target.loadingMore || !target.hasMore || submittedQuery.isBlank()) return
        val nextPage = target.currentPage + 1
        searchSections = searchSections.map { sec ->
            if (sec.sourceKey == sourceKey) sec.copy(loadingMore = true) else sec
        }
        scope.launch {
            val res = runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    repo.searchSource(
                        sourceKey = sourceKey,
                        keyword = submittedQuery,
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
        val nextPage = currentPage + 1
        explorePrefetchJob = scope.launch(Dispatchers.IO) {
            delay(120L)
            val res = repo.peekCachedExplore(src.key, 0, nextPage)
                ?: runCatching { repo.loadExplore(src.key, 0, page = nextPage, forceRefresh = false) }.getOrNull()
                ?: return@launch
            if (res.comics.isEmpty()) return@launch
            // Warm all 12 visible grid covers of `nextPage` into GPU-resident HARDWARE LruCache
            // so tapping「下一页」slides directly into fully painted covers at locked 144fps!
            val gate = kotlinx.coroutines.sync.Semaphore(3)
            kotlinx.coroutines.coroutineScope {
                res.comics.take(12).map { item ->
                    async(Dispatchers.IO) {
                        if (item.cover.isNotBlank() && repo.getCachedCoverBitmap(item.sourceKey, item.cover) == null) {
                            gate.withPermit {
                                runCatching { repo.loadCoverBitmap(item.sourceKey, item.cover) }
                            }
                        }
                    }
                }.awaitAll()
            }
            // Quietly pre-warm `page + 2` JSON metadata too so rapid double-tapping「下一页」hits cache!
            val page2 = nextPage + 1
            val maxP = res.maxPage?.takeIf { it > 0 }
            if ((maxP == null || page2 <= maxP) && repo.peekCachedExplore(src.key, 0, page2) == null) {
                delay(180L)
                runCatching { repo.loadExplore(src.key, 0, page = page2, forceRefresh = false) }
            }
        }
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
        val nextPage = currentPage + 1
        tagPrefetchJob = scope.launch(Dispatchers.IO) {
            delay(140L)
            val res = repo.peekCachedCategoryComics(sourceKey, category, param, options, nextPage)
                ?: runCatching {
                    repo.loadCategoryComics(
                        sourceKey = sourceKey,
                        category = category,
                        param = param,
                        options = options,
                        page = nextPage,
                    )
                }.getOrNull()
                ?: return@launch
            if (res.comics.isEmpty()) return@launch
            val gate = kotlinx.coroutines.sync.Semaphore(3)
            kotlinx.coroutines.coroutineScope {
                res.comics.take(12).map { item ->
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

    val exploreCarryoverByKey = remember { HashMap<String, List<VeneraComicSummary>>() }
    val tagCarryoverByKey = remember { HashMap<String, List<VeneraComicSummary>>() }

    fun loadExplorePage(src: VeneraSourceRecord?, targetPage: Int, forceRefresh: Boolean = false) {
        if (src == null || src.explorePages.isEmpty()) {
            exploreComics = emptyList()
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
        if (safePage == 1 || forceRefresh) {
            exploreCarryoverByKey.keys.removeIf { it.startsWith("${src.key}::") }
        }
        fun alignComicExplore(raw: List<VeneraComicSummary>, hasMore: Boolean): List<VeneraComicSummary> {
            if (!isPagedNow || raw.isEmpty()) return raw
            val carryIn = if (safePage > 1) exploreCarryoverByKey["${src.key}::$safePage"].orEmpty() else emptyList()
            val aligned = alignPagedFeedSlice(
                rawItems = raw,
                carryoverIn = carryIn,
                hasMore = hasMore,
                pageUnit = 9,
                keyOf = { "${it.sourceKey}::${it.id}" },
                trimFullPagesWhenNoMore = true,
            )
            if (aligned.carryoverOut.isNotEmpty()) {
                exploreCarryoverByKey["${src.key}::${safePage + 1}"] = aligned.carryoverOut
            } else {
                exploreCarryoverByKey.remove("${src.key}::${safePage + 1}")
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
        val cached = if (!forceRefresh) repo.peekCachedExplore(src.key, 0, safePage) else null
        if (cached != null && cached.comics.isNotEmpty()) {
            val reportedMax = cached.maxPage?.takeIf { it > 0 }
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && cached.comics.isNotEmpty()
            } else {
                cached.comics.isNotEmpty()
            }
            val shown = alignComicExplore(cached.comics, nextHasMore)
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
            scheduleExploreNextPagePrefetch(src, safePage, nextHasMore)
            return
        }
        if (forceRefresh) {
            exploreSnapshotsByTabId.remove(tabId)
            exploreSnapshotsByTabId.remove(contExploreTabId)
        }
        explorePage = safePage
        exploreContinuousAnchorPage = safePage
        exploreVisiblePage = safePage
        exploreComics = emptyList()
        explorePageBoundaries = listOf(ContinuousPageBoundary(page = safePage, startIndex = 0))
        exploreLoading = true
        exploreError = null
        exploreJob = scope.launch {
            val res = repo.loadExplore(src.key, 0, page = safePage, forceRefresh = forceRefresh)
            if (selectedSourceKey != src.key) return@launch
            val reportedMax = res.maxPage?.takeIf { it > 0 }
            val nextHasMore = if (reportedMax != null) {
                safePage < reportedMax && res.comics.isNotEmpty()
            } else {
                res.comics.isNotEmpty()
            }
            val shown = alignComicExplore(res.comics, nextHasMore)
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
            exploreError = res.error
            exploreMaxPage = reportedMax
            exploreHasMore = nextHasMore
            exploreLoading = false
            scheduleExploreNextPagePrefetch(src, safePage, nextHasMore)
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
        if (safePage == 1) {
            tagCarryoverByKey.keys.removeIf { it.startsWith("$tagStreamKey::") }
        }
        fun alignTagComics(raw: List<VeneraComicSummary>, hasMore: Boolean, streamKey: String): List<VeneraComicSummary> {
            if (!isPagedTagNow || raw.isEmpty()) return raw
            val carryIn = if (safePage > 1) tagCarryoverByKey["$streamKey::$safePage"].orEmpty() else emptyList()
            val aligned = alignPagedFeedSlice(
                rawItems = raw,
                carryoverIn = carryIn,
                hasMore = hasMore,
                pageUnit = 9,
                keyOf = { "${it.sourceKey}::${it.id}" },
                trimFullPagesWhenNoMore = true,
            )
            if (aligned.carryoverOut.isNotEmpty()) {
                tagCarryoverByKey["$streamKey::${safePage + 1}"] = aligned.carryoverOut
            } else {
                tagCarryoverByKey.remove("$streamKey::${safePage + 1}")
            }
            return aligned.displayed
        }
        if (cachedTagRes != null && cachedTagRes.comics.isNotEmpty()) {
            val tagTabId = "tag_${sourceKey}_${category}_p$safePage"
            val reportedMax = cachedTagRes.maxPage?.takeIf { it > 0 }
            val hasMore = if (reportedMax != null) {
                safePage < reportedMax && cachedTagRes.comics.isNotEmpty()
            } else {
                cachedTagRes.comics.isNotEmpty()
            }
            val shown = alignTagComics(cachedTagRes.comics, hasMore, tagStreamKey)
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
                maxPage = reportedMax,
                hasMore = hasMore,
                error = cachedTagRes.error,
            )
            scheduleTagNextPagePrefetch(sourceKey, category, param, immediateSelected, safePage, hasMore, isDedicatedRanking)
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
            val shown = alignTagComics(res.comics, hasMore, finalTagStreamKey)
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
            scheduleTagNextPagePrefetch(sourceKey, category, param, finalSelected, safePage, hasMore, isDedicatedRanking)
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

    // Consume Tag-Tap requests from OnlineComicDetailPage:
    // Prefer native Venera `comic.onClickTag(namespace, tag)` -> `categoryComics.load(...)` with 5B top-left pill;
    // gracefully fall back to global multi-source search if the source doesn't map this tag to a category.
    val pendingTagToken = flipHost?.pendingTagSearchTokenState?.intValue ?: 0
    LaunchedEffect(pendingTagToken) {
        val tag = flipHost?.pendingTagSearchQueryState?.value?.trim().orEmpty()
        val tagSourceKey = flipHost?.pendingTagSearchSourceKeyState?.value
        val tagNamespace = flipHost?.pendingTagSearchNamespaceState?.value.orEmpty()
        val tagIsNovel = flipHost?.pendingTagSearchIsNovelState?.value == true || tagNamespace == "__light_novel__"
        if (pendingTagToken > 0 && tag.isNotEmpty()) {
            // Dismiss any underlying Comic/Novel Detail overlay (z=65f) so Tag search results are NEVER covered!
            activeComicLaunch = null
            heroAirborneKeyState.value = null
            flipHost?.detailHeroBookIdState?.value = null
            flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
            flipHost?.pendingTagSearchQueryState?.value = null
            flipHost?.pendingTagSearchSourceKeyState?.value = null
            flipHost?.pendingTagSearchNamespaceState?.value = null
            flipHost?.pendingTagSearchIsNovelState?.value = false
            if (tagIsNovel) {
                activeTagCategory = null
                tagCategoryJob?.cancel()
                expandedSearchSourceKey = null
                flipHost?.setBrowseMode(OnlineBrowseMode.LightNovel)
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = tag
                recordHistory(tag)
                val targetNovelSearchSources = searchableNovelSources.ifEmpty {
                    novelController.repo.sources.value.filter { it.enabled && it.hasSearch }
                }
                novelController.runSearch(tag, targetNovelSearchSources)
                return@LaunchedEffect
            }
            val resolvedAction = if (!tagSourceKey.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    repo.resolveTagAction(tagSourceKey, tagNamespace, tag)
                }
            } else {
                null
            }
            if (resolvedAction != null && resolvedAction.action == "category" && !tagSourceKey.isNullOrBlank()) {
                val srcName = enabledSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: allSources.firstOrNull { it.key == tagSourceKey }?.name
                    ?: tagSourceKey
                flipHost.collapseSearch()
                showPageJumpMenu = false
                loadTagCategoryPage(
                    sourceKey = tagSourceKey,
                    sourceName = srcName,
                    displayLabel = tag,
                    category = resolvedAction.keyword,
                    param = resolvedAction.param,
                    targetPage = 1,
                )
            } else {
                activeTagCategory = null
                tagCategoryJob?.cancel()
                val kw = resolvedAction?.keyword?.takeIf { it.isNotBlank() } ?: tag
                flipHost?.searchExpandedState?.value = true
                flipHost?.searchQueryState?.value = kw
                runSearch(kw, sourceKeyOverride = null)
            }
        }
    }

    // Consume Shelf / ReadingNow / Reader Book Info -> unified Online Detail open requests (comic + novel)
    val pendingOpenDetailToken = flipHost?.pendingOpenDetailTokenState?.intValue ?: 0
    LaunchedEffect(pendingOpenDetailToken) {
        val targetSummary = flipHost?.pendingOpenDetailSummaryState?.value
        val targetNovelSummary = flipHost?.pendingOpenDetailNovelSummaryState?.value
        val originRect = flipHost?.pendingOpenDetailOriginRectState?.value ?: Rect.Zero
        val sourceBookId = flipHost?.pendingOpenDetailSourceBookIdState?.value
        val sourceSlotKind = flipHost?.pendingOpenDetailSlotKindState?.value
            ?: com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
        val sourceCover = flipHost?.pendingOpenDetailInitialCoverState?.value
        val instant = flipHost?.pendingOpenDetailInstantState?.value == true
        if (pendingOpenDetailToken > 0 && targetSummary != null) {
            flipHost.pendingOpenDetailSummaryState.value = null
            flipHost.pendingOpenDetailNovelSummaryState.value = null
            flipHost.pendingOpenDetailOriginRectState.value = null
            flipHost.pendingOpenDetailSourceBookIdState.value = null
            flipHost.pendingOpenDetailSlotKindState.value = com.squartor.reader.ui.glass.HeroLandingSlotKind.Other
            flipHost.pendingOpenDetailInitialCoverState.value = null
            flipHost.pendingOpenDetailInstantState.value = false
            // Detail arms detailHeroBookIdState via onHeroSlotStateChanged once the flight layer mounts,
            // preventing a 1-frame blank cover flash before MainOnlineComicDetailSlot composes.
            val cachedCover = sourceCover ?: if (targetNovelSummary != null) {
                com.squartor.reader.novel.LegadoSourceRepository.getInstance(context)
                    .getCachedCoverBitmap(targetNovelSummary.sourceUrl, targetNovelSummary.coverUrl)
            } else {
                repo.getCachedCoverBitmap(targetSummary.sourceKey, targetSummary.cover)
            }
            launchOnlineComicDetail(
                ActiveOnlineComicLaunch(
                    summary = targetSummary,
                    originRect = originRect,
                    initialCoverBitmap = cachedCover,
                    skipOpenHeroAnimation = instant,
                    sourceBookId = sourceBookId,
                    sourceSlotKind = sourceSlotKind,
                    novelSummary = targetNovelSummary,
                ),
            )
        }
    }

    // Live debounced direct-ID / comic-URL resolution across all enabled Venera sources (`idMatch` / `linkToId`)
    LaunchedEffect(browseMode, searchExpanded, isShowingSearch, searchQuery, enabledSources.map { it.key }) {
        val q = searchQuery.trim()
        if (browseMode != OnlineBrowseMode.Comic || !searchExpanded || isShowingSearch || q.length < 3 || enabledSources.isEmpty()) {
            directMatches = emptyList()
            directMatchLoading = false
            return@LaunchedEffect
        }
        val looksDirectCandidate = q.startsWith("http://", ignoreCase = true) ||
            q.startsWith("https://", ignoreCase = true) ||
            Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(q) ||
            enabledSources.any { src ->
                val pattern = src.idMatch?.takeIf { it.isNotBlank() } ?: return@any false
                runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(q) }.getOrDefault(false)
            }
        if (!looksDirectCandidate) {
            directMatches = emptyList()
            directMatchLoading = false
            return@LaunchedEffect
        }
        delay(340)
        directMatches = emptyList()
        directMatchLoading = true
        try {
            repo.resolveDirectComicCandidates(q) { resolved ->
                withContext(Dispatchers.Main) {
                    val exists = directMatches.any { it.sourceKey == resolved.sourceKey && it.id == resolved.id }
                    if (!exists) {
                        directMatches = directMatches + resolved
                    }
                }
            }
        } finally {
            directMatchLoading = false
        }
    }

    // Scheme 3A: Show 44dp Liquid Glass Pagination Bar in Explore OR Tag-Category browse (BOTH Comic & LightNovel!); collapse cleanly whenever Search is open!
    val showPaginationBar = !searchExpanded && (
        (browseMode == OnlineBrowseMode.Comic && (activeTagCategory != null || activeExploreSource != null)) ||
            (browseMode == OnlineBrowseMode.LightNovel && activeNovelSource != null)
        )
    val paginationBarExpandAnim = remember { Animatable(if (showPaginationBar) 1f else 0f) }
    LaunchedEffect(showPaginationBar, powerSave) {
        val target = if (showPaginationBar) 1f else 0f
        if (powerSave) {
            paginationBarExpandAnim.snapTo(target)
        } else {
            paginationBarExpandAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            )
        }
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

    val savedWebComics = remember(libraryBooks) {
        libraryBooks.filter { it.format == BookFormat.webComic }
            .sortedByDescending { it.lastReadAtMillis ?: it.importedAtMillis }
    }
    val savedWebComicsByKey = remember(savedWebComics) {
        savedWebComics.mapNotNull { book ->
            val meta = book.remoteComicMeta ?: return@mapNotNull null
            "${meta.sourceKey}::${meta.comicId}" to book
        }.toMap()
    }
    val novelSources by novelController.repo.sources.collectAsState()
    val savedWebNovelsByKey = remember(libraryBooks, novelSources) {
        buildMap {
            libraryBooks.forEach { book ->
                val meta = book.remoteNovelMeta ?: return@forEach
                novelController.repo.shelfLookupKeys(meta).forEach { key ->
                    put(key, book)
                }
            }
        }
    }

    // Only attach full-screen Vitro offscreen FBOs when an actual consumer (popover or search bar)
    // is active: eliminates TWO redundant 1080x2400 offscreen FBO passes during Explore browsing,
    // 3D Flip (`在读 ↔ 漫画`), and Detail Hero open/close!
    val anyPopoverBackdropActive by remember(
        flipHost,
        useRealtimeBackdrop,
    ) {
        derivedStateOf {
            useRealtimeBackdrop && (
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
        useRealtimeBackdrop,
        sharedTopChromeHostTop,
        searchExpanded,
    ) {
        derivedStateOf {
            useRealtimeBackdrop && (
                sharedTopChromeHostTop == null ||
                    searchExpanded ||
                    searchExpandAnim.value > 0.001f ||
                    recentStripExpandAnim.value > 0.001f
                )
        }
    }

    val feedBrowseFlow = flipHost?.feedBrowseFlowState?.value ?: OnlineFeedBrowseFlow.ContinuousScroll
    val isContinuousScrollFlow = feedBrowseFlow == OnlineFeedBrowseFlow.ContinuousScroll
    SideEffect {
        novelController.isPagedBrowseFlow = !isContinuousScrollFlow
    }
    var lastObservedBrowseFlow by remember { mutableStateOf(feedBrowseFlow) }
    LaunchedEffect(feedBrowseFlow) {
        if (lastObservedBrowseFlow != feedBrowseFlow) {
            lastObservedBrowseFlow = feedBrowseFlow
            novelController.isPagedBrowseFlow = !isContinuousScrollFlow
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

    val popoverSkylightHeightPx = with(LocalDensity.current) { (topInset + 166.dp).toPx().coerceAtLeast(1f) }
    val popoverSkylightBrush = remember(palette.primary, palette.isLight, popoverSkylightHeightPx) {
        val peakAlpha = if (palette.isLight) 0.085f else 0.095f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peakAlpha),
            0.52f to palette.primary.copy(alpha = peakAlpha * 0.36f),
            1.00f to Color.Transparent,
            startY = 0f,
            endY = popoverSkylightHeightPx,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (anyPopoverBackdropActive) Modifier.glassBackdrop(popoverBackdrop) else Modifier)
            .drawBehind {
                if (anyPopoverBackdropActive) {
                    drawRect(canvasBg)
                    val skyH = popoverSkylightHeightPx.coerceAtMost(size.height)
                    drawRect(
                        brush = popoverSkylightBrush,
                        size = androidx.compose.ui.geometry.Size(size.width, skyH),
                    )
                }
            },
    ) {
        val containerWidthDp = maxWidth
        val containerHeightDp = maxHeight

        // 1:1 PIXEL-IDENTICAL copy of Shelf Paged 3-column grid (`ShelfBookGridPager.kt`) —
        // Row 1, Row 2, Row 3 Y-coordinates, cover heights & 10dp rowGap match Shelf PIXEL-FOR-PIXEL!
        val colGapDp = 10.5.dp
        val rowGapDp = 10.dp
        val stackHeadroomDp = 5.dp
        val captionHeightDp = 31.5.dp
        val topStartDp = exploreTopEdgeClearance
        val dockTopDp = containerHeightDp - dockPillTopFromBottom
        val availStageHeightDp = (dockTopDp - topStartDp - 6.dp).coerceAtLeast(380.dp)
        val gridWidthDp = (containerWidthDp - 32.dp).coerceAtLeast(240.dp)
        val naturalCellWDp = ((gridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
        val maxRowSlotHDp = ((availStageHeightDp - rowGapDp * 2f) / 3f).coerceAtLeast(120.dp)
        val coverHeightDp = minOf(
            naturalCellWDp * 1.40f,
            (maxRowSlotHDp - stackHeadroomDp - captionHeightDp).coerceAtLeast(88.dp),
        )
        val rowCellHeightDp = stackHeadroomDp + coverHeightDp + captionHeightDp
        val pageContentHeightDp = (rowCellHeightDp * 3f + rowGapDp * 2f).coerceAtMost(availStageHeightDp)
        val extraStageSlackDp = (availStageHeightDp - pageContentHeightDp).coerceAtLeast(0.dp)
        val gridBasePageTopDp = topStartDp + extraStageSlackDp * 0.30f
        val pagePitchDp = (dockTopDp - gridBasePageTopDp + 4.dp).coerceAtLeast(pageContentHeightDp + 14.dp)
        // Continuous-scroll 4th-row alignment (1:1 unified with ShelfGridContinuousScroll):
        // +2.5dp optical compensation aligns Row 4's cover top visually flush with Mini-Dock's glass body.
        val continuousGridTargetTopDp = dockTopDp + 2.5.dp
        val continuousGridSpanDp = (continuousGridTargetTopDp - topStartDp - stackHeadroomDp).coerceAtLeast(rowCellHeightDp * 3f)
        val continuousGridRowGapDp = ((continuousGridSpanDp - rowCellHeightDp * 3f) / 3f).coerceIn(6.dp, 24.dp)
        val continuousGridTopDp = (continuousGridTargetTopDp - stackHeadroomDp - (rowCellHeightDp + continuousGridRowGapDp) * 3f)
            .coerceAtLeast(topStartDp)
        val row4DockAlignSpacerDp = 0.dp
        val listTopPadding = (if (viewMode == OnlineComicViewMode.Grid3) gridBasePageTopDp else topStartDp) + searchShiftDp

        // Exact 3-row-flush Shelf List sizing (`ShelfBookGridPager.kt:536-548`)!
        val listTopDividerDp = exploreTopEdgeClearance + 2.dp
        val listAvailStageHeightDp = (dockTopDp - listTopDividerDp).coerceAtLeast(420.dp)
        SideEffect {
            novelController.coverlessAvailStageHeightDp = listAvailStageHeightDp.value
        }
        val listRowSlotHeightDp = (listAvailStageHeightDp / 3f).coerceAtLeast(140.dp)
        val listRowVerticalPadDp = ((listRowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 26.dp)
        // Continuous-scroll List 4th-row alignment (1:1 unified with ShelfListContinuousScroll):
        // +2.5dp optical compensation aligns Row 4's cover top visually flush with Mini-Dock's glass body.
        val continuousListRowVerticalPadDp = ((listRowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 24.dp)
        val continuousListRowSlotHeightDp = ((listAvailStageHeightDp + 2.5.dp - continuousListRowVerticalPadDp) / 3f).coerceAtLeast(140.dp)
        val listCoverWidthDp = ((listRowSlotHeightDp - listRowVerticalPadDp * 2).coerceAtLeast(112.dp).value * 0.67f).dp
        val listDividerStartIndentDp = listCoverWidthDp + 20.dp
        val listRowDividerColor = if (palette.isLight) {
            Color(0xFF3C3C43).copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.11f)
        }

        // ── Layer 1: Scrollable Open-Canvas Content captured by localWallBackdrop
        //    CRITICAL: glassBackdrop MUST precede background(canvasBg) so canvasBg is recorded inside the backdrop!
        //    Attach a local SharedPreBlurredVitroBackdrop ONLY when `needLocalWallBackdrop` is active (e.g. search bar open)
        //    so the Online Search Bar renders via the exact same single-pass AGSL glass & Fresnel contact shadow as Top/Shelf capsules
        //    with ZERO RenderNode cycles and ZERO overhead during normal Explore browsing. ──
        val onlineIsRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }
        val onlinePreBlurScale = com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(
            blurLevel = readingStyle.glassBlurLevel,
            material = surfaceMaterial,
            enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
            liquidPreBlurScale = com.squartor.reader.ui.glass.RenderPerfLabState.preBlurResolution.scale,
        )
        val onlinePreBlurDp = com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(
            blurLevel = readingStyle.glassBlurLevel,
            material = surfaceMaterial,
            enableLiquidPreBlur = com.squartor.reader.ui.glass.RenderPerfLabState.liquidSharedPreBlur,
        )
        val useOnlineTopPreBlur = needLocalWallBackdrop &&
            !onlineIsRobolectric &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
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
            needLocalWallBackdrop -> effectiveWallBackdrop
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords -> onlineWallCoordsRef[0] = coords }
                .drawWithContent {
                    this@drawWithContent.drawContent()
                    if (useOnlineTopPreBlur && !isFlippingNowState.value) {
                        val searchFrac = searchExpandAnim.value.coerceIn(0f, 1f)
                        val topRegionFraction = 0.36f
                        val topSig = ((((if (palette.isLight) 1L else 0L) * 31L +
                            palette.primary.toArgb().toLong()) * 31L +
                            surfaceMaterial.ordinal.toLong()) * 31L) +
                            (onlinePreBlurDp * 100f).roundToInt().toLong()
                        onlineTopPreBlur.bakeTopRegion(
                            drawScope = this,
                            sourceBackdrop = localWallBackdrop,
                            fullResBlurPx = onlinePreBlurDp.dp.toPx(),
                            downsampleScale = onlinePreBlurScale,
                            heightFraction = topRegionFraction,
                            sourceCoords = onlineWallCoordsRef[0],
                            minBakeIntervalMs = if (searchFrac in 0.005f..0.995f) 0L else 28L,
                            contentSignature = topSig,
                        )
                    }
                }
                .then(if (needLocalWallBackdrop) Modifier.glassBackdrop(localWallBackdrop) else Modifier)
                .drawBehind {
                    if (needLocalWallBackdrop) {
                        drawRect(canvasBg)
                        val skyH = popoverSkylightHeightPx.coerceAtMost(size.height)
                        drawRect(
                            brush = popoverSkylightBrush,
                            size = androidx.compose.ui.geometry.Size(size.width, skyH),
                        )
                    }
                },
        ) {
            // Root MainSharedTopWaterfallAmbientProducer owns the unified top skylight and bottom dock glow.

            val isNovelBrowseMode = browseMode == OnlineBrowseMode.LightNovel
            if (!isNovelBrowseMode && enabledSources.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = listTopPadding + 16.dp,
                            start = 20.dp,
                            end = 20.dp,
                            bottom = dockBottom + 96.dp,
                        ),
                ) {
                    LiquidGlassEmptyStateCard(
                        icon = Icons.Rounded.Extension,
                        iconTint = accent,
                        title = "还没有启用漫画书源",
                        body = "前往「扩展与书源」粘贴书源仓库链接或导入本地 .js 脚本即可浏览与搜索。",
                        ctaLabel = "打开扩展与书源",
                        onCtaClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                        palette = palette,
                        accent = accent,
                        ctaInk = ctaInk,
                        bottomClearance = 0.dp,
                    )
                }
            } else if (isNovelBrowseMode && enabledNovelSources.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = listTopPadding + 16.dp,
                            start = 20.dp,
                            end = 20.dp,
                            bottom = dockBottom + 96.dp,
                        ),
                ) {
                    LiquidGlassEmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        iconTint = accent,
                        title = "还没有启用轻小说书源",
                        body = "前往「扩展与书源」订阅 Legado JSON 书源链接或导入本地 .json 书源文件，即可浏览、搜索与在线阅读轻小说。",
                        ctaLabel = "打开扩展与书源",
                        onCtaClick = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                        palette = palette,
                        accent = accent,
                        ctaInk = ctaInk,
                        bottomClearance = 0.dp,
                    )
                }
            } else {
                // Shelf-identical unified feed pipeline shared 1:1 between Comic AND Light Novel:
                // - Tab / Page switch -> pure opaque horizontal slide (ZERO translucent flash!)
                // - ViewMode switch (Grid <-> List) or Explore <-> Search -> crisp pure fadeIn+scaleIn(0.98f) (ZERO sideways jump!)
                val novelShowingSearch = isNovelBrowseMode && searchExpanded && novelController.submittedSearch.isNotBlank()
                val activeSingleSearchKey = when {
                    isNovelBrowseMode && novelShowingSearch && expandedSearchSourceKey != null -> expandedSearchSourceKey
                    !isNovelBrowseMode && isShowingSearch && expandedSearchSourceKey != null -> expandedSearchSourceKey
                    else -> null
                }
                val tagCat = if (!isNovelBrowseMode && !searchExpanded) activeTagCategory else null
                val modeTag = when {
                    isNovelBrowseMode && searchExpanded && !novelShowingSearch -> "search_typing"
                    isNovelBrowseMode && novelShowingSearch && activeSingleSearchKey != null -> "novel_search_single_$activeSingleSearchKey"
                    isNovelBrowseMode && novelShowingSearch -> "search_grouped"
                    isNovelBrowseMode -> "novel_explore_${activeNovelSource?.bookSourceUrl.orEmpty()}_${novelController.selectedKindIdx}"
                    searchExpanded && !isShowingSearch -> "search_typing"
                    !isShowingSearch && tagCat != null -> "tag_cat_${tagCat.sourceKey}_${tagCat.category}"
                    !isShowingSearch -> "explore"
                    activeSingleSearchKey != null -> "search_single_$activeSingleSearchKey"
                    else -> "search_grouped"
                }
                val transitionKey = remember(
                    isNovelBrowseMode,
                    modeTag,
                    activeExploreSource?.key,
                    explorePage,
                    exploreContinuousAnchorPage,
                    tagCat?.page,
                    tagContinuousAnchorPage,
                    activeNovelSource?.bookSourceUrl,
                    novelController.selectedKindIdx,
                    novelController.explorePage,
                    novelController.continuousAnchorPage,
                    viewMode,
                    feedBrowseFlow,
                ) {
                    val activePageNum = when {
                        searchExpanded -> 0
                        isContinuousScrollFlow && isNovelBrowseMode -> novelController.continuousAnchorPage
                        isContinuousScrollFlow && tagCat != null -> tagContinuousAnchorPage
                        isContinuousScrollFlow -> exploreContinuousAnchorPage
                        isNovelBrowseMode -> novelController.explorePage
                        tagCat != null -> tagCat.page
                        else -> explorePage
                    }
                    val activeTabId = when {
                        searchExpanded -> modeTag
                        isNovelBrowseMode -> if (isContinuousScrollFlow) {
                            novelController.exploreContinuousTabId(
                                activeNovelSource?.bookSourceUrl,
                                novelController.selectedKindIdx,
                                novelController.continuousAnchorPage,
                            )
                        } else {
                            novelController.exploreTabId(
                                activeNovelSource?.bookSourceUrl,
                                novelController.selectedKindIdx,
                                novelController.explorePage,
                            )
                        }
                        tagCat != null -> if (isContinuousScrollFlow) {
                            "tag_${tagCat.sourceKey}_${tagCat.category}_cont_p$tagContinuousAnchorPage"
                        } else {
                            "tag_${tagCat.sourceKey}_${tagCat.category}_p${tagCat.page}"
                        }
                        else -> if (isContinuousScrollFlow) {
                            "${activeExploreSource?.key ?: "none"}_cont_p$exploreContinuousAnchorPage"
                        } else {
                            "${activeExploreSource?.key ?: "none"}_p$explorePage"
                        }
                    }
                    ComicFeedTransitionKey(
                        modeTag = modeTag,
                        tabIndex = activePageNum,
                        tabId = activeTabId,
                        viewMode = viewMode,
                        browseFlow = feedBrowseFlow,
                    )
                }
                val sharedShimmerClock = rememberOnlineComicShimmerClock(powerSave = powerSave)
                CompositionLocalProvider(LocalOnlineComicShimmerClock provides sharedShimmerClock) {
                AnimatedContent(
                    targetState = transitionKey,
                    transitionSpec = {
                        val isSameSourcePageTurn = (targetState.modeTag == "explore" ||
                            targetState.modeTag.startsWith("tag_cat_") ||
                            targetState.modeTag.startsWith("novel_explore_")) &&
                            targetState.modeTag == initialState.modeTag &&
                            targetState.viewMode == initialState.viewMode &&
                            targetState.tabId.substringBefore("_p") == initialState.tabId.substringBefore("_p") &&
                            targetState.tabIndex != initialState.tabIndex
                        if (isSameSourcePageTurn) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.82f,
                                stiffness = 460f,
                                visibilityThreshold = IntOffset(1, 1),
                            )
                            val forward = targetState.tabIndex > initialState.tabIndex
                            if (forward) {
                                slideInHorizontally(slideSpec) { w -> w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> -w }
                            } else {
                                slideInHorizontally(slideSpec) { w -> -w } togetherWith
                                    slideOutHorizontally(slideSpec) { w -> w }
                            }
                        } else {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(200, easing = FastOutSlowInEasing))) togetherWith
                                fadeOut(tween(130, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "comicSegmentFeedTransition",
                    modifier = Modifier.fillMaxSize(),
                ) { target ->
                    if (target.modeTag == "search_typing") {
                        OnlineSearchTypingHistoryView(
                            browseMode = browseMode,
                            searchQuery = searchQuery,
                            searchHistory = searchHistory,
                            directMatches = directMatches,
                            directMatchLoading = directMatchLoading,
                            savedWebComicsByKey = savedWebComicsByKey,
                            listRowSlotHeightDp = listRowSlotHeightDp,
                            listRowVerticalPadDp = listRowVerticalPadDp,
                            listDividerStartIndentDp = listDividerStartIndentDp,
                            listRowDividerColor = listRowDividerColor,
                            dynamicChromeBottomDp = dynamicChromeBottomDp,
                            dockBottom = dockBottom,
                            powerSave = powerSave,
                            repo = repo,
                            palette = palette,
                            accent = accent,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onClearHistory = {
                                searchHistory = emptyList()
                                saveOnlineSearchHistory(context, emptyList())
                            },
                            onSelectHistoryKeyword = { kw ->
                                if (isNovelBrowseMode) {
                                    flipHost?.searchQueryState?.value = kw
                                    expandedSearchSourceKey = null
                                    recordHistory(kw)
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    novelController.runSearch(kw, searchableNovelSources)
                                } else {
                                    runSearch(kw)
                                }
                            },
                            onSelectDirectComic = { comic, originRect, coverBmp ->
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                launchOnlineComicDetail(
                                    ActiveOnlineComicLaunch(
                                        summary = comic,
                                        originRect = originRect,
                                        initialCoverBitmap = coverBmp,
                                        sourceSlotKind = com.squartor.reader.ui.glass.HeroLandingSlotKind.ShelfList,
                                    ),
                                )
                            },
                        )
                    } else if (target.modeTag == "search_grouped") {
                        OnlineGroupedSearchResultsView(
                            isNovelBrowseMode = isNovelBrowseMode,
                            activeSearchSections = if (isNovelBrowseMode) novelController.searchSections else searchSections,
                            novelController = novelController,
                            searchExpanded = searchExpanded,
                            topInset = topInset,
                            dynamicChromeBottomDp = dynamicChromeBottomDp,
                            dockBottom = dockBottom,
                            dockPillTopFromBottom = dockPillTopFromBottom,
                            canvasBg = canvasBg,
                            listRowDividerColor = listRowDividerColor,
                            powerSave = powerSave,
                            repo = repo,
                            palette = palette,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onExpandSource = { sourceKey ->
                                flipHost?.resetSingleSearchRefine()
                                expandedSearchSourceKey = sourceKey
                            },
                            onLaunchComicDetail = ::launchOnlineComicDetail,
                        )
                    } else {
                        val gridMetrics = OnlineBrowseFeedGridMetrics(
                            colGapDp = colGapDp,
                            rowGapDp = rowGapDp,
                            continuousGridRowGapDp = continuousGridRowGapDp,
                            continuousGridTopDp = continuousGridTopDp,
                            stackHeadroomDp = stackHeadroomDp,
                            captionHeightDp = captionHeightDp,
                            coverHeightDp = coverHeightDp,
                            rowCellHeightDp = rowCellHeightDp,
                            gridPageContentHeightDp = pageContentHeightDp,
                            gridPagePitchDp = pagePitchDp,
                            row4DockAlignSpacerDp = row4DockAlignSpacerDp,
                            listTopPadding = listTopPadding,
                            gridBasePageTopDp = gridBasePageTopDp,
                            listTopDividerDp = listTopDividerDp,
                            listAvailStageHeightDp = listAvailStageHeightDp,
                            searchShiftDp = searchShiftDp,
                            listRowSlotHeightDp = listRowSlotHeightDp,
                            listRowVerticalPadDp = listRowVerticalPadDp,
                            continuousListRowSlotHeightDp = continuousListRowSlotHeightDp,
                            continuousListRowVerticalPadDp = continuousListRowVerticalPadDp,
                            listDividerStartIndentDp = listDividerStartIndentDp,
                            listRowDividerColor = listRowDividerColor,
                            topInset = topInset,
                            dockBottom = dockBottom,
                            dockPillTopFromBottom = dockPillTopFromBottom,
                        )
                        OnlineBrowseFeedGridView(
                            target = target,
                            activeSingleSearchKey = activeSingleSearchKey,
                            tagCat = tagCat,
                            activeExploreSource = activeExploreSource,
                            activeNovelSource = activeNovelSource,
                            explorePage = explorePage,
                            exploreContinuousAnchorPage = exploreContinuousAnchorPage,
                            tagContinuousAnchorPage = tagContinuousAnchorPage,
                            exploreComics = exploreComics,
                            exploreLoading = exploreLoading,
                            exploreLoadingMore = exploreLoadingMore,
                            exploreError = exploreError,
                            exploreHasMore = exploreHasMore,
                            exploreSnapshotsByTabId = exploreSnapshotsByTabId,
                            tagSnapshotsByTabId = tagSnapshotsByTabId,
                            searchSections = searchSections,
                            novelController = novelController,
                            searchExpanded = searchExpanded,
                            singleSearchSortMode = flipHost?.singleSearchSortModeState?.value ?: SingleSearchSortMode.Default,
                            singleSearchStatusFilter = flipHost?.singleSearchStatusFilterState?.value,
                            singleSearchEngineFilter = flipHost?.singleSearchEngineFilterState?.value,
                            singleSearchTagFilter = flipHost?.singleSearchTagFilterState?.value,
                            onResetSingleSearchRefine = { flipHost?.resetSingleSearchRefine() },
                            savedWebComicsByKey = savedWebComicsByKey,
                            savedWebNovelsByKey = savedWebNovelsByKey,
                            metrics = gridMetrics,
                            canvasBg = canvasBg,
                            accent = accent,
                            accentOnGlass = accentOnGlass,
                            powerSave = powerSave,
                            sharedShimmerClock = sharedShimmerClock,
                            isSlideTransitioningProvider = { transition.currentState != transition.targetState },
                            isFeedSlideTransitioningState = isFeedSlideTransitioningState,
                            repo = repo,
                            palette = palette,
                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                            liveComicCoverRects = liveComicCoverRects,
                            activeFeedScrollCheckRef = activeFeedScrollCheckRef,
                            onLaunchComicDetail = ::launchOnlineComicDetail,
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
                            onLoadNextExplorePage = { loadExplorePage(activeExploreSource, explorePage + 1) },
                            onLoadMoreExplorePage = { loadMoreExplorePage(activeExploreSource) },
                            onLoadNextTagCategoryPage = { cat ->
                                loadTagCategoryPage(
                                    sourceKey = cat.sourceKey,
                                    sourceName = cat.sourceName,
                                    displayLabel = cat.displayLabel,
                                    category = cat.category,
                                    param = cat.param,
                                    targetPage = cat.page + 1,
                                    isDedicatedRanking = cat.isDedicatedRanking,
                                    optionsOverride = cat.selectedOptions,
                                    fromCategoryPanel = cat.fromCategoryPanel,
                                )
                            },
                            onLoadMoreTagCategoryPage = ::loadMoreTagCategoryPage,
                            onLoadMoreSourceSearch = ::loadMoreSourceSearch,
                            onOpenNovelLogin = { src -> novelLoginDialogSource = src },
                            onOpenSourcesSettings = { flipHost?.onOpenComicSourcesSettings?.invoke() },
                            activeContinuousBoundaries = when {
                                target.modeTag.startsWith("novel_") -> novelController.explorePageBoundaries
                                target.modeTag.startsWith("tag_cat_") -> tagPageBoundaries
                                else -> explorePageBoundaries
                            },
                            continuousScrollCommand = continuousScrollCommand,
                            isContinuousScrollResetting = isContinuousScrollResetting,
                            onContinuousScrollCommandHandled = { handledToken ->
                                if (continuousScrollCommand?.token == handledToken) {
                                    isContinuousScrollResetting = false
                                }
                            },
                            onContinuousVisiblePageChanged = { visibleP ->
                                when {
                                    target.modeTag.startsWith("novel_") -> {
                                        if (novelController.continuousVisiblePage != visibleP) {
                                            novelController.continuousVisiblePage = visibleP
                                        }
                                    }
                                    target.modeTag.startsWith("tag_cat_") -> {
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
                    }
                }
                }
            }
            // Top ambient skylight glow is owned by ReadingNowScreen's stationary layer below the 3D flip stage
            // so neither top skylight nor bottom dock glow ever rotates during Front <-> Explore 3D flips!
        }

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
                !useRealtimeBackdrop
            } else {
                isFlippingNowState.value || !useRealtimeBackdrop
            },
            t2sEnabled = t2sEnabled,
            activeExploreSource = activeExploreSource,
            activeTagCategory = activeTagCategory,
            explorePage = if (isContinuousScrollFlow) exploreVisiblePage else explorePage,
            exploreLoadedMaxPage = explorePage,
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
            onGoToPage = ::goToActiveExplorePage,
        )
        }
    }

    // ── Popovers (Page-Jump, Category/Ranking Morphing Panel, Source, Mode, More) + Legado Login Sheet ──
    // Prefer the root pre-blurred backdrop (same holder driving Top Capsules & Mini-Dock) so Discovery
    // Stretch popovers (`分类` / `页码`) run the true single-pass AGSL liquid-neck shader with zero
    // redundant full-screen Vitro FBO pass; fall back to local `popoverBackdrop` when standalone.
    val rootPreBlurredHoldersForPopovers = com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops.current
    val resolvedPopoverBackdrop = if (useRealtimeBackdrop) {
        rootPreBlurredHoldersForPopovers.firstOrNull()?.backdrop ?: effectivePopoverBackdrop
    } else {
        null
    }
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
        showPageJumpMenu = showPageJumpMenu,
        pageJumpAnchorRect = pageJumpAnchorRect,
        onDismissPageJumpMenu = { showPageJumpMenu = false },
        onPageJumpPresentingChanged = { pageJumpPopoverPresenting = it },
        onPageJumpAnchorVisibilityChanged = { pageJumpAnchorVisibility = it },
        showCategoryPanel = showCategoryPanel,
        categoryAnchorRect = categoryAnchorRect,
        onDismissCategoryPanel = { showCategoryPanel = false },
        onCategoryPanelPresentingChanged = { categoryPanelPresenting = it },
        onCategoryAnchorVisibilityChanged = { categoryAnchorVisibility = it },
        novelLoginDialogSource = novelLoginDialogSource,
        onOpenNovelLoginDialog = { src -> novelLoginDialogSource = src },
        onDismissNovelLoginDialog = { novelLoginDialogSource = null },
        onGoToPage = ::goToActiveExplorePage,
        onSelectComicSource = { src ->
            selectedSourceKey = src.key
            saveComicSourceKey(context, src.key)
            expandedSearchSourceKey = null
            activeTagCategory = null
            tagCategoryJob?.cancel()
            explorePage = 1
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

    // ── Unified Full-Screen Detail Page (shared 1:1 between Online Comic & Online Light Novel, z=65f!) ──
    OnlineComicDetailFullScreenHost(
        launch = activeComicLaunch,
        isReaderOpen = isReaderOpen,
        flipHost = flipHost,
        repo = repo,
        novelRepo = novelController.repo,
        palette = palette,
        libraryBooks = libraryBooks,
        availableShelves = flipHost?.availableShelvesState?.value.orEmpty(),
        onHeroSlotStateChanged = { key, _ ->
            if (heroAirborneKeyState.value != key) {
                heroAirborneKeyState.value = key
            }
            if (key == null) {
                flipHost?.detailHeroBookIdState?.value = null
            } else {
                // Re-arm the library source-cover hide state when the close flight starts, and
                // ALWAYS overwrite (including with null when launched from Explore) so a prior
                // library/recent bookId can NEVER stay stuck hidden!
                flipHost?.detailHeroBookIdState?.value = activeComicLaunch?.sourceBookId
            }
        },
        onOpenChapterInReader = { details, chIdx, detailCoverRect ->
            val handler = flipHost?.onUpsertAndOpenComic
            if (handler != null) {
                val entry = handler(details, chIdx, true)
                heroAirborneKeyState.value = null
                flipHost.detailHeroBookIdState.value = null
                onOpenBook(entry, detailCoverRect)
            }
        },
        onOpenNovelChapterInReader = { novelDetails, chIdx, detailCoverRect ->
            val handler = flipHost?.onUpsertAndOpenNovel
            if (handler != null) {
                val entry = handler(novelDetails, chIdx)
                heroAirborneKeyState.value = null
                flipHost.detailHeroBookIdState.value = null
                onOpenBook(entry, detailCoverRect)
            }
        },
        onSaveShelves = { details, includeDefaultShelf, customShelfNames ->
            flipHost?.onSaveComicShelves?.invoke(details, includeDefaultShelf, customShelfNames)
        },
        onSaveNovelShelves = { novelDetails, includeDefaultShelf, customShelfNames ->
            flipHost?.onSaveNovelShelves?.invoke(novelDetails, includeDefaultShelf, customShelfNames)
        },
        onCreateShelf = { name ->
            flipHost?.onCreateShelf?.invoke(name)
        },
        onSearchByTag = { sourceKey, namespace, tag ->
            val isNovelTag = namespace == "__light_novel__"
            flipHost?.triggerTagSearch(
                tag = tag,
                sourceKey = sourceKey,
                namespace = if (isNovelTag) "" else namespace,
                isLightNovel = isNovelTag,
            )
        },
        onDismissFinished = {
            activeComicLaunch = null
            heroAirborneKeyState.value = null
            flipHost?.detailHeroBookIdState?.value = null
            flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
        },
    )
}
