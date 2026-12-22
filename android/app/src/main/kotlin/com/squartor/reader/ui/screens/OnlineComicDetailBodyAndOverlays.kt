package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.WaterfallCoverBackdropHostState
import com.squartor.reader.ui.glass.WaterfallFixedCoverBackdrop
import com.squartor.reader.ui.glass.WaterfallWaveLiquidGlassCurtain
import com.squartor.reader.ui.glass.rememberWaterfallCoverBackdropHostState
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Stable
internal class OnlineDetailBodyThemeBundle(
    val canvasBg: Color,
    val auraPrimary: Color,
    val auraSecondary: Color,
    val isDark: Boolean,
    val palette: AppPalette,
    val comicPalette: AppPalette,
    val accent: Color,
    val accentOnGlass: Color,
    val primarySolidBg: Color,
    val ctaInk: Color,
    val chipGlassBg: Color,
    val rimCol: Color,
)

@Stable
private class OnlineDetailMainBodyDerived(
    val novelComments: List<VeneraComicComment>,
    val showCommentsTab: Boolean,
    val effectiveLowerTab: Int,
    val rawChapters: List<com.squartor.reader.comic.VeneraComicChapter>,
    val dividerInk: Color,
    val novelSections: List<NovelDirectorySection>,
    val chapterGroups: List<ComicChapterGroup>,
    val safeGroupIdx: Int,
    val chapters: List<com.squartor.reader.comic.VeneraComicChapter>,
    val totalRanges: Int,
    val safeRangeIdx: Int,
    val rangeLabels: List<String>,
    val visibleChapters: List<com.squartor.reader.comic.VeneraComicChapter>,
    val visibleChapterRows: List<List<com.squartor.reader.comic.VeneraComicChapter>>,
    val chapterBodyState: String,
    val chapterIndexLookup: Map<Pair<String, String>, Int>,
    val tileCurrentFill: Color,
    val tileActiveBg: Color,
    val tileActiveBorder: Color,
)

@Composable
private fun rememberOnlineDetailMainBodyDerived(
    loadedDetails: VeneraComicDetails?,
    novelDetails: com.squartor.reader.novel.OnlineNovelDetails?,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    isLightNovel: Boolean,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    sourceSupportsComments: Boolean,
    commentsSupported: Boolean,
    activeLowerTab: Int,
    reverseChapters: Boolean,
    selectedGroupIndex: Int,
    selectedRangeIndex: Int,
    loading: Boolean,
    errorMsg: String?,
    theme: OnlineDetailBodyThemeBundle,
): OnlineDetailMainBodyDerived {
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
    val dividerInk = theme.palette.text.copy(alpha = if (theme.isDark) 0.10f else 0.075f)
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
        if (isLightNovel) emptyList() else visibleChapters.chunked(2)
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
    val tileCurrentFill = remember(theme.isDark, theme.accent) {
        theme.accent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)
    }
    val tileActiveBg = remember(tileCurrentFill, theme.canvasBg) {
        tileCurrentFill.compositeOver(theme.canvasBg)
    }
    val tileActiveBorder = remember(theme.isDark, theme.accent) {
        theme.accent.copy(alpha = if (theme.isDark) 0.56f else 0.42f)
    }
    return OnlineDetailMainBodyDerived(
        novelComments = novelComments,
        showCommentsTab = showCommentsTab,
        effectiveLowerTab = effectiveLowerTab,
        rawChapters = rawChapters,
        dividerInk = dividerInk,
        novelSections = novelSections,
        chapterGroups = chapterGroups,
        safeGroupIdx = safeGroupIdx,
        chapters = chapters,
        totalRanges = totalRanges,
        safeRangeIdx = safeRangeIdx,
        rangeLabels = rangeLabels,
        visibleChapters = visibleChapters,
        visibleChapterRows = visibleChapterRows,
        chapterBodyState = chapterBodyState,
        chapterIndexLookup = chapterIndexLookup,
        tileCurrentFill = tileCurrentFill,
        tileActiveBg = tileActiveBg,
        tileActiveBorder = tileActiveBorder,
    )
}

/**
 * Suppresses the pinned bottom strip of `detail_top_header` (`加入书架` / `▶ 开始阅读` / `章节目录 | 吐槽`)
 * when switching lower tabs while scrolled past the header so `scrollToItem(1, -topVisibleThresholdPx)`
 * never flashes bright header controls behind the translucent Liquid Glass top bar, then smoothly
 * reveals the header over [fadeDistancePx] as the user scrolls back up into the cover section.
 */
internal fun computePinnedDetailTopHeaderAlpha(
    hideBehindTopBar: Boolean,
    dividerBottomInRootPx: Float,
    topVisibleThresholdPx: Float,
    fadeDistancePx: Float,
): Float {
    if (!hideBehindTopBar) return 1f
    val triggerY = topVisibleThresholdPx + 2f
    if (dividerBottomInRootPx <= triggerY) return 0f
    val dist = fadeDistancePx.coerceAtLeast(1f)
    val t = ((dividerBottomInRootPx - triggerY) / dist).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Stable
private class OnlineDetailLowerTabController(
    val lowerBodyAlpha: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val lowerBodyOffsetX: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val liveBodyAlphaState: androidx.compose.runtime.MutableFloatState,
    val liveBodyOffsetXState: androidx.compose.runtime.MutableFloatState,
    val liveBodyOffsetYPxState: androidx.compose.runtime.MutableFloatState,
    val outgoingSkeletonActiveState: androidx.compose.runtime.MutableState<Boolean>,
    val outgoingSkeletonAlphaState: androidx.compose.runtime.MutableFloatState,
    val lowerPagerProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val containerTopInRootPxState: androidx.compose.runtime.MutableFloatState,
    val dividerBottomInRootPxState: androidx.compose.runtime.MutableFloatState,
    val pinLowerTabAtTopState: androidx.compose.runtime.MutableState<Boolean>,
    val hidePinnedTopHeaderBehindBarState: androidx.compose.runtime.MutableState<Boolean>,
    val isShowingDualLowerPanesState: androidx.compose.runtime.State<Boolean>,
    val animateToLowerTab: (Int, Float) -> Unit,
    val lowerContinuousSwipeModifier: Modifier,
)

@Composable
private fun rememberOnlineDetailLowerTabController(
    summaryKey: String,
    lazyListState: androidx.compose.foundation.lazy.LazyListState,
    topVisibleThresholdPx: Float,
    windowWidthPx: Float,
    isLightNovel: Boolean,
    derived: OnlineDetailMainBodyDerived,
    reverseChapters: Boolean,
    detailSettledForComments: Boolean,
    commentsList: List<VeneraComicComment>,
    commentsLoading: Boolean,
    commentsError: String?,
    onSelectLowerTab: (Int) -> Unit,
    onFetchCommentsPage: (Int, Boolean) -> Unit,
    lowerTabBridge: OnlineDetailLowerTabBridge?,
): OnlineDetailLowerTabController {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    val lowerBodyAlpha = remember(summaryKey) { Animatable(1f) }
    val lowerBodyOffsetX = remember(summaryKey) { Animatable(0f) }
    val liveBodyAlphaState = remember(summaryKey) { mutableFloatStateOf(1f) }
    val liveBodyOffsetXState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val liveBodyOffsetYPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val outgoingSkeletonActiveState = remember(summaryKey) { mutableStateOf(false) }
    val outgoingSkeletonAlphaState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val lowerPagerProgress = remember(summaryKey) { Animatable(derived.effectiveLowerTab.toFloat()) }
    var isHorizontalTabDragging by remember(summaryKey) { mutableStateOf(false) }
    var isHorizontalTabAnimating by remember(summaryKey) { mutableStateOf(false) }
    var pagerSettleJob by remember(summaryKey) { mutableStateOf<Job?>(null) }
    val containerTopInRootPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val dividerBottomInRootPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    // Keeps `scrollToItem(1, -topBarClearance)` un-clamped when switching tabs while scrolled past
    // the header even if the target tab (e.g. a 1-volume manga) is shorter than one screen height;
    // clears ONLY once the user has scrolled all the way to the top (`index == 0 && offset <= 2`)
    // where the bottom spacer is 100% offscreen (0.0px jump instead of mid-scroll clamping teleport!).
    val pinLowerTabAtTopState = remember(summaryKey) { mutableStateOf(false) }
    val hidePinnedTopHeaderBehindBarState = remember(summaryKey) { mutableStateOf(false) }
    val pinnedHeaderRevealDistPx = with(density) { 28.dp.toPx() }

    LaunchedEffect(summaryKey, lazyListState) {
        snapshotFlow {
            lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset <= 2
        }
            .distinctUntilChanged()
            .collect { atVeryTop ->
                if (atVeryTop && pinLowerTabAtTopState.value) {
                    pinLowerTabAtTopState.value = false
                }
            }
    }
    LaunchedEffect(summaryKey, lazyListState, topVisibleThresholdPx, pinnedHeaderRevealDistPx) {
        snapshotFlow {
            if (!hidePinnedTopHeaderBehindBarState.value || isHorizontalTabAnimating || isHorizontalTabDragging) {
                false
            } else {
                val revealedByScrollUp = dividerBottomInRootPxState.floatValue >= topVisibleThresholdPx + 2f + pinnedHeaderRevealDistPx
                val scrolledCompletelyPastHeader = lazyListState.firstVisibleItemIndex >= 1 &&
                    lazyListState.layoutInfo.visibleItemsInfo.none { it.index == 0 }
                revealedByScrollUp || scrolledCompletelyPastHeader
            }
        }
            .distinctUntilChanged()
            .collect { shouldClear ->
                if (shouldClear && hidePinnedTopHeaderBehindBarState.value) {
                    hidePinnedTopHeaderBehindBarState.value = false
                }
            }
    }

    val isShowingDualLowerPanesState = remember(summaryKey, derived.showCommentsTab) {
        derivedStateOf {
            derived.showCommentsTab && (
                isHorizontalTabDragging ||
                    isHorizontalTabAnimating ||
                    lowerPagerProgress.value in 0.002f..0.998f
                )
        }
    }

    LaunchedEffect(derived.effectiveLowerTab, derived.showCommentsTab) {
        val target = if (derived.showCommentsTab) derived.effectiveLowerTab.toFloat() else 0f
        if (!isHorizontalTabDragging && !isHorizontalTabAnimating && lowerPagerProgress.value != target) {
            lowerPagerProgress.snapTo(target)
        }
    }

    LaunchedEffect(summaryKey, derived.showCommentsTab, isLightNovel, detailSettledForComments) {
        snapshotFlow { lowerPagerProgress.value > 0.03f }
            .distinctUntilChanged()
            .collect { peekingComments ->
                if (peekingComments &&
                    derived.showCommentsTab &&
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
        arrayOf<Any?>(derived.chapterBodyState, derived.safeGroupIdx, derived.safeRangeIdx, reverseChapters)
    }
    val pendingTransitionTokenState = remember(summaryKey) { mutableIntStateOf(0) }
    val pendingIsSkeletonExitRef = remember(summaryKey) { booleanArrayOf(false) }
    val pendingLoadOnlyFadeRef = remember(summaryKey) { booleanArrayOf(false) }
    val pendingSlidePxRef = remember(summaryKey) { floatArrayOf(0f) }
    val prevBody = prevLowerStateRef[0] as String
    val prevGrp = prevLowerStateRef[1] as Int
    val prevRng = prevLowerStateRef[2] as Int
    val prevRev = prevLowerStateRef[3] as Boolean
    val rangeOrGroupChanged = prevGrp != derived.safeGroupIdx ||
        prevRng != derived.safeRangeIdx ||
        prevRev != reverseChapters
    val loadChanged = prevBody != derived.chapterBodyState
    if (rangeOrGroupChanged || loadChanged) {
        prevLowerStateRef[0] = derived.chapterBodyState
        prevLowerStateRef[1] = derived.safeGroupIdx
        prevLowerStateRef[2] = derived.safeRangeIdx
        prevLowerStateRef[3] = reverseChapters
        val isSkeletonExit = prevBody == "loading" && derived.chapterBodyState != "loading"
        val slidePx = if (rangeOrGroupChanged) {
            val fwd = if (derived.safeGroupIdx != prevGrp) {
                derived.safeGroupIdx >= prevGrp
            } else {
                derived.safeRangeIdx >= prevRng
            }
            (if (fwd) 1f else -1f) * (windowWidthPx * 0.10f)
        } else {
            0f
        }
        // Synchronous Frame-0 prep before draw pass: eliminates 1-frame snap flash and black hole.
        if (isSkeletonExit) {
            liveBodyAlphaState.floatValue = 0f
            liveBodyOffsetYPxState.floatValue = with(density) { 8.dp.toPx() }
            liveBodyOffsetXState.floatValue = 0f
            outgoingSkeletonActiveState.value = true
            outgoingSkeletonAlphaState.floatValue = 1f
        } else if (rangeOrGroupChanged) {
            liveBodyAlphaState.floatValue = 0.25f
            liveBodyOffsetXState.floatValue = slidePx
            liveBodyOffsetYPxState.floatValue = 0f
        } else {
            liveBodyAlphaState.floatValue = 0f
            liveBodyOffsetXState.floatValue = 0f
            liveBodyOffsetYPxState.floatValue = 0f
        }
        pendingIsSkeletonExitRef[0] = isSkeletonExit
        pendingLoadOnlyFadeRef[0] = loadChanged && !rangeOrGroupChanged
        pendingSlidePxRef[0] = slidePx
        pendingTransitionTokenState.intValue += 1
    }
    val transitionToken = pendingTransitionTokenState.intValue
    LaunchedEffect(transitionToken) {
        if (transitionToken == 0) return@LaunchedEffect
        val isSkeletonExit = pendingIsSkeletonExitRef[0]
        val loadOnly = pendingLoadOnlyFadeRef[0]
        val slidePx = pendingSlidePxRef[0]
        if (isSkeletonExit) {
            coroutineScope {
                launch {
                    val skelAnim = Animatable(1f)
                    skelAnim.animateTo(0f, tween(160, easing = FastOutSlowInEasing)) {
                        outgoingSkeletonAlphaState.floatValue = value
                    }
                    outgoingSkeletonAlphaState.floatValue = 0f
                    outgoingSkeletonActiveState.value = false
                }
                launch {
                    delay(30L)
                    val alphaAnim = Animatable(0f)
                    alphaAnim.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) {
                        liveBodyAlphaState.floatValue = value
                    }
                    liveBodyAlphaState.floatValue = 1f
                }
                launch {
                    val yAnim = Animatable(liveBodyOffsetYPxState.floatValue)
                    yAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = 420f,
                            visibilityThreshold = 0.25f,
                        ),
                    ) {
                        liveBodyOffsetYPxState.floatValue = value
                    }
                    liveBodyOffsetYPxState.floatValue = 0f
                }
            }
        } else {
            outgoingSkeletonActiveState.value = false
            outgoingSkeletonAlphaState.floatValue = 0f
            liveBodyOffsetYPxState.floatValue = 0f
            coroutineScope {
                launch {
                    lowerBodyAlpha.snapTo(if (loadOnly) 0f else 0.25f)
                    lowerBodyAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) {
                        liveBodyAlphaState.floatValue = value
                    }
                    liveBodyAlphaState.floatValue = 1f
                }
                if (slidePx != 0f) {
                    launch {
                        lowerBodyOffsetX.snapTo(slidePx)
                        lowerBodyOffsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        ) {
                            liveBodyOffsetXState.floatValue = value
                        }
                        liveBodyOffsetXState.floatValue = 0f
                    }
                } else {
                    lowerBodyOffsetX.snapTo(0f)
                    liveBodyOffsetXState.floatValue = 0f
                }
            }
        }
    }

    val latestShowCommentsTab by rememberUpdatedState(derived.showCommentsTab)
    val latestEffectiveLowerTab by rememberUpdatedState(derived.effectiveLowerTab)
    val latestWindowWidthPx by rememberUpdatedState(windowWidthPx)
    val latestTopVisibleThresholdPx by rememberUpdatedState(topVisibleThresholdPx)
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
            val isScrolledDownNow = lazyListState.firstVisibleItemIndex >= 1 ||
                lazyListState.firstVisibleItemScrollOffset > 2
            if (targetTab != latestEffectiveLowerTab && isScrolledDownNow) {
                pinLowerTabAtTopState.value = true
            }
            pagerSettleJob?.cancel()
            pagerSettleJob = scope.launch {
                isHorizontalTabAnimating = true
                try {
                    val initVelFrac = (-initialVelocityPxPerSec / latestWindowWidthPx.coerceAtLeast(1f))
                        .coerceIn(-6f, 6f)
                    lowerPagerProgress.animateTo(
                        targetValue = targetTab.toFloat(),
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                        initialVelocity = initVelFrac,
                    )
                    if (targetTab != latestEffectiveLowerTab) {
                        val divBottomAtSettle = dividerBottomInRootPxState.floatValue
                        val pastHeaderAtSettle = lazyListState.firstVisibleItemIndex >= 1 ||
                            (divBottomAtSettle > 0f && divBottomAtSettle <= latestTopVisibleThresholdPx + 2f)
                        val scrolledAtSettle = pastHeaderAtSettle || lazyListState.firstVisibleItemScrollOffset > 2
                        if (scrolledAtSettle) {
                            pinLowerTabAtTopState.value = true
                        }
                        if (pastHeaderAtSettle) {
                            hidePinnedTopHeaderBehindBarState.value = true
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
            val divBottom = dividerBottomInRootPxState.floatValue
            lazyListState.firstVisibleItemIndex >= 1 ||
                (divBottom > 0f && divBottom <= topVisibleThresholdPx + 2f)
        }.distinctUntilChanged().collect { offScreen ->
            bridge.tabHeaderOffScreenState.value = offScreen
        }
    }
    SideEffect {
        lowerTabBridge?.let { bridge ->
            bridge.showCommentsTabState.value = derived.showCommentsTab
            bridge.activeTabState.intValue = derived.effectiveLowerTab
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
            val divBottomNow = dividerBottomInRootPxState.floatValue
            if (lazyListState.firstVisibleItemIndex == 0 && divBottomNow > 0f) {
                val dividerLocalY = divBottomNow - containerTopInRootPxState.floatValue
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
                                lazyListState.firstVisibleItemScrollOffset > 2
                            ) {
                                pinLowerTabAtTopState.value = true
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

    return remember(
        lowerBodyAlpha,
        lowerBodyOffsetX,
        liveBodyAlphaState,
        liveBodyOffsetXState,
        liveBodyOffsetYPxState,
        outgoingSkeletonActiveState,
        outgoingSkeletonAlphaState,
        lowerPagerProgress,
        containerTopInRootPxState,
        dividerBottomInRootPxState,
        pinLowerTabAtTopState,
        hidePinnedTopHeaderBehindBarState,
        isShowingDualLowerPanesState,
        animateToLowerTab,
        lowerContinuousSwipeModifier,
    ) {
        OnlineDetailLowerTabController(
            lowerBodyAlpha = lowerBodyAlpha,
            lowerBodyOffsetX = lowerBodyOffsetX,
            liveBodyAlphaState = liveBodyAlphaState,
            liveBodyOffsetXState = liveBodyOffsetXState,
            liveBodyOffsetYPxState = liveBodyOffsetYPxState,
            outgoingSkeletonActiveState = outgoingSkeletonActiveState,
            outgoingSkeletonAlphaState = outgoingSkeletonAlphaState,
            lowerPagerProgress = lowerPagerProgress,
            containerTopInRootPxState = containerTopInRootPxState,
            dividerBottomInRootPxState = dividerBottomInRootPxState,
            pinLowerTabAtTopState = pinLowerTabAtTopState,
            hidePinnedTopHeaderBehindBarState = hidePinnedTopHeaderBehindBarState,
            isShowingDualLowerPanesState = isShowingDualLowerPanesState,
            animateToLowerTab = animateToLowerTab,
            lowerContinuousSwipeModifier = lowerContinuousSwipeModifier,
        )
    }
}

@Composable
private fun OnlineDetailDualLowerPanesOverlay(
    summaryKey: String,
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    isLightNovel: Boolean,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    lazyListState: androidx.compose.foundation.lazy.LazyListState,
    topVisibleThresholdPx: Float,
    windowWidthPx: Float,
    derived: OnlineDetailMainBodyDerived,
    pagerCtrl: OnlineDetailLowerTabController,
    commentAnalysis: OnlineCommentThreadAnalysis,
    loading: Boolean,
    detailSettledForComments: Boolean,
    commentsLoading: Boolean,
    commentsError: String?,
    errorMsg: String?,
    effectiveCurrentChapterIndex: Int?,
    detailContentRevealAlphaState: androidx.compose.runtime.State<Float>,
    theme: OnlineDetailBodyThemeBundle,
) {
    val density = LocalDensity.current
    val divBottom = pagerCtrl.dividerBottomInRootPxState.floatValue
    val overlayTopPx = if (lazyListState.firstVisibleItemIndex == 0 && divBottom > 0f) {
        (divBottom - pagerCtrl.containerTopInRootPxState.floatValue).coerceAtLeast(topVisibleThresholdPx)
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
        if (derived.effectiveLowerTab == 0) {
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
                comicPalette = theme.comicPalette,
                accent = theme.accent,
                accentOnGlass = theme.accentOnGlass,
                dividerInk = derived.dividerInk,
                isDark = theme.isDark,
                modifier = Modifier.graphicsLayer {
                    val p = pagerCtrl.lowerPagerProgress.value.coerceIn(0f, 1f)
                    translationX = (1f - p) * windowWidthPx
                    alpha = detailContentRevealAlphaState.value
                },
            )
        } else {
            OnlineDetailIncomingChaptersPreview(
                isLightNovel = isLightNovel,
                chapterBodyState = derived.chapterBodyState,
                summaryKey = summaryKey,
                chapterGroups = derived.chapterGroups,
                safeGroupIdx = derived.safeGroupIdx,
                totalRanges = derived.totalRanges,
                safeRangeIdx = derived.safeRangeIdx,
                rangeLabels = derived.rangeLabels,
                visibleChapterRows = derived.visibleChapterRows,
                novelSections = derived.novelSections,
                chapterIndexLookup = derived.chapterIndexLookup,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                errorMsg = errorMsg,
                palette = theme.palette,
                canvasBg = theme.canvasBg,
                accent = theme.accent,
                accentOnGlass = theme.accentOnGlass,
                chipGlassBg = theme.chipGlassBg,
                rimCol = theme.rimCol,
                tileCurrentFill = derived.tileCurrentFill,
                tileActiveBg = derived.tileActiveBg,
                tileActiveBorder = derived.tileActiveBorder,
                dividerInk = derived.dividerInk,
                isDark = theme.isDark,
                modifier = Modifier.graphicsLayer {
                    val p = pagerCtrl.lowerPagerProgress.value.coerceIn(0f, 1f)
                    translationX = -p * windowWidthPx
                    alpha = detailContentRevealAlphaState.value
                },
            )
        }
    }
}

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
    theme: OnlineDetailBodyThemeBundle,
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
    val topVisibleThresholdPx = with(density) { (topInset + 54.dp).toPx() }

    val derived = rememberOnlineDetailMainBodyDerived(
        loadedDetails = loadedDetails,
        novelDetails = novelDetails,
        novelSummary = novelSummary,
        isLightNovel = isLightNovel,
        novelRepo = novelRepo,
        sourceSupportsComments = sourceSupportsComments,
        commentsSupported = commentsSupported,
        activeLowerTab = activeLowerTab,
        reverseChapters = reverseChapters,
        selectedGroupIndex = selectedGroupIndex,
        selectedRangeIndex = selectedRangeIndex,
        loading = loading,
        errorMsg = errorMsg,
        theme = theme,
    )

    val pagerCtrl = rememberOnlineDetailLowerTabController(
        summaryKey = summaryKey,
        lazyListState = lazyListState,
        topVisibleThresholdPx = topVisibleThresholdPx,
        windowWidthPx = windowWidthPx,
        isLightNovel = isLightNovel,
        derived = derived,
        reverseChapters = reverseChapters,
        detailSettledForComments = detailSettledForComments,
        commentsList = commentsList,
        commentsLoading = commentsLoading,
        commentsError = commentsError,
        onSelectLowerTab = onSelectLowerTab,
        onFetchCommentsPage = onFetchCommentsPage,
        lowerTabBridge = lowerTabBridge,
    )

    var lastSyncedChapterIdx by remember(summaryKey) { mutableStateOf(effectiveCurrentChapterIndex) }
    LaunchedEffect(effectiveCurrentChapterIndex, derived.chapterGroups.size, reverseChapters) {
        val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
        if (curIdx == lastSyncedChapterIdx) return@LaunchedEffect
        for (gIdx in derived.chapterGroups.indices) {
            val gList = derived.chapterGroups[gIdx].chapters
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

    LaunchedEffect(
        isReaderOpen,
        effectiveCurrentChapterIndex,
        derived.safeGroupIdx,
        derived.safeRangeIdx,
        lastLaunchedFromChapterTile,
        derived.visibleChapters.size,
    ) {
        if (!isReaderOpen || !lastLaunchedFromChapterTile) return@LaunchedEffect
        val curIdx = effectiveCurrentChapterIndex ?: return@LaunchedEffect
        val posInVisible = derived.visibleChapters.indexOfFirst { it.index == curIdx }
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
        visibleChapters = derived.visibleChapters,
        chapterIndexLookup = derived.chapterIndexLookup,
        chapterTileBoundsMap = chapterTileBoundsMap,
        topVisibleThresholdPx = topVisibleThresholdPx,
        windowHeightPx = windowHeightPx,
        accent = theme.accent,
        accentOnGlass = theme.accentOnGlass,
        canvasBg = theme.canvasBg,
        isDark = theme.isDark,
    )

    val activeSourceComments = if (isLightNovel) derived.novelComments else commentsList
    val commentAnalysis = rememberOnlineCommentThreadAnalysis(
        comments = activeSourceComments,
        reverseComments = reverseComments,
    )
    var highlightedCommentIdx by remember(summaryKey, reverseComments, activeSourceComments.size) {
        mutableIntStateOf(-1)
    }

    LaunchedEffect(
        lazyListState,
        derived.effectiveLowerTab,
        isLightNovel,
        commentsPage,
        commentsMaxPage,
        commentsLoading,
        commentsLoadingMore,
        commentsLoadMoreError,
        commentsList.size,
    ) {
        if (derived.effectiveLowerTab != 1 ||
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

    var prevSynopsisExpanded by remember(summaryKey) { mutableStateOf(synopsisExpanded) }
    LaunchedEffect(synopsisExpanded, summaryKey) {
        val wasExpanded = prevSynopsisExpanded
        prevSynopsisExpanded = synopsisExpanded
        if (wasExpanded && !synopsisExpanded) {
            val curIdx = lazyListState.firstVisibleItemIndex
            val curOff = lazyListState.firstVisibleItemScrollOffset
            if (curIdx > 0 || curOff > 2) {
                pagerCtrl.pinLowerTabAtTopState.value = true
                val deepScrollThresholdPx = with(density) { 360.dp.toPx() }.roundToInt()
                if (curIdx > 0 || curOff > deepScrollThresholdPx) {
                    runCatching {
                        lazyListState.animateScrollToItem(index = 0, scrollOffset = 0)
                    }
                }
            }
        }
    }

    val activeLowerPagerOffsetXProvider: () -> Float = {
        val p = if (derived.showCommentsTab) pagerCtrl.lowerPagerProgress.value.coerceIn(0f, 1f) else 0f
        if (derived.effectiveLowerTab == 0) {
            -p * windowWidthPx
        } else {
            (1f - p) * windowWidthPx
        }
    }

    // Calm idle vertical breathing runs ONLY when resting at the top of the page; the moment the
    // user touches or scrolls up, the portrait nails itself rock-steady at the top of the screen.
    val bannerFlowActiveState = remember(lazyListState, heroOpenSettled, isClosing, isReaderOpen) {
        derivedStateOf {
            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                heroOpenSettled &&
                !isClosing &&
                !isReaderOpen &&
                !lazyListState.isScrollInProgress &&
                lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    val windowHeightDp = with(density) { windowHeightPx.toDp() }
    val detailHeaderMetrics = remember(windowHeightDp, topInset, heroCoverWidthDp) {
        computeDetailLayout1HeaderMetrics(
            windowHeightDp = windowHeightDp,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val predictedTopHeaderHeightPx = remember(detailHeaderMetrics, heroCoverWidthDp, density) {
        with(density) {
            (detailHeaderMetrics.coverTopDp + heroCoverWidthDp / 0.71f + 16.dp + 48.dp + 14.dp + 58.dp).toPx()
        }
    }
    val topHeaderHeightPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val fixedBackdropHeightDp = remember(windowHeightDp, detailHeaderMetrics, heroCoverWidthDp) {
        val coverH = heroCoverWidthDp / 0.71f
        val minNeeded = detailHeaderMetrics.coverTopDp + coverH + 132.dp
        maxOf(windowHeightDp * 0.61f, minNeeded)
    }
    val backdropHostState = rememberWaterfallCoverBackdropHostState(
        flowActiveState = bannerFlowActiveState,
    )
    val readingStyle = LocalReadingStyle.current
    val activeWaterfallFilter = readingStyle.activeWaterfallFilter(!theme.isDark)
    val scrollOffsetPxProvider: () -> Float = {
        val topH = topHeaderHeightPxState.floatValue.takeIf { it > 1f } ?: predictedTopHeaderHeightPx
        if (lazyListState.firstVisibleItemIndex == 0) {
            lazyListState.firstVisibleItemScrollOffset.toFloat()
        } else {
            topH
        }
    }
    val waveAnchorPx = with(density) { detailHeaderMetrics.waterfallBackdropHeightDp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.canvasBg)
            .onGloballyPositioned { coords ->
                pagerCtrl.containerTopInRootPxState.floatValue = coords.positionInRoot().y
            }
            .then(pagerCtrl.lowerContinuousSwipeModifier),
    ) {
        // Pinned non-scrolling 0-blur colored-pencil / obsidian-skylight portrait backdrop (z = 0).
        // Stays nailed in place while the user scrolls up and feeds its edge-clamped pre-blurred
        // GraphicsLayer into the scrollable Vitro-parity curved-wave Liquid Glass curtain above it.
        WaterfallFixedCoverBackdrop(
            hostState = backdropHostState,
            coverBitmap = coverBmp,
            seedColor = theme.auraPrimary,
            canvasBg = theme.canvasBg,
            isLight = !theme.isDark,
            filterMode = activeWaterfallFilter,
            waveAnchorY = detailHeaderMetrics.waterfallBackdropHeightDp,
            backdropAlphaProvider = {
                val scrollY = scrollOffsetPxProvider()
                val fadeStart = waveAnchorPx
                val fadeEnd = waveAnchorPx + with(density) { 36.dp.toPx() }
                if (scrollY <= fadeStart) {
                    1f
                } else {
                    (1f - (scrollY - fadeStart) / (fadeEnd - fadeStart).coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(fixedBackdropHeightDp)
                .align(Alignment.TopCenter)
                .clipToBounds(),
        )

        // Solid opaque L0 canvas sheet sliding smoothly upward right below the top header divider
        // (`y = topHeaderHeight - scrollOffset`, where the extended wave dissolve is 100% solid
        // canvasBg) so the pinned top portrait NEVER bleeds behind chapters or comments.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val topH = topHeaderHeightPxState.floatValue.takeIf { it > 1f } ?: predictedTopHeaderHeightPx
                    val scrollY = scrollOffsetPxProvider()
                    val sheetTopY = (topH - scrollY - 1f).coerceIn(0f, size.height)
                    if (sheetTopY < size.height) {
                        drawRect(
                            color = theme.canvasBg,
                            topLeft = Offset(0f, sheetTopY),
                            size = Size(size.width, size.height - sheetTopY),
                        )
                    }
                },
        )

        LazyColumn(
            state = lazyListState,
            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
            contentPadding = PaddingValues(bottom = navBottom + 88.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "detail_top_header") {
                val pinnedHeaderFadeDistPx = with(density) { 28.dp.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = computePinnedDetailTopHeaderAlpha(
                                hideBehindTopBar = pagerCtrl.hidePinnedTopHeaderBehindBarState.value,
                                dividerBottomInRootPx = pagerCtrl.dividerBottomInRootPxState.floatValue,
                                topVisibleThresholdPx = topVisibleThresholdPx,
                                fadeDistancePx = pinnedHeaderFadeDistPx,
                            )
                        },
                ) {
                OnlineComicDetailTopHeaderColumn(
                    summaryKey = summaryKey,
                    heroBookId = deterministicHeroBookId,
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
                    windowHeightDp = windowHeightDp,
                    heroCoverWidthDp = heroCoverWidthDp,
                    canvasBg = theme.canvasBg,
                    auraPrimary = theme.auraPrimary,
                    auraSecondary = theme.auraSecondary,
                    isDark = theme.isDark,
                    palette = theme.palette,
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
                    chipGlassBg = theme.chipGlassBg,
                    rimCol = theme.rimCol,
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
                    accentOnGlass = theme.accentOnGlass,
                    primarySolidBg = theme.primarySolidBg,
                    showCommentsTab = derived.showCommentsTab,
                    lowerPagerProgressProvider = { pagerCtrl.lowerPagerProgress.value },
                    rawChaptersCount = derived.rawChapters.size,
                    chaptersCount = derived.chapters.size,
                    reverseChapters = reverseChapters,
                    reverseComments = reverseComments,
                    accent = theme.accent,
                    dividerInk = derived.dividerInk,
                    onDividerBottomInRootChanged = { pagerCtrl.dividerBottomInRootPxState.floatValue = it },
                    onSelectLowerTab = { targetTab -> pagerCtrl.animateToLowerTab(targetTab, 0f) },
                    onToggleSortForTab = { tab ->
                        if (tab == 0) {
                            onReverseChaptersChange(!reverseChapters)
                            onSelectedRangeIndexChange(0)
                        } else {
                            onReverseCommentsChange(!reverseComments)
                        }
                    },
                    backdropHostState = backdropHostState,
                    scrollOffsetPxProvider = scrollOffsetPxProvider,
                    onTopHeaderHeightPxChanged = { topHeaderHeightPxState.floatValue = it },
                )
                }
            }

            onlineDetailLowerBodyItems(
                effectiveLowerTab = derived.effectiveLowerTab,
                chapterBodyState = derived.chapterBodyState,
                isLightNovel = isLightNovel,
                summaryKey = summaryKey,
                sourceKey = summary.sourceKey,
                repo = repo,
                novelRepo = novelRepo,
                novelSourceUrl = novelSummary?.sourceUrl,
                novelDetails = novelDetails,
                novelSections = derived.novelSections,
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
                chapterGroups = derived.chapterGroups,
                totalRanges = derived.totalRanges,
                rangeLabels = derived.rangeLabels,
                expandedNovelSectionIds = expandedNovelSectionIds,
                everExpandedNovelSectionIds = everExpandedNovelSectionIds,
                onToggleNovelSectionExpanded = onToggleNovelSectionExpanded,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                actionBusy = actionBusy,
                visibleChapterRows = derived.visibleChapterRows,
                safeGroupIdx = derived.safeGroupIdx,
                safeRangeIdx = derived.safeRangeIdx,
                chapterIndexLookup = derived.chapterIndexLookup,
                chapterTileBoundsMap = chapterTileBoundsMap,
                heroAnnotationSlotAlpha = heroAnnotationSlotAlpha,
                lowerPagerOffsetXProvider = activeLowerPagerOffsetXProvider,
                lowerRevealAlphaProvider = { detailContentRevealAlphaState.value },
                lowerBodyAlphaProvider = { pagerCtrl.liveBodyAlphaState.floatValue * detailContentRevealAlphaState.value },
                lowerBodyOffsetXProvider = { activeLowerPagerOffsetXProvider() + pagerCtrl.liveBodyOffsetXState.floatValue },
                lowerBodyOffsetYProvider = { pagerCtrl.liveBodyOffsetYPxState.floatValue },
                palette = theme.palette,
                comicPalette = theme.comicPalette,
                canvasBg = theme.canvasBg,
                accent = theme.accent,
                accentOnGlass = theme.accentOnGlass,
                ctaInk = theme.ctaInk,
                chipGlassBg = theme.chipGlassBg,
                rimCol = theme.rimCol,
                tileCurrentFill = derived.tileCurrentFill,
                tileActiveBg = derived.tileActiveBg,
                tileActiveBorder = derived.tileActiveBorder,
                dividerInk = derived.dividerInk,
                isDark = theme.isDark,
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
            if (pagerCtrl.pinLowerTabAtTopState.value) {
                item(key = "lower_scroll_pin_fill") {
                    androidx.compose.foundation.layout.Spacer(
                        modifier = Modifier.height(with(density) { windowHeightPx.toDp() }),
                    )
                }
            }
        }

        if (pagerCtrl.outgoingSkeletonActiveState.value &&
            derived.effectiveLowerTab == 0 &&
            !pagerCtrl.isShowingDualLowerPanesState.value
        ) {
            val divBottom = pagerCtrl.dividerBottomInRootPxState.floatValue
            val overlayTopPx = if (lazyListState.firstVisibleItemIndex == 0 && divBottom > 0f) {
                (divBottom - pagerCtrl.containerTopInRootPxState.floatValue).coerceAtLeast(topVisibleThresholdPx)
            } else {
                topVisibleThresholdPx
            }
            val overlayTopDp = with(density) { overlayTopPx.toDp() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = overlayTopDp)
                    .clipToBounds()
                    .graphicsLayer {
                        alpha = pagerCtrl.outgoingSkeletonAlphaState.floatValue * detailContentRevealAlphaState.value
                        translationX = activeLowerPagerOffsetXProvider()
                    },
            ) {
                if (isLightNovel) {
                    OnlineNovelDirectoryShimmerList(
                        palette = theme.palette,
                        dividerColor = derived.dividerInk,
                        animateShimmer = false,
                    )
                } else {
                    OnlineComicChapterShimmerGrid(
                        isDark = theme.isDark,
                        dividerColor = derived.dividerInk,
                        animateShimmer = false,
                    )
                }
            }
        }

        if (pagerCtrl.isShowingDualLowerPanesState.value) {
            OnlineDetailDualLowerPanesOverlay(
                summaryKey = summaryKey,
                summary = summary,
                novelSummary = novelSummary,
                isLightNovel = isLightNovel,
                repo = repo,
                novelRepo = novelRepo,
                lazyListState = lazyListState,
                topVisibleThresholdPx = topVisibleThresholdPx,
                windowWidthPx = windowWidthPx,
                derived = derived,
                pagerCtrl = pagerCtrl,
                commentAnalysis = commentAnalysis,
                loading = loading,
                detailSettledForComments = detailSettledForComments,
                commentsLoading = commentsLoading,
                commentsError = commentsError,
                errorMsg = errorMsg,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                detailContentRevealAlphaState = detailContentRevealAlphaState,
                theme = theme,
            )
        }
    }
}

@Composable
internal fun OnlineComicDetailTopHeaderColumn(
    summaryKey: String,
    heroBookId: String = summaryKey,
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
    windowHeightDp: androidx.compose.ui.unit.Dp,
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
    @Suppress("UNUSED_PARAMETER") rimCol: Color,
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
    backdropHostState: WaterfallCoverBackdropHostState,
    scrollOffsetPxProvider: () -> Float,
    onTopHeaderHeightPxChanged: (Float) -> Unit,
) {
    val headerMetrics = remember(windowHeightDp, topInset, heroCoverWidthDp) {
        computeDetailLayout1HeaderMetrics(
            windowHeightDp = windowHeightDp,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val ctaTopDp = headerMetrics.coverTopDp + heroCoverWidthDp / 0.71f + 16.dp
    val ctaBottomDp = ctaTopDp + 48.dp
    // Anchor the ~136dp ReadingNow-style OKLAB dissolve runway strictly to the CTA row so the
    // jewel glass cradles the Bookmark Orb & CTA pill evenly and blooms softly into pure canvasBg
    // by the chapter tab hairline — unaffected when a Light Novel expands a multi-line synopsis!
    val meltStartYDp = ctaTopDp - 14.dp
    val floorEndYDp = ctaBottomDp + 74.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.height > 0) {
                    onTopHeaderHeightPxChanged(coords.size.height.toFloat())
                }
            }
            .clipToBounds(),
    ) {
        WaterfallWaveLiquidGlassCurtain(
            hostState = backdropHostState,
            seedColor = auraPrimary,
            canvasBg = canvasBg,
            isLight = !isDark,
            palette = palette,
            waveAnchorY = headerMetrics.waterfallBackdropHeightDp,
            meltStartY = meltStartYDp,
            floorEndY = floorEndYDp,
            scrollOffsetPxProvider = scrollOffsetPxProvider,
            modifier = Modifier
                .matchParentSize()
                .clipToBounds(),
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            OnlineDetailHeroCoverSection(
                summaryKey = summaryKey,
                heroBookId = heroBookId,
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
                windowHeightDp = windowHeightDp,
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
                taggedItems = taggedItems,
                chipGlassBg = chipGlassBg,
                onTagCopied = onTagCopied,
                onComicTagClicked = onComicTagClicked,
                inShelf = inShelf,
                actionBusy = actionBusy,
                pendingAutoStartReading = pendingAutoStartReading,
                effectiveCurrentChapterIndex = effectiveCurrentChapterIndex,
                resumeChapterTitle = resumeChapterTitle,
                onOpenShelfSheet = onOpenShelfSheet,
                onStartReadingClick = onStartReadingClick,
                accentOnGlass = accentOnGlass,
                primarySolidBg = primarySolidBg,
            )

            OnlineDetailSynopsisSection(
                loadedDetails = loadedDetails,
                synopsisExpanded = synopsisExpanded,
                onToggleSynopsis = onToggleSynopsis,
                palette = palette,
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
    resolveActiveRestingSlotAlpha: () -> Float = { 1f },
    summary: VeneraComicSummary,
    novelSummary: com.squartor.reader.novel.OnlineNovelSummary?,
    existingInShelf: BookEntry?,
    heroBookId: String = existingInShelf?.id ?: "",
    heroCoverWidthDp: androidx.compose.ui.unit.Dp = 148.dp,
    palette: AppPalette,
    launch: ActiveOnlineComicLaunch,
    matchedOrbIconInk: Color,
) {
    val density = LocalDensity.current
    val t2sEnabled = com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified
    val isLightNovel = novelSummary != null || existingInShelf?.format == com.squartor.reader.model.BookFormat.webNovel
    val detailFormatLabel = remember(isLightNovel, summary.sourceName) {
        resolveOnlineTypographicFormatEyebrow(
            isLightNovel = isLightNovel,
            sourceName = summary.sourceName,
        )
    }
    val restingLibrarySlotCoverless = launch.sourceBookId != null &&
        existingInShelf != null &&
        existingInShelf.coverPath.isNullOrBlank()
    val loadedOverlayCover = if (restingLibrarySlotCoverless) {
        null
    } else {
        coverBmp?.takeIf { !it.isRecycled }
    }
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
                    alignment = if (launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
                        androidx.compose.ui.BiasAlignment(0f, -0.64f)
                    } else {
                        Alignment.Center
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val isStatsPosterSlot = launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile
                val statsPosterTypoBitmap = remember(
                    isStatsPosterSlot,
                    existingInShelf?.id,
                    existingInShelf?.title,
                    existingInShelf?.author,
                    existingInShelf?.format,
                    palette.primary,
                    t2sEnabled,
                ) {
                    if (isStatsPosterSlot && existingInShelf != null) {
                        StatsTypographicCoverCache.getOrCreate(
                            book = existingInShelf,
                            palette = palette,
                            convertToSimplified = t2sEnabled,
                        )
                    } else {
                        null
                    }
                }
                if (statsPosterTypoBitmap != null) {
                    // Stats Poster Wall -> Online Detail coverless Hero flight:
                    // Start 100% pixel-identical to StatsTypographicCoverCache (0px jump on launch/landing),
                    // and crossfade smoothly mid-flight into the exact Online Detail cover typography!
                    val detailCoverHDp = heroCoverWidthDp / 0.71f
                    val detailBaseWPx = with(density) { heroCoverWidthDp.toPx().coerceAtLeast(1f) }
                    val detailBaseHPx = with(density) { detailCoverHDp.toPx().coerceAtLeast(1f) }
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = statsPosterTypoBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = androidx.compose.ui.BiasAlignment(0f, -0.64f),
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = ((heroProgress.value - 0.18f) / 0.56f).coerceIn(0f, 1f)
                                    val smooth = p * p * (3f - 2f * p)
                                    alpha = smooth
                                    compositingStrategy = if (smooth in 0.001f..0.999f) {
                                        androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    } else {
                                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                                    }
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = heroCoverWidthDp, height = detailCoverHDp)
                                    .graphicsLayer {
                                        scaleX = (fitW / detailBaseWPx).coerceAtLeast(0.1f)
                                        scaleY = (fitH / detailBaseHPx).coerceAtLeast(0.1f)
                                    },
                            ) {
                                UnifiedTypographicBookCover(
                                    title = existingInShelf?.title ?: novelSummary?.title ?: summary.title,
                                    author = existingInShelf?.author ?: novelSummary?.author ?: summary.subtitle,
                                    palette = palette,
                                    isCompact = false,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 4,
                                    contentPadding = 12.dp,
                                    formatLabel = detailFormatLabel,
                                    bookId = heroBookId,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                } else {
                    // Match source slot's exact resting dp dimensions & typography 1:1 (Shelf BookCover /
                    // BookCoverView / OnlineBrowseCards / OnlineBrowseListRows / OnlineDetail) so title
                    // lines, font size, and format eyebrow (`| LIGHT NOVEL`) NEVER jump on open or close.
                    val startRect = resolveLiveStartRect()
                    val slotBaseWDp = with(density) { startRect.width.coerceAtLeast(48f).toDp() }
                    val slotBaseHDp = with(density) { startRect.height.coerceAtLeast(64f).toDp() }
                    val baseCoverWPx = with(density) { slotBaseWDp.toPx().coerceAtLeast(1f) }
                    val baseCoverHPx = with(density) { slotBaseHDp.toPx().coerceAtLeast(1f) }
                    val isDetailCoverSlot = launch.sourceSlotKind == HeroLandingSlotKind.ComicDetailCover
                    val isLibraryBookCoverSlot = !isDetailCoverSlot && (
                        launch.sourceBookId != null ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ShelfGrid3 ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowHero ||
                            launch.sourceSlotKind == HeroLandingSlotKind.ReadingNowRecent ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingGrid ||
                            launch.sourceSlotKind == HeroLandingSlotKind.RecentReadingList ||
                            launch.sourceSlotKind == HeroLandingSlotKind.SeriesGrid ||
                            launch.sourceSlotKind == HeroLandingSlotKind.SeriesList
                        )
                    val isCompactBookCover = slotBaseWDp < 72.dp || slotBaseHDp < 96.dp
                    val isOnlineListSlot = !isLibraryBookCoverSlot &&
                        launch.sourceSlotKind == HeroLandingSlotKind.ShelfList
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
                            val shelfBookForFlight = if (isLibraryBookCoverSlot) existingInShelf else null
                            if (shelfBookForFlight != null) {
                                TypographicCoverPlaceholder(
                                    book = shelfBookForFlight,
                                    palette = palette,
                                    isCompact = isCompactBookCover,
                                    isLarge = false,
                                )
                            } else {
                                val typoCompact = isLibraryBookCoverSlot && isCompactBookCover
                                val typoFontSize = when {
                                    isDetailCoverSlot -> 14.sp
                                    isLibraryBookCoverSlot -> if (typoCompact) 10.sp else 12.sp
                                    isOnlineListSlot -> 11.5.sp
                                    else -> 11.5.sp
                                }
                                val typoLineHeight = when {
                                    isDetailCoverSlot -> 19.sp
                                    isLibraryBookCoverSlot -> if (typoCompact) 13.5.sp else 16.sp
                                    isOnlineListSlot -> 16.sp
                                    else -> 16.sp
                                }
                                val typoMaxLines = when {
                                    isDetailCoverSlot -> 4
                                    isLibraryBookCoverSlot -> if (typoCompact) 2 else 3
                                    else -> 3
                                }
                                val typoPadding = when {
                                    isDetailCoverSlot -> 12.dp
                                    isLibraryBookCoverSlot -> if (typoCompact) 6.dp else 9.dp
                                    else -> 8.dp
                                }
                                UnifiedTypographicBookCover(
                                    title = existingInShelf?.title ?: novelSummary?.title ?: summary.title,
                                    author = existingInShelf?.author ?: novelSummary?.author ?: summary.subtitle,
                                    palette = palette,
                                    isCompact = typoCompact,
                                    fontSize = typoFontSize,
                                    lineHeight = typoLineHeight,
                                    maxLines = typoMaxLines,
                                    contentPadding = typoPadding,
                                    formatLabel = if (isDetailCoverSlot || isLibraryBookCoverSlot) detailFormatLabel else "",
                                    bookId = heroBookId,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
        // Smooth 1:1 Stats focused-card chrome crossfade (dark vignette, HUD text/buttons, and 2dp white /
        // 1dp dark border) synced directly with `heroProgress` so nothing abruptly vanishes on open or pops on close!
        if (launch.sourceSlotKind == HeroLandingSlotKind.StatsPosterTile) {
            val statsChrome = launch.statsChromeSnapshot
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (chromeAlpha <= 0.003f) return@drawBehind
                        resolveCoverBoxState(coverDrawScratch)
                        val leftF = coverDrawScratch[HeroGeo.CARD_LEFT]
                        val topF = coverDrawScratch[HeroGeo.CARD_TOP]
                        val wF = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                        val hF = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                        val bottomF = topF + hF
                        val rad = kotlin.math.hypot(wF, hF) * 0.56f
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to Color.Transparent,
                                0.48f to Color(0xFF05060B).copy(alpha = 0.04f * chromeAlpha),
                                0.76f to Color(0xFF05060B).copy(alpha = 0.22f * chromeAlpha),
                                1.00f to Color(0xFF05060B).copy(alpha = 0.44f * chromeAlpha),
                                center = androidx.compose.ui.geometry.Offset(leftF + wF * 0.5f, topF + hF * 0.44f),
                                radius = rad.coerceAtLeast(1f),
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF),
                            size = androidx.compose.ui.geometry.Size(wF, hF),
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color(0xFF05060B).copy(alpha = 0.26f * chromeAlpha),
                                1.0f to Color.Transparent,
                                startY = topF,
                                endY = topF + hF * 0.20f,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF),
                            size = androidx.compose.ui.geometry.Size(wF, hF * 0.20f),
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.44f to Color(0xFF05060B).copy(alpha = 0.28f * chromeAlpha),
                                1.00f to Color(0xFF05060B).copy(alpha = 0.66f * chromeAlpha),
                                startY = topF + hF * 0.52f,
                                endY = bottomF,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF, topF + hF * 0.52f),
                            size = androidx.compose.ui.geometry.Size(wF, hF * 0.48f),
                        )
                    },
            )
            if (statsChrome != null) {
                val baseW = statsChrome.targetWidthPx.coerceAtLeast(32f)
                val baseH = statsChrome.targetHeightPx.coerceAtLeast(32f)
                Box(
                    modifier = Modifier
                        .size(
                            width = with(density) { baseW.toDp() },
                            height = with(density) { baseH.toDp() },
                        )
                        .graphicsLayer {
                            val pNow = heroProgress.value.coerceIn(0f, 1f)
                            val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                                p = pNow,
                                closing = isClosing,
                            )
                            if (chromeAlpha <= 0.003f) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            alpha = chromeAlpha
                            compositingStrategy = if (chromeAlpha < 0.999f) {
                                androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                            } else {
                                androidx.compose.ui.graphics.CompositingStrategy.Auto
                            }
                            resolveCoverBoxState(coverDrawScratch)
                            val cardLeft = coverDrawScratch[HeroGeo.CARD_LEFT]
                            val cardTop = coverDrawScratch[HeroGeo.CARD_TOP]
                            val cardW = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                            val cardH = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                            scaleX = (cardW / baseW).coerceIn(0.2f, 2.5f)
                            scaleY = (cardH / baseH).coerceIn(0.2f, 2.5f)
                            translationX = (cardLeft + cardW * 0.5f) - baseW * 0.5f
                            translationY = (cardTop + cardH * 0.5f) - baseH * 0.5f
                        }
                        .padding(16.dp),
                ) {
                    StatsFocusedCardHudOverlayContent(
                        badgeLabel = statsChrome.badgeLabel,
                        title = statsChrome.title,
                        author = statsChrome.author,
                        durationLabel = statsChrome.durationLabel,
                        progressPercent = statsChrome.progressPercent,
                        progressFraction = statsChrome.progressFraction,
                        ctaButtonColor = statsChrome.ctaButtonColor,
                        interactive = false,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val pNow = heroProgress.value.coerceIn(0f, 1f)
                        val chromeAlpha = computeOnlineComicCoverOverlayAlpha(
                            p = pNow,
                            closing = isClosing,
                        )
                        if (chromeAlpha <= 0.003f) return@drawBehind
                        resolveCoverBoxState(coverDrawScratch)
                        val leftF = coverDrawScratch[HeroGeo.CARD_LEFT]
                        val topF = coverDrawScratch[HeroGeo.CARD_TOP]
                        val wF = coverDrawScratch[HeroGeo.CARD_W].coerceAtLeast(1f)
                        val hF = coverDrawScratch[HeroGeo.CARD_H].coerceAtLeast(1f)
                        val fOuter = 2.dp.toPx()
                        val oHalf = fOuter * 0.5f
                        drawRect(
                            color = Color.White.copy(alpha = 0.96f * chromeAlpha),
                            topLeft = androidx.compose.ui.geometry.Offset(leftF + oHalf, topF + oHalf),
                            size = androidx.compose.ui.geometry.Size(
                                (wF - fOuter).coerceAtLeast(1f),
                                (hF - fOuter).coerceAtLeast(1f),
                            ),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = fOuter),
                        )
                    },
            )
        }
    } else if (originContainer != null && !suppressCloseHeroFlight && isCoverlessRowContainerMorph) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val pNow = heroProgress.value.coerceIn(0f, 1f)
                    val basePreviewAlpha = computeCoverlessRowPreviewAlpha(
                        p = pNow,
                        closing = isClosing,
                    )
                    val restSlotAlpha = resolveActiveRestingSlotAlpha()
                    val previewAlpha = if (restSlotAlpha < 0.99f) {
                        val veilBlend = computeBottomBandLandingVeilBlend(
                            progress = pNow,
                            closing = isClosing,
                        )
                        basePreviewAlpha * lerp(1f, restSlotAlpha, veilBlend)
                    } else {
                        basePreviewAlpha
                    }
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
                imageVector = SquartorIcons.AutoStories,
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
    effectiveDetailBackdrop: com.squartor.reader.ui.glass.GlassSceneBackdrop?,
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
