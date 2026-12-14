package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.HERO_GEOMETRY_SIZE
import com.squartor.reader.HeroGeo
import com.squartor.reader.heroFlightSmoothstep01
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
internal fun OnlineComicDetailMainBody(
    summaryKey: String,
    summary: VeneraComicSummary,
    launch: ActiveOnlineComicLaunch,
    loadedDetails: VeneraComicDetails?,
    novelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    isLightNovel: Boolean,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    flipHost: HomeSearchFlipHost?,
    deterministicHeroBookId: String,
    lazyListState: androidx.compose.foundation.lazy.LazyListState,
    coverBmp: Bitmap?,
    initiallyCachedCover: Boolean,
    coverLoadFailed: Boolean,
    displayTitle: String,
    displayAuthor: String,
    displayUpdateTime: String,
    topInset: androidx.compose.ui.unit.Dp,
    navBottom: androidx.compose.ui.unit.Dp,
    heroCoverWidthDp: androidx.compose.ui.unit.Dp,
    windowWidthPx: Float,
    windowHeightPx: Float,
    canvasBg: Color,
    auraPrimary: Color,
    auraSecondary: Color,
    isDark: Boolean,
    palette: AppPalette,
    comicPalette: AppPalette,
    accent: Color,
    accentOnGlass: Color,
    primarySolidBg: Color,
    ctaInk: Color,
    chipGlassBg: Color,
    rimCol: Color,
    powerSave: Boolean,
    suppressCloseHeroFlight: Boolean,
    isClosing: Boolean,
    isReaderOpen: Boolean,
    heroOpenSettled: Boolean,
    heroProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    measuredTargetRectRef: Array<Rect?>,
    readerHeroSlotAlpha: (String) -> Float,
    heroAnnotationSlotAlpha: (String) -> Float,
    detailContentRevealAlphaState: androidx.compose.runtime.State<Float>,
    taggedItems: List<Pair<String, String>>,
    inShelf: Boolean,
    actionBusy: Boolean,
    pendingAutoStartReading: Boolean,
    effectiveCurrentChapterIndex: Int?,
    resumeChapterTitle: String?,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    onOpenShelfSheet: () -> Unit,
    onTagCopied: (String) -> Unit,
    onComicTagClicked: (sourceKey: String, namespace: String, tag: String) -> Unit,
    sourceSupportsComments: Boolean,
    commentsSupported: Boolean,
    activeLowerTab: Int,
    onSelectLowerTab: (Int) -> Unit,
    reverseChapters: Boolean,
    onReverseChaptersChange: (Boolean) -> Unit,
    reverseComments: Boolean,
    onReverseCommentsChange: (Boolean) -> Unit,
    selectedGroupIndex: Int,
    onSelectedGroupIndexChange: (Int) -> Unit,
    selectedRangeIndex: Int,
    onSelectedRangeIndexChange: (Int) -> Unit,
    loading: Boolean,
    errorMsg: String?,
    detailSettledForComments: Boolean,
    commentsList: List<VeneraComicComment>,
    commentsLoading: Boolean,
    commentsLoadingMore: Boolean,
    commentsError: String?,
    commentsLoadMoreError: String?,
    commentsPage: Int,
    commentsMaxPage: Int,
    expandedNovelSectionIds: Set<String>,
    everExpandedNovelSectionIds: Set<String>,
    onToggleNovelSectionExpanded: (String, Boolean) -> Unit,
    lastLaunchedFromChapterTile: Boolean,
    chapterTileBoundsMap: HashMap<Int, Rect>,
    onRetryDetail: () -> Unit,
    onFetchCommentsPage: (Int, Boolean) -> Unit,
    onStartReading: (Int, Rect?, com.squartor.reader.ui.glass.AnnotationHeroCardSpec?) -> Unit,
    lowerTabBridge: OnlineDetailLowerTabBridge? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    val novelComments = novelDetails?.comments.orEmpty()
    val novelSourceSupportsComments = remember(isLightNovel, novelSummary?.sourceUrl, novelRepo) {
        isLightNovel && novelSummary != null && novelRepo?.sourceSupportsComments(novelSummary.sourceUrl) == true
    }
    val showCommentsTab = if (isLightNovel) {
        novelComments.isNotEmpty() || novelSourceSupportsComments
    } else {
        sourceSupportsComments && commentsSupported
    }
    val effectiveLowerTab = if (showCommentsTab) activeLowerTab else 0
    val rawChapters = loadedDetails?.chapters.orEmpty()
    val dividerInk = palette.text.copy(alpha = if (isDark) 0.10f else 0.075f)
    val novelSections = remember(isLightNovel, novelDetails?.chapters, reverseChapters) {
        if (isLightNovel) {
            partitionNovelDirectory(novelDetails?.chapters.orEmpty(), reverseChapters)
        } else {
            emptyList()
        }
    }
    val chapterGroups = remember(isLightNovel, rawChapters) {
        if (isLightNovel) emptyList() else partitionComicChapters(rawChapters)
    }
    val safeGroupIdx = selectedGroupIndex.coerceIn(0, (chapterGroups.size - 1).coerceAtLeast(0))
    val activeGroup = chapterGroups.getOrNull(safeGroupIdx)
    val groupChapters = activeGroup?.chapters.orEmpty()
    val chapters = remember(isLightNovel, groupChapters, reverseChapters) {
        when {
            isLightNovel -> emptyList()
            reverseChapters -> groupChapters.asReversed()
            else -> groupChapters
        }
    }
    val totalRanges = if (chapters.isEmpty()) 0 else ((chapters.size - 1) / CHAPTER_RANGE_SIZE) + 1
    val safeRangeIdx = selectedRangeIndex.coerceIn(0, (totalRanges - 1).coerceAtLeast(0))
    val rangeLabels = remember(isLightNovel, chapters, totalRanges) {
        if (isLightNovel) {
            emptyList()
        } else {
            (0 until totalRanges).map { rIdx ->
                val from = rIdx * CHAPTER_RANGE_SIZE
                val to = min(from + CHAPTER_RANGE_SIZE, chapters.size) - 1
                val firstCh = chapters[from]
                val lastCh = chapters[to]
                val a = compactChapterRangeEndpoint(firstCh.title, firstCh.index)
                val b = compactChapterRangeEndpoint(lastCh.title, lastCh.index)
                if (a == b) a else "$a–$b"
            }
        }
    }
    val visibleChapters = remember(isLightNovel, chapters, safeRangeIdx) {
        if (isLightNovel || chapters.isEmpty()) {
            emptyList()
        } else {
            val from = safeRangeIdx * CHAPTER_RANGE_SIZE
            val to = min(from + CHAPTER_RANGE_SIZE, chapters.size)
            chapters.subList(from, to)
        }
    }
    val visibleChapterRows = remember(isLightNovel, visibleChapters) {
        if (isLightNovel) emptyList() else visibleChapters.chunked(3)
    }
    val chapterBodyState = when {
        loading -> "loading"
        errorMsg != null && loadedDetails == null -> "error"
        if (isLightNovel) novelSections.isEmpty() else visibleChapters.isEmpty() -> "empty"
        else -> "ready"
    }
    val chapterIndexLookup = remember(isLightNovel, loadedDetails) {
        if (isLightNovel) {
            emptyMap()
        } else {
            buildMap<Pair<String, String>, Int>(loadedDetails?.chapters?.size ?: 0) {
                loadedDetails?.chapters?.forEachIndexed { idx, item ->
                    putIfAbsent(item.id to item.title, idx)
                }
            }
        }
    }
    val tileCurrentFill = remember(isDark, accent) {
        accent.copy(alpha = if (isDark) 0.24f else 0.14f)
    }
    val tileActiveBg = remember(tileCurrentFill, canvasBg) {
        tileCurrentFill.compositeOver(canvasBg)
    }
    val tileActiveBorder = remember(isDark, accent) {
        accent.copy(alpha = if (isDark) 0.56f else 0.42f)
    }

    val lowerBodyAlpha = remember(summaryKey) { Animatable(1f) }
    val lowerBodyOffsetX = remember(summaryKey) { Animatable(0f) }
    val lowerPagerProgress = remember(summaryKey) { Animatable(effectiveLowerTab.toFloat()) }
    var isHorizontalTabDragging by remember(summaryKey) { mutableStateOf(false) }
    var isHorizontalTabAnimating by remember(summaryKey) { mutableStateOf(false) }
    var pagerSettleJob by remember(summaryKey) { mutableStateOf<Job?>(null) }
    var containerTopInRootPx by remember(summaryKey) { mutableFloatStateOf(0f) }
    var dividerBottomInRootPx by remember(summaryKey) { mutableFloatStateOf(0f) }
    // Keeps `scrollToItem(1, -topBarClearance)` un-clamped when switching tabs while scrolled past
    // the header even if the target tab (e.g. a 1-volume manga) is shorter than one screen height;
    // clears ONLY once the user has scrolled all the way to the top (`index == 0 && offset <= 2`)
    // where the bottom spacer is 100% offscreen (0.0px jump instead of mid-scroll clamping teleport!).
    var pinLowerTabAtTop by remember(summaryKey) { mutableStateOf(false) }

    LaunchedEffect(summaryKey, lazyListState) {
        snapshotFlow {
            lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset <= 2
        }
            .distinctUntilChanged()
            .collect { atVeryTop ->
                if (atVeryTop && pinLowerTabAtTop) {
                    pinLowerTabAtTop = false
                }
            }
    }

    val isShowingDualLowerPanes by remember(summaryKey, showCommentsTab) {
        derivedStateOf {
            showCommentsTab && (
                isHorizontalTabDragging ||
                    isHorizontalTabAnimating ||
                    lowerPagerProgress.value in 0.002f..0.998f
                )
        }
    }

    LaunchedEffect(effectiveLowerTab, showCommentsTab) {
        val target = if (showCommentsTab) effectiveLowerTab.toFloat() else 0f
        if (!isHorizontalTabDragging && !isHorizontalTabAnimating && lowerPagerProgress.value != target) {
            lowerPagerProgress.snapTo(target)
        }
    }

    LaunchedEffect(summaryKey, showCommentsTab, isLightNovel, detailSettledForComments) {
        snapshotFlow { lowerPagerProgress.value > 0.03f }
            .distinctUntilChanged()
            .collect { peekingComments ->
                if (peekingComments &&
                    showCommentsTab &&
                    !isLightNovel &&
                    detailSettledForComments &&
                    !commentsLoading &&
                    commentsList.isEmpty() &&
                    commentsError == null
                ) {
                    onFetchCommentsPage(1, false)
                }
            }
    }

    val prevLowerStateRef = remember(summaryKey) {
        arrayOf<Any?>(chapterBodyState, safeGroupIdx, safeRangeIdx, reverseChapters)
    }
    LaunchedEffect(chapterBodyState, safeGroupIdx, safeRangeIdx, reverseChapters, powerSave) {
        val prevBody = prevLowerStateRef[0] as String
        val prevGrp = prevLowerStateRef[1] as Int
        val prevRng = prevLowerStateRef[2] as Int
        val prevRev = prevLowerStateRef[3] as Boolean
        prevLowerStateRef[0] = chapterBodyState
        prevLowerStateRef[1] = safeGroupIdx
        prevLowerStateRef[2] = safeRangeIdx
        prevLowerStateRef[3] = reverseChapters
        if (powerSave) {
            lowerBodyAlpha.snapTo(1f)
            lowerBodyOffsetX.snapTo(0f)
            return@LaunchedEffect
        }
        val rangeOrGroupChanged = prevGrp != safeGroupIdx || prevRng != safeRangeIdx || prevRev != reverseChapters
        val loadChanged = prevBody != chapterBodyState
        if (!rangeOrGroupChanged && !loadChanged) return@LaunchedEffect
        val slidePx = if (rangeOrGroupChanged) {
            val fwd = if (safeGroupIdx != prevGrp) safeGroupIdx >= prevGrp else safeRangeIdx >= prevRng
            (if (fwd) 1f else -1f) * (windowWidthPx * 0.10f)
        } else {
            0f
        }
        coroutineScope {
            launch {
                lowerBodyAlpha.snapTo(if (loadChanged && !rangeOrGroupChanged) 0f else 0.25f)
                lowerBodyAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            }
            if (slidePx != 0f) {
                launch {
                    lowerBodyOffsetX.snapTo(slidePx)
                    lowerBodyOffsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                    )
                }
            } else {
                lowerBodyOffsetX.snapTo(0f)
            }
        }
    }

    var lastSyncedChapterIdx by remember(summaryKey) { mutableStateOf(effectiveCurrentChapterIndex) }
    LaunchedEffect(effectiveCurrentChapterIndex, chapterGroups.size, reverseChapters) {
        val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
        if (curIdx == lastSyncedChapterIdx) return@LaunchedEffect
        for (gIdx in chapterGroups.indices) {
            val gList = chapterGroups[gIdx].chapters
            val ordered = if (reverseChapters) gList.asReversed() else gList
            val pos = ordered.indexOfFirst { it.index == curIdx }
            if (pos >= 0) {
                val rIdx = pos / CHAPTER_RANGE_SIZE
                if (selectedGroupIndex != gIdx) {
                    onSelectedGroupIndexChange(gIdx)
                }
                if (selectedRangeIndex != rIdx) {
                    onSelectedRangeIndexChange(rIdx)
                }
                lastSyncedChapterIdx = curIdx
                break
            }
        }
    }

    val topVisibleThresholdPx = with(density) { (topInset + 54.dp).toPx() }
    LaunchedEffect(isReaderOpen, effectiveCurrentChapterIndex, safeGroupIdx, safeRangeIdx, lastLaunchedFromChapterTile, visibleChapters.size) {
        if (!isReaderOpen || !lastLaunchedFromChapterTile) return@LaunchedEffect
        val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
        val posInVisible = visibleChapters.indexOfFirst { it.index == curIdx }
        if (posInVisible < 0) return@LaunchedEffect
        val existingRect = chapterTileBoundsMap[curIdx]
        val offScreen = existingRect == null ||
            existingRect.bottom <= topVisibleThresholdPx + 24f ||
            existingRect.top >= windowHeightPx - 48f
        if (offScreen) {
            val targetRowIndex = (if (!isLightNovel) 2 else 1) + (posInVisible / 3)
            lazyListState.scrollToItem(
                index = targetRowIndex,
                scrollOffset = -(windowHeightPx * 0.48f).roundToInt(),
            )
        }
    }

    OnlineComicDetailChapterCloseRetargetRegistration(
        flipHost = flipHost,
        launchedOverReader = launch.launchedOverReader,
        summaryKey = summaryKey,
        deterministicHeroBookId = deterministicHeroBookId,
        visibleChapters = visibleChapters,
        chapterIndexLookup = chapterIndexLookup,
        chapterTileBoundsMap = chapterTileBoundsMap,
        topVisibleThresholdPx = topVisibleThresholdPx,
        windowHeightPx = windowHeightPx,
        accent = accent,
        accentOnGlass = accentOnGlass,
        canvasBg = canvasBg,
        isDark = isDark,
    )

    val latestShowCommentsTab by rememberUpdatedState(showCommentsTab)
    val latestEffectiveLowerTab by rememberUpdatedState(effectiveLowerTab)
    val latestWindowWidthPx by rememberUpdatedState(windowWidthPx)
    val latestTopVisibleThresholdPx by rememberUpdatedState(topVisibleThresholdPx)
    val latestPowerSave by rememberUpdatedState(powerSave)
    val latestOnSelectLowerTab by rememberUpdatedState(onSelectLowerTab)
    val latestOnFetchCommentsPage by rememberUpdatedState(onFetchCommentsPage)
    val latestIsLightNovel by rememberUpdatedState(isLightNovel)
    val latestDetailSettledForComments by rememberUpdatedState(detailSettledForComments)
    val latestCommentsLoading by rememberUpdatedState(commentsLoading)
    val latestCommentsEmpty by rememberUpdatedState(commentsList.isEmpty())
    val latestCommentsError by rememberUpdatedState(commentsError)

    val animateToLowerTab: (Int, Float) -> Unit = remember(summaryKey, lazyListState) {
        { targetTabRaw, initialVelocityPxPerSec ->
            val targetTab = if (latestShowCommentsTab) targetTabRaw.coerceIn(0, 1) else 0
            if (targetTab == 1 &&
                !latestIsLightNovel &&
                latestDetailSettledForComments &&
                !latestCommentsLoading &&
                latestCommentsEmpty &&
                latestCommentsError == null
            ) {
                latestOnFetchCommentsPage(1, false)
            }
            val isPastTabHeaderNow = lazyListState.firstVisibleItemIndex >= 1 ||
                (dividerBottomInRootPx > 0f && dividerBottomInRootPx <= latestTopVisibleThresholdPx + 2f)
            if (targetTab != latestEffectiveLowerTab && isPastTabHeaderNow) {
                pinLowerTabAtTop = true
            }
            pagerSettleJob?.cancel()
            pagerSettleJob = scope.launch {
                isHorizontalTabAnimating = true
                try {
                    if (latestPowerSave) {
                        lowerPagerProgress.snapTo(targetTab.toFloat())
                    } else {
                        val initVelFrac = (-initialVelocityPxPerSec / latestWindowWidthPx.coerceAtLeast(1f))
                            .coerceIn(-6f, 6f)
                        lowerPagerProgress.animateTo(
                            targetValue = targetTab.toFloat(),
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                            initialVelocity = initVelFrac,
                        )
                    }
                    if (targetTab != latestEffectiveLowerTab) {
                        val pastHeaderAtSettle = lazyListState.firstVisibleItemIndex >= 1 ||
                            (dividerBottomInRootPx > 0f && dividerBottomInRootPx <= latestTopVisibleThresholdPx + 2f)
                        if (pastHeaderAtSettle) {
                            pinLowerTabAtTop = true
                            // Land item 1 cleanly below the floating top bar (matching `overlayTopPx`
                            // during the horizontal slide) so volume filters/chapters never collide
                            // with the status bar or back button and transition with 0.0px vertical shift!
                            lazyListState.scrollToItem(
                                index = 1,
                                scrollOffset = -latestTopVisibleThresholdPx.roundToInt(),
                            )
                        }
                        latestOnSelectLowerTab(targetTab)
                    }
                } finally {
                    isHorizontalTabAnimating = false
                }
            }
        }
    }

    LaunchedEffect(summaryKey, lazyListState, topVisibleThresholdPx, lowerTabBridge) {
        val bridge = lowerTabBridge ?: return@LaunchedEffect
        snapshotFlow {
            lazyListState.firstVisibleItemIndex >= 1 ||
                (dividerBottomInRootPx > 0f && dividerBottomInRootPx <= topVisibleThresholdPx + 2f)
        }.distinctUntilChanged().collect { offScreen ->
            bridge.tabHeaderOffScreenState.value = offScreen
        }
    }
    SideEffect {
        lowerTabBridge?.let { bridge ->
            bridge.showCommentsTabState.value = showCommentsTab
            bridge.progressProvider = { lowerPagerProgress.value }
            bridge.onSelectTab = { targetTab -> animateToLowerTab(targetTab, 0f) }
        }
    }

    val edgeBackGuardPx = with(density) { 22.dp.toPx() }
    val tabHeaderTouchAllowancePx = with(density) { 44.dp.toPx() }
    val lowerContinuousSwipeModifier = Modifier.pointerInput(summaryKey) {
        val touchSlop = viewConfiguration.touchSlop
        val velocityTracker = VelocityTracker()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!latestShowCommentsTab) return@awaitEachGesture
            if (down.position.x < edgeBackGuardPx || down.position.x > size.width - edgeBackGuardPx) {
                return@awaitEachGesture
            }
            if (lazyListState.firstVisibleItemIndex == 0 && dividerBottomInRootPx > 0f) {
                val dividerLocalY = dividerBottomInRootPx - containerTopInRootPx
                if (down.position.y < dividerLocalY - tabHeaderTouchAllowancePx) {
                    return@awaitEachGesture
                }
            }
            val pointerId = down.id
            var totalDx = 0f
            var totalDy = 0f
            var horizontalLocked = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) break
                    if (!horizontalLocked && change.isConsumed) break
                    val d = change.positionChange()
                    totalDx += d.x
                    totalDy += d.y
                    if (!horizontalLocked) {
                        val absX = abs(totalDx)
                        val absY = abs(totalDy)
                        if (absY > touchSlop && absY >= absX) {
                            break
                        }
                        if (absX > touchSlop && absX > absY * 1.12f) {
                            val curP = lowerPagerProgress.value
                            val pushingPastStart = curP <= 0.001f && totalDx > 0f
                            val pushingPastEnd = curP >= 0.999f && totalDx < 0f
                            if (pushingPastStart || pushingPastEnd) {
                                break
                            }
                            horizontalLocked = true
                            if (lazyListState.firstVisibleItemIndex >= 1 ||
                                (dividerBottomInRootPx > 0f && dividerBottomInRootPx <= latestTopVisibleThresholdPx + 2f)
                            ) {
                                pinLowerTabAtTop = true
                            }
                            pagerSettleJob?.cancel()
                            isHorizontalTabAnimating = false
                            isHorizontalTabDragging = true
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            change.consume()
                            val widthPx = latestWindowWidthPx.coerceAtLeast(1f)
                            val initialP = (curP - d.x / widthPx).coerceIn(0f, 1f)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                lowerPagerProgress.snapTo(initialP)
                            }
                        }
                    } else {
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val widthPx = latestWindowWidthPx.coerceAtLeast(1f)
                        val nextP = (lowerPagerProgress.value - d.x / widthPx).coerceIn(0f, 1f)
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            lowerPagerProgress.snapTo(nextP)
                        }
                    }
                }
            } finally {
                if (horizontalLocked) {
                    isHorizontalTabDragging = false
                    val velX = velocityTracker.calculateVelocity().x
                    val curP = lowerPagerProgress.value
                    val baseTab = latestEffectiveLowerTab
                    val targetTab = when {
                        velX < -520f -> 1
                        velX > 520f -> 0
                        baseTab == 0 -> if (curP >= 0.34f) 1 else 0
                        else -> if (curP <= 0.66f) 0 else 1
                    }
                    if (targetTab != baseTab) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    animateToLowerTab(targetTab, velX)
                }
            }
        }
    }

    val activeSourceComments = if (isLightNovel) novelComments else commentsList
    val commentAnalysis = rememberOnlineCommentThreadAnalysis(
        comments = activeSourceComments,
        reverseComments = reverseComments,
    )
    var highlightedCommentIdx by remember(summaryKey, reverseComments, activeSourceComments.size) {
        mutableIntStateOf(-1)
    }

    LaunchedEffect(
        lazyListState,
        effectiveLowerTab,
        isLightNovel,
        commentsPage,
        commentsMaxPage,
        commentsLoading,
        commentsLoadingMore,
        commentsLoadMoreError,
        commentsList.size,
    ) {
        if (effectiveLowerTab != 1 ||
            isLightNovel ||
            commentsLoading ||
            commentsLoadingMore ||
            commentsLoadMoreError != null ||
            commentsPage >= commentsMaxPage ||
            commentsList.isEmpty()
        ) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = lazyListState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= (total - 4).coerceAtLeast(0)
        }.collect { nearEnd ->
            if (nearEnd && !commentsLoading && !commentsLoadingMore && commentsPage < commentsMaxPage) {
                onFetchCommentsPage(commentsPage + 1, true)
            }
        }
    }

    val activeLowerPagerOffsetXProvider: () -> Float = {
        val p = if (showCommentsTab) lowerPagerProgress.value.coerceIn(0f, 1f) else 0f
        if (effectiveLowerTab == 0) {
            -p * windowWidthPx
        } else {
            (1f - p) * windowWidthPx
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                containerTopInRootPx = coords.positionInRoot().y
            }
            .then(lowerContinuousSwipeModifier),
    ) {
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(bottom = navBottom + 88.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "detail_top_header") {
                OnlineComicDetailTopHeaderColumn(
                    summaryKey = summaryKey,
                    summary = summary,
                    loadedDetails = loadedDetails,
                    novelDetails = novelDetails,
                    novelSummary = novelSummary,
                    isLightNovel = isLightNovel,
                    coverBmp = coverBmp,
                    initiallyCachedCover = initiallyCachedCover,
                    coverLoadFailed = coverLoadFailed,
                    displayTitle = displayTitle,
                    displayAuthor = displayAuthor,
                    displayUpdateTime = displayUpdateTime,
                    topInset = topInset,
                    heroCoverWidthDp = heroCoverWidthDp,
                    canvasBg = canvasBg,
                    auraPrimary = auraPrimary,
                    auraSecondary = auraSecondary,
                    isDark = isDark,
                    palette = palette,
                    suppressCloseHeroFlight = suppressCloseHeroFlight,
                    isHeroSettledForMeasure = { !isClosing && heroProgress.value >= 0.999f },
                    onMeasuredTargetRect = { measuredTargetRectRef[0] = it },
                    readerSlotAlphaProvider = {
                        if (launch.launchedOverReader) {
                            1f
                        } else {
                            val readerOnly = flipHost?.readerOnlyHeroSlotAlphaProvider
                            if (readerOnly != null) {
                                readerOnly(deterministicHeroBookId).coerceIn(0f, 1f)
                            } else if (flipHost?.detailHeroBookIdState?.value == deterministicHeroBookId) {
                                1f
                            } else {
                                readerHeroSlotAlpha(deterministicHeroBookId).coerceIn(0f, 1f)
                            }
                        }
                    },
                    detailContentRevealAlphaProvider = { detailContentRevealAlphaState.value },
                    taggedItems = taggedItems,
                    chipGlassBg = chipGlassBg,
                    rimCol = rimCol,
                    onTagCopied = onTagCopied,
                    onComicTagClicked = onComicTagClicked,
                    inShelf = inShelf,
                    actionBusy = actionBusy,
                    pendingAutoStartReading = pendingAutoStartReading,
                    effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                    resumeChapterTitle = resumeChapterTitle,
                    synopsisExpanded = synopsisExpanded,
                    onToggleSynopsis = onToggleSynopsis,
                    onOpenShelfSheet = onOpenShelfSheet,
                    onStartReadingClick = { chIdx -> onStartReading(chIdx, null, null) },
                    powerSave = powerSave,
                    accentOnGlass = accentOnGlass,
                    primarySolidBg = primarySolidBg,
                    showCommentsTab = showCommentsTab,
                    lowerPagerProgressProvider = { lowerPagerProgress.value },
                    rawChaptersCount = rawChapters.size,
                    chaptersCount = chapters.size,
                    reverseChapters = reverseChapters,
                    reverseComments = reverseComments,
                    accent = accent,
                    dividerInk = dividerInk,
                    onDividerBottomInRootChanged = { dividerBottomInRootPx = it },
                    onSelectLowerTab = { targetTab -> animateToLowerTab(targetTab, 0f) },
                    onToggleSortForTab = { tab ->
                        if (tab == 0) {
                            onReverseChaptersChange(!reverseChapters)
                            onSelectedRangeIndexChange(0)
                        } else {
                            onReverseCommentsChange(!reverseComments)
                        }
                    },
                )
            }

            onlineDetailLowerBodyItems(
                effectiveLowerTab = effectiveLowerTab,
                chapterBodyState = chapterBodyState,
                isLightNovel = isLightNovel,
                summaryKey = summaryKey,
                sourceKey = summary.sourceKey,
                repo = repo,
                novelRepo = novelRepo,
                novelSourceUrl = novelSummary?.sourceUrl,
                novelDetails = novelDetails,
                novelSections = novelSections,
                commentAnalysis = commentAnalysis,
                highlightedCommentIdx = highlightedCommentIdx,
                onJumpToParentComment = { targetIdx ->
                    scope.launch {
                        highlightedCommentIdx = targetIdx
                        runCatching {
                            lazyListState.animateScrollToItem(
                                index = 2 + targetIdx,
                                scrollOffset = -(topVisibleThresholdPx + 24f).roundToInt(),
                            )
                        }
                        delay(1300L)
                        if (highlightedCommentIdx == targetIdx) highlightedCommentIdx = -1
                    }
                },
                reverseComments = reverseComments,
                loading = loading,
                detailSettledForComments = detailSettledForComments,
                commentsLoading = commentsLoading,
                commentsLoadingMore = commentsLoadingMore,
                commentsError = commentsError,
                commentsLoadMoreError = commentsLoadMoreError,
                commentsPage = commentsPage,
                commentsMaxPage = commentsMaxPage,
                errorMsg = errorMsg,
                heroOpenSettled = heroOpenSettled,
                reverseChapters = reverseChapters,
                chapterGroups = chapterGroups,
                totalRanges = totalRanges,
                rangeLabels = rangeLabels,
                expandedNovelSectionIds = expandedNovelSectionIds,
                everExpandedNovelSectionIds = everExpandedNovelSectionIds,
                onToggleNovelSectionExpanded = onToggleNovelSectionExpanded,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                actionBusy = actionBusy,
                visibleChapterRows = visibleChapterRows,
                safeGroupIdx = safeGroupIdx,
                safeRangeIdx = safeRangeIdx,
                chapterIndexLookup = chapterIndexLookup,
                chapterTileBoundsMap = chapterTileBoundsMap,
                heroAnnotationSlotAlpha = heroAnnotationSlotAlpha,
                lowerPagerOffsetXProvider = activeLowerPagerOffsetXProvider,
                lowerRevealAlphaProvider = { detailContentRevealAlphaState.value },
                lowerBodyAlphaProvider = { lowerBodyAlpha.value * detailContentRevealAlphaState.value },
                lowerBodyOffsetXProvider = { activeLowerPagerOffsetXProvider() + lowerBodyOffsetX.value },
                palette = palette,
                comicPalette = comicPalette,
                canvasBg = canvasBg,
                accent = accent,
                accentOnGlass = accentOnGlass,
                ctaInk = ctaInk,
                chipGlassBg = chipGlassBg,
                rimCol = rimCol,
                tileCurrentFill = tileCurrentFill,
                tileActiveBg = tileActiveBg,
                tileActiveBorder = tileActiveBorder,
                dividerInk = dividerInk,
                isDark = isDark,
                powerSave = powerSave,
                onSelectGroup = { gIdx ->
                    onSelectedGroupIndexChange(gIdx)
                    onSelectedRangeIndexChange(0)
                },
                onSelectRange = onSelectedRangeIndexChange,
                onRetryDetail = onRetryDetail,
                onRetryComments = { if (!isLightNovel) onFetchCommentsPage(1, false) },
                onLoadMoreComments = { if (!isLightNovel) onFetchCommentsPage(commentsPage + 1, true) },
                onStartReading = onStartReading,
            )
            if (pinLowerTabAtTop) {
                item(key = "lower_scroll_pin_fill") {
                    androidx.compose.foundation.layout.Spacer(
                        modifier = Modifier.height(with(density) { windowHeightPx.toDp() }),
                    )
                }
            }
        }

        if (isShowingDualLowerPanes) {
            val overlayTopPx = if (lazyListState.firstVisibleItemIndex == 0 && dividerBottomInRootPx > 0f) {
                (dividerBottomInRootPx - containerTopInRootPx).coerceAtLeast(topVisibleThresholdPx)
            } else {
                topVisibleThresholdPx
            }
            val overlayTopDp = with(density) { overlayTopPx.toDp() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = overlayTopDp)
                    .clipToBounds(),
            ) {
                if (effectiveLowerTab == 0) {
                    OnlineDetailIncomingCommentsPreview(
                        isLightNovel = isLightNovel,
                        sourceKey = summary.sourceKey,
                        repo = repo,
                        novelRepo = novelRepo,
                        novelSourceUrl = novelSummary?.sourceUrl,
                        commentAnalysis = commentAnalysis,
                        loading = loading,
                        detailSettledForComments = detailSettledForComments,
                        commentsLoading = commentsLoading,
                        commentsError = commentsError,
                        comicPalette = comicPalette,
                        accent = accent,
                        accentOnGlass = accentOnGlass,
                        dividerInk = dividerInk,
                        isDark = isDark,
                        powerSave = powerSave,
                        modifier = Modifier.graphicsLayer {
                            val p = lowerPagerProgress.value.coerceIn(0f, 1f)
                            translationX = (1f - p) * windowWidthPx
                            alpha = detailContentRevealAlphaState.value
                        },
                    )
                } else {
                    OnlineDetailIncomingChaptersPreview(
                        isLightNovel = isLightNovel,
                        chapterBodyState = chapterBodyState,
                        summaryKey = summaryKey,
                        chapterGroups = chapterGroups,
                        safeGroupIdx = safeGroupIdx,
                        totalRanges = totalRanges,
                        safeRangeIdx = safeRangeIdx,
                        rangeLabels = rangeLabels,
                        visibleChapterRows = visibleChapterRows,
                        novelSections = novelSections,
                        chapterIndexLookup = chapterIndexLookup,
                        effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                        errorMsg = errorMsg,
                        palette = palette,
                        canvasBg = canvasBg,
                        accent = accent,
                        accentOnGlass = accentOnGlass,
                        chipGlassBg = chipGlassBg,
                        rimCol = rimCol,
                        tileCurrentFill = tileCurrentFill,
                        tileActiveBg = tileActiveBg,
                        tileActiveBorder = tileActiveBorder,
                        dividerInk = dividerInk,
                        isDark = isDark,
                        powerSave = powerSave,
                        modifier = Modifier.graphicsLayer {
                            val p = lowerPagerProgress.value.coerceIn(0f, 1f)
                            translationX = -p * windowWidthPx
                            alpha = detailContentRevealAlphaState.value
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun OnlineComicDetailTopHeaderColumn(
    summaryKey: String,
    summary: VeneraComicSummary,
    loadedDetails: VeneraComicDetails?,
    novelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    isLightNovel: Boolean,
    coverBmp: Bitmap?,
    initiallyCachedCover: Boolean,
    coverLoadFailed: Boolean,
    displayTitle: String,
    displayAuthor: String,
    displayUpdateTime: String,
    topInset: androidx.compose.ui.unit.Dp,
    heroCoverWidthDp: androidx.compose.ui.unit.Dp,
    canvasBg: Color,
    auraPrimary: Color,
    auraSecondary: Color,
    isDark: Boolean,
    palette: AppPalette,
    suppressCloseHeroFlight: Boolean,
    isHeroSettledForMeasure: () -> Boolean,
    onMeasuredTargetRect: (Rect) -> Unit,
    readerSlotAlphaProvider: () -> Float,
    detailContentRevealAlphaProvider: () -> Float,
    taggedItems: List<Pair<String, String>>,
    chipGlassBg: Color,
    rimCol: Color,
    onTagCopied: (String) -> Unit,
    onComicTagClicked: (sourceKey: String, namespace: String, tag: String) -> Unit,
    inShelf: Boolean,
    actionBusy: Boolean,
    pendingAutoStartReading: Boolean,
    effectiveCurrentChapterIndex: Int?,
    resumeChapterTitle: String?,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    onOpenShelfSheet: () -> Unit,
    onStartReadingClick: (Int) -> Unit,
    powerSave: Boolean,
    accentOnGlass: Color,
    primarySolidBg: Color,
    showCommentsTab: Boolean,
    lowerPagerProgressProvider: () -> Float,
    rawChaptersCount: Int,
    chaptersCount: Int,
    reverseChapters: Boolean,
    reverseComments: Boolean,
    accent: Color,
    dividerInk: Color,
    onDividerBottomInRootChanged: (Float) -> Unit,
    onSelectLowerTab: (Int) -> Unit,
    onToggleSortForTab: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnlineDetailHeroCoverSection(
            summaryKey = summaryKey,
            summary = summary,
            loadedDetails = loadedDetails,
            novelDetails = novelDetails,
            novelSummary = novelSummary,
            isLightNovel = isLightNovel,
            coverBmp = coverBmp,
            initiallyCachedCover = initiallyCachedCover,
            coverLoadFailed = coverLoadFailed,
            displayTitle = displayTitle,
            displayAuthor = displayAuthor,
            displayUpdateTime = displayUpdateTime,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
            canvasBg = canvasBg,
            auraPrimary = auraPrimary,
            auraSecondary = auraSecondary,
            isDark = isDark,
            palette = palette,
            suppressCloseHeroFlight = suppressCloseHeroFlight,
            isHeroSettledForMeasure = isHeroSettledForMeasure,
            onMeasuredTargetRect = onMeasuredTargetRect,
            readerSlotAlphaProvider = readerSlotAlphaProvider,
            detailContentRevealAlphaProvider = detailContentRevealAlphaProvider,
        )

        OnlineDetailTagStripRow(
            taggedItems = taggedItems,
            isLightNovel = isLightNovel,
            sourceKey = summary.sourceKey,
            palette = palette,
            canvasBg = canvasBg,
            chipGlassBg = chipGlassBg,
            rimCol = rimCol,
            detailContentRevealAlphaProvider = detailContentRevealAlphaProvider,
            onTagCopied = onTagCopied,
            onComicTagClicked = onComicTagClicked,
        )

        OnlineDetailActionAndSynopsisSection(
            inShelf = inShelf,
            isLightNovel = isLightNovel,
            loadedDetails = loadedDetails,
            actionBusy = actionBusy,
            pendingAutoStartReading = pendingAutoStartReading,
            effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
            resumeChapterTitle = resumeChapterTitle,
            synopsisExpanded = synopsisExpanded,
            onToggleSynopsis = onToggleSynopsis,
            onOpenShelfSheet = onOpenShelfSheet,
            onStartReadingClick = onStartReadingClick,
            palette = palette,
            isDark = isDark,
            powerSave = powerSave,
            accentOnGlass = accentOnGlass,
            primarySolidBg = primarySolidBg,
            suppressCloseHeroFlight = suppressCloseHeroFlight,
            detailContentRevealAlphaProvider = detailContentRevealAlphaProvider,
        )

        OnlineDetailLowerTabHeader(
            isLightNovel = isLightNovel,
            showCommentsTab = showCommentsTab,
            lowerPagerProgressProvider = lowerPagerProgressProvider,
            rawChaptersCount = rawChaptersCount,
            chaptersCount = chaptersCount,
            reverseChapters = reverseChapters,
            reverseComments = reverseComments,
            palette = palette,
            accent = accent,
            dividerInk = dividerInk,
            isDark = isDark,
            suppressCloseHeroFlight = suppressCloseHeroFlight,
            detailContentRevealAlphaProvider = detailContentRevealAlphaProvider,
            onDividerBottomInRootChanged = onDividerBottomInRootChanged,
            onSelectLowerTab = onSelectLowerTab,
            onToggleSortForTab = onToggleSortForTab,
        )
    }
}

@Composable
internal fun OnlineComicDetailSlotAmbientGlowLayer(
    isGrid3Slot: Boolean,
    sourceBookForAmbient: BookEntry?,
    onlineBrowseGlowAccent: Color? = null,
    isDark: Boolean,
    heroProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    bottomFadeScrimHeightPx: Float = 0f,
    bottomFadeScrimPeakAlpha: Float = 0f,
    restingSlotAlpha: Float = 1f,
) {
    val slotGlowBitmap = remember { ShelfBookGlowBitmapCache.get() }
    val shelfExtractedCoverColor = remember(
        onlineBrowseGlowAccent,
        sourceBookForAmbient?.id,
        sourceBookForAmbient?.coverPath,
        CoverAssetCache.versionTick,
    ) {
        if (onlineBrowseGlowAccent != null) {
            null
        } else {
            sourceBookForAmbient?.let { CoverAssetCache.getExtractedCoverColor(it) }
        }
    }
    val slotChromaticAccent = remember(onlineBrowseGlowAccent, shelfExtractedCoverColor, isDark) {
        onlineBrowseGlowAccent ?: resolveCoverShelfAccent(rawCoverColor = shelfExtractedCoverColor, isLight = !isDark)
    }
    val slotGlowColor = remember(slotChromaticAccent, isDark) {
        slotChromaticAccent ?: if (!isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
    }
    val slotGlowColorFilter = remember(slotGlowColor) { ColorFilter.tint(slotGlowColor) }
    val slotGlowPeakAlpha = if (isGrid3Slot) {
        when {
            slotChromaticAccent != null && !isDark -> 0.15f
            slotChromaticAccent != null -> 0.21f
            !isDark -> 0.08f
            else -> 0.10f
        }
    } else {
        when {
            slotChromaticAccent != null && !isDark -> 0.19f
            slotChromaticAccent != null -> 0.27f
            !isDark -> 0.11f
            else -> 0.14f
        }
    }
    val slotGlowScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(0.78f)
            .drawBehind {
                val pNow = heroProgress.value.coerceIn(0f, 1f)
                val glowFade = (1f - (pNow / 0.24f)).coerceIn(0f, 1f)
                val smoothGlow = glowFade * glowFade * (3f - 2f * glowFade)
                val alpha = slotGlowPeakAlpha * smoothGlow
                if (alpha <= 0.002f) return@drawBehind
                resolveCoverBoxState(slotGlowScratch)
                val left = slotGlowScratch[HeroGeo.HOST_LEFT]
                val top = slotGlowScratch[HeroGeo.HOST_TOP]
                val w = slotGlowScratch[HeroGeo.HOST_W]
                val h = slotGlowScratch[HeroGeo.HOST_H]
                if (w <= 2f || h <= 2f) return@drawBehind
                val glowRadius = h * (if (isGrid3Slot) 0.64f else 0.72f)
                val centerX = left + w * 0.50f
                val centerY = top + h * (if (isGrid3Slot) 0.54f else 0.52f)
                val bottomScrimA = if (bottomFadeScrimHeightPx > 1f && bottomFadeScrimPeakAlpha > 0.002f) {
                    computeUnifiedBottomDockFadeAlphaAtY(
                        yPx = centerY,
                        screenHeightPx = size.height,
                        scrimHeightPx = bottomFadeScrimHeightPx,
                        peakAlpha = bottomFadeScrimPeakAlpha,
                        isLight = !isDark,
                    )
                } else {
                    0f
                }
                val effectiveAlpha = (alpha * restingSlotAlpha.coerceIn(0f, 1f) * (1f - bottomScrimA)).coerceIn(0f, 1f)
                if (effectiveAlpha <= 0.002f) return@drawBehind
                val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = slotGlowBitmap,
                    dstOffset = IntOffset(
                        (centerX - glowRadius).roundToInt(),
                        (centerY - glowRadius).roundToInt(),
                    ),
                    dstSize = IntSize(diameterPx, diameterPx),
                    alpha = effectiveAlpha,
                    colorFilter = slotGlowColorFilter,
                )
            },
    )
}

@Composable
internal fun OnlineComicDetailFlightOverlays(
    originContainer: Rect?,
    suppressCloseHeroFlight: Boolean,
    isCoverlessRowContainerMorph: Boolean,
    isOrbContainerMorph: Boolean,
    coverBmp: Bitmap?,
    fitWidthDp: androidx.compose.ui.unit.Dp,
    fitHeightDp: androidx.compose.ui.unit.Dp,
    fitW: Float,
    fitH: Float,
    isDark: Boolean,
    isClosing: Boolean,
    heroProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    coverDrawScratch: FloatArray,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    resolveLiveStartRect: () -> Rect,
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingInShelf: BookEntry?,
    palette: AppPalette,
    launch: ActiveOnlineComicLaunch,
    matchedOrbIconInk: Color,
) {
    val density = LocalDensity.current
    val loadedOverlayCover = coverBmp?.takeIf { !it.isRecycled }
    val showTypographicCoverFlight = loadedOverlayCover == null &&
        originContainer != null &&
        !suppressCloseHeroFlight &&
        !isCoverlessRowContainerMorph &&
        !isOrbContainerMorph &&
        (novelSummary != null || summary.cover.isBlank())
    if (originContainer != null && !suppressCloseHeroFlight && !isCoverlessRowContainerMorph && !isOrbContainerMorph && (loadedOverlayCover != null || showTypographicCoverFlight)) {
        Box(
            modifier = Modifier
                .size(width = fitWidthDp, height = fitHeightDp)
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val coverAlpha = computeOnlineComicCoverOverlayAlpha(
                        p = pNow,
                        closing = isClosing,
                    )
                    if (coverAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    alpha = coverAlpha
                    compositingStrategy = if (coverAlpha < 0.999f) {
                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                    resolveCoverBoxState(coverDrawScratch)
                    val cardLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                    val cardTop = coverDrawScratch[HeroGeo.CARD_TOP]
                    val cardW = coverDrawScratch[HeroGeo.CARD_W]
                    val cardH = coverDrawScratch[HeroGeo.CARD_H]
                    val coverScale = maxOf(
                        cardW / fitW.coerceAtLeast(1f),
                        cardH / fitH.coerceAtLeast(1f),
                    ).coerceAtLeast(0.05f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    scaleX = coverScale
                    scaleY = coverScale
                    translationX = (cardLeft + cardW * 0.5f) - fitW * 0.5f
                    translationY = (cardTop + cardH * 0.5f) - fitH * 0.5f
                }
                .background(if (isDark) Color(0xFF1F222D) else Color(0xFFE9ECF2)),
        ) {
            if (loadedOverlayCover != null) {
                Image(
                    bitmap = loadedOverlayCover.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Match source slot's exact resting dp dimensions & typography 1:1 (OnlineBrowseCards /
                // OnlineBrowseListRows) so typographic title lines NEVER reflow on exit landing handoff.
                val startRect = resolveLiveStartRect()
                val slotBaseWDp = with(density) { startRect.width.coerceAtLeast(48f).toDp() }
                val slotBaseHDp = with(density) { startRect.height.coerceAtLeast(64f).toDp() }
                val baseCoverWPx = with(density) { slotBaseWDp.toPx().coerceAtLeast(1f) }
                val baseCoverHPx = with(density) { slotBaseHDp.toPx().coerceAtLeast(1f) }
                val useDetailTypography = launch.sourceSlotKind == HeroLandingSlotKind.ComicDetailCover ||
                    launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowHero
                val isCompactRecent = launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowRecent
                val typoFontSize = when {
                    useDetailTypography -> 13.5.sp
                    isCompactRecent -> 11.sp
                    else -> 11.5.sp
                }
                val typoLineHeight = when {
                    useDetailTypography -> 18.5.sp
                    isCompactRecent -> 15.sp
                    else -> 16.sp
                }
                val typoMaxLines = if (useDetailTypography) 4 else 3
                val typoPadding = if (useDetailTypography) 12.dp else 8.dp
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = slotBaseWDp, height = slotBaseHDp)
                            .graphicsLayer {
                                scaleX = (fitW / baseCoverWPx).coerceAtLeast(0.1f)
                                scaleY = (fitH / baseCoverHPx).coerceAtLeast(0.1f)
                            },
                    ) {
                        UnifiedTypographicBookCover(
                            title = existingInShelf?.title ?: novelSummary?.title ?: summary.title,
                            author = existingInShelf?.author ?: novelSummary?.author ?: summary.subtitle,
                            palette = palette,
                            fontSize = typoFontSize,
                            lineHeight = typoLineHeight,
                            maxLines = typoMaxLines,
                            contentPadding = typoPadding,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    } else if (originContainer != null && !suppressCloseHeroFlight && isCoverlessRowContainerMorph) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val previewAlpha = computeCoverlessRowPreviewAlpha(
                        p = pNow,
                        closing = isClosing,
                    )
                    if (previewAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val sr = resolveLiveStartRect()
                    translationX = 0f
                    translationY = lerp(sr.top, 0f, pNow)
                    alpha = previewAlpha
                    compositingStrategy = if (previewAlpha < 0.999f) {
                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                },
        ) {
            OnlineNovelTextOnlyRowPreview(
                summary = summary,
                novelSummary = novelSummary,
                existingBook = existingInShelf,
                palette = palette,
                showSourceBadge = launch.showCoverlessSourceBadge,
                slotHeightDp = launch.coverlessSlotHeightDp,
            )
        }
    } else if (originContainer != null && !suppressCloseHeroFlight && isOrbContainerMorph) {
        val orbIconBoxPx = with(density) { 38.dp.toPx() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val iconAlpha = if (!isClosing) {
                        1f - heroFlightSmoothstep01((pNow / 0.14f).coerceIn(0f, 1f))
                    } else {
                        1f - heroFlightSmoothstep01(((pNow - 0.04f) / 0.24f).coerceIn(0f, 1f))
                    }
                    if (iconAlpha <= 0.003f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    resolveCoverBoxState(coverDrawScratch)
                    val cx = coverDrawScratch[HeroGeo.CARD_LEFT] + coverDrawScratch[HeroGeo.CARD_W] * 0.5f
                    val cy = coverDrawScratch[HeroGeo.CARD_TOP] + coverDrawScratch[HeroGeo.CARD_H] * 0.5f
                    val bloomS = lerp(1f, 1.32f, (pNow / 0.22f).coerceIn(0f, 1f))
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    translationX = cx - orbIconBoxPx * 0.5f
                    translationY = cy - orbIconBoxPx * 0.5f
                    scaleX = bloomS
                    scaleY = bloomS
                    alpha = iconAlpha
                },
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoStories,
                contentDescription = null,
                tint = matchedOrbIconInk,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
internal fun OnlineComicDetailShelfSheetHost(
    summaryKey: String,
    showShelfSheet: Boolean,
    onDismiss: () -> Unit,
    displayTitle: String,
    displayAuthor: String,
    sourceName: String,
    coverBmp: Bitmap?,
    auraPrimary: Color,
    comicPalette: AppPalette,
    effectiveDetailBackdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    libraryBooks: List<BookEntry>,
    availableShelves: List<String>,
    existingInShelf: BookEntry?,
    onCreateShelf: (String) -> Unit,
    isLightNovel: Boolean,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    novelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    summaryDescription: String,
    buildFallbackDetails: () -> VeneraComicDetails,
    onSaveNovelShelves: suspend (com.squartor.reader.novel.OnlineNovelDetails, Boolean, Set<String>) -> BookEntry?,
    onSaveShelves: suspend (VeneraComicDetails, Boolean, Set<String>) -> BookEntry?,
) {
    val scope = rememberCoroutineScope()
    var mountShelfSheet by remember(summaryKey) { mutableStateOf(false) }
    if (showShelfSheet && !mountShelfSheet) {
        mountShelfSheet = true
    }
    if (mountShelfSheet) {
        OnlineComicMultiShelfSheet(
            visible = showShelfSheet,
            onDismiss = onDismiss,
            comicTitle = displayTitle,
            comicMeta = listOfNotNull(
                displayAuthor.takeIf { it.isNotBlank() },
                sourceName.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            coverBitmap = coverBmp,
            auraColor = auraPrimary,
            palette = comicPalette,
            backdrop = effectiveDetailBackdrop,
            libraryBooks = libraryBooks,
            availableShelves = availableShelves,
            existingBook = existingInShelf,
            onCreateShelf = onCreateShelf,
            onConfirm = { includeDefaultShelf, selectedCustomShelves ->
                onDismiss()
                if (isLightNovel && novelSummary != null) {
                    val targetNovel = novelDetails ?: com.squartor.reader.novel.OnlineNovelDetails(
                        summary = novelSummary,
                        tocUrl = novelSummary.bookUrl,
                        chapters = emptyList(),
                        description = summaryDescription,
                        tags = novelSummary.tags,
                        coverUrl = novelSummary.coverUrl,
                    )
                    scope.launch {
                        runCatching {
                            onSaveNovelShelves(targetNovel, includeDefaultShelf, selectedCustomShelves)
                        }
                    }
                } else {
                    val targetDetails = buildFallbackDetails()
                    scope.launch {
                        runCatching {
                            onSaveShelves(targetDetails, includeDefaultShelf, selectedCustomShelves)
                        }
                    }
                }
            },
        )
    }
}
