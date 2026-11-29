package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable as FloatAnimatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Shared easing curve so outgoing and incoming paged book layers travel at unified velocity. */
internal val UnifiedVerticalPageFlipEasing = CubicBezierEasing(0.22f, 0.68f, 0.30f, 1.0f)

internal const val VERTICAL_PAGE_PREVIEW_BRIDGE_UP_DP = 88f
internal const val VERTICAL_PAGE_PREVIEW_BRIDGE_DOWN_DP = 44f

/** Computes live preview translation for the adjacent page following a vertical drag offset. */
internal fun computeVerticalPagePreviewOffsetPx(
    pullPx: Float,
    dir: Int,
    pitchPx: Float,
    travelInPx: Float,
    itemHeightPx: Float,
    topBoundaryLocalPx: Float,
    previewEdgeMarginPx: Float,
    previewBridgeUpPx: Float,
    previewBridgeDownPx: Float,
): Float {
    val safePitch = pitchPx.coerceAtLeast(1f)
    return if (dir > 0) {
        val startAnchorUp = maxOf(safePitch, travelInPx)
        val extraGap = (startAnchorUp - safePitch).coerceAtLeast(0f)
        val merge = ((-pullPx) / previewBridgeUpPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val remainExtra = extraGap * (1f - merge) * (1f - merge)
        pullPx + safePitch + remainExtra
    } else {
        val startAnchorDown = minOf(-safePitch, topBoundaryLocalPx - itemHeightPx - previewEdgeMarginPx)
        val extraTuck = (-safePitch - startAnchorDown).coerceAtLeast(0f)
        val merge = (pullPx / previewBridgeDownPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val remainExtra = extraTuck * (1f - merge) * (1f - merge)
        pullPx - safePitch - remainExtra
    }
}

internal fun evalVerticalPageOutOffsetPx(
    progress: Float,
    direction: Int,
    startOffsetPx: Float,
    inStartOffsetPx: Float,
    travelOutPx: Float,
    travelInPx: Float,
): Float {
    val flipEase = UnifiedVerticalPageFlipEasing.transform(progress.coerceIn(0f, 1f))
    val inTravel = abs(inStartOffsetPx)
    return if (direction > 0) {
        val neededOut = (travelOutPx + startOffsetPx).coerceAtLeast(1f)
        val delta = maxOf(inTravel, neededOut)
        startOffsetPx - delta * flipEase
    } else {
        val neededOut = (travelInPx - startOffsetPx).coerceAtLeast(1f)
        val delta = maxOf(inTravel, neededOut)
        startOffsetPx + delta * flipEase
    }
}

internal data class AlignedShelfGridGeometry(
    val row1TopDp: Dp,
    val rowHeightDp: Dp,
    val rowGapDp: Dp,
    val coverWidthDp: Dp,
    val coverHeightDp: Dp,
    val slotWidthDp: Dp,
    val textReserveDp: Dp,
)

/**
 * Fallback cover top/bottom bounds matching `ReadingNowScreen`'s "最近阅读" row
 * when `ShelfScreen` renders in isolation before Tab 0 reports live coordinates.
 */
internal fun computeReadingNowFallbackRecentCoverBoundsDp(
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    topInsetDp: Dp,
    bottomInsetDp: Dp,
): Pair<Dp, Dp> {
    val dockBottom = com.squartor.reader.ui.glass.computeMainDockBottomDp(bottomInsetDp)
    val columnBottomPad = (dockBottom * 2 + 62.dp - 8.dp).coerceAtLeast(80.dp)
    val contentTopClearance = topInsetDp + 10.dp + 44.dp + 16.dp
    val availableBody = (containerHeightDp - contentTopClearance - columnBottomPad).coerceAtLeast(368.dp)
    val usableCards = (availableBody - 24.dp).coerceAtLeast(364.dp)
    val footprintH = (usableCards * 0.28f).coerceIn(114.dp, 142.dp)
    val heroH = (usableCards * 0.35f).coerceIn(168.dp, 192.dp)
    val upperPlateauBase = contentTopClearance + 16.dp + footprintH + 12.dp + heroH
    val flipBoxTop = upperPlateauBase + 20.dp + 32.dp + 6.dp + 4.dp
    val stageAvail = (containerHeightDp - columnBottomPad - 28.dp - flipBoxTop).coerceAtLeast(148.dp)
    val cardH = (stageAvail - 6.dp).coerceIn(146.dp, 212.dp)
    val slotW = ((containerWidthDp - 40.dp - 24.dp) / 3f).coerceIn(96.dp, 134.dp)
    val maxCoverW = (slotW - 8.dp).coerceAtLeast(72.dp)
    val maxCoverH = (cardH - 34.dp - 7.dp).coerceAtLeast(100.dp)
    val coverH = minOf(maxCoverH, (maxCoverW.value / 0.70f).dp)
    return flipBoxTop to (flipBoxTop + coverH)
}

/**
 * Computes 2x2 four-grid magazine-scale sizing for the display bookshelf while keeping
 * Row 1 tracking search expand 1:1 (translating cleanly downward without shrinking covers)
 * and preventing Row 2 from bleeding into the bottom chevron or Dock.
 */
internal fun computeAlignedShelfGridGeometry(
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    gridBaseTopDp: Dp,
    searchShiftDp: Dp,
    chevronTopDp: Dp,
    recentCoverTopDp: Dp,
    recentCoverBottomDp: Dp,
): AlignedShelfGridGeometry {
    val textReserve = 66.dp
    val restingGapMin = 12.dp
    val restingGapMax = 24.dp
    val minGap = 10.dp
    val slotW = ((containerWidthDp - 40.dp - 18.dp) / 2f).coerceIn(120.dp, 188.dp)
    val safeBottomLimit = (chevronTopDp - 8.dp).coerceAtLeast(gridBaseTopDp + 320.dp)
    val availableAtRest = (safeBottomLimit - gridBaseTopDp).coerceAtLeast(320.dp)
    val maxCoverHFromWidth = (slotW.value / 0.71f).dp
    val maxCoverHToFit = ((availableAtRest - restingGapMin) / 2f - textReserve).coerceAtLeast(108.dp)
    val restingCoverH = minOf(maxCoverHFromWidth, maxCoverHToFit).coerceAtLeast(108.dp)
    val restingRowH = restingCoverH + textReserve
    val restingGapResolved = (availableAtRest - restingRowH * 2f).coerceIn(minGap, restingGapMax)

    val row1Top = gridBaseTopDp + searchShiftDp
    val resolvedCoverH = restingCoverH
    val resolvedRowGap = restingGapResolved
    val resolvedRowH = resolvedCoverH + textReserve
    val coverW = (resolvedCoverH.value * 0.71f).dp.coerceAtMost(slotW)
    return AlignedShelfGridGeometry(
        row1TopDp = row1Top,
        rowHeightDp = resolvedRowH,
        rowGapDp = resolvedRowGap,
        coverWidthDp = coverW,
        coverHeightDp = resolvedCoverH,
        slotWidthDp = slotW,
        textReserveDp = textReserve,
    )
}

/**
 * Shared persistent bottom flip chevron host mounted once above the Dock in MainAppShell so
 * switching between Tab 0 (在读) and Tab 1 (书架) reuses the exact same chevron with zero reload.
 */
@Stable
internal class SharedPagerChevronSlot {
    var visible by mutableStateOf(false)
    var isAtLastPage by mutableStateOf(false)
    var isFlipping by mutableStateOf(false)
    var accentColor by mutableStateOf(Color.Unspecified)
    var forwardContentDescription by mutableStateOf("上翻查看更多")
    var backwardContentDescription by mutableStateOf("返回第一页")
    var dragFadeProvider: () -> Float = { 1f }
    var onClick: () -> Unit = {}
}

@Stable
internal class SharedPagerChevronHost {
    val tab0 = SharedPagerChevronSlot()
    val tab1 = SharedPagerChevronSlot()
}

internal val LocalSharedPagerChevronHost = compositionLocalOf<SharedPagerChevronHost?> { null }

/** Bottom coaxial flip chevron cue shared by ReadingNowScreen and ShelfScreen Grid3. */
@Composable
internal fun PagerChevronCue(
    accentColor: Color,
    isAtLastPage: Boolean,
    isFlipping: Boolean,
    isActiveState: State<Boolean>,
    isVisibleState: State<Boolean>,
    pagerTransitioningState: State<Boolean>?,
    forwardContentDescription: String,
    backwardContentDescription: String,
    anchorCenterXPxProvider: () -> Float = { -1f },
    dragFadeProvider: () -> Float = { 1f },
    onClick: () -> Unit,
) {
    val arrowRotState = animateFloatAsState(
        targetValue = if (isAtLastPage) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "pagerArrowDir",
    )
    val flipFadeAnim = remember { FloatAnimatable(if (isFlipping) 0f else 1f) }
    val bobOffsetAnim = remember { FloatAnimatable(0f) }
    var lastNudgedPageState by remember { mutableStateOf(isAtLastPage) }
    LaunchedEffect(isFlipping) {
        if (isFlipping) {
            flipFadeAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
            )
        } else {
            if (flipFadeAnim.value < 0.999f) {
                flipFadeAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    LaunchedEffect(isAtLastPage, isFlipping) {
        if (isFlipping || lastNudgedPageState == isAtLastPage) return@LaunchedEffect
        lastNudgedPageState = isAtLastPage
        if (!isVisibleState.value || !isActiveState.value || pagerTransitioningState?.value == true) {
            if (bobOffsetAnim.value != 0f) bobOffsetAnim.snapTo(0f)
            return@LaunchedEffect
        }
        val peak = if (isAtLastPage) 2.2f else -2.2f
        bobOffsetAnim.animateTo(
            targetValue = peak,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
        bobOffsetAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 560f),
        )
    }
    var boxLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var boxWidthPx by remember { mutableFloatStateOf(0f) }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onPlaced { coords ->
                val left = coords.positionInRoot().x
                val w = coords.size.width.toFloat()
                if (abs(boxLeftInRootPx - left) > 0.25f) boxLeftInRootPx = left
                if (abs(boxWidthPx - w) > 0.25f) boxWidthPx = w
            }
            .semantics {
                contentDescription = if (isAtLastPage) backwardContentDescription else forwardContentDescription
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier
                .size(26.dp)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        val targetCx = anchorCenterXPxProvider()
                        val dx = if (targetCx > 0f && boxWidthPx > 1f) {
                            (targetCx - (boxLeftInRootPx + boxWidthPx * 0.5f)).roundToInt()
                        } else {
                            0
                        }
                        placeable.placeRelative(dx, 0)
                    }
                }
                .graphicsLayer {
                    alpha = (dragFadeProvider() * flipFadeAnim.value).coerceIn(0f, 1f)
                    translationY = bobOffsetAnim.value.dp.toPx()
                    rotationZ = arrowRotState.value
                },
        )
    }
}
