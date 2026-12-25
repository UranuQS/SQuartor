package com.squartor.reader.ui.screens

import com.squartor.reader.IdleGpuPromoteGate
import com.squartor.reader.toPreUploadedHardwareOrSelf

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import com.squartor.reader.ui.components.interactiveSwipeBack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun OnlineComicDetailFullScreenContent(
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
    val detailPreBlurBundle = com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle(
        readingStyle = readingStyle,
        isLight = palette.isLight,
    )
    val detailBackdrop = detailPreBlurBundle.effectiveBackdrop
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

    val windowWidthDp = with(density) { windowWidthPx.toDp() }
    val windowHeightDp = with(density) { windowHeightPx.toDp() }
    val heroCoverWidthDp = (windowWidthDp * 0.347f).coerceIn(126.dp, 144.dp)
    val heroCoverHeightDp = heroCoverWidthDp / 0.71f
    val headerMetrics = remember(windowHeightDp, topInset, heroCoverWidthDp) {
        computeDetailLayout1HeaderMetrics(
            windowHeightDp = windowHeightDp,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val predictedTargetRect = remember(headerMetrics, heroCoverWidthDp, density) {
        with(density) {
            val w = heroCoverWidthDp.toPx()
            val h = heroCoverHeightDp.toPx()
            val left = 16.dp.toPx()
            val top = headerMetrics.coverTopDp.toPx()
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
    val isClosingState = remember(summaryKey) { mutableStateOf(false) }
    var isClosing by isClosingState
    var isPredictiveBackActive by remember(summaryKey) { mutableStateOf(false) }
    // Strict mutual exclusion between system PredictiveBackHandler (1) and inline interactiveSwipeBack (2)
    // so edge-back cancellation never launches a competing rebound spring while triggerClose() runs.
    var activeBackGestureOwner by remember(summaryKey) { mutableIntStateOf(0) }
    var suppressCloseHeroFlight by remember(summaryKey) { mutableStateOf(false) }
    // Mount lightweight skeleton UI immediately on Frame 0 (zero mid-flight 24ms composition stall!).
    var mountDetailContent by remember(summaryKey) { mutableStateOf(true) }
    var openAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var closeAnimJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val latestLaunchId = rememberUpdatedState(launch.launchId)
    val detailTransitionFreezeLayer = rememberGraphicsLayer()
    val closeFreezeReadyState = remember(summaryKey) { mutableStateOf(false) }
    val warmFreezeRequestTick = remember(summaryKey) { mutableIntStateOf(0) }
    val detailTransitionFreezeState = remember(summaryKey) {
        OnlineComicDetailFreezeState(
            freezeLayer = detailTransitionFreezeLayer,
            closeFreezeReadyState = closeFreezeReadyState,
        )
    }
    DisposableEffect(detailTransitionFreezeLayer, summaryKey) {
        onDispose { detailTransitionFreezeState.release() }
    }
    DisposableEffect(flipHost, summaryKey) {
        flipHost?.let { it.activeDetailOverlayCountState.intValue += 1 }
        onDispose {
            flipHost?.let { it.activeDetailOverlayCountState.intValue = (it.activeDetailOverlayCountState.intValue - 1).coerceAtLeast(0) }
        }
    }
    // Keep the Detail Compose tree & freeze FBO alive until the close spring reaches 0f
    // (onDismissFinished). Disposing 61 chapter pills or releasing the Offscreen FBO at tAvg=0.46
    // caused a visible mid-animation hitch on 144Hz displays.
    // Keep Vitro backdrop constant across open/close (NEVER flip on heroProgress>=0.98 or isClosing)
    // so the top-left Liquid Glass back orb has ZERO 1-frame flash on landing or close start!

    // Modal bottom sheet + in-app original webpage viewer + inline lower dual-tab (`章节目录` | `吐槽`) & tag copy toast state
    var showShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    var showOriginalWebOverlay by remember(summaryKey) { mutableStateOf(false) }
    var mountOriginalWebOverlay by remember(summaryKey) { mutableStateOf(false) }
    var originalWebOverlayUrl by remember(summaryKey) { mutableStateOf("") }
    var originalWebSessionNonce by remember(summaryKey) { mutableIntStateOf(0) }
    var activeLowerTab by remember(summaryKey) { mutableIntStateOf(0) } // 0 = 章节目录, 1 = 吐槽
    var copiedTagToast by remember(summaryKey) { mutableStateOf<String?>(null) }
    var activeTagMenuTarget by remember(summaryKey) { mutableStateOf<Triple<String, String, Rect>?>(null) }
    var activeTagLiveBounds by remember(summaryKey) { mutableStateOf<Rect?>(null) }
    var activeTagMenuEdgeMask by remember(summaryKey) { mutableStateOf<com.squartor.reader.ui.glass.TagStripEdgeMask?>(null) }
    var tagMenuPresenting by remember(summaryKey) { mutableStateOf(false) }
    var retainedTagMenuKey by remember(summaryKey) { mutableStateOf<String?>(null) }
    val tagMenuAnchorVisState = remember(summaryKey) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val rootPopoverHost = com.squartor.reader.ui.glass.LocalVitroPopoverHost.current
    val detailPopoverHost = com.squartor.reader.ui.glass.rememberVitroPopoverHostState()
    LaunchedEffect(copiedTagToast) {
        if (copiedTagToast != null) {
            delay(1600)
            copiedTagToast = null
        }
    }
    LaunchedEffect(isClosing) {
        if (isClosing) {
            activeTagMenuTarget = null
            showOriginalWebOverlay = false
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
    val commentRepliesMap = remember(summaryKey) { mutableStateMapOf<String, CommentRepliesThreadState>() }
    var detailSubId by remember(summaryKey) { mutableStateOf(initialDetails?.subId) }
    var detailSettledForComments by remember(summaryKey) { mutableStateOf(initialDetails != null) }

    fun fetchCommentRepliesPage(parentCommentId: String, targetPage: Int, append: Boolean) {
        if (parentCommentId.isBlank()) return
        val cur = commentRepliesMap[parentCommentId] ?: CommentRepliesThreadState(expanded = true)
        if (cur.loading || cur.loadingMore) return
        if (append && targetPage <= cur.page) return
        commentRepliesMap[parentCommentId] = cur.copy(
            expanded = true,
            loading = !append,
            loadingMore = append,
            error = null,
        )
        val activeSubId = detailSubId
        scope.launch {
            val res = repo.loadComicComments(
                sourceKey = summary.sourceKey,
                comicId = summary.id,
                subId = activeSubId,
                page = targetPage,
                replyTo = parentCommentId,
            )
            val latest = commentRepliesMap[parentCommentId] ?: CommentRepliesThreadState(expanded = true)
            if (res.error != null) {
                commentRepliesMap[parentCommentId] = latest.copy(
                    loading = false,
                    loadingMore = false,
                    error = res.error,
                )
            } else if (append) {
                val existing = latest.replies.map { it.id }.toHashSet()
                val added = res.comments.filter { it.id !in existing }
                commentRepliesMap[parentCommentId] = latest.copy(
                    loading = false,
                    loadingMore = false,
                    error = null,
                    replies = latest.replies + added,
                    page = targetPage,
                    maxPage = if (added.isEmpty()) targetPage else (res.maxPage?.takeIf { it > 0 } ?: targetPage),
                )
            } else {
                commentRepliesMap[parentCommentId] = latest.copy(
                    loading = false,
                    loadingMore = false,
                    error = null,
                    replies = res.comments,
                    page = targetPage,
                    maxPage = res.maxPage?.takeIf { it > 0 } ?: targetPage,
                )
            }
        }
    }

    fun toggleCommentReplies(cm: VeneraComicComment) {
        val parentId = cm.id
        if (parentId.isBlank()) return
        val cur = commentRepliesMap[parentId]
        if (cur == null) {
            fetchCommentRepliesPage(parentId, targetPage = 1, append = false)
        } else if (cur.expanded) {
            commentRepliesMap[parentId] = cur.copy(expanded = false)
        } else {
            commentRepliesMap[parentId] = cur.copy(expanded = true)
            if (cur.replies.isEmpty() && !cur.loading) {
                fetchCommentRepliesPage(parentId, targetPage = 1, append = false)
            }
        }
    }

    fun loadMoreCommentReplies(cm: VeneraComicComment) {
        val parentId = cm.id
        if (parentId.isBlank()) return
        val cur = commentRepliesMap[parentId]
        if (cur == null || cur.replies.isEmpty()) {
            fetchCommentRepliesPage(parentId, targetPage = 1, append = false)
        } else {
            fetchCommentRepliesPage(parentId, targetPage = (cur.page + 1).coerceAtLeast(1), append = true)
        }
    }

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

    val explicitOriginContainer = launch.originContainerRect?.takeIf { it.width >= 32f && it.height >= 32f }
    val isOrbContainerMorph = launch.launchedOverReader && explicitOriginContainer != null
    val isCoverlessRowContainerMorph = !launch.launchedOverReader &&
        explicitOriginContainer != null &&
        (launch.isCoverlessRowLaunch || (launch.initialCoverBitmap == null && summary.cover.isBlank()))

    // Keep `liveHeroProgressProvider` and `detailHeroBackdropDepthState` smoothly tracking
    // `heroProgress` even during `suppressCloseHeroFlight` (clean zoom-fade close when an
    // opened shelf book was removed from shelf) so the underlying Dock & stage depth glide
    // smoothly back in lockstep instead of snapping 1f -> 0f on Frame 0!
    val liveHeroProgressProvider = remember(summaryKey) {
        { heroProgress.value.coerceIn(0f, 1f) }
    }
    SideEffect {
        val host = flipHost
        if (host != null && host.activeDetailLaunchIdState.longValue == latestLaunchId.value) {
            host.activeDetailHeroProgressProvider = liveHeroProgressProvider
        }
    }
    DisposableEffect(summaryKey, flipHost) {
        onDispose {
            // Only clear shared hero slot/backdrop state if this instance is STILL the active launch;
            // never clobber a newly tapped Book B when switching rapidly from Book A -> Book B!
            val stillActive = flipHost == null || flipHost.activeDetailLaunchIdState.longValue == latestLaunchId.value
            if (stillActive) {
                onHeroSlotStateChanged(null, 1f)
                flipHost?.activeDetailSummaryKeyState?.value = null
                flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
                if (flipHost?.activeDetailHeroProgressProvider === liveHeroProgressProvider) {
                    flipHost.activeDetailHeroProgressProvider = null
                }
                flipHost?.activeDetailAuraPrimaryState?.value = null
                if (flipHost?.activeDetailBackdropCoverPatchState?.value?.launchId == latestLaunchId.value) {
                    flipHost.activeDetailBackdropCoverPatchState.value = null
                }
            }
        }
    }
    val localFlipHostForOrb = LocalHomeSearchFlipHost.current
    LaunchedEffect(summaryKey, flipHost, localFlipHostForOrb) {
        var lastPublishedKey: String? = "__unset__"
        snapshotFlow { Triple(heroProgress.value, isClosing, suppressCloseHeroFlight) }.collect { (prog, closing, cleanFade) ->
            flipHost?.detailHeroBackdropDepthState?.floatValue = prog.coerceIn(0f, 1f)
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

    // Latched per-launch open-settle flag: flips false -> true ONCE when THIS launch's Hero lands
    // (>= 0.985f) and resets cleanly on rapid re-entry of the same book so predictive back never
    // engages during an in-flight reopen animation. Kept as a State object (never read directly in
    // OnlineComicDetailFullScreenContent composition) to eliminate the 21ms landing recomposition storm!
    val heroOpenSettledState = remember(launch.launchId, launch.skipOpenHeroAnimation) {
        mutableStateOf(launch.skipOpenHeroAnimation || launch.originRect == Rect.Zero)
    }
    LaunchedEffect(launch.launchId, launch.skipOpenHeroAnimation) {
        if (!heroOpenSettledState.value) {
            snapshotFlow { heroProgress.value >= 0.985f }.first { it }
            heroOpenSettledState.value = true
        }
    }

    val sharedTopChromeForStats = com.squartor.reader.LocalSharedTopChromeHost.current
    val isRecentReadingOriginSlot = launch.sourceBookId != null &&
        !launch.launchedOverReader &&
        (launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList)
    val isUpdatesOriginSlot = launch.sourceBookId != null &&
        !launch.launchedOverReader &&
        launch.sourceSlotKind == HeroLandingSlotKind.UpdatesList
    // Only Shelf & Series slots belong to `effectiveLibraryBooks`; `StatsPosterTile`,
    // `ReadingNowHero`, `ReadingNowRecent`, and `RecentReading*` legitimately host transient
    // online books that are NOT saved to Shelf, so they must NEVER trigger `isOriginShelfBookRemoved`
    // (which would bypass the Hero zoom-back animation and predictive-back shrink into `useCleanFade`).
    val isShelfOriginSlot = launch.sourceBookId != null &&
        !launch.launchedOverReader &&
        (launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
            launch.sourceSlotKind == HeroLandingSlotKind.SeriesGrid ||
            launch.sourceSlotKind == HeroLandingSlotKind.SeriesList)
    val currentBlockedTagsState = rememberUpdatedState(readingStyle.blockedTags)
    val loadedBlockCheckTagsRef = remember(summaryKey) { arrayOf<List<String>>(emptyList()) }
    // Always read live library books from flipHost when available so Detail launched from Tab 1/2
    // NEVER observes Tab 0/1's frozen snapshot (e.g. when removing the origin book from Shelf!).
    val effectiveLibraryBooks = flipHost?.liveLibraryBooksState?.value ?: libraryBooks
    val isOriginShelfBookRemoved = (isShelfOriginSlot || isUpdatesOriginSlot) &&
        effectiveLibraryBooks.none { it.id == launch.sourceBookId }
    fun isOriginOnlineItemBlockedNow(): Boolean {
        if (launch.sourceBookId != null || launch.launchedOverReader) return false
        val blockedRules = currentBlockedTagsState.value
        if (blockedRules.isEmpty()) return false
        val allTags = buildList {
            addAll(summary.tags)
            if (novelSummary != null) addAll(novelSummary.tags)
            addAll(loadedBlockCheckTagsRef[0])
        }
        return com.squartor.reader.model.ContentBlockingFilter.shouldBlockOnlineItem(
            title = novelSummary?.title?.ifBlank { summary.title } ?: summary.title,
            tags = allTags,
            subtitle = novelSummary?.author?.ifBlank { summary.subtitle } ?: summary.subtitle,
            blockedTags = blockedRules,
        )
    }
    fun resolveHostLiveCoverRect(host: HomeSearchFlipHost?): Rect? {
        if (host == null) return null
        val srcBookId = launch.sourceBookId
        if (srcBookId != null && isRecentReadingOriginSlot && host.showRecentReadingPageState.value) {
            return host.recentReadingBookBoundsResolver?.invoke(srcBookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (srcBookId != null && isUpdatesOriginSlot && host.showComicUpdatesPageState.value) {
            return host.updatesBookBoundsResolver?.invoke(srcBookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (srcBookId != null && isShelfOriginSlot && host.activeTabIndexProvider?.invoke() == 1) {
            return host.shelfBookBoundsResolver?.invoke(srcBookId)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
        }
        if (srcBookId == null && host.activeTabIndexProvider?.invoke() == 0) {
            host.liveComicCoverRectResolver?.invoke(summaryKey)
                ?.takeIf { it.width >= 8f && it.height >= 8f }
                ?.let { return it }
        }
        return null
    }

    // Exact SQuartor Book-Open HeroMotionSpec critical-damped spring curve with full mid-flight
    // interruption & velocity handoff (1:1 local-book feel): re-tapping a closing comic reverses
    // smoothly from its current progress without snapping or dropping taps.
    LaunchedEffect(launch.launchId) {
        rootPopoverHost?.dismissAndEvictAll()
        openAnimJob?.cancel()
        openAnimJob = null
        closeAnimJob?.cancel()
        closeAnimJob = null
        isClosing = false
        closeFreezeReadyState.value = false
        suppressCloseHeroFlight = false
        offscreenCloseAlpha.snapTo(1f)
        detailTransitionFreezeState.liveFeedRectSeen =
            resolveHostLiveCoverRect(flipHost) != null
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
        if (launch.originRect == Rect.Zero) {
            mountDetailContent = true
            heroProgress.snapTo(1f)
            detailRevealAnim.snapTo(1f)
            if (launch.originRect == Rect.Zero) {
                onHeroSlotStateChanged(null, 1f)
            }
        } else {
            openAnimJob = scope.launch {
                // Let Frame 0 finish initial skeleton composition/measure at p=0f before the spring clock
                // starts ticking so Frame 1->2 NEVER stalls and teleports mid-flight.
                val reversingMidAir = heroProgress.value > 0.002f
                if (!reversingMidAir) {
                    androidx.compose.runtime.withFrameNanos { }
                }
                if (isClosing) return@launch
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
                        visibilityThreshold = 0.0004f,
                    ),
                )
            }
        }
    }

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
        if (showOriginalWebOverlay) {
            showOriginalWebOverlay = false
            return
        }
        if (showShelfSheet) {
            showShelfSheet = false
            return
        }
        val closingLaunchId = launch.launchId
        val originSlotGoneAtClose = !isOrbContainerMorph &&
            launch.originRect != Rect.Zero &&
            detailTransitionFreezeState.liveFeedRectSeen &&
            resolveHostLiveCoverRect(flipHost) == null
        val sanitizedOriginRect = sanitizeDetailOriginRect(launch.originRect, windowWidthPx, windowHeightPx)
        val useCleanFade = skipHeroFlight ||
            sanitizedOriginRect == null ||
            isOriginShelfBookRemoved ||
            originSlotGoneAtClose ||
            isOriginOnlineItemBlockedNow()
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
        // Also reuse the pre-baked freeze bitmap for `useCleanFade` (e.g. removed from Shelf) so
        // the smooth 220ms zoom-fade closes at locked 144fps with zero child alpha overlap or flash.
        val sigNow = detailTransitionFreezeState.currentSignatureProvider?.invoke()
        val warmReadyNow = (useCleanFade || detailTransitionFreezeState.hasOriginContainer) &&
            detailTransitionFreezeState.recorded &&
            detailTransitionFreezeState.warmBaked &&
            sigNow != null &&
            detailTransitionFreezeState.signature == sigNow &&
            detailTransitionFreezeState.size.width > 1 &&
            detailTransitionFreezeState.size.height > 1
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            if (warmReadyNow) {
                closeFreezeReadyState.value = true
            }
            suppressCloseHeroFlight = useCleanFade
            isClosing = true
            if (useCleanFade) {
                // Restore the origin Shelf slot cover immediately AND invalidate the pre-open
                // backdrop freeze so the 220ms fade re-records a clean zero-white-hole Shelf
                // before deferred removal fades out & spring-glides remaining books into place!
                onHeroSlotStateChanged(null, 1f)
                flipHost?.let { it.detailBackdropFreezeInvalidationTickState.intValue += 1 }
            }
        }
        flipHost?.detailPageBackEnabledState?.value = false
        openAnimJob?.cancel()
        openAnimJob = null
        closeAnimJob?.cancel()
        closeAnimJob = scope.launch {
            if (useCleanFade) {
                onHeroSlotStateChanged(null, 1f)
                if (!warmReadyNow) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (isClosing && detailTransitionFreezeState.recorded) {
                        closeFreezeReadyState.value = true
                    }
                }
                heroProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
                detailRevealAnim.snapTo(0f)
            } else {
                onHeroSlotStateChanged(summaryKey, 0f)
                // Only wait 1 VSync before starting the close spring when Close Frame 0 still
                // has to record the freeze layer at full screen; then promote Sibling A cleanly
                // AFTER Frame 0 commits (never inside drawWithContent -> zero 1-frame blank flash!).
                var deferredSiblingAHandoff = false
                if (!warmReadyNow) {
                    if (heroProgress.value >= 0.995f) {
                        androidx.compose.runtime.withFrameNanos { }
                        if (isClosing && detailTransitionFreezeState.recorded) {
                            closeFreezeReadyState.value = true
                        }
                    } else {
                        deferredSiblingAHandoff = true
                    }
                }
                val startVel = minOf(heroProgress.velocity, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
                    .coerceAtLeast(-4.5f)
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
                        val siblingAHandoffJob = if (deferredSiblingAHandoff) {
                            launch {
                                androidx.compose.runtime.withFrameNanos { }
                                if (isClosing && detailTransitionFreezeState.recorded) {
                                    closeFreezeReadyState.value = true
                                }
                            }
                        } else {
                            null
                        }
                        val springJob = launch {
                            heroProgress.animateTo(
                                targetValue = 0f,
                                initialVelocity = startVel,
                                animationSpec = spring(
                                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                    stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
                                    visibilityThreshold = if (isCoverlessRowContainerMorph) 0.0002f else HeroMotionSpec.CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD,
                                ),
                            )
                        }
                        val scrollHandoffWatcher = launch {
                            val host = flipHost
                            val wasStatsFocusedOnCloseStart =
                                launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile &&
                                    sharedTopChromeForStats?.tab2CameraFocused == true
                            if (host == null && !isOrbContainerMorph && !wasStatsFocusedOnCloseStart) return@launch
                            val closeAnchorRect = resolveHostLiveCoverRect(host) ?: launch.originRect
                            if (resolveHostLiveCoverRect(host) != null) {
                                detailTransitionFreezeState.liveFeedRectSeen = true
                            }
                            var prevLiveRect: Rect? = resolveHostLiveCoverRect(host)
                            var consecutiveLiveMoves = 0
                            while (springJob.isActive) {
                                androidx.compose.runtime.withFrameNanos { }
                                val pNow = heroProgress.value
                                if (wasStatsFocusedOnCloseStart && !sharedTopChromeForStats.tab2CameraFocused) {
                                    if (pNow <= 0.14f) {
                                        handoffEarly = true
                                    } else {
                                        handoffOffscreen = true
                                    }
                                    springJob.cancel()
                                    break
                                }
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
                                // Sub-pixel card-landing handoff:
                                // For coverless rows (sr.top up to ~1900px), wait until edge error <= 0.65px
                                // (eliminates visible 3px text/divider snap on unmount while keeping tail crisp!).
                                if (!isOrbContainerMorph) {
                                    val landThreshold = if (isCoverlessRowContainerMorph) {
                                        val srNow = resolveHostLiveCoverRect(host) ?: launch.originRect
                                        val maxTravelPx = maxOf(
                                            srNow.top.coerceAtLeast(0f),
                                            (windowHeightPx - srNow.bottom).coerceAtLeast(0f),
                                        ).coerceAtLeast(400f)
                                        (0.65f / maxTravelPx).coerceIn(0.00028f, 0.0018f)
                                    } else if (launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
                                        // Stats focused card already fills ~80% width; hand off once within ~1-2px
                                        // instead of stalling ~200ms in the critically-damped exponential tail.
                                        0.006f
                                    } else {
                                        0.0005f
                                    }
                                    if (pNow <= landThreshold) {
                                        handoffEarly = true
                                        springJob.cancel()
                                        break
                                    }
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
                                    val liveNow = resolveHostLiveCoverRect(host)
                                    if (liveNow != null) {
                                        detailTransitionFreezeState.liveFeedRectSeen = true
                                    }
                                    val prev = prevLiveRect
                                    val movedThisFrame = liveNow != null && prev != null && (
                                        kotlin.math.abs(liveNow.top - prev.top) > 3.5f ||
                                            kotlin.math.abs(liveNow.left - prev.left) > 3.5f
                                        )
                                    if (movedThisFrame) {
                                        consecutiveLiveMoves += 1
                                    } else if (liveNow != null) {
                                        consecutiveLiveMoves = 0
                                    }
                                    if (liveNow != null) {
                                        prevLiveRect = liveNow
                                    }
                                    val totalMoved = liveNow != null && (
                                        kotlin.math.abs(liveNow.top - closeAnchorRect.top) > 12f ||
                                            kotlin.math.abs(liveNow.left - closeAnchorRect.left) > 12f
                                        )
                                    val userActivelyScrolling =
                                        (host.isUnderlyingComicFeedScrolling?.invoke() == true) ||
                                            (consecutiveLiveMoves >= 2 && totalMoved)
                                    val earlyScrollThreshold = 0.025f
                                    if (userActivelyScrolling && pNow <= earlyScrollThreshold) {
                                        handoffEarly = true
                                        springJob.cancel()
                                        break
                                    }
                                    val liveOffscreen = liveNow == null ||
                                        liveNow.bottom <= 0f ||
                                        liveNow.top >= windowHeightPx
                                    if (detailTransitionFreezeState.liveFeedRectSeen && liveOffscreen) {
                                        handoffOffscreen = true
                                        springJob.cancel()
                                        break
                                    }
                                }
                            }
                        }
                        springJob.join()
                        scrollHandoffWatcher.cancel()
                        siblingAHandoffJob?.cancel()
                    }
                    if (handoffOffscreen) {
                        val depthStart = flipHost?.detailHeroBackdropDepthState?.floatValue ?: 0f
                        offscreenCloseAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
                        ) {
                            flipHost?.detailHeroBackdropDepthState?.floatValue = depthStart * value.coerceIn(0f, 1f)
                        }
                    }
                    if (handoffEarly || handoffOffscreen) {
                        heroProgress.snapTo(0f)
                    }
                    detailRevealAnim.snapTo(0f)
            }
            val stillCurrentLaunch = latestLaunchId.value == closingLaunchId &&
                (flipHost == null || (flipHost.activeDetailLaunchIdState.longValue == closingLaunchId &&
                    flipHost.pendingOpenDetailSummaryState.value == null))
            if (stillCurrentLaunch) {
                // Atomic single-frame handoff: clear overlay mount AND restore resting card slot in the
                // exact same snapshot so flying cover & resting slot NEVER overlap or flash for 1 frame!
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    flipHost?.activeDetailSummaryKeyState?.value = null
                    flipHost?.detailHeroBackdropDepthState?.floatValue = 0f
                    if (flipHost?.activeDetailHeroProgressProvider === liveHeroProgressProvider) {
                        flipHost.activeDetailHeroProgressProvider = null
                    }
                    flipHost?.detailPageOverlayContentState?.value = null
                    val activePatch = flipHost?.activeDetailBackdropCoverPatchState?.value
                    if (activePatch != null && (activePatch.launchId == closingLaunchId || activePatch.launchId == 0L)) {
                        flipHost.activeDetailBackdropCoverPatchState.value = null
                    }
                    onHeroSlotStateChanged(null, 1f)
                    onDismissFinished()
                }
            }
        }
    }

    // Do NOT read `isClosing` in composition (avoids 12.7ms full-tree recomposition on Close Frame 0);
    // `triggerClose()` already guards `if (isClosing) return`.
    // Android 16 Predictive Back: interactively shrinks the Hero Detail container toward its origin
    // book cover ONLY once the opening animation has settled (>= 0.985f). If the user commits back
    // mid-open, cancel `openAnimJob` and reverse smoothly from the exact live `heroProgress` with
    // zero jump to 100%!
    PredictiveBackHandler(enabled = !isReaderOpen && !showShelfSheet && !showOriginalWebOverlay) { progress: Flow<BackEventCompat> ->
        var receivedMove = false
        var committed = false
        var allowInteractiveDrag: Boolean? = null
        var tracker: com.squartor.reader.ui.components.PredictiveBackSpringTracker? = null
        var smoothJob: Job? = null
        try {
            progress.collect { backEvent ->
                if (isClosing || activeBackGestureOwner == 2) return@collect
                if (allowInteractiveDrag == null) {
                    val validOrigin = sanitizeDetailOriginRect(launch.originRect, windowWidthPx, windowHeightPx) != null
                    val slotGoneNow = detailTransitionFreezeState.liveFeedRectSeen &&
                        resolveHostLiveCoverRect(flipHost) == null
                    allowInteractiveDrag = validOrigin &&
                        !suppressCloseHeroFlight &&
                        !isOriginShelfBookRemoved &&
                        !isOriginOnlineItemBlockedNow() &&
                        !slotGoneNow &&
                        heroOpenSettledState.value &&
                        heroProgress.value >= 0.985f
                }
                if (allowInteractiveDrag == true) {
                    if (!receivedMove) {
                        receivedMove = true
                        activeBackGestureOwner = 1
                        isPredictiveBackActive = true
                        openAnimJob?.cancel()
                        openAnimJob = null
                        closeAnimJob?.cancel()
                        val t = com.squartor.reader.ui.components.PredictiveBackSpringTracker(heroProgress.value)
                        tracker = t
                        smoothJob = com.squartor.reader.ui.components.launchPredictiveBackSmoother(
                            scope = scope,
                            tracker = t,
                            minValue = 0.54f,
                            maxValue = 1f,
                        ) { smoothed ->
                            if (!isClosing && activeBackGestureOwner == 1) {
                                flipHost?.detailHeroBackdropDepthState?.floatValue = smoothed
                                heroProgress.snapTo(smoothed)
                            }
                        }
                    }
                    val visualBack = com.squartor.reader.ui.components.computePredictiveBackVisualProgress(backEvent.progress)
                    tracker?.target = (1f - visualBack * 0.42f).coerceIn(0.54f, 1f)
                }
            }
            committed = true
            smoothJob?.cancel()
            smoothJob = null
            if (activeBackGestureOwner == 1) activeBackGestureOwner = 0
            isPredictiveBackActive = false
            if (!isClosing) {
                triggerClose()
            }
        } catch (e: CancellationException) {
            smoothJob?.cancel()
            smoothJob = null
            val ownedPredictive = activeBackGestureOwner == 1
            if (ownedPredictive) activeBackGestureOwner = 0
            if (!committed && ownedPredictive && receivedMove && !isClosing) {
                closeAnimJob?.cancel()
                val releaseVel = (tracker?.velocity ?: 0f).coerceIn(-2.0f, 6.0f)
                closeAnimJob = scope.launch {
                    heroProgress.animateTo(
                        targetValue = 1f,
                        initialVelocity = releaseVel,
                        animationSpec = spring(
                            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                            stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                            visibilityThreshold = 0.0004f,
                        ),
                    ) {
                        flipHost?.detailHeroBackdropDepthState?.floatValue = value.coerceIn(0f, 1f)
                    }
                    flipHost?.detailHeroBackdropDepthState?.floatValue = 1f
                    isPredictiveBackActive = false
                }
            } else if (ownedPredictive) {
                isPredictiveBackActive = false
            }
            throw e
        } finally {
            smoothJob?.cancel()
            if (activeBackGestureOwner == 1 && !receivedMove) activeBackGestureOwner = 0
        }
    }

    BindOnlineDetailDismiss(flipHost, summaryKey) { triggerClose() }

    fun mapNovelDetailsToUnified(
        nSum: com.squartor.reader.novel.OnlineNovelSummary,
        loaded: com.squartor.reader.novel.OnlineNovelDetails,
    ): VeneraComicDetails = mapNovelDetailsToUnifiedComicDetails(nSum, loaded)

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
    loadedBlockCheckTagsRef[0] = details?.tags?.values?.flatten().orEmpty()
    var loading by remember(summaryKey) { mutableStateOf(seededDetails == null) }
    var errorMsg by remember(summaryKey) { mutableStateOf<String?>(null) }
    var coverBmp by remember(summaryKey, launch.launchId) {
        mutableStateOf<Bitmap?>(
            if (launch.sourceBookId != null) {
                launch.initialCoverBitmap ?: initialCover
            } else {
                initialCover ?: launch.initialCoverBitmap
            },
        )
    }
    var coverLoadFailed by remember(summaryKey) { mutableStateOf(false) }
    var reverseChapters by remember(summaryKey) { mutableStateOf(initialReverseChapters) }
    var reverseComments by remember(summaryKey) { mutableStateOf(false) }
    var selectedGroupIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedGroupIndex) }
    var selectedRangeIndex by remember(summaryKey) { mutableIntStateOf(initialSelectedRangeIndex) }
    var synopsisExpanded by remember(summaryKey) { mutableStateOf(false) }
    var actionBusy by remember(summaryKey) { mutableStateOf(false) }
    var pendingAutoStartReading by remember(summaryKey) { mutableStateOf(false) }
    var reloadNonce by remember(summaryKey) { mutableIntStateOf(0) }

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
            val host = flipHost
            if (host != null &&
                host.activeDetailLaunchIdState.longValue == launch.launchId &&
                host.activeDetailBackdropCoverPatchState.value == null &&
                !launch.skipOpenHeroAnimation &&
                !isCoverlessRowContainerMorph &&
                launch.originRect.width >= 8f &&
                launch.originRect.height >= 8f
            ) {
                val cornerPx = HeroMotionSpec.resolveHeroStartCornerPx(
                    slotKind = launch.sourceSlotKind,
                    srcRect = launch.originRect,
                    density = density,
                )
                host.activeDetailBackdropCoverPatchState.value =
                    com.squartor.reader.ui.glass.HeroBackdropCoverPatch(
                        key = summaryKey,
                        launchId = launch.launchId,
                        rectInRoot = launch.originRect,
                        imageBitmap = bmp.asImageBitmap(),
                        cornerRadiusPx = cornerPx,
                        restingAlpha = launch.restingSlotAlpha.coerceIn(0.4f, 1f),
                        isOnlineCard = launch.sourceBookId == null,
                    )
            }
        }
    }

    val localFlipHost = LocalHomeSearchFlipHost.current

    LaunchedEffect(summaryKey, reloadNonce, isLightNovel) {
        val trackedBookForCover = existingInShelf
            ?: launch.sourceBookId?.let { id ->
                (flipHost ?: localFlipHost)?.activeTransientOnlineBookState?.value?.takeIf { it.id == id }
                    ?: (flipHost ?: localFlipHost)?.recentTransientBooksState?.value?.firstOrNull { it.id == id }
            }
        val trackedCoverFileName = trackedBookForCover?.coverPath
            ?.takeIf { it.isNotBlank() }
            ?.substringAfterLast('/')
            .orEmpty()
        if (reloadNonce == 0 && details != null && (!isLightNovel || novelDetails != null)) {
            loading = false
            val cachedCoverUrl = if (isLightNovel) {
                novelDetails?.coverUrl?.ifBlank { novelSummary.coverUrl }.orEmpty().trim()
            } else {
                details?.cover?.ifBlank { summary.cover }.orEmpty().trim()
            }
            val expectedCachedCoverFile = com.squartor.reader.ui.state.onlineCoverFileNameForUrl(cachedCoverUrl)
            val cachedNeedsRemoteCover = cachedCoverUrl.isNotBlank() && (
                coverBmp == null ||
                    (launch.sourceBookId != null && trackedCoverFileName.isNotEmpty() && trackedCoverFileName != expectedCachedCoverFile)
                )
            if (cachedNeedsRemoteCover) {
                if (!launch.skipOpenHeroAnimation) {
                    awaitOnlineDetailOpen({ heroProgress.value }, { isClosing })
                }
                val loaded = if (isLightNovel && novelRepo != null) {
                    novelRepo.loadCoverBitmap(novelSummary.sourceUrl, cachedCoverUrl)
                } else {
                    repo.loadCoverBitmap(summary.sourceKey, cachedCoverUrl)
                }
                if (loaded != null) {
                    OnlineComicBlurredHeaderCache.invalidate(summaryKey)
                    coverBmp = loaded
                    coverLoadFailed = false
                    onCoverUpdated(loaded)
                } else if (coverBmp == null) {
                    coverLoadFailed = true
                }
            } else if (coverBmp == null && cachedCoverUrl.isBlank()) {
                coverLoadFailed = true
            }
            if (isLightNovel) {
                novelDetails?.let { loaded ->
                    launch { runCatching { (flipHost ?: localFlipHost)?.onSyncLoadedNovelDetails?.invoke(loaded) } }
                }
            } else {
                details?.let { loaded ->
                    launch { runCatching { (flipHost ?: localFlipHost)?.onSyncLoadedComicDetails?.invoke(loaded) } }
                }
            }
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        // Wait until the open spring settles (>= 0.985f) so network/QuickJS deserialization and
        // full chapter-grid composition never compete with the 120/144Hz open animation.
        if (reloadNonce == 0 && !launch.skipOpenHeroAnimation) {
            awaitOnlineDetailOpen({ heroProgress.value }, { isClosing })
        }
        if (isLightNovel && novelRepo != null) {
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
                val resolvedCoverUrl = loadedNovel.coverUrl.ifBlank { novelSummary.coverUrl }.trim()
                val expectedNovelCoverFile = com.squartor.reader.ui.state.onlineCoverFileNameForUrl(resolvedCoverUrl)
                val coverNeedsRemoteRefresh = resolvedCoverUrl.isNotBlank() && (
                    coverBmp == null ||
                        reloadNonce > 0 ||
                        (novelSummary.coverUrl.isNotBlank() && resolvedCoverUrl != novelSummary.coverUrl.trim()) ||
                        (launch.sourceBookId != null && trackedCoverFileName.isNotEmpty() && trackedCoverFileName != expectedNovelCoverFile)
                    )
                if (coverNeedsRemoteRefresh) {
                    val loaded = novelRepo.loadCoverBitmap(novelSummary.sourceUrl, resolvedCoverUrl)
                    if (loaded != null) {
                        OnlineComicBlurredHeaderCache.invalidate(summaryKey)
                        coverBmp = loaded
                        coverLoadFailed = false
                        onCoverUpdated(loaded)
                    } else if (coverBmp == null) {
                        coverLoadFailed = true
                    }
                } else if (coverBmp == null && resolvedCoverUrl.isBlank()) {
                    coverLoadFailed = true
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
                    val resolvedComicCoverUrl = d.cover.ifBlank { summary.cover }.trim()
                    val expectedComicCoverFile = com.squartor.reader.ui.state.onlineCoverFileNameForUrl(resolvedComicCoverUrl)
                    val comicCoverNeedsRefresh = resolvedComicCoverUrl.isNotBlank() && (
                        coverBmp == null ||
                            reloadNonce > 0 ||
                            (summary.cover.isNotBlank() && resolvedComicCoverUrl != summary.cover.trim()) ||
                            (launch.sourceBookId != null && trackedCoverFileName.isNotEmpty() && trackedCoverFileName != expectedComicCoverFile)
                        )
                    if (comicCoverNeedsRefresh) {
                        val loaded = repo.loadCoverBitmap(d.sourceKey, resolvedComicCoverUrl)
                        if (loaded != null) {
                            OnlineComicBlurredHeaderCache.invalidate(summaryKey)
                            coverBmp = loaded
                            coverLoadFailed = false
                            onCoverUpdated(loaded)
                        } else if (coverBmp == null) {
                            coverLoadFailed = true
                        }
                    } else if (coverBmp == null && summary.cover.isNotBlank()) {
                        coverLoadFailed = true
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

    val collapseThresholdPx = with(density) { headerMetrics.collapseThresholdDp.toPx() }
    val showCollapsedBarTitle by remember(collapseThresholdPx) {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0 ||
                lazyListState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    // No separate flying thumbnail Hero: the source cover fills the expanding rounded card and
    // cross-fades cleanly into the Detail page (1:1 local-book/manga loading feel).
    // When Apple iOS Container Morph is active (`originRect` present), Layer 1 & Layer 2 already
    // scale and cross-fade smoothly as a unified page via `subAlpha`,
    // so inner sections stay at 1f to avoid double-fading.
    val detailContentRevealAlphaState = remember(summaryKey, launch.originRect) {
        derivedStateOf {
            when {
                suppressCloseHeroFlight -> 1f
                launch.originRect != Rect.Zero -> 1f
                !isClosing -> {
                    val p = heroProgress.value.coerceIn(0f, 1f)
                    val t = ((p - 0.08f) / 0.28f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
                else -> {
                    val p = heroProgress.value.coerceIn(0f, 1f)
                    val t = ((p - 0.16f) / 0.48f).coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
            }
        }
    }
    // Keep Vitro detailBackdrop attached and live from Frame 0 (1:1 with SettingsAboutSubPage)
    // so the Top-Left Back Orb NEVER swaps between a flat fallback circle and live AGSL Vitro
    // glass at t=280ms (eliminating the visible brightness/rim pop on Detail entry forever!).
    val suspendDetailGlass = false
    val seedBookForCoverAccent = existingInShelf
        ?: launch.sourceBookId?.let { id ->
            flipHost?.activeTransientOnlineBookState?.value?.takeIf { it.id == id }
                ?: flipHost?.recentTransientBooksState?.value?.firstOrNull { it.id == id }
        }
    val coverCacheVersionTick = CoverAssetCache.versionTick
    val shelfSeedCoverColor = remember(
        seedBookForCoverAccent?.id,
        seedBookForCoverAccent?.coverPath,
        coverCacheVersionTick,
    ) {
        CoverAssetCache.getExtractedCoverColor(seedBookForCoverAccent)
    }

    val canvasBg = palette.unifiedCanvasBackground
    // Use the same vibrant-cover extraction as the app-wide book-cover theme pipeline, seeded
    // synchronously from CoverAssetCache when already in shelf or transient history so Frame 0 needs
    // ZERO mid-flight color snaps. Only defer extraction during flight for HARDWARE bitmaps (which
    // require a GPU->CPU copy); software bitmaps resolve in <0.3ms immediately.
    val needsDeferredHardwareCoverExtract = coverBmp?.config == Bitmap.Config.HARDWARE &&
        shelfSeedCoverColor == null &&
        OnlineComicCoverAccentCache.peekOrSeed(summaryKey, null, coverBmp) == null
    val coverAccentTokens = rememberOnlineComicAccentTokens(
        bitmap = coverBmp,
        cacheKey = summaryKey,
        palette = palette,
        seedColor = shelfSeedCoverColor,
        deferExtraction = needsDeferredHardwareCoverExtract && !heroOpenSettledState.value,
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
    val chipGlassBg = if (isDark) Color.White.copy(alpha = 0.09f) else Color(0xFFF1F2F6)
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
    val originalWebUrl = remember(
        isLightNovel,
        summary.sourceKey,
        summary.id,
        loadedDetails?.url,
        novelSummary?.bookUrl,
        seedBookForCoverAccent?.remoteComicMeta?.comicUrl,
        seedBookForCoverAccent?.remoteNovelMeta?.bookUrl,
        novelRepo,
    ) {
        val resolvedNovelSrc = if (isLightNovel) novelRepo?.findSource(summary.sourceKey) else null
        resolveOnlineDetailOriginalWebUrl(
            isLightNovel = isLightNovel,
            sourceKey = summary.sourceKey,
            bookId = summary.id,
            loadedDetailsUrl = loadedDetails?.url,
            novelBookUrl = novelSummary?.bookUrl,
            resolvedNovelBaseUrl = resolvedNovelSrc?.bookSourceUrl,
            sourceBookWebUrl = if (isLightNovel) {
                seedBookForCoverAccent?.remoteNovelMeta?.bookUrl
            } else {
                seedBookForCoverAccent?.remoteComicMeta?.comicUrl
            },
            rewriteNovelUrl = if (isLightNovel && novelRepo != null && resolvedNovelSrc != null) {
                { u -> novelRepo.rewriteUrlIfSourceRedirected(summary.sourceKey, resolvedNovelSrc, u) }
            } else {
                null
            },
        )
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
    LaunchedEffect(isLightNovel, loadedDetails?.id, loadedDetails?.chapters?.size, effectiveCurrentChapterIndex, launch.launchId) {
        val d = loadedDetails ?: return@LaunchedEffect
        if (isLightNovel || isClosing) return@LaunchedEffect
        if (!heroOpenSettledState.value) {
            snapshotFlow { heroOpenSettledState.value || isClosing }.first { it }
        }
        if (isClosing) return@LaunchedEffect
        coroutineScope {
            val prefetchJob = launch {
                delay(80L)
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

    // Every Hero launch has a deterministic cover or row container rect. Use Apple iOS Container Morph:
    // hardware rounded-rect clip from originContainer -> full screen with physical R-corner, while the
    // Detail page & top bar scale and translate proportionally inside the morphing card and cross-fade
    // cleanly on open & close.
    val originContainer = sanitizeDetailOriginRect(explicitOriginContainer, windowWidthPx, windowHeightPx)
        ?: sanitizeDetailOriginRect(launch.originRect, windowWidthPx, windowHeightPx)
    val cardMorphCornerPx = with(density) {
        when {
            isCoverlessRowContainerMorph -> 0f
            isOrbContainerMorph ->
                minOf(explicitOriginContainer.width, explicitOriginContainer.height) * 0.5f
            explicitOriginContainer != null -> 28.dp.toPx()
            launch.launchedOverReader -> 16.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile -> 0f
            launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowHero -> 13.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                launch.sourceSlotKind == HeroLandingSlotKind.SeriesGrid -> 12.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList ||
                launch.sourceSlotKind == HeroLandingSlotKind.UpdatesList -> 8.dp.toPx()
            launch.sourceSlotKind == HeroLandingSlotKind.SeriesList -> 12.dp.toPx()
            else -> 10.dp.toPx()
        }
    }
    val detailView = androidx.compose.ui.platform.LocalView.current
    val fallbackDeviceCornerPx = with(density) { 34.dp.toPx() }
    val minDeviceCornerPx = with(density) { 16.dp.toPx() }
    val maxDeviceCornerPx = with(density) { 54.dp.toPx() }
    val deviceCornerPx = remember(detailView, windowWidthPx, windowHeightPx) {
        val insets = detailView.rootWindowInsets
        val tl = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f
        val tr = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat() ?: 0f
        val br = insets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat() ?: 0f
        val measured = maxOf(tl, tr, br)
        if (measured >= 8f) measured.coerceIn(minDeviceCornerPx, maxDeviceCornerPx) else fallbackDeviceCornerPx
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
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.42f, 1.60f)
        } else {
            (startRect.width / startRect.height.coerceAtLeast(1f)).coerceIn(0.42f, 1.60f)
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
        val live = resolveHostLiveCoverRect(flipHost)
        if (live != null) {
            detailTransitionFreezeState.liveFeedRectSeen = true
            liveStartRectRef[0] = live
            live
        } else {
            liveStartRectRef[0]
        }
    }
    val coverlessDividerStrokePx = remember(density) {
        with(density) { 0.65.dp.roundToPx().toFloat().coerceAtLeast(1f) }
    }
    val resolveCoverBoxState: (FloatArray) -> Boolean = { out ->
        val pNow = heroProgress.value.coerceIn(0f, 1f)
        if (isCoverlessRowContainerMorph) {
            val sr = resolveLiveStartRect()
            // Align the curtain's starting top edge pixel-exact to row[i-1]'s resting bottom divider
            // (`[sr.top - strokePx, sr.top]`) so the curtain's moving top hairline covers and hands
            // off 1:1 onto the real resting divider with 0 double-line and 0 fade-out blink!
            val curtainStartTop = if (launch.hasCoverlessTopDivider) {
                (sr.top - coverlessDividerStrokePx).coerceAtLeast(0f)
            } else {
                sr.top
            }
            val curTop = computeCoverlessCurtainTopPx(
                startTop = curtainStartTop,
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
    val landingFadeVisuals = rememberOnlineDetailLandingBottomFadeVisuals(
        landingBottomFadeActive = launch.landingBottomFadeActive && !launch.launchedOverReader,
        useShelfSpec = launch.landingBottomFadeUseShelfSpec,
        miniDockOnly = launch.landingBottomFadeMiniDockOnly,
        isDark = isDark,
        navBottom = navBottom,
        windowWidthPx = windowWidthPx,
        windowHeightPx = windowHeightPx,
        unifiedCanvasBackground = palette.unifiedCanvasBackground,
    )
    val resolveActiveRestingSlotAlpha: () -> Float = {
        val srcId = launch.sourceBookId
        if (isClosing && !launch.landingBottomFadeMiniDockOnly && launch.landingBottomFadeUseShelfSpec && srcId != null) {
            (flipHost?.shelfSlotRestingAlphaResolver?.invoke(srcId) ?: launch.restingSlotAlpha).coerceIn(0.4f, 1f)
        } else {
            launch.restingSlotAlpha.coerceIn(0.4f, 1f)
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
    val onlineBrowseGlowAccent = if (launch.sourceBookId == null) coverAccentTokens.accent else null
    val retiringSlotGlowColor = remember(
        onlineBrowseGlowAccent,
        sourceBookForAmbient?.id,
        sourceBookForAmbient?.coverPath,
        CoverAssetCache.versionTick,
        isDark,
    ) {
        val chromatic = onlineBrowseGlowAccent ?: sourceBookForAmbient
            ?.let { CoverAssetCache.getExtractedCoverColor(it) }
            ?.let { resolveCoverShelfAccent(rawCoverColor = it, isLight = !isDark) }
        chromatic ?: if (!isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
    }
    val retiringSlotGlowHasChromatic = onlineBrowseGlowAccent != null ||
        sourceBookForAmbient?.let { CoverAssetCache.getExtractedCoverColor(it) } != null
    val retiringSlotGlowPeakAlpha = when (launch.sourceSlotKind) {
        HeroLandingSlotKind.ShelfGrid3 -> when {
            retiringSlotGlowHasChromatic && !isDark -> 0.15f
            retiringSlotGlowHasChromatic -> 0.21f
            !isDark -> 0.08f
            else -> 0.10f
        }
        HeroLandingSlotKind.ShelfList -> when {
            retiringSlotGlowHasChromatic && !isDark -> 0.19f
            retiringSlotGlowHasChromatic -> 0.27f
            !isDark -> 0.11f
            else -> 0.14f
        }
        else -> 0f
    }
    val latestAuraPrimary = rememberUpdatedState(auraPrimary)
    val latestSlotAmbientColor = rememberUpdatedState(slotAmbientColor)
    val latestSlotGlowColor = rememberUpdatedState(retiringSlotGlowColor)
    val latestSlotGlowPeakAlpha = rememberUpdatedState(retiringSlotGlowPeakAlpha)
    val latestIsDark = rememberUpdatedState(isDark)
    DisposableEffect(summaryKey, flipHost, launch.sourceBookId, launch.sourceSlotKind) {
        val provider: () -> LiveOnlineComicDetailFlightSnapshot? = {
            val rect = resolveHostLiveCoverRect(flipHost)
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
                    slotGlowColor = latestSlotGlowColor.value,
                    slotGlowPeakAlpha = latestSlotGlowPeakAlpha.value,
                    isDark = latestIsDark.value,
                    restingSlotAlpha = launch.restingSlotAlpha.coerceIn(0.4f, 1f),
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
    LaunchedEffect(summaryKey, freezeContentSignature, showShelfSheet, originContainer) {
        if (showShelfSheet || originContainer == null) {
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
            delay(32L)
            if (!isClosing && !suppressCloseHeroFlight && !showShelfSheet && heroProgress.value >= 0.995f && !lazyListState.isScrollInProgress) {
                warmFreezeRequestTick.intValue += 1
            }
        }
    }
    val detailLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val detailTopBreathingActiveState = remember(lazyListState, heroOpenSettledState, isClosingState, isReaderOpen) {
        derivedStateOf {
            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                heroOpenSettledState.value &&
                !isClosingState.value &&
                !isReaderOpen &&
                !lazyListState.isScrollInProgress &&
                lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    // Strictly idle-only HardwareBitmap promotion for Detail's pre-blur backdrop (`378x235`) when
    // the top cover is static (scrolled or Static waterfall): avoids fighting 84ms top breathing
    // while severing Android 16 HWUI's per-frame BlurEffect cascade on static Detail & Close!
    LaunchedEffect(
        summaryKey,
        launch.launchId,
        isReaderOpen,
        showShelfSheet,
        activeTagMenuTarget != null,
    ) {
        if (!detailPreBlurBundle.usePreBlur || isReaderOpen || showShelfSheet || activeTagMenuTarget != null) {
            return@LaunchedEffect
        }
        snapshotFlow {
            Triple(
                heroOpenSettledState.value && !isClosingState.value && !detailTopBreathingActiveState.value,
                detailPreBlurBundle.preBlur.bakedLayerBakeTickState.intValue,
                detailPreBlurBundle.preBlur.bakedLayerHardwarePromoted,
            )
        }.collectLatest { (eligible, _, promoted) ->
            if (!eligible || promoted) return@collectLatest
            delay(120L)
            fun stillIdleForDetailPreBlurPromote(): Boolean =
                heroOpenSettledState.value &&
                    !isClosingState.value &&
                    !isReaderOpen &&
                    !showShelfSheet &&
                    activeTagMenuTarget == null &&
                    !detailTopBreathingActiveState.value &&
                    !lazyListState.isScrollInProgress &&
                    !detailPreBlurBundle.preBlur.bakedLayerHardwarePromoted
            if (!com.squartor.reader.AppInteractionQuietGate.awaitQuietWhile(
                    stillValid = ::stillIdleForDetailPreBlurPromote,
                )
            ) {
                return@collectLatest
            }
            IdleGpuPromoteGate.withLockYieldingFrame(
                stillIdle = ::stillIdleForDetailPreBlurPromote,
            ) {
                detailPreBlurBundle.preBlur.promoteBakedLayerToHardwareBitmap(
                    density = density,
                    layoutDirection = detailLayoutDirection,
                ) { captured -> captured.toPreUploadedHardwareOrSelf() }
            }
        }
    }

    // Strictly idle-only HardwareBitmap promotion AFTER Detail is 100% settled & warm-baked:
    // severs HWUI's per-frame RenderEffect cascade inside `detailTransitionFreezeLayer` during Close
    // (zero flight readback, serialized via IdleGpuPromoteGate so it never collides with Home pyramid promotion).
    LaunchedEffect(summaryKey, detailTransitionFreezeState.bitmapBakeTick.intValue) {
        val bakeTick = detailTransitionFreezeState.bitmapBakeTick.intValue
        if (bakeTick <= 0 || isClosing || suppressCloseHeroFlight || showShelfSheet) {
            return@LaunchedEffect
        }
        androidx.compose.runtime.withFrameNanos { }
        fun stillIdleForDetailPromote(): Boolean = !isClosing &&
            !suppressCloseHeroFlight &&
            !showShelfSheet &&
            heroProgress.value >= 0.995f &&
            !lazyListState.isScrollInProgress &&
            detailTransitionFreezeState.recorded &&
            detailTransitionFreezeState.warmBaked &&
            detailTransitionFreezeState.frozenBitmap == null
        val expectedSig = detailTransitionFreezeState.signature
        val expectedSize = detailTransitionFreezeState.size
        if (!com.squartor.reader.AppInteractionQuietGate.awaitQuietWhile {
                stillIdleForDetailPromote() &&
                    detailTransitionFreezeState.signature == expectedSig &&
                    detailTransitionFreezeState.size == expectedSize
            }
        ) {
            return@LaunchedEffect
        }
        val captured = IdleGpuPromoteGate.withLockYieldingFrame(
            stillIdle = {
                stillIdleForDetailPromote() &&
                    detailTransitionFreezeState.signature == expectedSig &&
                    detailTransitionFreezeState.size == expectedSize
            },
        ) {
            runCatching { detailTransitionFreezeLayer.toImageBitmap() }.getOrNull()
        } ?: return@LaunchedEffect
        val hwBmp = captured.toPreUploadedHardwareOrSelf()
        if (!isClosing &&
            detailTransitionFreezeState.recorded &&
            detailTransitionFreezeState.signature == expectedSig &&
            detailTransitionFreezeState.size == expectedSize
        ) {
            detailTransitionFreezeState.frozenBitmap = hwBmp
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isClosing) {
                if (isClosing) return@pointerInput
                // Pure hit-test boundary shield: registering pointerInput stops hit-testing of
                // lower siblings behind Detail without calling `consume()` on PointerEventPass.Main,
                // so LazyColumn vertical scrolling and interactiveSwipeBack receive unconsumed Down/Move.
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Final)
                    }
                }
            }
            .interactiveSwipeBack(
                // Detach the full-screen pointer handler on commit or while system PredictiveBack
                // owns the gesture so competing drag/rebound springs never fight over heroProgress.
                enabled = !isClosing && !isReaderOpen && !showShelfSheet && !showOriginalWebOverlay && activeBackGestureOwner != 1,
                canStartPredicate = { heroOpenSettledState.value },
                onDragStart = {
                    if (!isClosing && activeBackGestureOwner == 0) {
                        activeBackGestureOwner = 2
                        isPredictiveBackActive = true
                        closeAnimJob?.cancel()
                    }
                },
                onDragProgress = { dragP ->
                    val validOrigin = sanitizeDetailOriginRect(launch.originRect, windowWidthPx, windowHeightPx) != null
                    val slotGoneNow = detailTransitionFreezeState.liveFeedRectSeen &&
                        resolveHostLiveCoverRect(flipHost) == null
                    if (!isClosing && activeBackGestureOwner == 2 && validOrigin && !suppressCloseHeroFlight && !isOriginShelfBookRemoved && !isOriginOnlineItemBlockedNow() && !slotGoneNow) {
                        val nextP = (1f - dragP * 0.48f).coerceIn(0.46f, 1f)
                        flipHost?.detailHeroBackdropDepthState?.floatValue = nextP
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            heroProgress.snapTo(nextP)
                        }
                    }
                },
                onDragEnd = { commit, _, _ ->
                    val ownedSwipe = activeBackGestureOwner == 2
                    if (ownedSwipe) activeBackGestureOwner = 0
                    if (isClosing || !ownedSwipe) {
                        if (ownedSwipe) isPredictiveBackActive = false
                        return@interactiveSwipeBack
                    }
                    val validOrigin = sanitizeDetailOriginRect(launch.originRect, windowWidthPx, windowHeightPx) != null
                    val slotGoneNow = detailTransitionFreezeState.liveFeedRectSeen &&
                        resolveHostLiveCoverRect(flipHost) == null
                    if (commit) {
                        isPredictiveBackActive = false
                        triggerClose()
                    } else if (validOrigin && !suppressCloseHeroFlight && !isOriginShelfBookRemoved && !isOriginOnlineItemBlockedNow() && !slotGoneNow) {
                        closeAnimJob?.cancel()
                        closeAnimJob = scope.launch {
                            heroProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
                                    stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
                                    visibilityThreshold = 0.0004f,
                                ),
                            ) {
                                flipHost?.detailHeroBackdropDepthState?.floatValue = value.coerceIn(0f, 1f)
                            }
                            flipHost?.detailHeroBackdropDepthState?.floatValue = 1f
                            isPredictiveBackActive = false
                        }
                    } else {
                        isPredictiveBackActive = false
                    }
                },
            )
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
        if (originContainer != null && !suppressCloseHeroFlight && !isCoverlessRowContainerMorph) {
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
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    if (isOrbContainerMorph) {
                        // Dissolve outer drop shadow cleanly before p = 0.045f orb handoff (0 shadow pop).
                        heroFlightSmoothstep01(((pNow - 0.06f) / 0.18f).coerceIn(0f, 1f))
                    } else if (isClosing && launch.sourceBookId != null && flipHost?.detailHeroBookIdState?.value != launch.sourceBookId) {
                        0f
                    } else if (
                        (landingFadeVisuals.landingBottomFadeHeightPx > 1f || resolveActiveRestingSlotAlpha() < 0.99f) &&
                        (launch.landingBottomFadeActive ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.UpdatesList)
                    ) {
                        val veilBlend = computeBottomBandLandingVeilBlend(progress = pNow, closing = isClosing)
                        if (veilBlend <= 0.003f) {
                            1f
                        } else {
                            val sr = resolveLiveStartRect()
                            val bottomScrimA = if (landingFadeVisuals.landingBottomFadeHeightPx > 1f) {
                                computeUnifiedBottomDockFadeAlphaAtY(
                                    yPx = sr.center.y,
                                    screenHeightPx = windowHeightPx,
                                    scrimHeightPx = landingFadeVisuals.landingBottomFadeHeightPx,
                                    peakAlpha = landingFadeVisuals.landingBottomFadePeakAlpha,
                                    isLight = !isDark,
                                )
                            } else {
                                0f
                            }
                            val dockOverlap = (launch.landingMainDockVisible && sr.bottom > landingFadeVisuals.fallbackMainDockPillRect.top) ||
                                (launch.landingBottomFadeMiniDockOnly && sr.bottom > landingFadeVisuals.fallbackMiniDockTopPx)
                            val baseAtRest = if (dockOverlap) 0f else (1f - bottomScrimA).coerceIn(0f, 1f)
                            val liftT = (1f - veilBlend).coerceIn(0f, 1f)
                            lerp(baseAtRest, 1f, liftT) * lerp(resolveActiveRestingSlotAlpha(), 1f, liftT)
                        }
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
                    val fullyExpanded = !isPredictiveBackActive && pNow >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                    if (originContainer != null && !suppressCloseHeroFlight && !fullyExpanded) {
                        shape = heroCardBoundsShape
                        clip = true
                    } else {
                        shape = androidx.compose.ui.graphics.RectangleShape
                        clip = false
                    }
                    alpha = 1f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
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
                                // Keep the coverless curtain backing 100% opaque pure Apple canvas throughout flight
                                // so underlying static list dividers never bleed through to create
                                // double lines beside the moving top/bottom curtain hairlines.
                                drawRect(color = canvasBg)
                            }
                        } else {
                            val detailA = computeOnlineComicDetailAlpha(
                                p = pNow,
                                closing = isClosing,
                                closeEntryReveal = closeEntryReveal,
                            )
                            val hasLiveCoverOverlay = (coverBmp != null && !coverBmp!!.isRecycled) ||
                                isLightNovel ||
                                summary.cover.isBlank()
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
                            val strokePx = coverlessDividerStrokePx
                            val curtainStartTop = if (launch.hasCoverlessTopDivider) {
                                (sr.top - strokePx).coerceAtLeast(0f)
                            } else {
                                sr.top
                            }
                            val naturalTop = lerp(curtainStartTop, 0f, pNow)
                            val clipTop = computeCoverlessCurtainTopPx(
                                startTop = curtainStartTop,
                                startBottom = sr.bottom,
                                progress = pNow,
                                topChromeClearancePx = launch.topChromeClearancePx,
                            )
                            val curBottom = lerp(sr.bottom, windowHeightPx, pNow)
                            val insetT = heroFlightSmoothstep01((pNow / 0.35f).coerceIn(0f, 1f))
                            val hInsetPx = lerp(16.dp.toPx(), 0f, insetT)
                            val lineWidth = (size.width - hInsetPx * 2f).coerceAtLeast(0f)
                            if (lineWidth > 1f) {
                                val restSlotAlpha = resolveActiveRestingSlotAlpha()
                                val dividerSlotAlpha = if (restSlotAlpha < 0.99f) {
                                    val veilBlend = computeBottomBandLandingVeilBlend(
                                        progress = pNow,
                                        closing = isClosing,
                                    )
                                    lerp(1f, restSlotAlpha, veilBlend)
                                } else {
                                    1f
                                }
                                // Keep divider alpha 100% steady at resting listRowDividerColor (0 midBoost flash!)
                                // and snap to integer pixels when within 0.75px of rest so 2px lines never shift
                                // between 3-row anti-aliased and 2-row crisp on unmount.
                                val restingBoundaryAlpha = if (isDark) 0.11f else 0.12f
                                val baseBoundaryRgb = if (isDark) Color.White else Color(0xFF3C3C43)
                                val topY = if (kotlin.math.abs(naturalTop - curtainStartTop) <= 0.75f) {
                                    curtainStartTop.roundToInt().toFloat()
                                } else {
                                    naturalTop
                                }
                                if (launch.hasCoverlessTopDivider &&
                                    naturalTop >= clipTop - 0.5f &&
                                    topY >= -strokePx &&
                                    topY <= size.height
                                ) {
                                    drawRect(
                                        color = baseBoundaryRgb.copy(alpha = restingBoundaryAlpha),
                                        topLeft = Offset(hInsetPx, topY),
                                        size = Size(lineWidth, strokePx),
                                    )
                                }
                                val rawBotY = curBottom - strokePx
                                val restBotY = sr.bottom - strokePx
                                val botY = if (kotlin.math.abs(rawBotY - restBotY) <= 0.75f) {
                                    restBotY.roundToInt().toFloat()
                                } else {
                                    rawBotY
                                }
                                if (launch.hasCoverlessBottomDivider && botY >= -strokePx && botY <= size.height) {
                                    drawRect(
                                        color = baseBoundaryRgb.copy(alpha = restingBoundaryAlpha * dividerSlotAlpha),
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
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.UpdatesList)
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
                            if (cW > 2f && cH > 2f) {
                                // Only local Shelf / RecentReading cards with a real cover bitmap (`coverPath != null`)
                                // render BookCoverFrame's 6.dp SpineCreaseBitmapCache; resting covers have zero border rim.
                                val hasRestingBookCover = launch.sourceBookId != null &&
                                    launch.sourceSlotKind != HeroLandingSlotKind.UpdatesList &&
                                    !sourceBookForAmbient?.coverPath.isNullOrBlank()
                                if (hasRestingBookCover) {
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
                                }
                            }
                        }
                    }
                    // Smoothly blend Discovery & Shelf Row-4 / peeking coverless rows into UnifiedBottomDockFadeScrim
                    // and peeking-page dim (`alpha = 0.70f` over exact `canvasBg`) across ~115ms Open / ~150ms Close
                    // so bottom-band cards & coverless rows brighten & re-dim organically with 0.00 RGB snap!
                    if (
                        !isOrbContainerMorph &&
                        !suppressCloseHeroFlight &&
                        (originContainer != null || launch.originRect != Rect.Zero) &&
                        (isCoverlessRowContainerMorph ||
                            launch.landingBottomFadeActive ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.UpdatesList)
                    ) {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val restSlotAlpha = resolveActiveRestingSlotAlpha()
                        if (landingFadeVisuals.landingBottomFadeBrush != null || restSlotAlpha < 0.99f) {
                            val veilBlend = computeBottomBandLandingVeilBlend(
                                progress = pNow,
                                closing = isClosing,
                            )
                            if (veilBlend > 0.003f) {
                                // Coverless rows apply peeking-page dim directly to the row preview alpha
                                // so dark-mode bottom theme glow underneath stays 100% undimmed.
                                if (!isCoverlessRowContainerMorph) {
                                    val peekDimAlpha = ((1f - restSlotAlpha) * veilBlend).coerceIn(0f, 0.85f)
                                    if (peekDimAlpha > 0.003f) {
                                        drawRect(color = canvasBg.copy(alpha = peekDimAlpha))
                                    }
                                }
                                val fadeBrush = landingFadeVisuals.landingBottomFadeBrush
                                if (fadeBrush != null && landingFadeVisuals.landingBottomFadeHeightPx > 1f) {
                                    val scrimTop = (size.height - landingFadeVisuals.landingBottomFadeHeightPx).coerceAtLeast(0f)
                                    drawRect(
                                        brush = fadeBrush,
                                        topLeft = Offset(0f, scrimTop),
                                        size = Size(size.width, (size.height - scrimTop).coerceAtLeast(0f)),
                                        alpha = veilBlend,
                                    )
                                }
                            }
                        }
                    }
                },
        ) {
        val lowerTabBridge = remember(summaryKey) { OnlineDetailLowerTabBridge() }
        OnlineComicDetailCloseFreezeStage(
            originContainer = originContainer,
            suppressCloseHeroFlight = suppressCloseHeroFlight,
            isClosingState = isClosingState,
            canvasBg = canvasBg,
            isPredictiveBackActive = isPredictiveBackActive,
            isOrbContainerMorph = isOrbContainerMorph,
            isCoverlessRowContainerMorph = isCoverlessRowContainerMorph,
            closeEntryReveal = closeEntryReveal,
            heroProgress = heroProgress,
            closeFreezeReadyState = closeFreezeReadyState,
            warmFreezeRequestTick = warmFreezeRequestTick,
            latestFreezeSignature = latestFreezeSignature,
            lazyListState = lazyListState,
            detailTransitionFreezeLayer = detailTransitionFreezeLayer,
            detailTransitionFreezeState = detailTransitionFreezeState,
            layer1Scratch = layer1Scratch,
            layer2Scratch = layer2Scratch,
            resolveCoverBoxState = resolveCoverBoxState,
        ) {
        // ── Layer 1: Full-Screen Detail Canvas with Waterfall-Synced Cover Header (strict sibling of Layer 2 for Vitro backdrop!) ──
        // OnlineComicDetailPage is the Hero destination (not the origin list), so `useHeroPatchFreeze`
        // MUST stay false; otherwise the origin card's cover patch would stamp into Detail's top-left
        // backdrop under the Back orb! Refresh pre-blur once Hero open settles, cover loads, or filter/seed changes.
        val activeDetailWaterfallFilter = readingStyle.activeWaterfallFilter(!isDark)
        val activeDetailTransitionStyle = readingStyle.activeWaterfallTransitionStyle(!isDark)
        val initialDetailPreBlurSig = remember(launch.launchId) {
            intArrayOf(
                if (coverBmp != null) 1 else 0,
                auraPrimary.hashCode(),
                activeDetailWaterfallFilter.ordinal,
                activeDetailTransitionStyle.ordinal,
            )
        }
        LaunchedEffect(
            launch.launchId,
            coverBmp != null,
            auraPrimary,
            activeDetailWaterfallFilter,
            activeDetailTransitionStyle,
        ) {
            val changedSinceFrame0 = (if (coverBmp != null) 1 else 0) != initialDetailPreBlurSig[0] ||
                auraPrimary.hashCode() != initialDetailPreBlurSig[1] ||
                activeDetailWaterfallFilter.ordinal != initialDetailPreBlurSig[2] ||
                activeDetailTransitionStyle.ordinal != initialDetailPreBlurSig[3]
            if (!changedSinceFrame0) return@LaunchedEffect
            if (!heroOpenSettledState.value || heroProgress.value < HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) {
                snapshotFlow {
                    (heroOpenSettledState.value && heroProgress.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD) ||
                        isClosingState.value
                }.first { it }
            }
            if (isClosingState.value) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            detailPreBlurBundle.requestRefresh()
        }
        val tagMenuBackdropActive = activeTagMenuTarget != null ||
            tagMenuPresenting ||
            detailPopoverHost.entries.isNotEmpty() ||
            detailPopoverHost.panelEntries.isNotEmpty()
        val tagAnchorHiddenForBackdrop = tagMenuAnchorVisState.floatValue < 0.5f
        LaunchedEffect(tagMenuBackdropActive, tagAnchorHiddenForBackdrop) {
            if (tagMenuBackdropActive) {
                detailPreBlurBundle.requestRefresh()
            } else {
                retainedTagMenuKey = null
                activeTagMenuEdgeMask = null
                tagMenuAnchorVisState.floatValue = 1f
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .subpageGlassSceneBackdrop(
                    bundle = detailPreBlurBundle,
                    topOnly = !showCollapsedBarTitle && !showShelfSheet && !tagMenuBackdropActive,
                    topOnlyMinBakeIntervalMsProvider = { if (detailTopBreathingActiveState.value) 84L else 28L },
                    fullFrameBakeProvider = { showShelfSheet || tagMenuBackdropActive },
                    useHeroPatchFreeze = false,
                    recordBackingColor = canvasBg,
                    contentDrawsOpaqueBacking = true,
                    recordAndBakeEnabledProvider = {
                        val heroOpenSettled = heroOpenSettledState.value &&
                            heroProgress.value >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                        heroOpenSettled ||
                            !detailPreBlurBundle.preBlur.hasBaked ||
                            showShelfSheet ||
                            tagMenuBackdropActive
                    },
                )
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
                    theme = remember(
                        canvasBg,
                        auraPrimary,
                        auraSecondary,
                        isDark,
                        palette,
                        comicPalette,
                        accent,
                        accentOnGlass,
                        primarySolidBg,
                        ctaInk,
                        chipGlassBg,
                        rimCol,
                    ) {
                        OnlineDetailBodyThemeBundle(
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
                        )
                    },
                    suppressCloseHeroFlight = suppressCloseHeroFlight,
                    isClosing = isClosing,
                    isReaderOpen = isReaderOpen,
                    heroOpenSettledState = heroOpenSettledState,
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
                        activeTagMenuTarget = null
                        val effectiveNs = if (isLightNovel) "__light_novel__" else ns
                        onSearchByTag?.invoke(srcKey, effectiveNs, tag)
                        triggerClose(skipHeroFlight = true)
                    },
                    onTagTapMenu = { _, ns, tag, anchorRect, edgeMask ->
                        val displayTag = if (readingStyle.convertAppTraditionalToSimplified) {
                            com.squartor.reader.data.TraditionalSimplifiedConverter.toSimplified(tag)
                        } else {
                            tag
                        }
                        retainedTagMenuKey = "$ns::$tag"
                        activeTagLiveBounds = anchorRect
                        activeTagMenuEdgeMask = edgeMask
                        detailPreBlurBundle.requestRefresh()
                        activeTagMenuTarget = Triple(tag, displayTag, anchorRect)
                    },
                    hiddenTagKey = retainedTagMenuKey,
                    hiddenTagAlphaProvider = { tagMenuAnchorVisState.floatValue },
                    onHiddenTagBoundsUpdated = { liveRect ->
                        if (activeTagMenuTarget != null || tagMenuPresenting) {
                            activeTagLiveBounds = liveRect
                        }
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
                    commentRepliesMap = commentRepliesMap,
                    onToggleCommentReplies = if (isLightNovel) null else ::toggleCommentReplies,
                    onLoadMoreCommentReplies = if (isLightNovel) null else ::loadMoreCommentReplies,
                    onStartReading = ::startReading,
                    lowerTabBridge = lowerTabBridge,
                )
            }
        }
        }

        // Floating chrome & local VitroPopoverOverlayHost (1:1 mirror of Settings SubPageScaffold!)
        // stay strict siblings of Layer 1's detailBackdrop inside the shared transition freeze wrapper.
        com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur(detailPreBlurBundle) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.squartor.reader.ui.glass.LocalVitroPopoverHost provides detailPopoverHost,
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
        if (mountDetailContent) {
        OnlineDetailFloatingChromeOverlay(
            summaryKey = summaryKey,
            displayTitle = displayTitle,
            displayAuthor = displayAuthor,
            bookId = summary.id,
            topInset = topInset,
            navBottom = navBottom,
            palette = comicPalette,
            effectiveDetailBackdrop = detailBackdrop,
            suspendDetailGlass = suspendDetailGlass,
            showCollapsedBarTitle = showCollapsedBarTitle,
            isClosing = isClosing,
            isPredictiveBackActive = isPredictiveBackActive,
            heroProgressProvider = { heroProgress.value },
            copiedTagToast = copiedTagToast,
            onBackClick = { triggerClose() },
            onBackToTopClick = { scope.launch { lazyListState.animateScrollToItem(0) } },
            hasOriginalWebUrl = originalWebUrl != null,
            onOpenOriginalWebUrl = {
                val targetUrl = originalWebUrl
                if (!targetUrl.isNullOrBlank()) {
                    activeTagMenuTarget = null
                    originalWebOverlayUrl = targetUrl
                    originalWebSessionNonce += 1
                    mountOriginalWebOverlay = true
                    showOriginalWebOverlay = true
                }
            },
            onCopyDetailText = { label, value ->
                runCatching {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("detail_$label", value))
                }
                val preview = if (value.length > 26) "${value.take(26)}…" else value
                copiedTagToast = "已复制$label「$preview」"
            },
            onMoreMenuOpened = { activeTagMenuTarget = null },
            isLightNovel = isLightNovel,
            lowerTabBridge = lowerTabBridge,
            canvasBg = canvasBg,
        )
        val tagMenuTarget = activeTagMenuTarget
        val liveBlockedTags = com.squartor.reader.ui.glass.LocalReadingStyle.current.blockedTags
        LaunchedEffect(lazyListState.isScrollInProgress) {
            if (lazyListState.isScrollInProgress && activeTagMenuTarget != null) {
                activeTagMenuTarget = null
            }
        }
        val tagBubbleActions = remember(tagMenuTarget, liveBlockedTags, isDark, comicPalette) {
            val (rawTag, displayTag, _) = tagMenuTarget ?: return@remember emptyList()
            val isBlockedNow = com.squartor.reader.model.ContentBlockingFilter.isTagBlocked(rawTag, liveBlockedTags)
            listOf(
                com.squartor.reader.ui.glass.LiquidGlassInlineBubbleAction(
                    key = "toggle_block_tag",
                    label = if (isBlockedNow) "取消屏蔽" else "屏蔽",
                    icon = if (isBlockedNow) {
                        com.squartor.reader.ui.icons.SquartorIcons.CheckCircle
                    } else {
                        com.squartor.reader.ui.icons.SquartorIcons.VisibilityOff
                    },
                    tint = if (isBlockedNow) {
                        com.squartor.reader.ui.glass.resolveAppleCrispAccentInk(comicPalette, isDark)
                    } else {
                        com.squartor.reader.ui.theme.SquartorSurfaces.danger(!isDark)
                    },
                    onClick = {
                        val nowBlocked = flipHost?.onToggleBlockedTag?.invoke(rawTag) ?: !isBlockedNow
                        copiedTagToast = if (nowBlocked) "已屏蔽标签「$displayTag」" else "已取消屏蔽「$displayTag」"
                    },
                ),
                com.squartor.reader.ui.glass.LiquidGlassInlineBubbleAction(
                    key = "copy_tag",
                    label = "复制",
                    icon = com.squartor.reader.ui.icons.SquartorIcons.ContentCopy,
                    tint = comicPalette.text,
                    onClick = {
                        runCatching {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    if (isLightNovel) "novel_tag" else "comic_tag",
                                    displayTag,
                                ),
                            )
                        }
                        copiedTagToast = "已复制「$displayTag」"
                    },
                ),
            )
        }
        val lastTagRawRef = remember { arrayOfNulls<String>(1) }
        if (tagMenuTarget != null) {
            lastTagRawRef[0] = tagMenuTarget.first
        } else if (!tagMenuPresenting) {
            lastTagRawRef[0] = null
            activeTagLiveBounds = null
        }
        val tagMenuIsBlocked = remember(tagMenuTarget, tagMenuPresenting, liveBlockedTags) {
            val raw = tagMenuTarget?.first ?: lastTagRawRef[0] ?: return@remember false
            com.squartor.reader.model.ContentBlockingFilter.isTagBlocked(raw, liveBlockedTags)
        }
        val tagAnchorUseWashInk = !isDark && coverBmp != null
        val tagAnchorWash = remember(auraPrimary) {
            com.squartor.reader.ui.glass.computeLightColorWashPalette(auraPrimary)
        }
        val tagAnchorGlassTint = remember(isDark, tagAnchorUseWashInk) {
            when {
                tagAnchorUseWashInk -> Color.White.copy(alpha = 0.17f)
                isDark -> Color.White.copy(alpha = 0.10f)
                else -> Color(0xFFF1F2F6)
            }
        }
        val tagAnchorTextColor = remember(isDark, tagAnchorUseWashInk, tagAnchorWash) {
            when {
                tagAnchorUseWashInk -> tagAnchorWash.inkPrimary
                isDark -> Color.White.copy(alpha = 0.90f)
                else -> Color(0xFF2B303A)
            }
        }
        val tagAnchorTextShadow = remember(isDark, tagAnchorUseWashInk, tagAnchorWash) {
            when {
                tagAnchorUseWashInk -> com.squartor.reader.ui.glass.washLegibleTextShadow(tagAnchorWash, subtle = true)
                isDark -> com.squartor.reader.ui.glass.glassLegibleTextShadow(isLight = false, subtle = true)
                else -> null
            }
        }
        com.squartor.reader.ui.glass.LiquidGlassInlineActionBubble(
            visible = tagMenuTarget != null && !isClosing,
            anchorBoundsInRoot = activeTagLiveBounds ?: tagMenuTarget?.third,
            actions = tagBubbleActions,
            palette = comicPalette,
            title = tagMenuTarget?.second.orEmpty(),
            badgeText = if (tagMenuIsBlocked) "已屏蔽" else null,
            badgeColor = com.squartor.reader.ui.theme.SquartorSurfaces.danger(!isDark),
            anchorTintOverride = tagAnchorGlassTint,
            anchorChipTextColor = tagAnchorTextColor,
            anchorChipTextShadow = tagAnchorTextShadow,
            anchorChipIsBlocked = tagMenuIsBlocked,
            anchorEdgeMask = activeTagMenuEdgeMask,
            backdrop = detailBackdrop,
            isDarkSurface = isDark,
            onPresentingChanged = { tagMenuPresenting = it },
            onAnchorVisibilityChanged = { tagMenuAnchorVisState.floatValue = it },
            onDismiss = { activeTagMenuTarget = null },
        )
        }
        com.squartor.reader.ui.glass.VitroPopoverOverlayHost(
            hostState = detailPopoverHost,
            fallbackBackdrop = detailBackdrop,
        )
        }
        }
        }

        } // close OnlineComicDetailCloseFreezeStage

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
            resolveActiveRestingSlotAlpha = resolveActiveRestingSlotAlpha,
            summary = summary,
            novelSummary = novelSummary,
            existingInShelf = sourceBookForAmbient,
            heroBookId = deterministicHeroBookId,
            heroCoverWidthDp = heroCoverWidthDp,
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
        effectiveDetailBackdrop = detailBackdrop,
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

    // ── Overlay 2: Lazily mount Safari-style in-app original webpage viewer only when tapped (0 Frame-0 cost!) ──
    if (mountOriginalWebOverlay) {
        SafariImmersiveBookWebOverlay(
            visible = showOriginalWebOverlay,
            sessionKey = "${summaryKey}_web_$originalWebSessionNonce",
            bookTitle = displayTitle,
            initialUrl = originalWebOverlayUrl,
            palette = comicPalette,
            zIndex = if (launch.launchedOverReader) {
                com.squartor.reader.ui.theme.SquartorZLayer.ReaderDetailOverlay + 2f
            } else {
                com.squartor.reader.ui.theme.SquartorZLayer.RootModal
            },
            onDismiss = { showOriginalWebOverlay = false },
        )
    }
}

@androidx.compose.runtime.Stable
private class OnlineDetailLandingBottomFadeVisuals(
    val landingBottomFadeHeightPx: Float,
    val landingBottomFadePeakAlpha: Float,
    val landingBottomFadeColor: Color,
    val fallbackMainDockPillRect: Rect,
    val fallbackMiniDockTopPx: Float,
    val landingBottomFadeBrush: Brush?,
)

@Composable
private fun rememberOnlineDetailLandingBottomFadeVisuals(
    landingBottomFadeActive: Boolean,
    useShelfSpec: Boolean,
    miniDockOnly: Boolean,
    isDark: Boolean,
    navBottom: androidx.compose.ui.unit.Dp,
    windowWidthPx: Float,
    windowHeightPx: Float,
    unifiedCanvasBackground: Color,
): OnlineDetailLandingBottomFadeVisuals {
    val density = LocalDensity.current
    val (specColor, specPeak, specExtraDp) = resolveUnifiedBottomDockFadeSpec(
        useShelfSpec = useShelfSpec,
        isLight = !isDark,
        unifiedCanvasBackground = unifiedCanvasBackground,
        miniDockOnly = miniDockOnly,
    )
    val landingBottomFadeHeightPx = if (landingBottomFadeActive) {
        with(density) { (navBottom + specExtraDp.dp).toPx() }
    } else {
        0f
    }
    val landingBottomFadePeakAlpha = if (landingBottomFadeActive) specPeak else 0f
    val landingBottomFadeColor = specColor
    val fallbackMainDockPillRect = remember(windowWidthPx, windowHeightPx, navBottom, density) {
        val marginPx = with(density) { 20.dp.toPx() }
        val barHPx = with(density) { 62.dp.toPx() }
        val orbFootprintPx = with(density) { (58.dp + 10.dp).toPx() }
        val bottomPx = (windowHeightPx - with(density) {
            com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom).toPx()
        }).coerceIn(0f, windowHeightPx)
        Rect(
            left = marginPx,
            top = (bottomPx - barHPx).coerceAtLeast(0f),
            right = (windowWidthPx - marginPx - orbFootprintPx).coerceAtLeast(marginPx + barHPx),
            bottom = bottomPx,
        )
    }
    val fallbackMiniDockTopPx = remember(windowHeightPx, navBottom, density) {
        val miniBarHPx = with(density) { 44.dp.toPx() }
        val bottomPx = (windowHeightPx - with(density) {
            com.squartor.reader.ui.glass.computeMainDockBottomDp(navBottom).toPx()
        }).coerceIn(0f, windowHeightPx)
        (bottomPx - miniBarHPx).coerceAtLeast(0f)
    }
    val landingBottomFadeBrush = remember(
        landingBottomFadeHeightPx,
        landingBottomFadePeakAlpha,
        landingBottomFadeColor,
        windowHeightPx,
        isDark,
    ) {
        if (landingBottomFadeHeightPx > 1f && landingBottomFadePeakAlpha > 0.002f) {
            val positions = if (!isDark) UNIFIED_BOTTOM_FADE_LIGHT_POSITIONS else UNIFIED_BOTTOM_FADE_POSITIONS
            val weights = if (!isDark) UNIFIED_BOTTOM_FADE_LIGHT_WEIGHTS else UNIFIED_BOTTOM_FADE_DARK_WEIGHTS
            val stops = Array(positions.size) { i ->
                positions[i] to landingBottomFadeColor.copy(
                    alpha = (landingBottomFadePeakAlpha * weights[i]).coerceIn(0f, 1f),
                )
            }
            Brush.verticalGradient(
                colorStops = stops,
                startY = (windowHeightPx - landingBottomFadeHeightPx).coerceAtLeast(0f),
                endY = windowHeightPx,
            )
        } else {
            null
        }
    }
    return remember(
        landingBottomFadeHeightPx,
        landingBottomFadePeakAlpha,
        landingBottomFadeColor,
        fallbackMainDockPillRect,
        fallbackMiniDockTopPx,
        landingBottomFadeBrush,
    ) {
        OnlineDetailLandingBottomFadeVisuals(
            landingBottomFadeHeightPx = landingBottomFadeHeightPx,
            landingBottomFadePeakAlpha = landingBottomFadePeakAlpha,
            landingBottomFadeColor = landingBottomFadeColor,
            fallbackMainDockPillRect = fallbackMainDockPillRect,
            fallbackMiniDockTopPx = fallbackMiniDockTopPx,
            landingBottomFadeBrush = landingBottomFadeBrush,
        )
    }
}

/**
 * Validates that a Hero origin cover/container rect is finite, non-degenerate, reasonably sized,
 * and intersects the active viewport — preventing stale or mid-transition off-screen coordinates
 * (e.g. captured while Tab 0 pager overshoot or scroll is settling) from flinging the closing
 * cover wildly across the screen.
 */
internal fun sanitizeDetailOriginRect(
    rect: Rect?,
    windowWidthPx: Float,
    windowHeightPx: Float,
): Rect? {
    if (rect == null || rect == Rect.Zero) return null
    if (!rect.left.isFinite() || !rect.top.isFinite() || !rect.right.isFinite() || !rect.bottom.isFinite()) {
        return null
    }
    val w = rect.width
    val h = rect.height
    val maxW = (windowWidthPx * 1.15f).coerceAtLeast(16f)
    val maxH = (windowHeightPx * 1.15f).coerceAtLeast(16f)
    if (w < 16f || h < 16f || w > maxW || h > maxH) return null
    if (rect.right <= 0f || rect.left >= windowWidthPx || rect.bottom <= 0f || rect.top >= windowHeightPx) {
        return null
    }
    return rect
}
