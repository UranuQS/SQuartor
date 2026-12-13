package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.ShelfMorphCoverAnchor
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.state.BookImportArrival
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val VERTICAL_PAGE_FLIP_SPRING_STIFFNESS = 460f
private const val VERTICAL_PAGE_FLIP_FLICK_THRESHOLD = 0.55f
private const val VERTICAL_PAGE_FLIP_DISTANCE_THRESHOLD = 0.16f
private const val VERTICAL_PAGE_FLIP_MAX_LAUNCH_VELOCITY = 4.2f
private const val VERTICAL_PAGE_FLIP_IDLE_DECAY_START_MS = 36L
private const val VERTICAL_PAGE_FLIP_IDLE_ZERO_MS = 80L

/**
 * Decays stale VelocityTracker velocity when the user pauses their finger before lifting.
 * Compose's VelocityTracker computes velocity relative to the last move sample, so a pause before
 * ACTION_UP would otherwise replay stale pre-pause momentum as an unexpected post-lift fling.
 */
internal fun applyVerticalPageFlipLiftIdleDecay(
    vPages: Float,
    liftIdleMs: Long,
): Float = when {
    liftIdleMs <= VERTICAL_PAGE_FLIP_IDLE_DECAY_START_MS -> vPages
    liftIdleMs >= VERTICAL_PAGE_FLIP_IDLE_ZERO_MS -> 0f
    else -> {
        val factor = (VERTICAL_PAGE_FLIP_IDLE_ZERO_MS - liftIdleMs).toFloat() /
            (VERTICAL_PAGE_FLIP_IDLE_ZERO_MS - VERTICAL_PAGE_FLIP_IDLE_DECAY_START_MS).toFloat()
        vPages * factor
    }
}

/**
 * Resolves the target page index on vertical paged-flip drag release.
 * - Handles direction reversals cleanly (dragging toward N+1 then flicking back cancels to N).
 * - Handles mid-flight interruption cleanly using per-gesture displacement (`curPos - dragStartPos`)
 *   instead of only distance from `dragStartPage`.
 * - Supports >0.5-page drags naturally without snapping backwards across multiple pages.
 */
internal fun resolveVerticalPageFlipTarget(
    dragStartPos: Float,
    curPos: Float,
    vPages: Float,
    maxPageIndex: Int,
): Int {
    if (maxPageIndex <= 0) return 0
    val basePage = dragStartPos.roundToInt().coerceIn(0, maxPageIndex)
    val deltaFromBase = curPos - basePage.toFloat()
    val dragDelta = curPos - dragStartPos

    if (abs(deltaFromBase) >= 0.5f) {
        return when {
            vPages > VERTICAL_PAGE_FLIP_FLICK_THRESHOLD -> ceil(curPos).toInt().coerceIn(0, maxPageIndex)
            vPages < -VERTICAL_PAGE_FLIP_FLICK_THRESHOLD -> floor(curPos).toInt().coerceIn(0, maxPageIndex)
            else -> curPos.roundToInt().coerceIn(0, maxPageIndex)
        }
    }

    if (vPages > VERTICAL_PAGE_FLIP_FLICK_THRESHOLD) {
        return if (curPos < basePage.toFloat() - 0.04f && dragDelta < 0f) {
            basePage
        } else {
            (basePage + 1).coerceAtMost(maxPageIndex)
        }
    }
    if (vPages < -VERTICAL_PAGE_FLIP_FLICK_THRESHOLD) {
        return if (curPos > basePage.toFloat() + 0.04f && dragDelta > 0f) {
            basePage
        } else {
            (basePage - 1).coerceAtLeast(0)
        }
    }

    return when {
        dragDelta > VERTICAL_PAGE_FLIP_DISTANCE_THRESHOLD &&
            deltaFromBase > VERTICAL_PAGE_FLIP_DISTANCE_THRESHOLD &&
            vPages >= -0.20f -> (basePage + 1).coerceAtMost(maxPageIndex)
        dragDelta < -VERTICAL_PAGE_FLIP_DISTANCE_THRESHOLD &&
            deltaFromBase < -VERTICAL_PAGE_FLIP_DISTANCE_THRESHOLD &&
            vPages <= 0.20f -> (basePage - 1).coerceAtLeast(0)
        else -> curPos.roundToInt().coerceIn(0, maxPageIndex)
    }
}

/**
 * Conditions release velocity for a critically damped vertical page-flip spring:
 * - Applies the exact chain-rule slope of boundary rubber-banding (`tanh` or linear 0.28x) so releasing
 *   at the first/last page never launches the page faster than the finger was moving it.
 * - Bounds inward velocity to `omegaN * |remaining|` (and a 4.2 pages/s cap) so the critically damped
 *   spring mathematically never overshoots or bounces past the target page.
 * - Heavily damps outward velocity (pushing into a boundary wall or tiny reverse jitter) to avoid
 *   abnormal slingshot inertia after lift.
 */
internal fun computeVerticalPageFlipLaunchVelocity(
    rawPos: Float,
    curPos: Float,
    targetPage: Int,
    maxPageIndex: Int,
    vPages: Float,
    useTanhOverscroll: Boolean,
    stiffness: Float = VERTICAL_PAGE_FLIP_SPRING_STIFFNESS,
): Float {
    val maxP = maxPageIndex.toFloat().coerceAtLeast(0f)
    val boundarySlope = when {
        rawPos < 0f -> if (useTanhOverscroll) {
            val th = tanh((-rawPos) / 0.36f)
            (0.5f * (1f - th * th)).coerceIn(0.02f, 0.5f)
        } else {
            0.28f
        }
        rawPos > maxP -> if (useTanhOverscroll) {
            val th = tanh((rawPos - maxP) / 0.36f)
            (0.5f * (1f - th * th)).coerceIn(0.02f, 0.5f)
        } else {
            0.28f
        }
        else -> 1f
    }
    val effectiveV = vPages * boundarySlope
    val remaining = targetPage.toFloat() - curPos
    if (abs(remaining) <= 0.0005f) return 0f

    val omegaN = sqrt(stiffness.coerceAtLeast(1f))
    return if (effectiveV * remaining > 0f) {
        val maxNoOvershoot = minOf(VERTICAL_PAGE_FLIP_MAX_LAUNCH_VELOCITY, omegaN * abs(remaining))
        val mag = abs(effectiveV).coerceAtMost(maxNoOvershoot)
        if (remaining > 0f) mag else -mag
    } else {
        val pushingBoundaryWall = (targetPage == 0 && curPos <= 0f && effectiveV < 0f) ||
            (targetPage == maxPageIndex && curPos >= maxP && effectiveV > 0f)
        val dampedMag = if (pushingBoundaryWall) {
            (abs(effectiveV) * 0.18f).coerceAtMost(0.35f)
        } else {
            (abs(effectiveV) * 0.25f).coerceAtMost(0.45f)
        }
        if (effectiveV >= 0f) dampedMag else -dampedMag
    }
}

/**
 * Interruptible vertical drag-to-flip & critically-damped spring page-snap controller shared by
 * [ShelfBookGridPager], [ShelfListVerticalPager], and [OnlineBrowseVerticalSnapPager].
 */
internal class ShelfBookGridPageFlipController(
    val pagePosAnim: Animatable<Float, AnimationVector1D>,
    val scope: CoroutineScope,
    val touchSlop: Float,
    val cancelActiveFlipForDrag: () -> Unit,
    val animateToPage: (targetPage: Int, initialVelocityPagesPerSec: Float) -> Unit,
)

@Composable
internal fun rememberShelfBookGridPageFlipController(
    handle: ShelfBookGridPagerHandle,
    totalPages: Int,
    maxPageIndex: Int,
    isActiveRenderTarget: Boolean,
    onVisualStateChanged: () -> Unit,
): ShelfBookGridPageFlipController {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val pagePosAnim = remember(handle) { Animatable(handle.settledPage.toFloat()) }
    var activeFlipJob by remember(handle) { mutableStateOf<Job?>(null) }
    var activeFlipToken by remember(handle) { mutableIntStateOf(0) }
    val latestMaxPageIndex by rememberUpdatedState(maxPageIndex)
    val latestOnVisualStateChanged by rememberUpdatedState(onVisualStateChanged)

    LaunchedEffect(totalPages, isActiveRenderTarget) {
        if (isActiveRenderTarget) {
            handle.totalPages = totalPages
        }
        val clamped = handle.settledPage.coerceIn(0, maxPageIndex)
        if (handle.settledPage != clamped) {
            handle.settledPage = clamped
        }
        if (activeFlipJob == null && !handle.isDraggingOrRebounding) {
            if (abs(pagePosAnim.value - clamped.toFloat()) > 0.001f) {
                pagePosAnim.snapTo(clamped.toFloat())
            }
        }
    }

    fun animateToPage(
        targetPage: Int,
        initialVelocityPagesPerSec: Float = 0f,
    ) {
        val clampedTarget = targetPage.coerceIn(0, latestMaxPageIndex)
        val oldPage = handle.settledPage
        val myToken = ++activeFlipToken
        activeFlipJob?.cancel()
        if (clampedTarget != oldPage) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        activeFlipJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                handle.transitioningFromPage = if (clampedTarget != oldPage) oldPage else null
                handle.settledPage = clampedTarget
                handle.isDraggingOrRebounding = true
                pagePosAnim.animateTo(
                    targetValue = clampedTarget.toFloat(),
                    initialVelocity = initialVelocityPagesPerSec.coerceIn(
                        -VERTICAL_PAGE_FLIP_MAX_LAUNCH_VELOCITY,
                        VERTICAL_PAGE_FLIP_MAX_LAUNCH_VELOCITY,
                    ),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = VERTICAL_PAGE_FLIP_SPRING_STIFFNESS,
                        visibilityThreshold = 0.001f,
                    ),
                )
            } finally {
                if (activeFlipToken == myToken) {
                    activeFlipJob = null
                    handle.transitioningFromPage = null
                    handle.isDraggingOrRebounding = false
                    handle.dragOffsetState.floatValue = 0f
                    latestOnVisualStateChanged()
                }
            }
        }
    }

    if (isActiveRenderTarget) {
        SideEffect {
            handle.totalPages = totalPages
            handle.onChevronFlipRequested = {
                val last = (totalPages - 1).coerceAtLeast(0)
                if (handle.settledPage >= last) {
                    animateToPage(0)
                } else {
                    animateToPage(handle.settledPage + 1)
                }
            }
        }
    }

    return remember(handle, scope, touchSlop) {
        ShelfBookGridPageFlipController(
            pagePosAnim = pagePosAnim,
            scope = scope,
            touchSlop = touchSlop,
            cancelActiveFlipForDrag = {
                activeFlipToken++
                activeFlipJob?.cancel()
                activeFlipJob = null
                handle.transitioningFromPage = null
                handle.isDraggingOrRebounding = true
            },
            animateToPage = ::animateToPage,
        )
    }
}

internal fun Modifier.shelfBookGridVerticalPageFlipGesture(
    totalPages: Int,
    maxPageIndex: Int,
    handle: ShelfBookGridPagerHandle,
    controller: ShelfBookGridPageFlipController,
    latestPagePitchPxProvider: () -> Float,
    useTanhOverscroll: Boolean,
): Modifier = this.pointerInput(handle, controller, totalPages, maxPageIndex, useTanhOverscroll) {
    if (totalPages <= 1) return@pointerInput
    val velocityTracker = VelocityTracker()
    val slop = viewConfiguration.touchSlop
    val maxFlingVelocity = viewConfiguration.maximumFlingVelocity

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        velocityTracker.resetTracking()
        velocityTracker.addPointerInputChange(down)

        val pointerId = down.id
        var totalDx = 0f
        var totalDy = 0f
        var dragging = false
        var dragStartPos = 0f
        var dragStartPage = 0
        var cumulativeDy = 0f
        var lastRawPos = 0f
        var lastMoveUptimeMs = down.uptimeMillis
        var upUptimeMs = down.uptimeMillis
        var cancelled = false

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == pointerId }
            if (change == null) {
                cancelled = true
                break
            }
            if (!change.pressed) {
                velocityTracker.addPointerInputChange(change)
                upUptimeMs = change.uptimeMillis
                cancelled = !change.changedToUpIgnoreConsumed()
                break
            }
            if (!dragging && change.isConsumed) {
                return@awaitEachGesture
            }
            velocityTracker.addPointerInputChange(change)
            val dx = change.position.x - change.previousPosition.x
            val dy = change.position.y - change.previousPosition.y
            if (abs(dy) > 0.5f) {
                lastMoveUptimeMs = change.uptimeMillis
            }

            if (!dragging) {
                totalDx += dx
                totalDy += dy
                val absDx = abs(totalDx)
                val absDy = abs(totalDy)
                if (absDx > slop && absDx > absDy) {
                    return@awaitEachGesture
                }
                if (absDy > slop && absDy >= absDx) {
                    dragging = true
                    controller.cancelActiveFlipForDrag()
                    dragStartPos = controller.pagePosAnim.value
                    dragStartPage = dragStartPos.roundToInt().coerceIn(0, maxPageIndex)
                    cumulativeDy = totalDy - sign(totalDy) * slop
                    lastRawPos = dragStartPos
                    change.consume()
                } else {
                    continue
                }
            } else {
                cumulativeDy += dy
                change.consume()
            }

            val pitch = latestPagePitchPxProvider().coerceAtLeast(1f)
            val rawPos = dragStartPos - (cumulativeDy / pitch)
            lastRawPos = rawPos
            val maxP = maxPageIndex.toFloat()
            val clampedPos = if (useTanhOverscroll) {
                when {
                    rawPos < 0f -> -0.18f * tanh((-rawPos) / 0.36f)
                    rawPos > maxP -> maxP + 0.18f * tanh((rawPos - maxP) / 0.36f)
                    else -> rawPos
                }
            } else {
                when {
                    rawPos < 0f -> rawPos * 0.28f
                    rawPos > maxP -> maxP + (rawPos - maxP) * 0.28f
                    else -> rawPos
                }
            }
            handle.dragOffsetState.floatValue = -(clampedPos - dragStartPage) * pitch
            controller.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                controller.pagePosAnim.snapTo(clampedPos)
            }
        }

        if (dragging) {
            val curPos = controller.pagePosAnim.value
            if (cancelled) {
                controller.animateToPage(curPos.roundToInt().coerceIn(0, maxPageIndex), 0f)
            } else {
                val pitch = latestPagePitchPxProvider().coerceAtLeast(1f)
                val vyPx = velocityTracker.calculateVelocity(
                    Velocity(maxFlingVelocity, maxFlingVelocity),
                ).y
                val liftIdleMs = (upUptimeMs - lastMoveUptimeMs).coerceAtLeast(0L)
                val vPages = applyVerticalPageFlipLiftIdleDecay(
                    vPages = -vyPx / pitch,
                    liftIdleMs = liftIdleMs,
                )
                val targetPage = resolveVerticalPageFlipTarget(
                    dragStartPos = dragStartPos,
                    curPos = curPos,
                    vPages = vPages,
                    maxPageIndex = maxPageIndex,
                )
                val launchVel = computeVerticalPageFlipLaunchVelocity(
                    rawPos = lastRawPos,
                    curPos = curPos,
                    targetPage = targetPage,
                    maxPageIndex = maxPageIndex,
                    vPages = vPages,
                    useTanhOverscroll = useTanhOverscroll,
                )
                controller.animateToPage(targetPage, launchVel)
            }
        }
    }
}

/**
 * 书架单列分页内单页容器：包含离页幽灵卡退场层、1D 同步重排槽位跟踪、新导入交错弹入与系列合并脉冲。
 */
@Composable
internal fun ShelfBookGridListPageContent(
    pageIdx: Int,
    pageBlocks: List<ShelfBookBlock>,
    allBlockKeys: Set<String>,
    allBlockIndexMap: Map<String, Int>,
    recentImportArrival: BookImportArrival,
    pagePosAnim: Animatable<Float, AnimationVector1D>,
    pageTopDp: Dp,
    pageContentHeightDp: Dp,
    pagePitchPx: Float,
    rowSlotHeightDp: Dp,
    rowVerticalPadDp: Dp,
    rowDividerColor: Color,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    trackCoords: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onEditMeta: (BookEntry) -> Unit,
) {
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val rowSlotHeightPx = with(density) { rowSlotHeightDp.toPx().coerceAtLeast(1f) }
    val enterLiftPx = with(density) { 14.dp.toPx() }
    val ghostDropPx = with(density) { 26.dp.toPx() }
    var prevSettledListBlocks by remember(pageIdx) { mutableStateOf(pageBlocks) }
    val committedListState = remember(pageIdx) {
        object {
            var pageKeys: Set<String> = pageBlocks.mapTo(HashSet()) { it.key }
            var allKeys: Set<String> = allBlockKeys
            var allIndexMap: Map<String, Int> = allBlockIndexMap
        }
    }
    val activeReorderCounter = remember(pageIdx) { mutableIntStateOf(0) }
    val listGhosts = remember(pageIdx) { mutableStateListOf<Pair<Int, Pair<ShelfBookBlock, Boolean>>>() }
    LaunchedEffect(pageBlocks, recentImportArrival.seq) {
        val prev = prevSettledListBlocks
        if (prev !== pageBlocks && prev != pageBlocks) {
            val currentKeys = pageBlocks.mapTo(HashSet()) { it.key }
            if (!powerSave && trackCoords) {
                val removedCount = prev.count { it.key !in currentKeys && it.key !in allBlockKeys }
                val allowRemovedGhosts = removedCount in 1..4
                prev.forEachIndexed { oldIdx, oldBlock ->
                    val stillInShelf = oldBlock.key in allBlockKeys
                    if (oldBlock.key !in currentKeys &&
                        (stillInShelf || allowRemovedGhosts) &&
                        listGhosts.none { it.second.first.key == oldBlock.key }
                    ) {
                        val newGlobalIdx = allBlockIndexMap[oldBlock.key] ?: -1
                        val pushedDownward = stillInShelf && newGlobalIdx >= (pageIdx + 1) * 3
                        listGhosts.add(oldIdx to (oldBlock to pushedDownward))
                    }
                }
            }
            prevSettledListBlocks = pageBlocks
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = pageTopDp, start = 16.dp, end = 16.dp)
            .height(pageContentHeightDp)
            .graphicsLayer {
                val belowProgress = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                translationY = (pageIdx.toFloat() - pagePosAnim.value) * pagePitchPx
                alpha = 1f - 0.30f * belowProgress
                clip = activeReorderCounter.intValue > 0 || listGhosts.isNotEmpty()
                // ModulateAlpha avoids allocating a 968x1688 offscreen blur/alpha saveLayer
                // on every Shelf/Tab-switch frame (previously repeated 5x/frame in Vitro captures).
                compositingStrategy = if (belowProgress > 0.001f) {
                    CompositingStrategy.ModulateAlpha
                } else {
                    CompositingStrategy.Auto
                }
            },
    ) {
        // Ghost exit layer for rows leaving this page (drop downward if pushed to Page N+1, soft fade otherwise)
        listGhosts.forEach { entry ->
            val (oldIdx, ghostMeta) = entry
            val (ghostBlock, pushedDownward) = ghostMeta
            key("ghost-list-${ghostBlock.key}") {
                val ghostProg = remember { Animatable(0f) }
                val isRemovedFromList = ghostBlock.key !in allBlockKeys
                LaunchedEffect(ghostBlock.key) {
                    ghostProg.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = when {
                                isRemovedFromList -> 230
                                pushedDownward -> 185
                                else -> 145
                            },
                            easing = if (isRemovedFromList) FastOutSlowInEasing else FastOutLinearInEasing,
                        ),
                    )
                    listGhosts.remove(entry)
                }
                Box(
                    modifier = Modifier
                        .offset(y = rowSlotHeightDp * oldIdx)
                        .fillMaxWidth()
                        .height(rowSlotHeightDp)
                        .graphicsLayer {
                            val p = ghostProg.value
                            translationY = if (pushedDownward) ghostDropPx * p else 0f
                            val s = 1f - (when {
                                isRemovedFromList -> 0.12f
                                pushedDownward -> 0.06f
                                else -> 0.03f
                            }) * p
                            scaleX = s
                            scaleY = s
                            alpha = (1f - p).coerceIn(0f, 1f)
                        },
                ) {
                    ShelfListRowItem(
                        block = ghostBlock,
                        cardHeight = rowSlotHeightDp,
                        rowVerticalPad = rowVerticalPadDp,
                        palette = palette,
                        isSelectionMode = isSelectionMode,
                        isSelected = false,
                        isPartial = false,
                        activeSeriesOverlayKeyState = null,
                        seriesSlotAlpha = AlwaysOneFloatProvider,
                        onCoverPlaced = null,
                        onClick = { _ -> },
                        onLongClick = {},
                        onEditMeta = onEditMeta,
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            pageBlocks.forEachIndexed { rowIdx, block ->
                key(block.key) {
                    val isNewImportCandidate = recentImportArrival.seq > 0L &&
                        block.books.isNotEmpty() &&
                        block.books.all { it.id in recentImportArrival.bookIds }
                    // Synchronous slot-delta & pushed-in tracker prevents the 1-frame destination flash
                    // and makes books pushed down from Page N-1 glide smoothly into slot 0 in lockstep.
                    val slotTracker = remember {
                        val wasOnPage = block.key in committedListState.pageKeys
                        val existedBefore = block.key in committedListState.allKeys
                        val initPushDy = if (!powerSave && !wasOnPage && existedBefore && !isNewImportCandidate) {
                            val prevGlobalIdx = committedListState.allIndexMap[block.key] ?: -1
                            if (prevGlobalIdx >= 0) {
                                if (prevGlobalIdx < pageIdx * 3) -rowSlotHeightPx else rowSlotHeightPx
                            } else {
                                0f
                            }
                        } else {
                            0f
                        }
                        val hasInitPush = abs(initPushDy) > 0.5f
                        object {
                            var lastRowIdx = rowIdx
                            var pendingOffsetY = initPushDy
                            var pendingFadeIn = hasInitPush
                            var hasPending by mutableStateOf(hasInitPush)
                            var generation by mutableIntStateOf(if (hasInitPush) 1 else 0)
                        }
                    }
                    val reorderDeltaY = remember { Animatable(slotTracker.pendingOffsetY) }
                    val pushInAlpha = remember {
                        Animatable(if (slotTracker.pendingFadeIn && !powerSave) 0f else 1f)
                    }
                    if (rowIdx != slotTracker.lastRowIdx) {
                        val currentOffset = if (slotTracker.hasPending) slotTracker.pendingOffsetY else reorderDeltaY.value
                        val nextOffset = (slotTracker.lastRowIdx - rowIdx) * rowSlotHeightPx + currentOffset
                        slotTracker.lastRowIdx = rowIdx
                        slotTracker.pendingOffsetY = if (powerSave) 0f else nextOffset
                        slotTracker.pendingFadeIn = false
                        slotTracker.hasPending = !powerSave && abs(nextOffset) > 0.5f
                        slotTracker.generation++
                    }
                    LaunchedEffect(slotTracker.generation) {
                        if (slotTracker.generation == 0) return@LaunchedEffect
                        val fromOffset = slotTracker.pendingOffsetY
                        val needsFadeIn = slotTracker.pendingFadeIn
                        slotTracker.pendingFadeIn = false
                        if (trackCoords && !powerSave && (abs(fromOffset) > 0.5f || needsFadeIn)) {
                            activeReorderCounter.intValue += 1
                            try {
                                reorderDeltaY.snapTo(fromOffset)
                                if (needsFadeIn) pushInAlpha.snapTo(0f) else if (pushInAlpha.value < 0.999f) pushInAlpha.snapTo(1f)
                                slotTracker.hasPending = false
                                coroutineScope {
                                    launch {
                                        reorderDeltaY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.80f,
                                                stiffness = 380f,
                                                visibilityThreshold = 0.5f,
                                            ),
                                        )
                                    }
                                    if (needsFadeIn) {
                                        launch {
                                            pushInAlpha.animateTo(
                                                targetValue = 1f,
                                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                                            )
                                        }
                                    }
                                }
                            } finally {
                                activeReorderCounter.intValue = (activeReorderCounter.intValue - 1).coerceAtLeast(0)
                            }
                        } else {
                            slotTracker.hasPending = false
                            reorderDeltaY.snapTo(0f)
                            if (pushInAlpha.value < 0.999f) pushInAlpha.snapTo(1f)
                        }
                    }

                    val isNewFullBlock = recentImportArrival.seq > 0L &&
                        block.books.isNotEmpty() &&
                        block.books.all { it.id in recentImportArrival.bookIds }
                    val isSeriesAbsorb = !isNewFullBlock &&
                        recentImportArrival.seq > 0L &&
                        block.books.any { it.id in recentImportArrival.bookIds }
                    val enterAnim = remember {
                        Animatable(if (isNewFullBlock && !powerSave) 0f else 1f)
                    }
                    val pulseScaleAnim = remember { Animatable(1f) }
                    var lastPulsedSeq by remember { mutableLongStateOf(0L) }
                    LaunchedEffect(recentImportArrival.seq, powerSave) {
                        if (powerSave) {
                            if (enterAnim.value < 0.999f) enterAnim.snapTo(1f)
                            if (pulseScaleAnim.value != 1f) pulseScaleAnim.snapTo(1f)
                            return@LaunchedEffect
                        }
                        if (isNewFullBlock && enterAnim.value < 0.999f) {
                            val newRank = pageBlocks.take(rowIdx).count { b ->
                                b.books.isNotEmpty() && b.books.all { it.id in recentImportArrival.bookIds }
                            }
                            val staggerMs = (newRank * 24L).coerceAtMost(96L)
                            try {
                                if (staggerMs > 0L) delay(staggerMs)
                                enterAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.82f,
                                        stiffness = 560f,
                                        visibilityThreshold = 0.002f,
                                    ),
                                )
                            } finally {
                                if (enterAnim.value < 0.999f) {
                                    enterAnim.snapTo(1f)
                                }
                            }
                        } else if (
                            isSeriesAbsorb &&
                            recentImportArrival.seq > 0L &&
                            recentImportArrival.seq != lastPulsedSeq
                        ) {
                            lastPulsedSeq = recentImportArrival.seq
                            try {
                                pulseScaleAnim.snapTo(0.95f)
                                pulseScaleAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.48f,
                                        stiffness = 440f,
                                        visibilityThreshold = 0.002f,
                                    ),
                                )
                            } finally {
                                if (pulseScaleAnim.value != 1f) {
                                    pulseScaleAnim.snapTo(1f)
                                }
                            }
                        } else if (enterAnim.value < 0.999f) {
                            enterAnim.snapTo(1f)
                        }
                    }

                    val blockSelected = block.books.isNotEmpty() && block.books.all { it.id in selectedBookIds }
                    val blockPartial = !blockSelected && block.books.any { it.id in selectedBookIds }
                    val onCoverPlacedItem = remember(block, trackCoords) {
                        { coords: LayoutCoordinates ->
                            if (trackCoords) {
                                onBlockPlaced(block, coords)
                            }
                        }
                    }
                    val onClickItem = remember(block) {
                        { bounds: Rect? ->
                            onBlockClick(block, bounds)
                        }
                    }
                    val onLongClickItem = remember(block) {
                        {
                            onBlockLongClick(block)
                        }
                    }
                    val rowCoverWidthDp = ((rowSlotHeightDp - rowVerticalPadDp * 2).coerceAtLeast(112.dp).value * 0.67f).dp
                    val dividerStartIndentDp = rowCoverWidthDp + 20.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowSlotHeightDp)
                            .graphicsLayer {
                                // Always read Compose snapshot states unconditionally (including generation & hasPending)
                                // so synchronous composition slot-delta updates invalidate GraphicsLayer on Frame 0 (zero flash!).
                                val syncGen = slotTracker.generation
                                val isPending = slotTracker.hasPending
                                val animDy = reorderDeltaY.value
                                val eT = enterAnim.value.coerceIn(0f, 1.05f)
                                val pFade = pushInAlpha.value.coerceIn(0f, 1f)
                                val pS = pulseScaleAnim.value
                                val baseS = 0.90f + 0.10f * eT
                                val s = baseS * pS
                                val dyReorder = if (isPending && syncGen >= 0) slotTracker.pendingOffsetY else animDy
                                translationY = dyReorder + (1f - eT) * enterLiftPx
                                scaleX = s
                                scaleY = s
                                alpha = (eT * pFade).coerceIn(0f, 1f)
                            },
                    ) {
                        if (pageIdx > 0 && rowIdx == 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(start = dividerStartIndentDp)
                                    .height(0.65.dp)
                                    .background(rowDividerColor),
                            )
                        }
                        ShelfListRowItem(
                            block = block,
                            cardHeight = rowSlotHeightDp,
                            rowVerticalPad = rowVerticalPadDp,
                            palette = palette,
                            isSelectionMode = isSelectionMode,
                            isSelected = blockSelected,
                            isPartial = blockPartial,
                            activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                            seriesSlotAlpha = seriesSlotAlpha,
                            onCoverPlaced = onCoverPlacedItem,
                            onClick = onClickItem,
                            onLongClick = onLongClickItem,
                            onEditMeta = onEditMeta,
                        )
                        if (rowIdx < pageBlocks.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = dividerStartIndentDp)
                                    .height(0.65.dp)
                                    .background(rowDividerColor),
                            )
                        }
                    }
                }
            }
        }
        SideEffect {
            committedListState.pageKeys = pageBlocks.mapTo(HashSet()) { it.key }
            committedListState.allKeys = allBlockKeys
            committedListState.allIndexMap = allBlockIndexMap
        }
    }
}

/**
 * 三列纯画廊书架页（单页 9 本书，无外层笨重黑框）：
 * - 直接铺在纯净画廊画布上，左右 20.dp 与上下液态玻璃胶囊严格齐平；
 * - 内部每格继承单列方案 2 的精装书脊压痕、多卷物理叠册、局部封面微光与克制封面主色细进度线，
 *   并承载 2D 同步重排槽位弹簧、离页幽灵卡与新导入交错弹入物理。
 */
@Composable
internal fun ShelfBookGridPage(
    pageIdx: Int = 0,
    pageBlocks: List<ShelfBookBlock>,
    allBlockKeys: Set<String> = emptySet(),
    allBlockIndexMap: Map<String, Int> = emptyMap(),
    recentImportArrival: BookImportArrival = BookImportArrival(),
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    trackCoords: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
) {
    val density = LocalDensity.current
    val powerSave = LocalPowerSaveMode.current
    val enterLiftPx = with(density) { 14.dp.toPx() }
    val ghostDropPx = with(density) { 26.dp.toPx() }

    val visibleBlocks = if (pageBlocks.size <= 9) pageBlocks else pageBlocks.subList(0, 9)
    val committedGridState = remember(pageIdx) {
        object {
            var pageKeys: Set<String> = visibleBlocks.mapTo(HashSet()) { it.key }
            var allKeys: Set<String> = allBlockKeys
            var allIndexMap: Map<String, Int> = allBlockIndexMap
        }
    }
    val activeGridReorderCounter = remember(pageIdx) { mutableIntStateOf(0) }
    val gridGhosts = remember(pageIdx) { mutableStateListOf<Pair<Int, Pair<ShelfBookBlock, Boolean>>>() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { clip = activeGridReorderCounter.intValue > 0 || gridGhosts.isNotEmpty() },
    ) {
        val colGap = 10.5.dp
        val rowGap = 10.dp
        val cellW = ((maxWidth - colGap * 2f) / 3f).coerceAtLeast(1.dp)
        val cellH = ((maxHeight - rowGap * 2f) / 3f).coerceAtLeast(1.dp)
        val stepXPx = with(density) { (cellW + colGap).toPx() }
        val stepYPx = with(density) { (cellH + rowGap).toPx() }

        var prevSettledGridBlocks by remember(pageIdx) { mutableStateOf(visibleBlocks) }
        LaunchedEffect(visibleBlocks, recentImportArrival.seq) {
            val prev = prevSettledGridBlocks
            if (prev !== visibleBlocks && prev != visibleBlocks) {
                val currentKeys = visibleBlocks.mapTo(HashSet()) { it.key }
                if (!powerSave && trackCoords) {
                    val removedCount = prev.count { it.key !in currentKeys && it.key !in allBlockKeys }
                    val allowRemovedGhosts = removedCount in 1..4
                    prev.forEachIndexed { oldIdx, oldBlock ->
                        val stillInShelf = oldBlock.key in allBlockKeys
                        if (oldBlock.key !in currentKeys &&
                            (stillInShelf || allowRemovedGhosts) &&
                            gridGhosts.none { it.second.first.key == oldBlock.key }
                        ) {
                            val newGlobalIdx = allBlockIndexMap[oldBlock.key] ?: -1
                            val pushedDownward = stillInShelf && newGlobalIdx >= (pageIdx + 1) * 9
                            gridGhosts.add(oldIdx to (oldBlock to pushedDownward))
                        }
                    }
                }
                prevSettledGridBlocks = visibleBlocks
            }
        }

        // Ghost exit layer for books leaving this page (drop downward if pushed to Page N+1, soft fade otherwise)
        gridGhosts.forEach { entry ->
            val (oldIdx, ghostMeta) = entry
            val (ghostBlock, pushedDownward) = ghostMeta
            key("ghost-grid-${ghostBlock.key}") {
                val col = oldIdx % 3
                val row = oldIdx / 3
                val targetXDp = (cellW + colGap) * col
                val targetYDp = (cellH + rowGap) * row
                val ghostProg = remember { Animatable(0f) }
                val isRemovedFromGrid = ghostBlock.key !in allBlockKeys
                LaunchedEffect(ghostBlock.key) {
                    ghostProg.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = when {
                                isRemovedFromGrid -> 240
                                pushedDownward -> 185
                                else -> 145
                            },
                            easing = if (isRemovedFromGrid) FastOutSlowInEasing else FastOutLinearInEasing,
                        ),
                    )
                    gridGhosts.remove(entry)
                }
                Box(
                    modifier = Modifier
                        .offset(x = targetXDp, y = targetYDp)
                        .size(width = cellW, height = cellH)
                        .graphicsLayer {
                            val p = ghostProg.value
                            translationY = if (pushedDownward) ghostDropPx * p else 0f
                            val s = 1f - (when {
                                isRemovedFromGrid -> 0.14f
                                pushedDownward -> 0.06f
                                else -> 0.03f
                            }) * p
                            scaleX = s
                            scaleY = s
                            alpha = (1f - p).coerceIn(0f, 1f)
                        },
                ) {
                    ShelfUnifiedTrayBookCell(
                        block = ghostBlock,
                        palette = palette,
                        isSelectionMode = isSelectionMode,
                        isSelected = false,
                        isPartial = false,
                        activeSeriesOverlayKeyState = null,
                        seriesSlotAlpha = AlwaysOneFloatProvider,
                        onCoverPlaced = null,
                        onClick = { _ -> },
                        onLongClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        visibleBlocks.forEachIndexed { idx, block ->
            key(block.key) {
                val col = idx % 3
                val row = idx / 3
                val targetXDp = (cellW + colGap) * col
                val targetYDp = (cellH + rowGap) * row
                val isNewImportCandidate = recentImportArrival.seq > 0L &&
                    block.books.isNotEmpty() &&
                    block.books.all { it.id in recentImportArrival.bookIds }
                // Synchronous 2D slot-delta & pushed-in tracker prevents the 1-frame jump/flash on sort reorder.
                val gridSlotTracker = remember {
                    val wasOnPage = block.key in committedGridState.pageKeys
                    val existedBefore = block.key in committedGridState.allKeys
                    val initPushDy = if (!powerSave && !wasOnPage && existedBefore && !isNewImportCandidate) {
                        val prevGlobalIdx = committedGridState.allIndexMap[block.key] ?: -1
                        if (prevGlobalIdx >= 0) {
                            if (prevGlobalIdx < pageIdx * 9) -stepYPx else stepYPx
                        } else {
                            0f
                        }
                    } else {
                        0f
                    }
                    val hasInitPush = abs(initPushDy) > 0.5f
                    object {
                        var lastSlotIdx = idx
                        var pendingDx = 0f
                        var pendingDy = initPushDy
                        var pendingFadeIn = hasInitPush
                        var hasPending by mutableStateOf(hasInitPush)
                        var generation by mutableIntStateOf(if (hasInitPush) 1 else 0)
                    }
                }
                val deltaX = remember { Animatable(gridSlotTracker.pendingDx) }
                val deltaY = remember { Animatable(gridSlotTracker.pendingDy) }
                val pushInAlpha = remember {
                    Animatable(if (gridSlotTracker.pendingFadeIn && !powerSave) 0f else 1f)
                }

                if (idx != gridSlotTracker.lastSlotIdx) {
                    val prevCol = gridSlotTracker.lastSlotIdx % 3
                    val prevRow = gridSlotTracker.lastSlotIdx / 3
                    val curDx = if (gridSlotTracker.hasPending) gridSlotTracker.pendingDx else deltaX.value
                    val curDy = if (gridSlotTracker.hasPending) gridSlotTracker.pendingDy else deltaY.value
                    val startDx = (prevCol - col) * stepXPx + curDx
                    val startDy = (prevRow - row) * stepYPx + curDy
                    gridSlotTracker.lastSlotIdx = idx
                    gridSlotTracker.pendingDx = if (powerSave) 0f else startDx
                    gridSlotTracker.pendingDy = if (powerSave) 0f else startDy
                    gridSlotTracker.pendingFadeIn = false
                    gridSlotTracker.hasPending = !powerSave && (abs(startDx) > 0.5f || abs(startDy) > 0.5f)
                    gridSlotTracker.generation++
                }

                LaunchedEffect(gridSlotTracker.generation) {
                    if (gridSlotTracker.generation == 0) return@LaunchedEffect
                    val startDx = gridSlotTracker.pendingDx
                    val startDy = gridSlotTracker.pendingDy
                    val needsFadeIn = gridSlotTracker.pendingFadeIn
                    gridSlotTracker.pendingFadeIn = false
                    if (trackCoords && !powerSave && (abs(startDx) > 0.5f || abs(startDy) > 0.5f || needsFadeIn)) {
                        activeGridReorderCounter.intValue += 1
                        try {
                            deltaX.snapTo(startDx)
                            deltaY.snapTo(startDy)
                            if (needsFadeIn) pushInAlpha.snapTo(0f) else if (pushInAlpha.value < 0.999f) pushInAlpha.snapTo(1f)
                            gridSlotTracker.hasPending = false
                            val moveSpec = spring<Float>(dampingRatio = 0.80f, stiffness = 360f, visibilityThreshold = 0.5f)
                            coroutineScope {
                                launch { deltaX.animateTo(0f, animationSpec = moveSpec) }
                                launch { deltaY.animateTo(0f, animationSpec = moveSpec) }
                                if (needsFadeIn) {
                                    launch {
                                        pushInAlpha.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                                        )
                                    }
                                }
                            }
                        } finally {
                            activeGridReorderCounter.intValue = (activeGridReorderCounter.intValue - 1).coerceAtLeast(0)
                        }
                    } else {
                        gridSlotTracker.hasPending = false
                        deltaX.snapTo(0f)
                        deltaY.snapTo(0f)
                        if (pushInAlpha.value < 0.999f) pushInAlpha.snapTo(1f)
                    }
                }

                val isNewFullBlock = recentImportArrival.seq > 0L &&
                    block.books.isNotEmpty() &&
                    block.books.all { it.id in recentImportArrival.bookIds }
                val isSeriesAbsorb = !isNewFullBlock &&
                    recentImportArrival.seq > 0L &&
                    block.books.any { it.id in recentImportArrival.bookIds }
                val enterAnim = remember {
                    Animatable(if (isNewFullBlock && !powerSave) 0f else 1f)
                }
                val pulseScaleAnim = remember { Animatable(1f) }
                var lastPulsedSeq by remember { mutableLongStateOf(0L) }
                LaunchedEffect(recentImportArrival.seq, powerSave) {
                    if (powerSave) {
                        if (enterAnim.value < 0.999f) enterAnim.snapTo(1f)
                        if (pulseScaleAnim.value != 1f) pulseScaleAnim.snapTo(1f)
                        return@LaunchedEffect
                    }
                    if (isNewFullBlock && enterAnim.value < 0.999f) {
                        val newRank = visibleBlocks.take(idx).count { b ->
                            b.books.isNotEmpty() && b.books.all { it.id in recentImportArrival.bookIds }
                        }
                        val staggerMs = (newRank * 22L).coerceAtMost(132L)
                        try {
                            if (staggerMs > 0L) delay(staggerMs)
                            enterAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.82f,
                                    stiffness = 560f,
                                    visibilityThreshold = 0.002f,
                                ),
                            )
                        } finally {
                            if (enterAnim.value < 0.999f) {
                                enterAnim.snapTo(1f)
                            }
                        }
                    } else if (
                        isSeriesAbsorb &&
                        recentImportArrival.seq > 0L &&
                        recentImportArrival.seq != lastPulsedSeq
                    ) {
                        lastPulsedSeq = recentImportArrival.seq
                        try {
                            pulseScaleAnim.snapTo(0.94f)
                            pulseScaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.48f,
                                    stiffness = 440f,
                                    visibilityThreshold = 0.002f,
                                ),
                            )
                        } finally {
                            if (pulseScaleAnim.value != 1f) {
                                pulseScaleAnim.snapTo(1f)
                            }
                        }
                    } else if (enterAnim.value < 0.999f) {
                        enterAnim.snapTo(1f)
                    }
                }

                val blockSelected = block.books.all { it.id in selectedBookIds }
                val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
                val shelfMorphState = LocalHomeShelfMorphState.current
                val shelfPagerTransState = LocalPagerTransitioningState.current
                val onCoverPlacedItem = remember(block.key, trackCoords, shelfMorphState, shelfPagerTransState, block) {
                    if (trackCoords) {
                        { coords: LayoutCoordinates ->
                            onBlockPlaced(block, coords)
                            if (shelfMorphState != null && coords.isAttached) {
                                val isSettled = !shelfMorphState.isActiveState.value &&
                                    shelfPagerTransState?.value != true
                                val existing = shelfMorphState.tab1VisibleCovers[block.key]
                                val rect = if (isSettled) {
                                    coords.unclippedBoundsInRoot()
                                } else {
                                    existing?.boundsInRoot ?: coords.unclippedBoundsInRoot()
                                }
                                if (!rect.isEmpty && rect.left >= -4f && rect.top >= -4f) {
                                    val lead = block.books.first()
                                    shelfMorphState.tab1VisibleCovers[block.key] = ShelfMorphCoverAnchor(
                                        blockKey = block.key,
                                        leadBook = lead,
                                        bookIds = block.books.mapTo(HashSet()) { it.id },
                                        boundsInRoot = rect,
                                        cornerRadiusDp = 10f,
                                        coords = coords,
                                    )
                                }
                            }
                        }
                    } else {
                        null
                    }
                }
                val onClickItem = remember(block) {
                    { bounds: Rect? -> onBlockClick(block, bounds) }
                }
                val onLongClickItem = remember(block) {
                    { onBlockLongClick(block) }
                }

                Box(
                    modifier = Modifier
                        .offset(x = targetXDp, y = targetYDp)
                        .size(width = cellW, height = cellH)
                        .graphicsLayer {
                            // Always read Compose snapshot states unconditionally (including generation & hasPending)
                            // so synchronous composition slot-delta updates invalidate GraphicsLayer on Frame 0 (zero flash!).
                            val syncGen = gridSlotTracker.generation
                            val isPending = gridSlotTracker.hasPending
                            val animDx = deltaX.value
                            val animDy = deltaY.value
                            val eT = enterAnim.value.coerceIn(0f, 1.05f)
                            val pFade = pushInAlpha.value.coerceIn(0f, 1f)
                            val pS = pulseScaleAnim.value
                            val baseS = 0.88f + 0.12f * eT
                            val s = baseS * pS
                            val dxReorder = if (isPending && syncGen >= 0) gridSlotTracker.pendingDx else animDx
                            val dyReorder = if (isPending && syncGen >= 0) gridSlotTracker.pendingDy else animDy
                            translationX = dxReorder
                            translationY = dyReorder + (1f - eT) * enterLiftPx
                            scaleX = s
                            scaleY = s
                            alpha = (eT * pFade).coerceIn(0f, 1f)
                        },
                ) {
                    ShelfUnifiedTrayBookCell(
                        block = block,
                        palette = palette,
                        isSelectionMode = isSelectionMode,
                        isSelected = blockSelected,
                        isPartial = partiallySelected,
                        activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                        seriesSlotAlpha = seriesSlotAlpha,
                        onCoverPlaced = onCoverPlacedItem,
                        onClick = onClickItem,
                        onLongClick = onLongClickItem,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        SideEffect {
            committedGridState.pageKeys = visibleBlocks.mapTo(HashSet()) { it.key }
            committedGridState.allKeys = allBlockKeys
            committedGridState.allIndexMap = allBlockIndexMap
        }
    }
}

@Composable
internal fun LazyItemScope.ShelfPlacementListItemBox(
    suppressPlacementState: State<Boolean>,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.animateItem(
            placementSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 480f,
            ),
        ),
    ) {
        content()
    }
}

internal fun smoothstepSeries(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun lerpRectBounds(a: Rect, b: Rect, t: Float): Rect {
    val f = t.coerceIn(0f, 1f)
    return Rect(
        left = lerpSeriesFloat(a.left, b.left, f),
        top = lerpSeriesFloat(a.top, b.top, f),
        right = lerpSeriesFloat(a.right, b.right, f),
        bottom = lerpSeriesFloat(a.bottom, b.bottom, f),
    )
}

internal class SeriesModalPanelGeometry {
    var overlayW by mutableFloatStateOf(1f)
    var overlayH by mutableFloatStateOf(1f)
    var startCx by mutableFloatStateOf(0.5f)
    var startCy by mutableFloatStateOf(0.5f)
    var startW by mutableFloatStateOf(1f)
    var startH by mutableFloatStateOf(1f)
    var endCx by mutableFloatStateOf(0.5f)
    var endCy by mutableFloatStateOf(0.5f)
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
}

internal class DynamicSeriesModalMorphCornerShape(
    private val originTopCornerPx: Float,
    private val originBottomCornerPx: Float,
    private val targetCornerPx: Float,
    private val panelGeometry: SeriesModalPanelGeometry,
    private val rawWidthTState: State<Float>,
    private val rawHeightTState: State<Float>,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val rawW = rawWidthTState.value
        val rawH = rawHeightTState.value
        val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
        val endW = panelGeometry.endW.coerceAtLeast(1f)
        val endH = panelGeometry.endH.coerceAtLeast(1f)
        val overlayW = panelGeometry.overlayW.coerceAtLeast(1f)
        val overlayH = panelGeometry.overlayH.coerceAtLeast(1f)
        val curW = lerpSeriesFloat(panelGeometry.startW, endW, rawW)
            .coerceIn(16f, (overlayW - 8f).coerceAtLeast(16f))
        val curH = lerpSeriesFloat(panelGeometry.startH, endH, rawH)
            .coerceIn(16f, (overlayH - 8f).coerceAtLeast(16f))
        val safeSx = (curW / endW).coerceAtLeast(0.08f)
        val safeSy = (curH / endH).coerceAtLeast(0.08f)
        // Use a uniform circular corner radius (rx == ry) via average scale so Skia OpenGL takes its
        // fast analytic rounded-rect clipper instead of allocating an offscreen AA clip-mask FBO per frame.
        val avgScale = ((safeSx + safeSy) * 0.5f).coerceAtLeast(0.08f)
        val desiredTop = lerpSeriesFloat(originTopCornerPx, targetCornerPx, boundsT).coerceAtLeast(0f)
        val desiredBottom = lerpSeriesFloat(originBottomCornerPx, targetCornerPx, boundsT).coerceAtLeast(0f)
        val maxR = minOf(size.width, size.height) * 0.5f
        val topR = (desiredTop / avgScale).coerceIn(0f, maxR)
        val bottomR = (desiredBottom / avgScale).coerceIn(0f, maxR)
        val topCorner = CornerRadius(topR, topR)
        val bottomCorner = CornerRadius(bottomR, bottomR)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = topCorner,
                topRight = topCorner,
                bottomRight = bottomCorner,
                bottomLeft = bottomCorner,
            ),
        )
    }
}

internal class SeriesModalMorphCornerShape(
    private val topRadiusX: Float,
    private val topRadiusY: Float = topRadiusX,
    private val bottomRadiusX: Float = topRadiusX,
    private val bottomRadiusY: Float = topRadiusY,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val maxRx = size.width * 0.5f
        val maxRy = size.height * 0.5f
        val topCorner = CornerRadius(
            x = topRadiusX.coerceIn(0f, maxRx),
            y = topRadiusY.coerceIn(0f, maxRy),
        )
        val bottomCorner = CornerRadius(
            x = bottomRadiusX.coerceIn(0f, maxRx),
            y = bottomRadiusY.coerceIn(0f, maxRy),
        )
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = topCorner,
                topRight = topCorner,
                bottomRight = bottomCorner,
                bottomLeft = bottomCorner,
            ),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SeriesModalMorphCornerShape &&
            other.topRadiusX == topRadiusX &&
            other.topRadiusY == topRadiusY &&
            other.bottomRadiusX == bottomRadiusX &&
            other.bottomRadiusY == bottomRadiusY

    override fun hashCode(): Int {
        var result = topRadiusX.hashCode()
        result = 31 * result + topRadiusY.hashCode()
        result = 31 * result + bottomRadiusX.hashCode()
        result = 31 * result + bottomRadiusY.hashCode()
        return result
    }
}

internal fun lerpSeriesFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
