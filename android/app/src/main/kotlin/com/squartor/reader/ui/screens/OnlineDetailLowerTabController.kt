package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Stable
internal class OnlineDetailLowerTabController(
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
    val pinLowerTabFillHeightPxState: androidx.compose.runtime.MutableFloatState,
    val hidePinnedTopHeaderBehindBarState: androidx.compose.runtime.MutableState<Boolean>,
    val isShowingDualLowerPanesState: androidx.compose.runtime.State<Boolean>,
    val animateToLowerTab: (Int, Float) -> Unit,
    val lowerContinuousSwipeModifier: Modifier,
)

/**
 * Computes the exact bottom filler height needed while [OnlineDetailLowerTabController.pinLowerTabAtTopState]
 * is active so switching tabs while scrolled past the header keeps item 1 pinned below the top bar
 * for short tabs (e.g. 1-volume manga) WITHOUT appending a full-screen blank tail below long tabs
 * (such as comments or multi-chapter directories).
 */
internal fun computeDetailLowerPinFillHeightPx(
    viewportHeightPx: Float,
    topVisibleThresholdPx: Float,
    afterContentPaddingPx: Float,
    hasRealLowerItems: Boolean,
    allRealLowerItemsVisible: Boolean,
    measuredRealLowerContentPx: Float,
): Float {
    if (!viewportHeightPx.isFinite() || viewportHeightPx <= 1f) return 0f
    val targetLowerSpanPx = (viewportHeightPx - topVisibleThresholdPx - afterContentPaddingPx)
        .coerceAtLeast(0f)
    if (!hasRealLowerItems) return targetLowerSpanPx
    if (!allRealLowerItemsVisible) return 0f
    val rawShortfall = targetLowerSpanPx - measuredRealLowerContentPx.coerceAtLeast(0f)
    if (rawShortfall <= 0f) return 0f
    // Add a 4px sub-pixel rounding cushion when filler is required so Compose's LazyColumn scroll
    // bounds never clamp item 1 back up toward item 0 due to fractional dp/px truncation.
    return rawShortfall + 4f
}

@Composable
internal fun rememberOnlineDetailLowerTabController(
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
    val pinLowerTabFillHeightPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val pendingPinTargetTabState = remember(summaryKey) { mutableIntStateOf(-1) }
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
                    pinLowerTabFillHeightPxState.floatValue = 0f
                    pendingPinTargetTabState.intValue = -1
                }
            }
    }
    // Dynamically size (or clear) the bottom pin filler to the exact shortfall of the active lower
    // tab so long comments/chapter lists never retain a full-screen blank gap at the bottom after
    // switching between Chapters and Comments while scrolled down — while strictly gating on
    // `pendingPinTargetTabState` so the outgoing long tab NEVER clears the filler 1 frame before
    // a short incoming tab (e.g. a single collapsed volume range) mounts and teleports to top!
    LaunchedEffect(summaryKey, lazyListState, topVisibleThresholdPx, derived.effectiveLowerTab) {
        val pendingTarget = pendingPinTargetTabState.intValue
        if (pendingTarget != -1 && pendingTarget != derived.effectiveLowerTab) {
            return@LaunchedEffect
        }
        // Yield 2 frames after switching lower tabs so Compose commits BOTH recomposition and
        // LazyColumn measure/layout of the incoming tab before inspecting visible items.
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        if (pendingPinTargetTabState.intValue == derived.effectiveLowerTab) {
            pendingPinTargetTabState.intValue = -1
        }
        snapshotFlow {
            val active = pinLowerTabAtTopState.value
            val busy = isHorizontalTabAnimating || isHorizontalTabDragging
            val waitingForTabCommit = pendingPinTargetTabState.intValue != -1 &&
                pendingPinTargetTabState.intValue != derived.effectiveLowerTab
            val info = lazyListState.layoutInfo
            val viewportH = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
            val afterPad = info.afterContentPadding.toFloat()
            val firstIdx = lazyListState.firstVisibleItemIndex
            val total = info.totalItemsCount
            val hasFillItemInList = active && pinLowerTabFillHeightPxState.floatValue > 0.5f
            val lastRealIdx = if (hasFillItemInList) total - 2 else total - 1
            val realVisible = info.visibleItemsInfo.filter {
                it.key != "detail_top_header" && it.key != "lower_scroll_pin_fill"
            }
            val firstRealVisible = realVisible.firstOrNull()
            val lastRealVisible = realVisible.lastOrNull()
            val allRealVisible = lastRealIdx >= 1 &&
                firstIdx <= 1 &&
                firstRealVisible != null &&
                lastRealVisible != null &&
                firstRealVisible.index == 1 &&
                lastRealVisible.index == lastRealIdx
            val measuredSpanPx = if (allRealVisible) {
                (lastRealVisible.offset + lastRealVisible.size - firstRealVisible.offset).toFloat().coerceAtLeast(0f)
            } else {
                0f
            }
            val hasMoreRealBelow = lastRealIdx >= 1 && (firstIdx > 1 || (lastRealVisible?.index ?: 0) < lastRealIdx)
            Triple(
                active && !busy && !waitingForTabCommit,
                Triple(viewportH, afterPad, lastRealIdx >= 1),
                Triple(allRealVisible, hasMoreRealBelow, measuredSpanPx),
            )
        }.collect { (shouldRefine, metrics, visibility) ->
            if (!shouldRefine) return@collect
            val (viewportH, afterPad, hasRealItems) = metrics
            val (allRealVisible, hasMoreRealBelow, measuredSpanPx) = visibility
            if (viewportH <= 1f) return@collect
            if (hasMoreRealBelow) {
                pinLowerTabFillHeightPxState.floatValue = 0f
                pinLowerTabAtTopState.value = false
                return@collect
            }
            val exactFillPx = computeDetailLowerPinFillHeightPx(
                viewportHeightPx = viewportH,
                topVisibleThresholdPx = topVisibleThresholdPx,
                afterContentPaddingPx = afterPad,
                hasRealLowerItems = hasRealItems,
                allRealLowerItemsVisible = allRealVisible,
                measuredRealLowerContentPx = measuredSpanPx,
            )
            if (exactFillPx <= 1f) {
                pinLowerTabFillHeightPxState.floatValue = 0f
                pinLowerTabAtTopState.value = false
            } else if (abs(pinLowerTabFillHeightPxState.floatValue - exactFillPx) > 1f) {
                pinLowerTabFillHeightPxState.floatValue = exactFillPx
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
                val infoNow = lazyListState.layoutInfo
                val provisionalFill = (
                    (infoNow.viewportEndOffset - infoNow.viewportStartOffset).toFloat() -
                        latestTopVisibleThresholdPx -
                        infoNow.afterContentPadding.toFloat()
                    ).coerceAtLeast(0f)
                pinLowerTabFillHeightPxState.floatValue = provisionalFill
                pinLowerTabAtTopState.value = true
                pendingPinTargetTabState.intValue = targetTab
            } else if (targetTab == latestEffectiveLowerTab && pendingPinTargetTabState.intValue != -1) {
                pendingPinTargetTabState.intValue = targetTab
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
                            val infoAtSettle = lazyListState.layoutInfo
                            val provisionalFill = (
                                (infoAtSettle.viewportEndOffset - infoAtSettle.viewportStartOffset).toFloat() -
                                    latestTopVisibleThresholdPx -
                                    infoAtSettle.afterContentPadding.toFloat()
                                ).coerceAtLeast(0f)
                            pinLowerTabFillHeightPxState.floatValue = provisionalFill
                            pinLowerTabAtTopState.value = true
                            pendingPinTargetTabState.intValue = targetTab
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
                                val infoDrag = lazyListState.layoutInfo
                                val provisionalFill = (
                                    (infoDrag.viewportEndOffset - infoDrag.viewportStartOffset).toFloat() -
                                        latestTopVisibleThresholdPx -
                                        infoDrag.afterContentPadding.toFloat()
                                    ).coerceAtLeast(0f)
                                pinLowerTabFillHeightPxState.floatValue = provisionalFill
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
        pinLowerTabFillHeightPxState,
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
            pinLowerTabFillHeightPxState = pinLowerTabFillHeightPxState,
            hidePinnedTopHeaderBehindBarState = hidePinnedTopHeaderBehindBarState,
            isShowingDualLowerPanesState = isShowingDualLowerPanesState,
            animateToLowerTab = animateToLowerTab,
            lowerContinuousSwipeModifier = lowerContinuousSwipeModifier,
        )
    }
}

@Composable
internal fun OnlineDetailDualLowerPanesOverlay(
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
                palette = theme.comicPalette,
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

