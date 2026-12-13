package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HERO_GEOMETRY_SIZE
import com.squartor.reader.HeroBackdropPrebakedShadowLayer
import com.squartor.reader.HeroDynamicCoverRectShape
import com.squartor.reader.HeroFrameGeometry
import com.squartor.reader.HeroGeo
import com.squartor.reader.HeroMotionSpec
import com.squartor.reader.computeHeroCoverBoxFrameState
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.resolveHeroSlotShadowConfig
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.comic.VeneraComicChapter
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootModalHost
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Scheme A (v3) — Centered Editorial Apple iOS 26 Liquid Glass Online Comic Detail Page lifted into
 * [LocalRootModalHost] (`zIndex = 84f`), featuring:
 * - Full-bleed blurred actual comic cover backdrop feathering organically into open canvas;
 * - Real Vitro Liquid Glass top orbs (`[ ← ]` back & `[ 💬 ]` comments) refracting the blurred cover art;
 * - Exact [HeroMotionSpec] critical-damped spring curve (`0.96f`, `230f/280f`, `v0 = 0.6/-0.8`);
 * - Bookmark button opening an Apple iOS 26 multi-select `加入书架` bottom sheet;
 * - Open-canvas zero-box-in-box chapters wall with feathered horizontal tags & underline range selector.
 */
private class OnlineComicDetailOverlayBridge {
    val launchState = mutableStateOf<ActiveOnlineComicLaunch?>(null)
    val isReaderOpenState = mutableStateOf(false)
    val paletteState = mutableStateOf<AppPalette?>(null)
    val libraryBooksState = mutableStateOf<List<BookEntry>>(emptyList())
    val pendingChapterIndexByBookIdState = mutableStateOf<Map<String, Int>>(emptyMap())
    val availableShelvesState = mutableStateOf<List<String>>(emptyList())
    var flipHost: HomeSearchFlipHost? = null
    var repo: VeneraSourceRepository? = null
    var novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null
    var cachedLaunchKey: String? = null
    var cachedDetails: VeneraComicDetails? = null
    var cachedNovelDetails: com.squartor.reader.novel.OnlineNovelDetails? = null
    var cachedCover: Bitmap? = null
    var cachedReverseChapters: Boolean = false
    var cachedSelectedGroupIndex: Int = 0
    var cachedSelectedRangeIndex: Int = 0
    var onHeroSlotStateChanged: (String?, Float) -> Unit = { _, _ -> }
    var onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit = { _, _, _ -> }
    var onOpenNovelChapterInReader: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Int, Rect?) -> Unit)? = null
    var onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry? = { _, _, _ -> null }
    var onSaveNovelShelves: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?)? = null
    var onCreateShelf: (String) -> Unit = {}
    var onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null
    var onDismissFinished: () -> Unit = {}
}

@Composable
internal fun OnlineComicDetailFullScreenHost(
    launch: ActiveOnlineComicLaunch?,
    isReaderOpen: Boolean = false,
    flipHost: HomeSearchFlipHost? = null,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository? = null,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    pendingChapterIndexByBookId: Map<String, Int> = emptyMap(),
    availableShelves: List<String>,
    onHeroSlotStateChanged: (String?, Float) -> Unit,
    onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit,
    onOpenNovelChapterInReader: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Int, Rect?) -> Unit)? = null,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
    onSaveNovelShelves: (suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?)? = null,
    onCreateShelf: (String) -> Unit,
    onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)? = null,
    renderInline: Boolean = false,
    onDismissFinished: () -> Unit,
) {
    val fallbackModalHost = LocalRootModalHost.current
    val readingStyle = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val glassDarkTheme = !palette.isLight
    val token = remember { Any() }

    val launchKey = launch?.let { "${it.summary.sourceKey}::${it.summary.id}" }
    val bridge = remember { OnlineComicDetailOverlayBridge() }
    if (bridge.cachedLaunchKey != launchKey) {
        bridge.cachedLaunchKey = launchKey
        bridge.cachedDetails = launchKey?.let { OnlineComicDetailsMemoryCache.get(it) }
        bridge.cachedNovelDetails = launch?.novelSummary?.let { ns ->
            novelRepo?.peekCachedDetails(ns.sourceUrl, ns.bookUrl)
        }
        bridge.cachedCover = launch?.initialCoverBitmap
        bridge.cachedReverseChapters = false
        bridge.cachedSelectedGroupIndex = 0
        bridge.cachedSelectedRangeIndex = 0
    } else if (bridge.cachedCover == null && launch?.initialCoverBitmap != null) {
        bridge.cachedCover = launch.initialCoverBitmap
    }
    bridge.flipHost = flipHost
    bridge.repo = repo
    bridge.novelRepo = novelRepo
    bridge.onHeroSlotStateChanged = onHeroSlotStateChanged
    bridge.onOpenChapterInReader = onOpenChapterInReader
    bridge.onOpenNovelChapterInReader = onOpenNovelChapterInReader
    bridge.onSaveShelves = onSaveShelves
    bridge.onSaveNovelShelves = onSaveNovelShelves
    bridge.onCreateShelf = onCreateShelf
    bridge.onSearchByTag = onSearchByTag
    bridge.onDismissFinished = onDismissFinished
    if (bridge.launchState.value != launch) bridge.launchState.value = launch
    if (bridge.isReaderOpenState.value != isReaderOpen) bridge.isReaderOpenState.value = isReaderOpen
    if (bridge.paletteState.value != palette) bridge.paletteState.value = palette
    if (bridge.libraryBooksState.value !== libraryBooks) bridge.libraryBooksState.value = libraryBooks
    if (bridge.pendingChapterIndexByBookIdState.value != pendingChapterIndexByBookId) {
        bridge.pendingChapterIndexByBookIdState.value = pendingChapterIndexByBookId
    }
    if (bridge.availableShelvesState.value !== availableShelves) bridge.availableShelvesState.value = availableShelves

    // Single stable composable lambda: prevents ReadingNowOnlineComicSearchFace recompositions
    // (e.g. heroSlotGlowAlphaState / explore paging) from rewriting detailPageOverlayContentState
    // and triggering redundant full-Detail recompositions during open/close flights.
    val stableOverlayContent: @Composable () -> Unit = remember(bridge) {
        {
            val activeLaunch = bridge.launchState.value
            val activePalette = bridge.paletteState.value
            val activeRepo = bridge.repo
            if (activeLaunch != null && activePalette != null && activeRepo != null) {
                val activeKey = "${activeLaunch.summary.sourceKey}::${activeLaunch.summary.id}"
                OnlineComicDetailFullScreenContent(
                    launch = activeLaunch,
                    isReaderOpen = bridge.isReaderOpenState.value,
                    flipHost = bridge.flipHost,
                    initialDetails = bridge.cachedDetails,
                    initialNovelDetails = bridge.cachedNovelDetails,
                    initialCover = bridge.cachedCover,
                    initialReverseChapters = bridge.cachedReverseChapters,
                    initialSelectedGroupIndex = bridge.cachedSelectedGroupIndex,
                    initialSelectedRangeIndex = bridge.cachedSelectedRangeIndex,
                    onDetailsUpdated = {
                        bridge.cachedDetails = it
                        OnlineComicDetailsMemoryCache.put(activeKey, it)
                    },
                    onNovelDetailsUpdated = { bridge.cachedNovelDetails = it },
                    onCoverUpdated = { bridge.cachedCover = it },
                    onReverseChaptersUpdated = { bridge.cachedReverseChapters = it },
                    onSelectedGroupIndexUpdated = { bridge.cachedSelectedGroupIndex = it },
                    onSelectedRangeIndexUpdated = { bridge.cachedSelectedRangeIndex = it },
                    repo = activeRepo,
                    novelRepo = bridge.novelRepo,
                    palette = activePalette,
                    libraryBooks = bridge.libraryBooksState.value,
                    pendingChapterIndexByBookId = bridge.pendingChapterIndexByBookIdState.value,
                    availableShelves = bridge.availableShelvesState.value,
                    onHeroSlotStateChanged = { k, g -> bridge.onHeroSlotStateChanged(k, g) },
                    onOpenChapterInReader = { d, idx, rect -> bridge.onOpenChapterInReader(d, idx, rect) },
                    onOpenNovelChapterInReader = { nd, idx, rect -> bridge.onOpenNovelChapterInReader?.invoke(nd, idx, rect) },
                    onSaveShelves = { d, inc, custom -> bridge.onSaveShelves(d, inc, custom) },
                    onSaveNovelShelves = { nd, inc, custom -> bridge.onSaveNovelShelves?.invoke(nd, inc, custom) },
                    onCreateShelf = { name -> bridge.onCreateShelf(name) },
                    onSearchByTag = { src, ns, tag -> bridge.onSearchByTag?.invoke(src, ns, tag) },
                    onDismissFinished = { bridge.onDismissFinished() },
                )
            }
        }
    }

    // Inline mount (used by MainOnlineComicDetailSlot when jumping directly from Reader Book Info at z=65f)
    if (renderInline) {
        if (launch != null) {
            stableOverlayContent()
        }
        return
    }

    // Preferred mount: `flipHost.detailPageOverlayContentState` -> `MainOnlineComicDetailSlot` (z=65f, BELOW MainReaderHeroOverlayHost!)
    // so Detail Page stays LIVE underneath Reader & Hero cover flies directly out of / back into Detail's centered cover!
    if (flipHost != null) {
        SideEffect {
            if (launch != null) {
                if (flipHost.detailPageOverlayContentState.value !== stableOverlayContent) {
                    flipHost.detailPageOverlayContentState.value = stableOverlayContent
                }
            } else if (flipHost.detailPageOverlayContentState.value === stableOverlayContent) {
                flipHost.detailPageOverlayContentState.value = null
            }
        }
        DisposableEffect(flipHost) {
            onDispose {
                if (flipHost.detailPageOverlayContentState.value === stableOverlayContent) {
                    onHeroSlotStateChanged(null, 1f)
                    flipHost.detailPageOverlayContentState.value = null
                }
            }
        }
    } else if (fallbackModalHost != null) {
        SideEffect {
            if (launch != null && !isReaderOpen) {
                fallbackModalHost.upsert(
                    token = token,
                    zIndex = 84f,
                    readingStyle = readingStyle,
                    surfaceMaterial = surfaceMaterial,
                    powerSave = powerSave,
                    glassDarkTheme = glassDarkTheme,
                    content = stableOverlayContent,
                )
            } else {
                fallbackModalHost.remove(token)
            }
        }
        DisposableEffect(fallbackModalHost, token) {
            onDispose {
                onHeroSlotStateChanged(null, 1f)
                fallbackModalHost.remove(token)
            }
        }
    } else if (launch != null) {
        stableOverlayContent()
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun OnlineComicDetailFullScreenContent(
    launch: ActiveOnlineComicLaunch,
    isReaderOpen: Boolean,
    flipHost: HomeSearchFlipHost?,
    initialDetails: VeneraComicDetails?,
    initialNovelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    initialCover: Bitmap?,
    initialReverseChapters: Boolean,
    initialSelectedGroupIndex: Int,
    initialSelectedRangeIndex: Int,
    onDetailsUpdated: (VeneraComicDetails) -> Unit,
    onNovelDetailsUpdated: (com.squartor.reader.novel.OnlineNovelDetails) -> Unit,
    onCoverUpdated: (Bitmap) -> Unit,
    onReverseChaptersUpdated: (Boolean) -> Unit,
    onSelectedGroupIndexUpdated: (Int) -> Unit,
    onSelectedRangeIndexUpdated: (Int) -> Unit,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    palette: AppPalette,
    libraryBooks: List<BookEntry>,
    pendingChapterIndexByBookId: Map<String, Int> = emptyMap(),
    availableShelves: List<String>,
    onHeroSlotStateChanged: (String?, Float) -> Unit,
    onOpenChapterInReader: suspend (VeneraComicDetails, Int, Rect?) -> Unit,
    onOpenNovelChapterInReader: suspend (com.squartor.reader.novel.OnlineNovelDetails, Int, Rect?) -> Unit,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
    onSaveNovelShelves: suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?,
    onCreateShelf: (String) -> Unit,
    onSearchByTag: ((sourceKey: String, namespace: String, tag: String) -> Unit)?,
    onDismissFinished: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val detailBackdrop = rememberGlassBackdrop()
    val isDark = !palette.isLight
    val summary = launch.summary
    val novelSummary = launch.novelSummary
    val isLightNovel = novelSummary != null
    val summaryKey = "${summary.sourceKey}::${summary.id}"

    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTop, cutoutTop)
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val windowWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
        .takeIf { it > 0f } ?: with(density) { 390.dp.toPx() }
    val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat()
        .takeIf { it > 0f } ?: with(density) { 844.dp.toPx() }

    val heroCoverWidthDp = 138.dp
    val heroCoverHeightDp = heroCoverWidthDp / 0.71f
    val predictedTargetRect = remember(topInset, density, windowWidthPx) {
        with(density) {
            val w = heroCoverWidthDp.toPx()
            val h = heroCoverHeightDp.toPx()
            val left = (windowWidthPx - w) * 0.5f
            val top = (topInset + 10.dp + 44.dp + 12.dp).toPx()
            Rect(left, top, left + w, top + h)
        }
    }
    val measuredTargetRectRef = remember(summaryKey) { arrayOf<Rect?>(null) }
    val heroProgress = remember(summaryKey) {
        Animatable(if (launch.skipOpenHeroAnimation) 1f else launch.initialProgress.coerceIn(0f, 1f))
    }
    val detailRevealAnim = remember(summaryKey) { Animatable(if (launch.skipOpenHeroAnimation) 1f else 0f) }
    val offscreenCloseAlpha = remember(summaryKey) { Animatable(1f) }
    val lazyListState = rememberLazyListState()
    var closeEntryReveal by remember(summaryKey) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var isClosing by remember(summaryKey) { mutableStateOf(false) }
    var suppressCloseHeroFlight by remember(summaryKey) { mutableStateOf(false) }
    // Mount lightweight skeleton UI immediately on Frame 0 (zero mid-flight 24ms composition stall!).
    var mountDetailContent by remember(summaryKey) { mutableStateOf(true) }
    var closeAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val latestLaunchId = rememberUpdatedState(launch.launchId)
    val detailTransitionFreezeLayer = rememberGraphicsLayer()
    val closeFreezeReadyState = remember(summaryKey) { mutableStateOf(false) }
    val warmFreezeRequestTick = remember(summaryKey) { mutableIntStateOf(0) }
    val detailTransitionFreezeState = remember(summaryKey) {
        object {
            var recorded = false
            var warmBaked = false
            var size = IntSize.Zero
            var recSize = IntSize.Zero
            var signature: Int = 0
            var lastHandledWarmTick: Int = 0
            var frozenBitmap: ImageBitmap? = null
            val bitmapBakeTick = mutableIntStateOf(0)
            var currentSignatureProvider: (() -> Int)? = null
            var hasOriginContainer: Boolean = false
            var liveFeedRectSeen: Boolean = false

            fun release() {
                if (recorded || frozenBitmap != null) {
                    recorded = false
                    warmBaked = false
                    size = IntSize.Zero
                    recSize = IntSize.Zero
                    signature = 0
                    frozenBitmap = null
                    detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                }
                closeFreezeReadyState.value = false
            }
        }
    }
    DisposableEffect(detailTransitionFreezeLayer, summaryKey) {
        onDispose { detailTransitionFreezeState.release() }
    }
    // Keep the Detail Compose tree & freeze FBO alive until the close spring reaches 0f
    // (onDismissFinished). Disposing 61 chapter pills or releasing the Offscreen FBO at tAvg=0.46
    // caused a visible mid-animation hitch on 144Hz displays.
    // Keep Vitro backdrop constant across open/close (NEVER flip on heroProgress>=0.98 or isClosing)
    // so the top-left Liquid Glass back orb has ZERO 1-frame flash on landing or close start!
    val useRealtimeBackdrop = surfaceMaterial.usesRealtimeBackdrop && !powerSave

    // Modal bottom sheet + inline lower dual-tab (`章节目录` | `吐槽`) & tag copy toast state
    var showShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    var activeLowerTab by remember(summaryKey) { mutableIntStateOf(0) } // 0 = 章节目录, 1 = 吐槽
    var copiedTagToast by remember(summaryKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedTagToast) {
        if (copiedTagToast != null) {
            delay(1600)
            copiedTagToast = null
        }
    }

    // Inline Comments state (lazily loaded when user switches to `吐槽` tab; disabled for Light Novels)
    val allRepoSources by repo.sources.collectAsState()
    val sourceSupportsComments = remember(isLightNovel, allRepoSources, summary.sourceKey) {
        if (isLightNovel) false else (allRepoSources.firstOrNull { it.key == summary.sourceKey }?.hasComments ?: true)
    }
    var commentsSupported by remember(summaryKey) { mutableStateOf(true) }
    var commentsLoading by remember(summaryKey) { mutableStateOf(false) }
    var commentsLoadingMore by remember(summaryKey) { mutableStateOf(false) }
    var commentsError by remember(summaryKey) { mutableStateOf<String?>(null) }
    var commentsLoadMoreError by remember(summaryKey) { mutableStateOf<String?>(null) }
    var commentsList by remember(summaryKey) { mutableStateOf<List<VeneraComicComment>>(emptyList()) }
    var commentsPage by remember(summaryKey) { mutableIntStateOf(1) }
    var commentsMaxPage by remember(summaryKey) { mutableIntStateOf(1) }
    var commentsLoadedOnce by remember(summaryKey) { mutableStateOf(false) }
    var detailSubId by remember(summaryKey) { mutableStateOf(initialDetails?.subId) }
    var detailSettledForComments by remember(summaryKey) { mutableStateOf(initialDetails != null) }

    fun fetchCommentsPage(targetPage: Int, append: Boolean) {
        if (append && (commentsLoading || commentsLoadingMore || targetPage <= commentsPage)) return
        if (append) {
            commentsLoadingMore = true
            commentsLoadMoreError = null
        } else {
            commentsLoading = true
            commentsError = null
            commentsLoadMoreError = null
        }
        val activeSubId = detailSubId
        scope.launch {
            val res = repo.loadComicComments(
                sourceKey = summary.sourceKey,
                comicId = summary.id,
                subId = activeSubId,
                page = targetPage,
            )
            commentsSupported = res.supported
            if (res.error != null) {
                if (append) commentsLoadMoreError = res.error else commentsError = res.error
            } else {
                if (append) {
                    val existing = commentsList.map { it.id }.toHashSet()
                    val added = res.comments.filter { it.id !in existing }
                    commentsList = commentsList + added
                    commentsPage = targetPage
                    commentsMaxPage = if (added.isEmpty()) {
                        targetPage
                    } else {
                        res.maxPage?.takeIf { it > 0 } ?: (targetPage + 1)
                    }
                } else {
                    commentsList = res.comments
                    commentsPage = targetPage
                    commentsMaxPage = res.maxPage?.takeIf { it > 0 }
                        ?: if (res.comments.isNotEmpty()) targetPage + 1 else targetPage
                }
            }
            commentsLoadedOnce = true
            commentsLoading = false
            commentsLoadingMore = false
        }
    }

    LaunchedEffect(activeLowerTab, summaryKey, detailSettledForComments) {
        if (activeLowerTab == 1 && !commentsLoadedOnce && sourceSupportsComments && detailSettledForComments) {
            fetchCommentsPage(1, append = false)
        }
    }

    // Keep the resting slot hidden stably across Open -> Settled -> Close (1:1 LocalHeroBookSlotAlpha
    // for local books) and release ONCE when fully closed (`closing && prog <= 0.002f`) or disposed.
    // Avoiding mid-flight `heroSlotGlowAlpha` mutations and `null <-> summaryKey` flips keeps
    // `heroUnifiedSharpLayer` (1080x2400 Offscreen FBO) 100% clean with ZERO re-rasterization spikes!
    DisposableEffect(summaryKey, flipHost) {
        onDispose {
            // Only clear shared hero slot/backdrop state if this instance is STILL the active launch;
            // never clobber a newly tapped Book B when switching rapidly from Book A -> Book B!
            val stillActive = flipHost == null || flipHost.activeDetailLaunchIdState.longValue == latestLaunchId.value
            if (stillActive) {
                onHeroSlotStateChanged(null, 1f)
                flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
                flipHost?.activeDetailAuraPrimaryState?.value = null
            }
        }
    }
    val localFlipHostForOrb = LocalHomeSearchFlipHost.current
    LaunchedEffect(summaryKey, flipHost, localFlipHostForOrb) {
        var lastPublishedKey: String? = "__unset__"
        snapshotFlow { Triple(heroProgress.value, isClosing, suppressCloseHeroFlight) }.collect { (prog, closing, cleanFade) ->
            flipHost?.detailHeroBackdropDepthState?.floatValue = if (cleanFade) 0f else prog.coerceIn(0f, 1f)
            // Keep the resting slot hidden throughout closing until onDismissFinished() atomically
            // clears BOTH detailHeroBookIdState and detailPageOverlayContentState in the same frame!
            val nextKey: String? = if (cleanFade || launch.originRect == Rect.Zero) {
                null
            } else {
                summaryKey
            }
            if (nextKey != lastPublishedKey) {
                lastPublishedKey = nextKey
                onHeroSlotStateChanged(nextKey, if (nextKey == null) 1f else 0f)
            }
        }
    }

    // Exact SQuartor Book-Open HeroMotionSpec critical-damped spring curve with full mid-flight
    // interruption & velocity handoff (1:1 local-book feel): re-tapping a closing comic reverses
    // smoothly from its current progress without snapping or dropping taps.
    LaunchedEffect(launch.launchId) {
        closeAnimJob?.cancel()
        closeAnimJob = null
        isClosing = false
        suppressCloseHeroFlight = false
        offscreenCloseAlpha.snapTo(1f)
        detailTransitionFreezeState.liveFeedRectSeen =
            flipHost?.liveComicCoverRectResolver?.invoke(summaryKey) != null
        flipHost?.detailPageBackEnabledState?.value = true
        if (launch.skipOpenHeroAnimation) {
            mountDetailContent = true
            heroProgress.snapTo(1f)
            detailRevealAnim.snapTo(1f)
            if (launch.originRect == Rect.Zero) {
                onHeroSlotStateChanged(null, 1f)
            }
            return@LaunchedEffect
        }
        if (launch.originRect != Rect.Zero) {
            onHeroSlotStateChanged(summaryKey, 0f)
        }
        if (powerSave || launch.originRect == Rect.Zero) {
            mountDetailContent = true
            heroProgress.snapTo(1f)
            detailRevealAnim.snapTo(1f)
            if (launch.originRect == Rect.Zero) {
                onHeroSlotStateChanged(null, 1f)
            }
        } else {
            // Let Frame 0 finish initial skeleton composition/measure at p=0f before the spring clock
            // starts ticking so Frame 1->2 NEVER stalls and teleports mid-flight.
            val reversingMidAir = heroProgress.value > 0.002f
            if (!reversingMidAir) {
                androidx.compose.runtime.withFrameNanos { }
            }
            detailRevealAnim.snapTo(1f)
            val startVel = maxOf(
                heroProgress.velocity,
                launch.initialVelocity,
                HeroMotionSpec.OPEN_X_INITIAL_VELOCITY,
            )
            heroProgress.animateTo(
                targetValue = 1f,
                initialVelocity = startVel,
                animationSpec = spring(
                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                    stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                    visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
                ),
            )
        }
    }

    val explicitOriginContainer = launch.originContainerRect?.takeIf { it.width >= 32f && it.height >= 32f }
    val isOrbContainerMorph = launch.launchedOverReader && explicitOriginContainer != null
    val isCoverlessRowContainerMorph = !launch.launchedOverReader &&
        explicitOriginContainer != null &&
        (launch.isCoverlessRowLaunch || (launch.initialCoverBitmap == null && summary.cover.isBlank()))

    // Atomic Frame-1 handoff: hide the underlying Browse Face slot inside SideEffect (which runs
    // after Detail's Frame-1 composition commits and BEFORE Frame-1 draw) so the Browse Face row
    // stays visible on Frame 0 and swaps 1:1 with OnlineNovelTextOnlyRowPreview on Frame 1 draw!
    SideEffect {
        if (!suppressCloseHeroFlight && launch.originRect != Rect.Zero) {
            onHeroSlotStateChanged(summaryKey, 0f)
        }
    }

    fun triggerClose(skipHeroFlight: Boolean = false) {
        if (isClosing) return
        if (showShelfSheet) {
            showShelfSheet = false
            return
        }
        val closingLaunchId = launch.launchId
        val useCleanFade = skipHeroFlight || launch.originRect == Rect.Zero
        closeEntryReveal = if (isOrbContainerMorph) {
            heroFlightSmoothstep01(((heroProgress.value.coerceIn(0f, 1f) - 0.14f) / 0.34f).coerceIn(0f, 1f))
        } else if (isCoverlessRowContainerMorph) {
            computeCoverlessDetailContentAlpha(
                p = heroProgress.value,
                closing = false,
                closeEntryReveal = 1f,
            )
        } else {
            computeOnlineComicDetailAlpha(
                p = heroProgress.value,
                closing = false,
                closeEntryReveal = 1f,
            )
        }
        // Synchronous Frame-0 handoff to Sibling A when idle warm-bake already matches current
        // signature & scroll offset: Sibling B skips Close Frame 0 completely (0ms Vitro / tree draw!).
        val sigNow = detailTransitionFreezeState.currentSignatureProvider?.invoke()
        val warmReadyNow = !useCleanFade &&
            detailTransitionFreezeState.hasOriginContainer &&
            detailTransitionFreezeState.recorded &&
            detailTransitionFreezeState.warmBaked &&
            sigNow != null &&
            detailTransitionFreezeState.signature == sigNow &&
            detailTransitionFreezeState.size.width > 1 &&
            detailTransitionFreezeState.size.height > 1
        if (warmReadyNow) {
            closeFreezeReadyState.value = true
        }
        suppressCloseHeroFlight = useCleanFade
        isClosing = true
        flipHost?.detailPageBackEnabledState?.value = false
        closeAnimJob?.cancel()
        closeAnimJob = scope.launch {
            if (useCleanFade) {
                onHeroSlotStateChanged(null, 1f)
                if (powerSave) {
                    heroProgress.snapTo(0f)
                    detailRevealAnim.snapTo(0f)
                } else {
                    androidx.compose.runtime.withFrameNanos { }
                    heroProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    )
                    detailRevealAnim.snapTo(0f)
                }
            } else {
                onHeroSlotStateChanged(summaryKey, 0f)
                if (powerSave) {
                    heroProgress.snapTo(0f)
                    detailRevealAnim.snapTo(0f)
                } else {
                    // Only wait 1 VSync before starting the close spring when Close Frame 0 still
                    // has to record the freeze layer; warm-baked closes launch immediately on Frame 0!
                    if (!warmReadyNow && heroProgress.value >= 0.995f) {
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    val startVel = minOf(heroProgress.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
                    // Watch underlying feed scrolling during close:
                    // - Cancel ONLY the child springJob (NEVER call heroProgress.snapTo from a
                    //   parallel coroutine, which would throw MutationInterruptedException out of
                    //   closeAnimJob and skip onDismissFinished()!).
                    // - If the card is already in its sub-pixel landing tail (p <= 0.045f) when the
                    //   user starts scrolling, hand off immediately so the real grid cover scrolls
                    //   natively with ZERO floating ghost and ZERO empty hole.
                    // - If the user flings the target card completely off-screen mid-close, fade
                    //   cleanly in 85ms instead of floating over unrelated cards.
                    var handoffEarly = false
                    var handoffOffscreen = false
                    val closeOriginTab = flipHost?.activeTabIndexProvider?.invoke()
                    coroutineScope {
                        val springJob = launch {
                            heroProgress.animateTo(
                                targetValue = 0f,
                                initialVelocity = startVel,
                                animationSpec = spring(
                                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                                    visibilityThreshold = 0.0012f,
                                ),
                            )
                        }
                        val scrollHandoffWatcher = launch {
                            val host = flipHost
                            if (host == null && !isOrbContainerMorph) return@launch
                            while (springJob.isActive) {
                                androidx.compose.runtime.withFrameNanos { }
                                val pNow = heroProgress.value
                                // Orb-to-page close handoff at p <= 0.008f (within ~2.7dp of the 38dp orb,
                                // avoiding any abrupt final-segment speed-up cliff!) -> atomically reveals
                                // the live orb and fires C¹ elastic recoil in the exact same snapshot!
                                if (isOrbContainerMorph && pNow <= 0.008f) {
                                    handoffEarly = true
                                    localFlipHostForOrb?.standaloneDetailOrbRecoilTickState?.intValue =
                                        (localFlipHostForOrb.standaloneDetailOrbRecoilTickState.intValue) + 1
                                    springJob.cancel()
                                    break
                                }
                                // Early sub-pixel card-landing handoff (within ~1.5dp of resting slot):
                                // eliminates the ~180-220ms asymptotic critical-damping tail where a Row-4
                                // cover hangs bright-white ABOVE the floating Mini-Dock before popping behind it.
                                if (!isOrbContainerMorph && !isCoverlessRowContainerMorph && pNow <= 0.012f) {
                                    handoffEarly = true
                                    springJob.cancel()
                                    break
                                }
                                if (host != null) {
                                    val tabSwitchedOrSliding =
                                        (closeOriginTab != null && host.activeTabIndexProvider?.invoke() != closeOriginTab) ||
                                            host.isTabPagerTransitioningProvider?.invoke() == true
                                    if (tabSwitchedOrSliding) {
                                        if (pNow <= 0.08f) {
                                            handoffEarly = true
                                        } else {
                                            handoffOffscreen = true
                                        }
                                        springJob.cancel()
                                        break
                                    }
                                    val scrolling = host.isUnderlyingComicFeedScrolling?.invoke() == true
                                    val liveNow = host.liveComicCoverRectResolver?.invoke(summaryKey)
                                    if (liveNow != null) {
                                        detailTransitionFreezeState.liveFeedRectSeen = true
                                    }
                                    if (scrolling && pNow <= 0.045f) {
                                        handoffEarly = true
                                        springJob.cancel()
                                        break
                                    }
                                    if (detailTransitionFreezeState.liveFeedRectSeen && liveNow == null) {
                                        handoffOffscreen = true
                                        springJob.cancel()
                                        break
                                    }
                                }
                            }
                        }
                        springJob.join()
                        scrollHandoffWatcher.cancel()
                    }
                    if (handoffOffscreen) {
                        offscreenCloseAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing),
                        )
                    }
                    if (handoffEarly || handoffOffscreen) {
                        heroProgress.snapTo(0f)
                    }
                    detailRevealAnim.snapTo(0f)
                }
            }
            if (latestLaunchId.value == closingLaunchId) {
                // Atomic single-frame handoff: clear overlay mount AND restore resting card slot in the
                // exact same snapshot so flying glow & resting glow NEVER overlap for even 1 frame!
                flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
                flipHost?.detailPageOverlayContentState?.value = null
                onHeroSlotStateChanged(null, 1f)
                onDismissFinished()
            }
        }
    }

    // Do NOT read `isClosing` in composition (avoids 12.7ms full-tree recomposition on Close Frame 0);
    // `triggerClose()` already guards `if (isClosing) return`.
    BackHandler(enabled = !isReaderOpen && !showShelfSheet) {
        triggerClose()
    }

    // The Detail content is mounted through `detailPageOverlayContentState`, so also publish the
    // close request to the root Detail slot. Its parent BackHandler is the final guard that keeps
    // system edge-back inside the app instead of letting the Activity finish.
    DisposableEffect(summaryKey, flipHost) {
        val requestClose: () -> Unit = { triggerClose() }
        val requestState = flipHost?.detailPageDismissRequestState
        requestState?.value = requestClose
        flipHost?.detailPageBackEnabledState?.value = true
        onDispose {
            if (requestState?.value === requestClose) {
                requestState.value = null
            }
            flipHost?.detailPageBackEnabledState?.value = true
        }
    }

    fun mapNovelDetailsToUnified(
        nSum: com.squartor.reader.novel.OnlineNovelSummary,
        loaded: com.squartor.reader.novel.OnlineNovelDetails,
    ): VeneraComicDetails {
        val readableList = loaded.chapters.filter { !it.isVolume && it.url.isNotBlank() }
        return VeneraComicDetails(
            sourceKey = nSum.sourceUrl,
            sourceName = nSum.sourceName,
            id = nSum.bookUrl,
            title = loaded.summary.title.ifBlank { nSum.title },
            subtitle = loaded.summary.author.ifBlank { nSum.author },
            cover = loaded.coverUrl.ifBlank { nSum.coverUrl },
            description = com.squartor.reader.novel.LegadoSourceRepository.cleanLegadoIntroText(
                loaded.description.ifBlank { nSum.intro },
            ),
            tags = if (loaded.tags.isNotEmpty()) mapOf("标签" to loaded.tags) else emptyMap(),
            chapters = readableList.mapIndexed { idx, ch ->
                com.squartor.reader.comic.VeneraComicChapter(
                    id = ch.url,
                    title = ch.title,
                    index = idx,
                )
            },
            updateTime = loaded.summary.updateDate.ifBlank { nSum.updateDate },
        )
    }

    var novelDetails by remember(summaryKey) {
        mutableStateOf(
            initialNovelDetails ?: novelSummary?.let { novelRepo?.peekCachedDetails(it.sourceUrl, it.bookUrl) },
        )
    }
    var expandedNovelSectionIds by remember(summaryKey) { mutableStateOf<Set<String>>(emptySet()) }
    var everExpandedNovelSectionIds by remember(summaryKey) { mutableStateOf<Set<String>>(emptySet()) }
    val seededDetails = remember(summaryKey, initialDetails, novelDetails) {
        initialDetails ?: if (novelSummary != null && novelDetails != null) {
            mapNovelDetailsToUnified(novelSummary, novelDetails!!)
        } else {
            null
        }
    }
    var details by remember(summaryKey) { mutableStateOf<VeneraComicDetails?>(seededDetails) }
    var loading by remember(summaryKey) { mutableStateOf(seededDetails == null) }
    var errorMsg by remember(summaryKey) { mutableStateOf<String?>(null) }
    var coverBmp by remember(summaryKey) { mutableStateOf<Bitmap?>(initialCover ?: launch.initialCoverBitmap) }
    var coverLoadFailed by remember(summaryKey) { mutableStateOf(false) }
    var reverseChapters by remember(summaryKey) { mutableStateOf(initialReverseChapters) }
    var reverseComments by remember(summaryKey) { mutableStateOf(false) }
    var selectedGroupIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedGroupIndex) }
    var selectedRangeIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedRangeIndex) }
    var synopsisExpanded by remember(summaryKey) { mutableStateOf(false) }
    var actionBusy by remember(summaryKey) { mutableStateOf(false) }
    var pendingAutoStartReading by remember(summaryKey) { mutableStateOf(false) }
    var reloadNonce by remember(summaryKey) { mutableIntStateOf(0) }

    // Always read live library books from flipHost when available so Detail launched from Tab 1/2
    // NEVER observes Tab 0's frozen HomeTabSnapshot!
    val effectiveLibraryBooks = flipHost?.liveLibraryBooksState?.value ?: libraryBooks
    val existingInShelf = remember(effectiveLibraryBooks, isLightNovel, summary.sourceKey, summary.id, novelRepo) {
        effectiveLibraryBooks.firstOrNull { book ->
            if (isLightNovel) {
                val meta = book.remoteNovelMeta
                novelRepo?.matchesBook(meta, summary.sourceKey, summary.id)
                    ?: (meta != null && meta.sourceUrl == summary.sourceKey && meta.bookUrl == summary.id)
            } else {
                val meta = book.remoteComicMeta
                meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
            }
        }
    }
    // Lightweight transient history progress so Detail shows `继续阅读 · 03` even when NOT added to Shelf!
    // Uses in-memory OnlineComicHistoryCache (warmed off-thread at startup) so Open Frame 0 performs
    // zero synchronous SharedPreferences disk I/O.
    var transientChapterIndex by remember(summaryKey, isReaderOpen, existingInShelf?.id, isLightNovel) {
        mutableStateOf(
            if (isLightNovel) null else com.squartor.reader.ui.state.OnlineComicHistoryCache.peekChapterIndex(summaryKey),
        )
    }
    LaunchedEffect(summaryKey, isReaderOpen, existingInShelf?.id, isLightNovel) {
        if (!isLightNovel && !com.squartor.reader.ui.state.OnlineComicHistoryCache.isWarmed()) {
            val loadedCh = withContext(Dispatchers.IO) {
                com.squartor.reader.ui.state.OnlineComicHistoryCache.warm(context)
                com.squartor.reader.ui.state.OnlineComicHistoryCache.peekChapterIndex(summaryKey)
            }
            if (loadedCh != transientChapterIndex) {
                transientChapterIndex = loadedCh
            }
        }
    }
    val activeTransientChapterIndex = flipHost?.activeTransientOnlineBookState?.value
        ?.takeIf { book ->
            if (isLightNovel) {
                val meta = book.remoteNovelMeta
                novelRepo?.matchesBook(meta, summary.sourceKey, summary.id)
                    ?: (meta != null && meta.sourceUrl == summary.sourceKey && meta.bookUrl == summary.id)
            } else {
                val meta = book.remoteComicMeta
                meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
            }
        }
        ?.currentChapterIndex
    val liveTransientChapterIndex = flipHost?.recentTransientBooksState?.value
        ?.firstOrNull { book ->
            if (isLightNovel) {
                val meta = book.remoteNovelMeta
                novelRepo?.matchesBook(meta, summary.sourceKey, summary.id)
                    ?: (meta != null && meta.sourceUrl == summary.sourceKey && meta.bookUrl == summary.id)
            } else {
                val meta = book.remoteComicMeta
                meta != null && meta.sourceKey == summary.sourceKey && meta.comicId == summary.id
            }
        }
        ?.currentChapterIndex
    val deterministicHeroBookId = remember(existingInShelf?.id, isLightNovel, summary.sourceKey, summary.id) {
        existingInShelf?.id ?: if (isLightNovel) {
            com.squartor.reader.novel.WebNovelStreamEngine.stableBookId(summary.sourceKey, summary.id)
        } else {
            val safeSrc = summary.sourceKey.replace(SAFE_COMIC_ID_REGEX, "_").take(24)
            val safeComic = summary.id.replace(SAFE_COMIC_ID_REGEX, "_").take(40)
            "webcomic_${safeSrc}_$safeComic"
        }
    }
    val livePendingChapterIndex = (existingInShelf?.id ?: deterministicHeroBookId).let { bookId ->
        flipHost?.pendingChapterIndexByBookIdState?.value?.get(bookId)
            ?: pendingChapterIndexByBookId[bookId]
    }
    val effectiveCurrentChapterIndex = livePendingChapterIndex
        ?: existingInShelf?.currentChapterIndex
        ?: activeTransientChapterIndex
        ?: liveTransientChapterIndex
        ?: transientChapterIndex
    var lastLaunchedFromChapterTile by remember(summaryKey) { mutableStateOf(false) }
    val chapterTileBoundsMap = remember(summaryKey) { java.util.HashMap<Int, Rect>() }
    val readerHeroSlotAlpha = LocalHeroBookSlotAlpha.current

    LaunchedEffect(coverBmp) {
        val bmp = coverBmp
        if (bmp != null && !bmp.isRecycled) {
            onCoverUpdated(bmp)
        }
    }

    val localFlipHost = LocalHomeSearchFlipHost.current

    LaunchedEffect(summaryKey, reloadNonce, isLightNovel) {
        if (reloadNonce == 0 && details != null && (!isLightNovel || novelDetails != null)) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        // Wait until the open spring settles (>= 0.985f) so network/QuickJS deserialization and
        // full chapter-grid composition never compete with the 120/144Hz open animation.
        if (reloadNonce == 0 && !launch.skipOpenHeroAnimation && !powerSave) {
            snapshotFlow { heroProgress.value >= 0.985f || isClosing }.first { it }
            if (isClosing) return@LaunchedEffect
        }
        if (isLightNovel && novelSummary != null && novelRepo != null) {
            if (coverBmp == null && novelSummary.coverUrl.isNotBlank()) {
                val loaded = novelRepo.loadCoverBitmap(novelSummary.sourceUrl, novelSummary.coverUrl)
                if (loaded != null) {
                    coverBmp = loaded
                    coverLoadFailed = false
                    onCoverUpdated(loaded)
                }
            }
            runCatching {
                novelRepo.loadNovelDetails(
                    sourceUrl = novelSummary.sourceUrl,
                    bookUrl = novelSummary.bookUrl,
                    fallbackSummary = novelSummary,
                    forceRefresh = reloadNonce > 0,
                )
            }.onSuccess { loadedNovel ->
                novelDetails = loadedNovel
                onNovelDetailsUpdated(loadedNovel)
                val mapped = mapNovelDetailsToUnified(novelSummary, loadedNovel)
                details = mapped
                detailSettledForComments = true
                onDetailsUpdated(mapped)
                launch {
                    runCatching {
                        (flipHost ?: localFlipHost)?.onSyncLoadedNovelDetails?.invoke(loadedNovel)
                    }
                }
                val resolvedCoverUrl = loadedNovel.coverUrl.ifBlank { novelSummary.coverUrl }
                if (coverBmp == null) {
                    if (resolvedCoverUrl.isNotBlank()) {
                        val loaded = novelRepo.loadCoverBitmap(novelSummary.sourceUrl, resolvedCoverUrl)
                        if (loaded != null) {
                            coverBmp = loaded
                            coverLoadFailed = false
                            onCoverUpdated(loaded)
                        } else {
                            coverLoadFailed = true
                        }
                    } else {
                        coverLoadFailed = true
                    }
                }
            }.onFailure {
                detailSettledForComments = true
                if (coverBmp == null && novelSummary.coverUrl.isNotBlank()) {
                    coverLoadFailed = true
                }
                errorMsg = it.message ?: "加载轻小说详情失败"
            }
        } else {
            if (coverBmp == null && summary.cover.isNotBlank()) {
                val loaded = repo.loadCoverBitmap(summary.sourceKey, summary.cover)
                if (loaded != null) {
                    coverBmp = loaded
                    coverLoadFailed = false
                    onCoverUpdated(loaded)
                }
            }
            runCatching { repo.loadComicDetails(summary.sourceKey, summary.id) }
                .onSuccess { rawDetails ->
                    val authorFromTags = rawDetails.tags.entries
                        .firstOrNull { (k, _) ->
                            k.contains("作者") || k.equals("author", ignoreCase = true) || k.equals("authors", ignoreCase = true)
                        }
                        ?.value
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.distinct()
                        ?.joinToString(" / ")
                        .orEmpty()
                    val resolvedSubtitle = rawDetails.subtitle.trim()
                        .ifBlank { authorFromTags }
                        .ifBlank { summary.subtitle.trim() }
                    val d = if (resolvedSubtitle != rawDetails.subtitle) {
                        rawDetails.copy(subtitle = resolvedSubtitle)
                    } else {
                        rawDetails
                    }
                    details = d
                    detailSubId = d.subId
                    detailSettledForComments = true
                    onDetailsUpdated(d)
                    launch {
                        runCatching {
                            (flipHost ?: localFlipHost)?.onSyncLoadedComicDetails?.invoke(d)
                        }
                    }
                    if (coverBmp == null) {
                        if (d.cover.isNotBlank()) {
                            val loaded = repo.loadCoverBitmap(d.sourceKey, d.cover)
                            if (loaded != null) {
                                coverBmp = loaded
                                coverLoadFailed = false
                                onCoverUpdated(loaded)
                            } else {
                                coverLoadFailed = true
                            }
                        } else if (summary.cover.isNotBlank()) {
                            coverLoadFailed = true
                        }
                    }
                }
                .onFailure {
                    detailSettledForComments = true
                    if (coverBmp == null && summary.cover.isNotBlank()) {
                        coverLoadFailed = true
                    }
                    errorMsg = it.message ?: "加载漫画详情失败"
                }
        }
        loading = false
    }

    val collapseThresholdPx = with(density) { 210.dp.toPx() }
    val showCollapsedBarTitle by remember(collapseThresholdPx) {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0 ||
                lazyListState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    // No separate flying thumbnail Hero: the source cover fills the expanding rounded card and
    // cross-fades cleanly into the Detail page (1:1 local-book/manga loading feel).
    // When Apple iOS Container Morph is active (`originRect` present), Layer 1 & Layer 2 already
    // scale and cross-fade smoothly as a unified page via `subAlpha` (1:1 SettingsFastPropertyMorphOverlay),
    // so inner sections stay at 1f to avoid double-fading.
    val detailContentRevealAlphaState = remember(summaryKey, launch.originRect) {
        derivedStateOf {
            val p = heroProgress.value.coerceIn(0f, 1f)
            when {
                suppressCloseHeroFlight -> 1f
                launch.originRect != Rect.Zero -> 1f
                !isClosing -> {
                    val t = ((p - 0.08f) / 0.28f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
                else -> {
                    val t = ((p - 0.16f) / 0.48f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
            }
        }
    }
    // Latched open-settle flag: flips false -> true ONCE when Hero lands (>= 0.985f) and NEVER
    // reverts to false during Close, eliminating the Close Frame 1 14-16ms chapter teardown spike!
    var heroOpenSettled by remember(summaryKey, launch.skipOpenHeroAnimation, powerSave) {
        mutableStateOf(launch.skipOpenHeroAnimation || powerSave)
    }
    LaunchedEffect(summaryKey, launch.skipOpenHeroAnimation, powerSave) {
        if (!heroOpenSettled) {
            snapshotFlow { heroProgress.value >= 0.985f }.first { it }
            heroOpenSettled = true
        }
    }
    // Keep Vitro detailBackdrop attached and live from Frame 0 (1:1 with SettingsAboutSubPage)
    // so the Top-Left Back Orb NEVER swaps between a flat fallback circle and live AGSL Vitro
    // glass at t=280ms (eliminating the visible brightness/rim pop on Detail entry forever!).
    val attachDetailBackdropNow = useRealtimeBackdrop
    val effectiveDetailBackdrop = if (useRealtimeBackdrop) detailBackdrop else null
    val suspendDetailGlass = false
    val shelfSeedCoverColor = remember(existingInShelf?.id, existingInShelf?.coverPath) {
        CoverAssetCache.getExtractedCoverColor(existingInShelf)
    }

    val canvasBg = palette.unifiedCanvasBackground
    // Exact 1:1 mirror of ReadingNowOnlineComicSearchFace's top ambient skylight (with explicit
    // endY = skylightHPx so Compose never stretches the gradient across the full 2400px DrawScope!).
    val coverlessLandingSkylightHeightDp = topInset + 166.dp
    val coverlessLandingSkylightHeightPx = with(density) { coverlessLandingSkylightHeightDp.toPx() }
    val coverlessLandingSkylightBrush = remember(palette.primary, palette.isLight, coverlessLandingSkylightHeightPx) {
        val peakAlpha = if (palette.isLight) 0.085f else 0.095f
        Brush.verticalGradient(
            0.00f to palette.primary.copy(alpha = peakAlpha),
            0.52f to palette.primary.copy(alpha = peakAlpha * 0.36f),
            1.00f to Color.Transparent,
            startY = 0f,
            endY = coverlessLandingSkylightHeightPx.coerceAtLeast(1f),
        )
    }
    // Use the same vibrant-cover extraction as the app-wide book-cover theme pipeline, seeded
    // synchronously from CoverAssetCache when already in shelf so Frame 0 needs ZERO mid-flight
    // 4x animateColorAsState recomposition storms. Cache-miss extraction defers until spring settle.
    val coverAccentTokens = rememberOnlineComicAccentTokens(
        bitmap = coverBmp,
        cacheKey = summaryKey,
        palette = palette,
        seedColor = shelfSeedCoverColor,
        deferExtraction = !heroOpenSettled,
    )
    val auraPrimary = coverAccentTokens.primarySolidBg
    val auraSecondary = coverAccentTokens.accentOnGlass
    LaunchedEffect(auraPrimary, flipHost) {
        flipHost?.activeDetailAuraPrimaryState?.value = auraPrimary
    }
    val accent by animateColorAsState(
        targetValue = coverAccentTokens.accent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverAccent",
    )
    val accentOnGlass by animateColorAsState(
        targetValue = coverAccentTokens.accentOnGlass,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverAccentOnGlass",
    )
    val ctaInk by animateColorAsState(
        targetValue = coverAccentTokens.ctaInk,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverCtaInk",
    )
    val primarySolidBg by animateColorAsState(
        targetValue = coverAccentTokens.primarySolidBg,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "comicCoverPrimarySolidBg",
    )
    // Preserve the global theme hue while applying the contrast-safe solid/glass token pair used
    // by active chapter pills and sheets.
    val comicPalette = remember(palette, accent, accentOnGlass, primarySolidBg) {
        palette.copy(
            primary = primarySolidBg,
            primarySoft = accentOnGlass,
        )
    }
    val chipGlassBg = if (isDark) Color.White.copy(alpha = 0.085f) else Color.White.copy(alpha = 0.72f)
    val rimCol = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.085f)

    val loadedDetails = details
    val inShelf = existingInShelf != null
    val displayTitle = loadedDetails?.title?.ifBlank { summary.title } ?: summary.title
    val displayAuthor = loadedDetails?.subtitle?.ifBlank { loadedDetails.uploader ?: summary.subtitle } ?: summary.subtitle
    val displayUpdateTime = loadedDetails?.updateTime.orEmpty()
    val taggedItems = remember(loadedDetails, summary, displayAuthor) {
        val pairs = buildList {
            val map = loadedDetails?.tags
            if (!map.isNullOrEmpty()) {
                for ((ns, list) in map) {
                    for (t in list) {
                        val clean = t.trim()
                        if (clean.isNotEmpty() && !clean.equals(displayAuthor, ignoreCase = true)) {
                            add(ns to clean)
                        }
                    }
                }
            } else {
                for (t in summary.tags) {
                    val clean = t.trim()
                    if (clean.isNotEmpty() && !clean.equals(displayAuthor, ignoreCase = true)) {
                        add("" to clean)
                    }
                }
            }
        }
        pairs.distinctBy { it.second.lowercase() }
    }
    val resumeChapterTitle = remember(loadedDetails, effectiveCurrentChapterIndex) {
        val curIdx = effectiveCurrentChapterIndex ?: return@remember null
        loadedDetails?.chapters?.firstOrNull { it.index == curIdx }?.title
    }

    fun buildFallbackDetails(): VeneraComicDetails = loadedDetails ?: VeneraComicDetails(
        sourceKey = summary.sourceKey,
        sourceName = summary.sourceName,
        id = summary.id,
        title = summary.title,
        subtitle = summary.subtitle,
        cover = summary.cover,
        description = summary.description,
        tags = if (summary.tags.isNotEmpty()) mapOf("标签" to summary.tags) else emptyMap(),
    )

    val annotationSpecRegistrar = com.squartor.reader.ui.glass.LocalAnnotationHeroSpecRegistrar.current
    val heroAnnotationSlotAlpha = com.squartor.reader.ui.glass.LocalHeroAnnotationSlotAlpha.current

    fun startReading(
        chapterIndex: Int,
        chapterTileRect: Rect? = null,
        chapterTileSpec: com.squartor.reader.ui.glass.AnnotationHeroCardSpec? = null,
    ) {
        // A retiring Detail page must never launch Reader from its still-visible chapter wall.
        if (isClosing) return
        val d = loadedDetails ?: run {
            if (!actionBusy) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pendingAutoStartReading = true
            }
            return
        }
        if (actionBusy) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        actionBusy = true
        pendingAutoStartReading = false
        val topVisibleThreshold = with(density) { (topInset + 54.dp).toPx() }
        val fullCoverH = with(density) { heroCoverHeightDp.toPx() }
        val visibleCoverRect = measuredTargetRectRef[0]?.takeIf { r ->
            if (r.width < 8f || r.height < 8f) return@takeIf false
            val visibleTop = maxOf(r.top, topVisibleThreshold)
            val visibleBottom = minOf(r.bottom, windowHeightPx)
            val visibleH = (visibleBottom - visibleTop).coerceAtLeast(0f)
            visibleH >= fullCoverH * 0.45f
        } ?: if (!showCollapsedBarTitle && lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset <= 24) predictedTargetRect else null

        val validChapterTileRect = chapterTileRect?.takeIf { r ->
            r.width >= 16f && r.height >= 16f &&
                r.bottom > topVisibleThreshold && r.top < windowHeightPx - 8f
        }
        val originRect = if (validChapterTileRect != null && chapterTileSpec != null) {
            // Always morph directly from & back to the tapped chapter tile (even when the cover is visible on screen)
            lastLaunchedFromChapterTile = true
            annotationSpecRegistrar?.invoke(chapterTileSpec)
            validChapterTileRect
        } else if (visibleCoverRect != null) {
            // CTA button launch without a specific chapter tile -> fall back to cover Hero flight
            lastLaunchedFromChapterTile = false
            annotationSpecRegistrar?.invoke(null)
            visibleCoverRect
        } else {
            lastLaunchedFromChapterTile = false
            annotationSpecRegistrar?.invoke(null)
            null
        }
        scope.launch {
            if (isLightNovel) {
                val nd = novelDetails
                if (nd != null && nd.chapters.any { !it.isVolume && it.url.isNotBlank() }) {
                    runCatching { onOpenNovelChapterInReader(nd, chapterIndex, originRect) }
                }
            } else {
                runCatching { onOpenChapterInReader(d, chapterIndex, originRect) }
            }
            actionBusy = false
            if (launch.launchedOverReader) {
                triggerClose(skipHeroFlight = true)
            }
        }
    }

    LaunchedEffect(loadedDetails, pendingAutoStartReading) {
        val d = loadedDetails
        if (pendingAutoStartReading && d != null && !actionBusy) {
            pendingAutoStartReading = false
            startReading(effectiveCurrentChapterIndex ?: 0)
        }
    }

    // Background-prefetch target chapter's episode list + Page 1 full-res bitmap AFTER the open
    // Hero spring & idle warm-bake settle, and CANCEL IMMEDIATELY on `isClosing` so QuickJS/HTTP/
    // 1600px BitmapFactory decode NEVER contends with the 144Hz close animation!
    LaunchedEffect(isLightNovel, loadedDetails?.id, loadedDetails?.chapters?.size, effectiveCurrentChapterIndex, heroOpenSettled) {
        val d = loadedDetails ?: return@LaunchedEffect
        if (isLightNovel || !heroOpenSettled || isClosing) return@LaunchedEffect
        coroutineScope {
            val prefetchJob = launch {
                delay(500L)
                if (isClosing) return@launch
                val targetIdx = (effectiveCurrentChapterIndex ?: 0).coerceIn(0, (d.chapters.size - 1).coerceAtLeast(0))
                val targetEpId = d.chapters.getOrNull(targetIdx)?.id.orEmpty()
                withContext(Dispatchers.IO) {
                    runCatching {
                        com.squartor.reader.comic.WebComicStreamEngine.prefetchChapterFirstPage(
                            sourceKey = d.sourceKey,
                            comicId = d.id,
                            epId = targetEpId,
                            context = context,
                        )
                    }
                }
            }
            val cancelWatcher = launch {
                snapshotFlow { isClosing }.first { it }
                prefetchJob.cancel()
            }
            prefetchJob.join()
            cancelWatcher.cancel()
        }
    }

    // Every Hero launch has a deterministic cover or row container rect. Use Apple iOS Container Morph
    // (1:1 SettingsFastPropertyMorphOverlay): hardware rounded-rect clip from originContainer ->
    // full screen with physical R-corner, while the Detail page & top bar scale and translate
    // proportionally inside the morphing card and cross-fade cleanly on open & close.
    val originContainer = explicitOriginContainer
        ?: launch.originRect.takeIf { it.width >= 16f && it.height >= 16f }
    val cardMorphCornerPx = with(density) {
        when {
            isCoverlessRowContainerMorph -> 0f
            isOrbContainerMorph ->
                minOf(explicitOriginContainer.width, explicitOriginContainer.height) * 0.5f
            explicitOriginContainer != null -> 28.dp.toPx()
            launch.launchedOverReader -> 16.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowHero -> 13.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                launch.sourceSlotKind == HeroLandingSlotKind.SeriesGrid -> 12.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.SeriesList -> 7.dp.toPx()
            else -> 10.dp.toPx()
        }
    }
    val detailView = androidx.compose.ui.platform.LocalView.current
    val fallbackDeviceCornerPx = with(density) { 34.dp.toPx() }
    val minDeviceCornerPx = with(density) { 16.dp.toPx() }
    val maxDeviceCornerPx = with(density) { 54.dp.toPx() }
    val deviceCornerPx = remember(detailView, windowWidthPx, windowHeightPx) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val insets = detailView.rootWindowInsets
            val tl = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f
            val tr = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat() ?: 0f
            val br = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat() ?: 0f
            val measured = maxOf(tl, tr, br)
            if (measured >= 8f) measured.coerceIn(minDeviceCornerPx, maxDeviceCornerPx) else fallbackDeviceCornerPx
        } else {
            fallbackDeviceCornerPx
        }
    }

    // Exact 1:1 local-book MainHeroTransitions geometry, prebaked 9-patch outer shadow,
    // zero-allocation HeroDynamicCoverRectShape, and uniform-aspect cover cross-fade!
    val startRect = originContainer ?: Rect(
        left = windowWidthPx * 0.18f,
        top = windowHeightPx * 0.18f,
        right = windowWidthPx * 0.82f,
        bottom = windowHeightPx * 0.82f,
    )
    val coverAspect = remember(coverBmp, startRect) {
        val bmp = coverBmp?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (bmp != null) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 0.85f)
        } else {
            (startRect.width / startRect.height.coerceAtLeast(1f)).coerceIn(0.55f, 0.85f)
        }
    }
    val fitW = windowWidthPx.coerceAtLeast(1f)
    val fitH = (fitW / coverAspect).coerceAtLeast(1f)
    val fitWidthDp = with(density) { fitW.roundToInt().coerceAtLeast(1).toDp() }
    val fitHeightDp = with(density) { fitH.roundToInt().coerceAtLeast(1).toDp() }
    val showcaseCornerPx = with(density) { 12.dp.toPx() }
    val frameGeometry = remember(summaryKey, fitW, fitH, startRect, cardMorphCornerPx, deviceCornerPx) {
        HeroFrameGeometry()
    }
    val liveStartRectRef = remember(summaryKey, startRect) { arrayOf(startRect) }
    val resolveLiveStartRect: () -> Rect = {
        val live = flipHost?.liveComicCoverRectResolver?.invoke(summaryKey)
        if (live != null && live.width >= 8f && live.height >= 8f) {
            detailTransitionFreezeState.liveFeedRectSeen = true
            liveStartRectRef[0] = live
            live
        } else {
            liveStartRectRef[0]
        }
    }
    val resolveCoverBoxState: (FloatArray) -> Boolean = { out ->
        val pNow = heroProgress.value.coerceIn(0f, 1f)
        if (isCoverlessRowContainerMorph) {
            val sr = resolveLiveStartRect()
            val curTop = computeCoverlessCurtainTopPx(
                startTop = sr.top,
                startBottom = sr.bottom,
                progress = pNow,
                topChromeClearancePx = launch.topChromeClearancePx,
            )
            val curBottom = lerp(sr.bottom, windowHeightPx, pNow)
            val curH = (curBottom - curTop).coerceAtLeast(1f)
            out[HeroGeo.CARD_LEFT] = 0f
            out[HeroGeo.CARD_TOP] = curTop
            out[HeroGeo.CARD_W] = windowWidthPx
            out[HeroGeo.CARD_H] = curH
            out[HeroGeo.CARD_CORNER] = 0f
            out[HeroGeo.COVER_LEFT] = 0f
            out[HeroGeo.COVER_TOP] = curTop
            out[HeroGeo.COVER_W] = windowWidthPx
            out[HeroGeo.COVER_H] = curH
            out[HeroGeo.COVER_CORNER] = 0f
            out[HeroGeo.COVER_SCALE] = 1f
            out[HeroGeo.PAPER] = 1f
            out[HeroGeo.BLEND] = 0f
            out[HeroGeo.HOST_LEFT] = 0f
            out[HeroGeo.HOST_TOP] = curTop
            out[HeroGeo.HOST_W] = windowWidthPx
            out[HeroGeo.HOST_H] = curH
            out[HeroGeo.HOST_CORNER] = 0f
            out[HeroGeo.START_W] = windowWidthPx
            true
        } else if (isOrbContainerMorph) {
            val sr = resolveLiveStartRect()
            // Gently ease vertical span (`pH = p * (0.68 + 0.32 * p)`) so the 2.35x taller vertical
            // travel naturally converges into a plump 1:1 circle as it docks into the 38dp orb!
            val pH = (pNow * (0.68f + 0.32f * pNow)).coerceIn(0f, 1f)
            val curLeft = lerp(sr.left, 0f, pNow)
            val curTop = lerp(sr.top, 0f, pH)
            val curRight = lerp(sr.right, windowWidthPx, pNow)
            val curBottom = lerp(sr.bottom, windowHeightPx, pH)
            val curW = (curRight - curLeft).coerceAtLeast(1f)
            val curH = (curBottom - curTop).coerceAtLeast(1f)
            val curCorner = lerp(cardMorphCornerPx, deviceCornerPx, pNow)
                .coerceIn(0f, minOf(curW, curH) * 0.5f)
            out[HeroGeo.CARD_LEFT] = curLeft
            out[HeroGeo.CARD_TOP] = curTop
            out[HeroGeo.CARD_W] = curW
            out[HeroGeo.CARD_H] = curH
            out[HeroGeo.CARD_CORNER] = curCorner
            out[HeroGeo.COVER_LEFT] = curLeft
            out[HeroGeo.COVER_TOP] = curTop
            out[HeroGeo.COVER_W] = curW
            out[HeroGeo.COVER_H] = curH
            out[HeroGeo.COVER_CORNER] = curCorner
            out[HeroGeo.COVER_SCALE] = 1f
            out[HeroGeo.PAPER] = 1f
            out[HeroGeo.BLEND] = 0f
            out[HeroGeo.HOST_LEFT] = curLeft
            out[HeroGeo.HOST_TOP] = curTop
            out[HeroGeo.HOST_W] = curW
            out[HeroGeo.HOST_H] = curH
            out[HeroGeo.HOST_CORNER] = curCorner
            out[HeroGeo.START_W] = sr.width.coerceAtLeast(1f)
            true
        } else {
            computeHeroCoverBoxFrameState(
                out = out,
                frameGeometry = frameGeometry,
                tx = pNow,
                ty = pNow,
                closing = isClosing,
                isSeamlessActive = false,
                targetRect = null,
                seamlessBlendRaw = 0f,
                retarget = 0f,
                revealT = detailRevealAnim.value.coerceIn(0f, 1f),
                screenW = windowWidthPx,
                screenH = windowHeightPx,
                fitW = fitW,
                fitH = fitH,
                coverAspect = coverAspect,
                deviceCornerPx = deviceCornerPx,
                targetCoverCornerPx = 0f,
                showcaseCornerPx = showcaseCornerPx,
                resolveLiveStartRect = resolveLiveStartRect,
                resolveEffectiveStartCornerPx = { cardMorphCornerPx },
            )
        }
    }
    val latestResolveCoverBoxState = rememberUpdatedState(resolveCoverBoxState)
    val cardShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val heroCardBoundsShape = remember {
        HeroDynamicCoverRectShape { outRect ->
            latestResolveCoverBoxState.value(cardShapeScratch)
            outRect[0] = cardShapeScratch[HeroGeo.CARD_LEFT]
            outRect[1] = cardShapeScratch[HeroGeo.CARD_TOP]
            outRect[2] = cardShapeScratch[HeroGeo.CARD_LEFT] + cardShapeScratch[HeroGeo.CARD_W]
            outRect[3] = cardShapeScratch[HeroGeo.CARD_TOP] + cardShapeScratch[HeroGeo.CARD_H]
            outRect[4] = cardShapeScratch[HeroGeo.CARD_CORNER]
            true
        }
    }
    val coverShapeScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val heroCoverBoundsShape = remember {
        HeroDynamicCoverRectShape { outRect ->
            latestResolveCoverBoxState.value(coverShapeScratch)
            outRect[0] = coverShapeScratch[HeroGeo.COVER_LEFT]
            outRect[1] = coverShapeScratch[HeroGeo.COVER_TOP]
            outRect[2] = coverShapeScratch[HeroGeo.COVER_LEFT] + coverShapeScratch[HeroGeo.COVER_W]
            outRect[3] = coverShapeScratch[HeroGeo.COVER_TOP] + coverShapeScratch[HeroGeo.COVER_H]
            outRect[4] = coverShapeScratch[HeroGeo.COVER_CORNER]
            true
        }
    }
    val sourceBookForAmbient = existingInShelf
        ?: launch.sourceBookId?.let { id ->
            flipHost?.activeTransientOnlineBookState?.value?.takeIf { it.id == id }
                ?: flipHost?.recentTransientBooksState?.value?.firstOrNull { it.id == id }
        }
    val slotAmbientColor = remember(
        sourceBookForAmbient?.id,
        sourceBookForAmbient?.coverPath,
        CoverAssetCache.versionTick,
        palette,
        auraPrimary,
    ) {
        if (sourceBookForAmbient != null) {
            CoverAssetCache.getAmbientColor(sourceBookForAmbient, 0, palette)
        } else {
            auraPrimary
        }
    }
    val slotShadowConfig = remember(launch.sourceSlotKind, isDark, slotAmbientColor) {
        resolveHeroSlotShadowConfig(
            slotKind = launch.sourceSlotKind,
            isLight = !isDark,
            readingNowAmbientColor = slotAmbientColor,
        )
    }
    val layer1Scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val layer2Scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val coverDrawScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }

    // Publish live flight state to flipHost so tapping another comic mid-close hands this card
    // off to the parallel retiring flight pool seamlessly (1:1 MainReaderHeroCoordinator).
    val latestCoverBmp = rememberUpdatedState(coverBmp)
    val latestOriginRect = rememberUpdatedState(originContainer)
    val latestCanvasBg = rememberUpdatedState(canvasBg)
    val latestAuraPrimary = rememberUpdatedState(auraPrimary)
    val latestSlotAmbientColor = rememberUpdatedState(slotAmbientColor)
    val latestIsDark = rememberUpdatedState(isDark)
    DisposableEffect(summaryKey, flipHost, launch.sourceBookId, launch.sourceSlotKind) {
        val provider: () -> LiveOnlineComicDetailFlightSnapshot? = {
            val rect = flipHost?.liveComicCoverRectResolver?.invoke(summaryKey)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
                ?: latestOriginRect.value
            if (rect != null && rect.width >= 8f && rect.height >= 8f && !suppressCloseHeroFlight && !isCoverlessRowContainerMorph) {
                val pNow = heroProgress.value.coerceIn(0f, 1f)
                LiveOnlineComicDetailFlightSnapshot(
                    summaryKey = summaryKey,
                    sourceBookId = launch.sourceBookId,
                    sourceSlotKind = launch.sourceSlotKind,
                    originRect = rect,
                    startCornerPx = cardMorphCornerPx,
                    coverBitmap = latestCoverBmp.value?.takeIf { !it.isRecycled },
                    canvasBgColor = latestCanvasBg.value,
                    auraPrimary = latestAuraPrimary.value,
                    slotAmbientColor = latestSlotAmbientColor.value,
                    isDark = latestIsDark.value,
                    progress = pNow,
                    velocity = heroProgress.velocity,
                    coverAlpha = computeOnlineComicCoverOverlayAlpha(p = pNow, closing = true),
                )
            } else {
                null
            }
        }
        flipHost?.activeDetailFlightSnapshotProvider = provider
        onDispose {
            if (flipHost?.activeDetailFlightSnapshotProvider === provider) {
                flipHost.activeDetailFlightSnapshotProvider = null
            }
        }
    }

    // Idle full-size GPU pre-rasterization: 180ms after chapters/scroll settle, record the 1/2-res
    // Offscreen freeze layer and draw it FULL-SIZE at alpha=1f underneath drawContent() (which
    // covers it completely with opaque canvasBg). Unlike 1x1/low-alpha draws, HWUI cannot cull
    // this, so the GPU texture is 100% rasterized while idle -> 0ms record & 0ms flush layers on
    // Close Frame 0, and 0 black-card risk because the subtree stays placed until Frame 1!
    // Do NOT read scrollState.value in composition (prevents 144Hz full-Detail recomposition on
    // every scroll pixel); combine scrollState.value inside drawWithContent & snapshotFlow instead.
    val freezeContentSignature = remember(
        loadedDetails,
        coverBmp,
        inShelf,
        effectiveCurrentChapterIndex,
        reverseChapters,
        selectedGroupIndex,
        selectedRangeIndex,
        synopsisExpanded,
        activeLowerTab,
        commentsList.size,
        novelDetails?.comments?.size ?: 0,
        expandedNovelSectionIds,
        isDark,
        copiedTagToast,
    ) {
        var h = System.identityHashCode(loadedDetails)
        h = 31 * h + System.identityHashCode(coverBmp)
        h = 31 * h + (if (inShelf) 1 else 0)
        h = 31 * h + (effectiveCurrentChapterIndex ?: -1)
        h = 31 * h + (if (reverseChapters) 1 else 0)
        h = 31 * h + selectedGroupIndex
        h = 31 * h + selectedRangeIndex
        h = 31 * h + (if (synopsisExpanded) 1 else 0)
        h = 31 * h + activeLowerTab
        h = 31 * h + commentsList.size
        h = 31 * h + (novelDetails?.comments?.size ?: 0)
        h = 31 * h + expandedNovelSectionIds.hashCode()
        h = 31 * h + (if (isDark) 1 else 0)
        h = 31 * h + (copiedTagToast?.hashCode() ?: 0)
        h
    }
    val latestFreezeSignature = rememberUpdatedState(freezeContentSignature)
    detailTransitionFreezeState.hasOriginContainer = originContainer != null
    detailTransitionFreezeState.currentSignatureProvider = {
        latestFreezeSignature.value * 31 +
            (lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset)
    }
    LaunchedEffect(summaryKey, freezeContentSignature, showShelfSheet, powerSave, originContainer) {
        if (showShelfSheet || powerSave || originContainer == null) {
            return@LaunchedEffect
        }
        snapshotFlow {
            Triple(
                heroProgress.value >= 0.995f && !lazyListState.isScrollInProgress && !isClosing && !suppressCloseHeroFlight,
                lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset,
                freezeContentSignature,
            )
        }.collectLatest { (ready, _, _) ->
            if (!ready) return@collectLatest
            delay(220L)
            if (!isClosing && !suppressCloseHeroFlight && !showShelfSheet && heroProgress.value >= 0.995f && !lazyListState.isScrollInProgress) {
                warmFreezeRequestTick.intValue += 1
            }
        }
    }
    // Keep `detailTransitionFreezeLayer` purely GPU-resident (`Offscreen` 1/3-res `GraphicsLayer`)
    // without calling `toImageBitmap()`, avoiding synchronous GPU->CPU readback stalls while resting.

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val oa = offscreenCloseAlpha.value
                if (oa < 0.999f) {
                    alpha = oa.coerceIn(0f, 1f)
                }
            },
    ) {
        // [0.7] Subtle backdrop depth scrim behind the blooming orb-to-page card
        // Finishes fading to 0f by p = 0.14f (well before p = 0.045f orb docking) so the sheet
        // brightness around the button never snaps at landing!
        if (isOrbContainerMorph && !suppressCloseHeroFlight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.7f)
                    .drawBehind {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val peak = if (isDark) 0.40f else 0.22f
                        val scrimT = heroFlightSmoothstep01(((pNow - 0.14f) / 0.86f).coerceIn(0f, 1f))
                        val scrimA = (peak * scrimT).coerceIn(0f, peak)
                        if (scrimA > 0.002f) {
                            drawRect(color = Color.Black.copy(alpha = scrimA))
                        }
                    },
            )
        }
        // [0.8] Exact local-book pre-baked 9-patch GPU outer drop shadow beneath the expanding card
        if (!powerSave && originContainer != null && !suppressCloseHeroFlight && !isCoverlessRowContainerMorph) {
            val readingNowHeroPadPx = with(density) { 13.dp.toPx() }
            val readingNowHeroCardCornerPx = with(density) { 22.dp.toPx() }
            val readingNowCardMarginPx = with(density) { 20.dp.toPx() }
            HeroBackdropPrebakedShadowLayer(
                rootDensity = density,
                isLight = !isDark,
                slotShadowConfig = slotShadowConfig,
                heroExpandX = heroProgress,
                heroExpandY = heroProgress,
                resolveCloseSeriesStackFade = {
                    if (isOrbContainerMorph) {
                        // Dissolve outer drop shadow cleanly before p = 0.045f orb handoff (0 shadow pop).
                        heroFlightSmoothstep01(((heroProgress.value - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else if (isClosing && launch.sourceBookId != null && flipHost?.detailHeroBookIdState?.value != launch.sourceBookId) {
                        0f
                    } else {
                        1f
                    }
                },
                resolveCoverBoxState = resolveCoverBoxState,
                resolveLandingClipRect = if (launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowHero) {
                    {
                        val sr = resolveLiveStartRect()
                        Rect(
                            left = (sr.left - readingNowHeroPadPx).coerceAtLeast(0f),
                            top = (sr.top - readingNowHeroPadPx).coerceAtLeast(0f),
                            right = (windowWidthPx - readingNowCardMarginPx).coerceAtLeast(sr.right + readingNowHeroPadPx),
                            bottom = (sr.bottom + readingNowHeroPadPx).coerceAtMost(windowHeightPx),
                        )
                    }
                } else {
                    null
                },
                landingClipCornerPx = readingNowHeroCardCornerPx,
            )
        }
        // [0.9] Exact OnlineBrowseCards resting slot ambient glow handoff for ShelfList / ShelfGrid3 launches
        if (!powerSave &&
            originContainer != null &&
            !suppressCloseHeroFlight &&
            !isCoverlessRowContainerMorph &&
            (launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3)
        ) {
            OnlineComicDetailSlotAmbientGlowLayer(
                isGrid3Slot = launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3,
                sourceBookForAmbient = sourceBookForAmbient,
                isDark = isDark,
                heroProgress = heroProgress,
                resolveCoverBoxState = resolveCoverBoxState,
            )
        }

        // [1 + 2] Unified zero-allocation physical-R-corner hardware clipped card container
        val matchedOrbStartBg = remember(localFlipHostForOrb, isDark, isOrbContainerMorph) {
            val published = localFlipHostForOrb?.standaloneDetailOrbFillColor ?: Color.Unspecified
            if (isOrbContainerMorph && published != Color.Unspecified && published.alpha >= 0.99f) {
                published
            } else if (isDark) {
                Color(0xFF2D2E33)
            } else {
                Color(0xFFDCDEE4)
            }
        }
        val matchedOrbIconInk = remember(localFlipHostForOrb, isDark, isOrbContainerMorph) {
            val published = localFlipHostForOrb?.standaloneDetailOrbInkColor ?: Color.Unspecified
            if (isOrbContainerMorph && published != Color.Unspecified) {
                published
            } else if (isDark) {
                Color(0xFFF5F5F7)
            } else {
                Color(0xFF1D1D1F)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded) {
                        shape = heroCardBoundsShape
                        clip = true
                    } else {
                        shape = androidx.compose.ui.graphics.RectangleShape
                        clip = false
                    }
                }
                .drawBehind {
                    // Only paint solid canvasBg when neither the frozen detail layer nor the
                    // cover overlay is already 100% opaque — saves a full 1080x2400 overdraw
                    // pass across the heaviest first 60ms of close!
                    // For coverless full-width vertical-stretch morphs, keep the curtain backing
                    // 100% opaque throughout flight while ONLY the inner content crossfades.
                    if (originContainer != null && !suppressCloseHeroFlight) {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        if (isOrbContainerMorph) {
                            if (pNow < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) {
                                val blendT = if (!isClosing) {
                                    heroFlightSmoothstep01(((pNow - 0.04f) / 0.40f).coerceIn(0f, 1f))
                                } else {
                                    heroFlightSmoothstep01(((pNow - 0.14f) / 0.74f).coerceIn(0f, 1f))
                                }
                                drawRect(color = lerpColor(matchedOrbStartBg, canvasBg, blendT))
                            }
                        } else if (isCoverlessRowContainerMorph) {
                            if (pNow < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) {
                                // Keep the coverless curtain backing 100% opaque throughout flight
                                // so underlying static list dividers never bleed through to create
                                // double lines beside the moving top/bottom curtain hairlines;
                                // `coverlessLandingSkylightBrush` (with exact endY = skylightHPx)
                                // matches Browse Face RGB pixel-for-pixel at pNow = 0!
                                drawRect(color = canvasBg)
                                val skylightBlend = heroFlightSmoothstep01(((1f - pNow) / 0.72f).coerceIn(0f, 1f))
                                if (skylightBlend > 0.004f && coverlessLandingSkylightHeightPx > 1f) {
                                    drawRect(
                                        brush = coverlessLandingSkylightBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, coverlessLandingSkylightHeightPx),
                                        alpha = skylightBlend,
                                    )
                                }
                            }
                        } else {
                            val detailA = computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = isClosing,
                                closeEntryReveal = closeEntryReveal,
                            )
                            val hasLiveCoverOverlay = coverBmp != null && !coverBmp!!.isRecycled
                            val coverA = if (hasLiveCoverOverlay) {
                                computeOnlineComicCoverOverlayAlpha(
                                    p = pNow,
                                    closing = isClosing,
                                )
                            } else {
                                0f
                            }
                            if (detailA < 0.995f && coverA < 0.995f) {
                                drawRect(color = canvasBg)
                            }
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    // Crisp 100% solid top & bottom horizontal boundary hairlines for coverless
                    // vertical-stretch morphs: NEVER fade the outer edges; at p=0 they align
                    // pixel-exact with the list row's 20.dp-inset dividers and glide cleanly off
                    // the top/bottom screen edges at p=1.
                    if (isCoverlessRowContainerMorph && originContainer != null && !suppressCloseHeroFlight) {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        if (pNow < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) {
                            val sr = resolveLiveStartRect()
                            val naturalTop = lerp(sr.top, 0f, pNow)
                            val clipTop = computeCoverlessCurtainTopPx(
                                startTop = sr.top,
                                startBottom = sr.bottom,
                                progress = pNow,
                                topChromeClearancePx = launch.topChromeClearancePx,
                            )
                            val curBottom = lerp(sr.bottom, windowHeightPx, pNow)
                            val strokePx = 0.65.dp.toPx().coerceAtLeast(1f)
                            val insetT = heroFlightSmoothstep01((pNow / 0.35f).coerceIn(0f, 1f))
                            val hInsetPx = lerp(20.dp.toPx(), 0f, insetT)
                            val lineWidth = (size.width - hInsetPx * 2f).coerceAtLeast(0f)
                            if (lineWidth > 1f) {
                                val midBoost = kotlin.math.sin(pNow * Math.PI).toFloat().coerceIn(0f, 1f)
                                val boundaryColor = if (isDark) {
                                    Color.White.copy(alpha = 0.11f + 0.07f * midBoost)
                                } else {
                                    Color(0xFF3C3C43).copy(alpha = 0.12f + 0.06f * midBoost)
                                }
                                if (launch.hasCoverlessTopDivider &&
                                    naturalTop >= clipTop - 0.5f &&
                                    naturalTop >= -strokePx &&
                                    naturalTop <= size.height
                                ) {
                                    drawRect(
                                        color = boundaryColor,
                                        topLeft = Offset(hInsetPx, naturalTop),
                                        size = Size(lineWidth, strokePx),
                                    )
                                }
                                val botY = curBottom - strokePx
                                if (launch.hasCoverlessBottomDivider && botY >= -strokePx && botY <= size.height) {
                                    drawRect(
                                        color = boundaryColor,
                                        topLeft = Offset(hInsetPx, botY),
                                        size = Size(lineWidth, strokePx),
                                    )
                                }
                            }
                        }
                    } else if (
                        !isOrbContainerMorph &&
                        originContainer != null &&
                        !suppressCloseHeroFlight &&
                        (launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList)
                    ) {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val chromeReveal = if (isClosing) {
                            heroFlightSmoothstep01(((0.24f - pNow) / 0.24f).coerceIn(0f, 1f))
                        } else {
                            1f - heroFlightSmoothstep01((pNow / 0.20f).coerceIn(0f, 1f))
                        }
                        if (chromeReveal > 0.005f) {
                            resolveCoverBoxState(coverDrawScratch)
                            val cLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                            val cTop = coverDrawScratch[HeroGeo.CARD_TOP]
                            val cW = coverDrawScratch[HeroGeo.CARD_W]
                            val cH = coverDrawScratch[HeroGeo.CARD_H]
                            val cRad = coverDrawScratch[HeroGeo.CARD_CORNER]
                            if (cW > 2f && cH > 2f) {
                                val creaseW = 6.dp.toPx().coerceAtMost(cW)
                                if (creaseW > 0.5f) {
                                    drawImage(
                                        image = SpineCreaseBitmapCache.get(!isDark),
                                        dstOffset = IntOffset(cLeft.roundToInt(), cTop.roundToInt()),
                                        dstSize = IntSize(
                                            width = creaseW.roundToInt().coerceAtLeast(1),
                                            height = cH.roundToInt().coerceAtLeast(1),
                                        ),
                                        alpha = chromeReveal,
                                    )
                                }
                                val strokePx = 0.7.dp.toPx().coerceAtLeast(1f)
                                val half = strokePx * 0.5f
                                val rimColor = if (!isDark) {
                                    Color.Black.copy(alpha = 0.09f * chromeReveal)
                                } else {
                                    Color.White.copy(alpha = 0.17f * chromeReveal)
                                }
                                drawRoundRect(
                                    color = rimColor,
                                    topLeft = Offset(cLeft + half, cTop + half),
                                    size = Size((cW - strokePx).coerceAtLeast(1f), (cH - strokePx).coerceAtLeast(1f)),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                        (cRad - half).coerceAtLeast(0f),
                                        (cRad - half).coerceAtLeast(0f),
                                    ),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx),
                                )
                            }
                        }
                    }
                },
        ) {
        // ── Sibling A: Touch-Transparent Frozen Close Display Layer (ZERO interactive children!) ──
        // Draws the pre-baked `detailTransitionFreezeLayer` during close while Sibling B (the live
        // interactive subtree) is parked offscreen via outer matrix translation — because the
        // translation lives OUTSIDE the freeze recording source, `detailTransitionFreezeLayer`'s
        // local coordinates always stay at (0, 0) and can NEVER turn black!
        if (originContainer != null && !suppressCloseHeroFlight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val active = isClosing && closeFreezeReadyState.value
                        if (!active) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                        alpha = 1f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                        if (!fullyExpanded && size.width > 1f && size.height > 1f) {
                            resolveCoverBoxState(layer2Scratch)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            if (isOrbContainerMorph) {
                                val cardLeft = layer2Scratch[HeroGeo.CARD_LEFT]
                                val cardTop = layer2Scratch[HeroGeo.CARD_TOP]
                                val cardW = layer2Scratch[HeroGeo.CARD_W]
                                val cardH = layer2Scratch[HeroGeo.CARD_H]
                                val subScale = maxOf(cardW / size.width, cardH / size.height).coerceAtLeast(0.05f)
                                translationX = cardLeft + (cardW - size.width * subScale) * 0.5f
                                translationY = cardTop
                                scaleX = subScale
                                scaleY = subScale
                            } else if (isCoverlessRowContainerMorph) {
                                translationX = 0f
                                translationY = layer2Scratch[HeroGeo.CARD_TOP]
                                scaleX = 1f
                                scaleY = 1f
                            } else {
                                val cardLeft = layer2Scratch[HeroGeo.CARD_LEFT]
                                val cardTop = layer2Scratch[HeroGeo.CARD_TOP]
                                val cardW = layer2Scratch[HeroGeo.CARD_W]
                                val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                                translationX = cardLeft
                                translationY = cardTop
                                scaleX = widthScale
                                scaleY = widthScale
                            }
                        } else {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                            translationX = 0f
                            translationY = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    }
                    .drawBehind {
                        if (!isClosing || !closeFreezeReadyState.value || !detailTransitionFreezeState.recorded) {
                            return@drawBehind
                        }
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val closeAlpha = if (isOrbContainerMorph) {
                            heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                        } else if (isCoverlessRowContainerMorph) {
                            computeCoverlessDetailContentAlpha(
                                p = pNow,
                                closing = true,
                                closeEntryReveal = closeEntryReveal,
                            )
                        } else {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = true,
                                closeEntryReveal = closeEntryReveal,
                            )
                        }
                        if (closeAlpha <= 0.005f) return@drawBehind
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        val frozenBmp = detailTransitionFreezeState.frozenBitmap
                        if (frozenBmp != null && wPx > 0 && hPx > 0) {
                            drawImage(
                                image = frozenBmp,
                                dstSize = IntSize(wPx, hPx),
                                alpha = closeAlpha,
                                filterQuality = FilterQuality.Low,
                            )
                        } else {
                            val rec = detailTransitionFreezeState.recSize
                            detailTransitionFreezeLayer.alpha = closeAlpha
                            if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                                scale(
                                    scaleX = wPx.toFloat() / rec.width.toFloat(),
                                    scaleY = hPx.toFloat() / rec.height.toFloat(),
                                    pivot = Offset.Zero,
                                ) {
                                    drawLayer(detailTransitionFreezeLayer)
                                }
                            } else {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        }
                    },
            )
        }

        // ── Sibling B: Outer O(1) Touch Pass-Through Parking Wrapper around Live Detail Subtree ──
        // Because `translationX = -100_000f` lives OUTSIDE the inner recording Box, parking this
        // wrapper rejects all hitTests in O(1) (0 measure/layout/unplace) while leaving the inner
        // recording source's local RenderNode coordinates untouched at (0, 0)!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    if (isClosing && originContainer != null && !suppressCloseHeroFlight && closeFreezeReadyState.value) {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = -100_000f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 0f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
                        return@graphicsLayer
                    }
                    val fullyExpanded = pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded && size.width > 1f && size.height > 1f) {
                        resolveCoverBoxState(layer1Scratch)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        if (isOrbContainerMorph) {
                            val cardLeft = layer1Scratch[HeroGeo.CARD_LEFT]
                            val cardTop = layer1Scratch[HeroGeo.CARD_TOP]
                            val cardW = layer1Scratch[HeroGeo.CARD_W]
                            val cardH = layer1Scratch[HeroGeo.CARD_H]
                            val subScale = maxOf(cardW / size.width, cardH / size.height).coerceAtLeast(0.05f)
                            translationX = cardLeft + (cardW - size.width * subScale) * 0.5f
                            translationY = cardTop
                            scaleX = subScale
                            scaleY = subScale
                        } else if (isCoverlessRowContainerMorph) {
                            translationX = 0f
                            translationY = layer1Scratch[HeroGeo.CARD_TOP]
                            scaleX = 1f
                            scaleY = 1f
                        } else {
                            val cardLeft = layer1Scratch[HeroGeo.CARD_LEFT]
                            val cardTop = layer1Scratch[HeroGeo.CARD_TOP]
                            val cardW = layer1Scratch[HeroGeo.CARD_W]
                            val widthScale = (cardW / size.width).coerceAtLeast(0.05f)
                            translationX = cardLeft
                            translationY = cardTop
                            scaleX = widthScale
                            scaleY = widthScale
                        }
                        val resolvedAlpha = if (isOrbContainerMorph) {
                            if (!isClosing) {
                                heroFlightSmoothstep01(((pNow - 0.14f) / 0.34f).coerceIn(0f, 1f))
                            } else {
                                heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                            }
                        } else if (isCoverlessRowContainerMorph) {
                            computeCoverlessDetailContentAlpha(
                                p = pNow,
                                closing = isClosing,
                                closeEntryReveal = closeEntryReveal,
                            )
                        } else {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = isClosing,
                                closeEntryReveal = closeEntryReveal,
                            )
                        }
                        alpha = resolvedAlpha
                        compositingStrategy = if (resolvedAlpha in 0.004f..0.996f) {
                            androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    } else if (suppressCloseHeroFlight) {
                        val s = lerp(0.95f, 1f, pNow)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = s
                        scaleY = s
                        alpha = pNow
                    } else {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        translationX = 0f
                        translationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = if (originContainer != null) {
                            if (isCoverlessRowContainerMorph) {
                                computeCoverlessDetailContentAlpha(
                                    p = pNow,
                                    closing = isClosing,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            } else {
                                computeOnlineComicDetailAlpha(
                                    p = pNow,
                                    closing = isClosing,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            }
                        } else if (!isClosing) {
                            (pNow / 0.16f).coerceIn(0f, 1f)
                        } else {
                            computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = true,
                                closeEntryReveal = closeEntryReveal,
                            )
                        }
                    }
                },
        ) {
        // Inner recording source strictly at local (0, 0) — never translated or unplaced!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val warmReq = warmFreezeRequestTick.intValue
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    val freezeSize = IntSize(wPx, hPx)
                    val sigNow = latestFreezeSignature.value * 31 +
                        (lazyListState.firstVisibleItemIndex * 100_000 + lazyListState.firstVisibleItemScrollOffset)

                    fun recordHalfResFreeze() {
                        // 1/3-res offscreen texture (~360x800): cuts GPU texture fetch bandwidth by
                        // 55% vs 1/2-res during the first 100ms of close while staying crisp as the
                        // card rapidly shrinks and crossfades to cover.
                        val recW = (wPx / 3).coerceAtLeast(1)
                        val recH = (hPx / 3).coerceAtLeast(1)
                        val recSize = IntSize(recW, recH)
                        val sx = recW.toFloat() / wPx.toFloat()
                        val sy = recH.toFloat() / hPx.toFloat()
                        detailTransitionFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                        detailTransitionFreezeLayer.alpha = 1f
                        detailTransitionFreezeLayer.record(size = recSize) {
                            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        detailTransitionFreezeState.recorded = true
                        detailTransitionFreezeState.size = freezeSize
                        detailTransitionFreezeState.recSize = recSize
                        detailTransitionFreezeState.signature = sigNow
                        detailTransitionFreezeState.frozenBitmap = null
                    }

                    fun drawFrozenFullSize(alphaOverride: Float = 1f) {
                        val frozenBmp = detailTransitionFreezeState.frozenBitmap
                        if (frozenBmp != null && wPx > 0 && hPx > 0) {
                            drawImage(
                                image = frozenBmp,
                                dstSize = IntSize(wPx, hPx),
                                alpha = alphaOverride,
                                filterQuality = FilterQuality.Low,
                            )
                            return
                        }
                        val rec = detailTransitionFreezeState.recSize
                        detailTransitionFreezeLayer.alpha = alphaOverride
                        if (rec.width > 0 && rec.height > 0 && (rec.width != wPx || rec.height != hPx)) {
                            scale(
                                scaleX = wPx.toFloat() / rec.width.toFloat(),
                                scaleY = hPx.toFloat() / rec.height.toFloat(),
                                pivot = Offset.Zero,
                            ) {
                                drawLayer(detailTransitionFreezeLayer)
                            }
                        } else {
                            drawLayer(detailTransitionFreezeLayer)
                        }
                    }

                    if (isClosing && originContainer != null && !suppressCloseHeroFlight) {
                        if (closeFreezeReadyState.value) {
                            // Sibling A is already displaying the frozen layer; skip live draw completely.
                            return@drawWithContent
                        }
                        if (wPx > 1 && hPx > 1) {
                            val hasWarmBaked = detailTransitionFreezeState.recorded &&
                                detailTransitionFreezeState.warmBaked &&
                                detailTransitionFreezeState.size == freezeSize &&
                                detailTransitionFreezeState.signature == sigNow
                            if (!hasWarmBaked) {
                                recordHalfResFreeze()
                            }
                            val closeAlpha = if (isOrbContainerMorph) {
                                heroFlightSmoothstep01(((pNow - 0.48f) / 0.44f).coerceIn(0f, 1f)) * closeEntryReveal.coerceIn(0f, 1f)
                            } else if (isCoverlessRowContainerMorph) {
                                computeCoverlessDetailContentAlpha(
                                    p = pNow,
                                    closing = true,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            } else {
                                computeOnlineComicDetailAlpha(
                                    p = pNow,
                                    closing = true,
                                    closeEntryReveal = closeEntryReveal,
                                )
                            }
                            drawFrozenFullSize(alphaOverride = closeAlpha)
                            closeFreezeReadyState.value = true
                            return@drawWithContent
                        }
                    } else if (
                        !isClosing &&
                        originContainer != null &&
                        !suppressCloseHeroFlight &&
                        !powerSave &&
                        pNow >= 0.995f &&
                        wPx > 1 &&
                        hPx > 1 &&
                        warmReq != detailTransitionFreezeState.lastHandledWarmTick
                    ) {
                        detailTransitionFreezeState.lastHandledWarmTick = warmReq
                        val alreadyBaked = detailTransitionFreezeState.recorded &&
                            detailTransitionFreezeState.warmBaked &&
                            detailTransitionFreezeState.size == freezeSize &&
                            detailTransitionFreezeState.signature == sigNow
                        if (!alreadyBaked) {
                            recordHalfResFreeze()
                            detailTransitionFreezeState.warmBaked = true
                            detailTransitionFreezeState.bitmapBakeTick.intValue++
                            drawFrozenFullSize(alphaOverride = 1f)
                            drawContent()
                            return@drawWithContent
                        }
                    } else if (!isClosing && closeFreezeReadyState.value) {
                        closeFreezeReadyState.value = false
                    }
                    drawContent()
                },
        ) {
        // ── Layer 1: Full-Screen Detail Canvas with Blurred Cover Header (strict sibling of Layer 2 for Vitro backdrop!) ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (attachDetailBackdropNow) Modifier.glassBackdrop(detailBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (mountDetailContent) {
                OnlineComicDetailMainBody(
                    summaryKey = summaryKey,
                    summary = summary,
                    launch = launch,
                    loadedDetails = loadedDetails,
                    novelDetails = novelDetails,
                    novelSummary = novelSummary,
                    isLightNovel = isLightNovel,
                    repo = repo,
                    novelRepo = novelRepo,
                    flipHost = flipHost,
                    deterministicHeroBookId = deterministicHeroBookId,
                    lazyListState = lazyListState,
                    coverBmp = coverBmp,
                    initiallyCachedCover = initialCover != null || launch.initialCoverBitmap != null,
                    coverLoadFailed = coverLoadFailed,
                    displayTitle = displayTitle,
                    displayAuthor = displayAuthor,
                    displayUpdateTime = displayUpdateTime,
                    topInset = topInset,
                    navBottom = navBottom,
                    heroCoverWidthDp = heroCoverWidthDp,
                    windowWidthPx = windowWidthPx,
                    windowHeightPx = windowHeightPx,
                    canvasBg = canvasBg,
                    auraPrimary = auraPrimary,
                    auraSecondary = auraSecondary,
                    isDark = isDark,
                    palette = palette,
                    comicPalette = comicPalette,
                    accent = accent,
                    accentOnGlass = accentOnGlass,
                    primarySolidBg = primarySolidBg,
                    ctaInk = ctaInk,
                    chipGlassBg = chipGlassBg,
                    rimCol = rimCol,
                    powerSave = powerSave,
                    suppressCloseHeroFlight = suppressCloseHeroFlight,
                    isClosing = isClosing,
                    isReaderOpen = isReaderOpen,
                    heroOpenSettled = heroOpenSettled,
                    heroProgress = heroProgress,
                    measuredTargetRectRef = measuredTargetRectRef,
                    readerHeroSlotAlpha = readerHeroSlotAlpha,
                    heroAnnotationSlotAlpha = heroAnnotationSlotAlpha,
                    detailContentRevealAlphaState = detailContentRevealAlphaState,
                    taggedItems = taggedItems,
                    inShelf = inShelf,
                    actionBusy = actionBusy,
                    pendingAutoStartReading = pendingAutoStartReading,
                    effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                    resumeChapterTitle = resumeChapterTitle,
                    synopsisExpanded = synopsisExpanded,
                    onToggleSynopsis = { synopsisExpanded = !synopsisExpanded },
                    onOpenShelfSheet = { showShelfSheet = true },
                    onTagCopied = { copiedTagToast = it },
                    onComicTagClicked = { srcKey, ns, tag ->
                        val effectiveNs = if (isLightNovel) "__light_novel__" else ns
                        onSearchByTag?.invoke(srcKey, effectiveNs, tag)
                        triggerClose(skipHeroFlight = true)
                    },
                    sourceSupportsComments = sourceSupportsComments,
                    commentsSupported = commentsSupported,
                    activeLowerTab = activeLowerTab,
                    onSelectLowerTab = { activeLowerTab = it },
                    reverseChapters = reverseChapters,
                    onReverseChaptersChange = {
                        reverseChapters = it
                        onReverseChaptersUpdated(it)
                    },
                    reverseComments = reverseComments,
                    onReverseCommentsChange = { reverseComments = it },
                    selectedGroupIndex = selectedGroupIndex,
                    onSelectedGroupIndexChange = {
                        selectedGroupIndex = it
                        onSelectedGroupIndexUpdated(it)
                    },
                    selectedRangeIndex = selectedRangeIndex,
                    onSelectedRangeIndexChange = {
                        selectedRangeIndex = it
                        onSelectedRangeIndexUpdated(it)
                    },
                    loading = loading,
                    errorMsg = errorMsg,
                    detailSettledForComments = detailSettledForComments,
                    commentsList = commentsList,
                    commentsLoading = commentsLoading,
                    commentsLoadingMore = commentsLoadingMore,
                    commentsError = commentsError,
                    commentsLoadMoreError = commentsLoadMoreError,
                    commentsPage = commentsPage,
                    commentsMaxPage = commentsMaxPage,
                    expandedNovelSectionIds = expandedNovelSectionIds,
                    everExpandedNovelSectionIds = everExpandedNovelSectionIds,
                    onToggleNovelSectionExpanded = { secId, expand ->
                        if (expand && secId !in everExpandedNovelSectionIds) {
                            everExpandedNovelSectionIds = everExpandedNovelSectionIds + secId
                        }
                        expandedNovelSectionIds = if (expand) {
                            expandedNovelSectionIds + secId
                        } else {
                            expandedNovelSectionIds - secId
                        }
                    },
                    lastLaunchedFromChapterTile = lastLaunchedFromChapterTile,
                    chapterTileBoundsMap = chapterTileBoundsMap,
                    onRetryDetail = { reloadNonce += 1 },
                    onFetchCommentsPage = ::fetchCommentsPage,
                    onStartReading = ::startReading,
                )
            }
        }
        }

        // Floating chrome stays a strict sibling of Layer 1's detailBackdrop inside the shared
        // transition freeze wrapper (zero duplicated transform, zero extra FBO!).
        Box(modifier = Modifier.fillMaxSize()) {
        if (mountDetailContent) {
        OnlineDetailFloatingChromeOverlay(
            summaryKey = summaryKey,
            displayTitle = displayTitle,
            topInset = topInset,
            navBottom = navBottom,
            palette = palette,
            effectiveDetailBackdrop = effectiveDetailBackdrop,
            suspendDetailGlass = suspendDetailGlass,
            showCollapsedBarTitle = showCollapsedBarTitle,
            isClosing = isClosing,
            heroProgressProvider = { heroProgress.value },
            copiedTagToast = copiedTagToast,
            onBackClick = { triggerClose() },
            onBackToTopClick = { scope.launch { lazyListState.animateScrollToItem(0) } },
        )
        }
        }

        }
        }

        // ── [2] Flush Card-Fill Cover Overlay / Coverless Row Preview / Orb Icon Crossfade (inside solid [1]) ──
        OnlineComicDetailFlightOverlays(
            originContainer = originContainer,
            suppressCloseHeroFlight = suppressCloseHeroFlight,
            isCoverlessRowContainerMorph = isCoverlessRowContainerMorph,
            isOrbContainerMorph = isOrbContainerMorph,
            coverBmp = coverBmp,
            fitWidthDp = fitWidthDp,
            fitHeightDp = fitHeightDp,
            fitW = fitW,
            fitH = fitH,
            isDark = isDark,
            isClosing = isClosing,
            heroProgress = heroProgress,
            coverDrawScratch = coverDrawScratch,
            resolveCoverBoxState = resolveCoverBoxState,
            resolveLiveStartRect = resolveLiveStartRect,
            summary = summary,
            novelSummary = novelSummary,
            existingInShelf = existingInShelf,
            palette = palette,
            launch = launch,
            matchedOrbIconInk = matchedOrbIconInk,
        )
        }
    }

    // ── Bottom Sheet 1: Lazily mount `加入书架` only once requested (zero Frame-0 modal overhead!) ──
    OnlineComicDetailShelfSheetHost(
        summaryKey = summaryKey,
        showShelfSheet = showShelfSheet,
        onDismiss = { showShelfSheet = false },
        displayTitle = displayTitle,
        displayAuthor = displayAuthor,
        sourceName = summary.sourceName,
        coverBmp = coverBmp,
        auraPrimary = auraPrimary,
        comicPalette = comicPalette,
        effectiveDetailBackdrop = effectiveDetailBackdrop,
        libraryBooks = libraryBooks,
        availableShelves = availableShelves,
        existingInShelf = existingInShelf,
        onCreateShelf = onCreateShelf,
        isLightNovel = isLightNovel,
        novelSummary = novelSummary,
        novelDetails = novelDetails,
        summaryDescription = summary.description,
        buildFallbackDetails = ::buildFallbackDetails,
        onSaveNovelShelves = onSaveNovelShelves,
        onSaveShelves = onSaveShelves,
    )
}
