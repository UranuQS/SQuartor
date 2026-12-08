package com.squartor.reader.ui.reader

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun ReaderPanelFastScrollbar(
    listState: LazyListState,
    totalCount: Int,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestTotalCount by rememberUpdatedState(totalCount)

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val visibleInfo by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            val count = info.totalItemsCount
            val hasOverflow = count > 1 &&
                visible.isNotEmpty() &&
                (count > visible.size || listState.canScrollForward || listState.canScrollBackward)
            val avgItemH = if (visible.isNotEmpty()) {
                (visible.sumOf { it.size }.toFloat() / visible.size).coerceAtLeast(1f)
            } else {
                1f
            }
            val viewportH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val visibleEst = (viewportH / avgItemH).coerceIn(1f, count.toFloat().coerceAtLeast(1f))
            val maxFirst = (count.toFloat() - visibleEst).coerceAtLeast(1f)
            val firstFrac = (listState.firstVisibleItemScrollOffset / avgItemH).coerceIn(0f, 1f)
            val rawProgress = when {
                !listState.canScrollBackward -> 0f
                !listState.canScrollForward -> 1f
                else -> ((listState.firstVisibleItemIndex + firstFrac) / maxFirst).coerceIn(0f, 1f)
            }
            Triple(hasOverflow, (visibleEst / count.coerceAtLeast(1)).coerceIn(0.06f, 0.45f), rawProgress)
        }
    }

    val (hasOverflow, thumbRatio, scrollProgress) = visibleInfo
    if (!hasOverflow || totalCount <= 1) return

    val activeFraction = if (isDragging) dragFraction else scrollProgress
    val isScrollingOrDragging = isDragging || listState.isScrollInProgress
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "tocScrollbarWidth",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.88f
            isScrollingOrDragging -> 0.68f
            else -> 0.36f
        },
        animationSpec = tween(durationMillis = if (isScrollingOrDragging) 90 else 280),
        label = "tocScrollbarAlpha",
    )

    val minThumbPx = with(density) { 36.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx > 1f) {
        (trackHeightPx * thumbRatio).coerceIn(minThumbPx.coerceAtMost(trackHeightPx * 0.45f), trackHeightPx * 0.50f)
    } else {
        minThumbPx
    }
    val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
    val thumbOffsetPx = (activeFraction.coerceIn(0f, 1f) * travelPx).roundToInt()

    val accentThumbColor = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.25f)
    } else {
        palette.accentText
    }
    val thumbColor = if (isDragging) {
        accentThumbColor.copy(alpha = thumbAlpha)
    } else {
        glass.text.copy(alpha = thumbAlpha)
    }

    fun jumpToPointerY(pointerY: Float) {
        val count = latestTotalCount
        if (count <= 1 || trackHeightPx <= thumbHeightPx + 1f) return
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val frac = ((pointerY - thumbHeightPx * 0.5f) / usable).coerceIn(0f, 1f)
        dragFraction = frac
        val targetIdx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
        val bucketCount = minOf(count - 1, 36).coerceAtLeast(1)
        val bucket = (frac * bucketCount).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            listState.scrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .width(24.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(0f) }
            .pointerInput(listState) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    lastHapticBucket = -1
                    jumpToPointerY(offset.y)
                }
            }
            .pointerInput(listState) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!latestEnabled) return@detectDragGestures
                        isDragging = true
                        lastHapticBucket = -1
                        jumpToPointerY(startOffset.y)
                    },
                    onDrag = { change, _ ->
                        if (!isDragging) return@detectDragGestures
                        change.consume()
                        jumpToPointerY(change.position.y)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 2.dp)
                .offset { IntOffset(x = 0, y = thumbOffsetPx) }
                .width(thumbWidthDp)
                .height(with(density) { thumbHeightPx.toDp() })
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
internal fun ReaderPanelGridFastScrollbar(
    gridState: LazyGridState,
    totalCount: Int,
    columns: Int,
    palette: AppPalette,
    glass: ReaderGlassColors,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestTotalCount by rememberUpdatedState(totalCount)
    val safeCols = columns.coerceAtLeast(1)

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragPageNumber by remember { mutableIntStateOf(1) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val visibleInfo by remember(gridState, safeCols) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val visible = info.visibleItemsInfo
            val count = info.totalItemsCount
            val totalRows = ((count + safeCols - 1) / safeCols).coerceAtLeast(1)
            val hasOverflow = count > safeCols &&
                visible.isNotEmpty() &&
                (count > visible.size || gridState.canScrollForward || gridState.canScrollBackward)
            val avgRowH = if (visible.isNotEmpty()) {
                (visible.sumOf { it.size.height }.toFloat() / visible.size + info.mainAxisItemSpacing).coerceAtLeast(1f)
            } else {
                1f
            }
            val viewportH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
            val visibleRowsEst = (viewportH / avgRowH).coerceIn(1f, totalRows.toFloat())
            val maxFirstRow = (totalRows.toFloat() - visibleRowsEst).coerceAtLeast(1f)
            val firstVisibleRow = gridState.firstVisibleItemIndex / safeCols
            val firstRowFrac = (gridState.firstVisibleItemScrollOffset / avgRowH).coerceIn(0f, 1f)
            val rawProgress = when {
                !gridState.canScrollBackward -> 0f
                !gridState.canScrollForward -> 1f
                else -> ((firstVisibleRow + firstRowFrac) / maxFirstRow).coerceIn(0f, 1f)
            }
            Triple(hasOverflow, (visibleRowsEst / totalRows.toFloat()).coerceIn(0.06f, 0.45f), rawProgress)
        }
    }

    val (hasOverflow, thumbRatio, scrollProgress) = visibleInfo
    if (!hasOverflow || totalCount <= safeCols) return

    val activeFraction = if (isDragging) dragFraction else scrollProgress
    val isScrollingOrDragging = isDragging || gridState.isScrollInProgress
    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "mangaTocScrollbarWidth",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 0.90f
            isScrollingOrDragging -> 0.72f
            else -> 0.40f
        },
        animationSpec = tween(durationMillis = if (isScrollingOrDragging) 90 else 280),
        label = "mangaTocScrollbarAlpha",
    )

    val minThumbPx = with(density) { 40.dp.toPx() }
    val thumbHeightPx = if (trackHeightPx > 1f) {
        (trackHeightPx * thumbRatio).coerceIn(minThumbPx.coerceAtMost(trackHeightPx * 0.45f), trackHeightPx * 0.50f)
    } else {
        minThumbPx
    }
    val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
    val thumbOffsetPx = (activeFraction.coerceIn(0f, 1f) * travelPx).roundToInt()

    val accentThumbColor = if (glass.dark) {
        lerpColor(palette.primarySoft, Color.White, 0.25f)
    } else {
        palette.accentText
    }
    val thumbColor = if (isDragging) {
        accentThumbColor.copy(alpha = thumbAlpha)
    } else {
        glass.text.copy(alpha = thumbAlpha)
    }

    fun jumpToPointerY(pointerY: Float) {
        val count = latestTotalCount
        if (count <= 1 || trackHeightPx <= thumbHeightPx + 1f) return
        val usable = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val frac = ((pointerY - thumbHeightPx * 0.5f) / usable).coerceIn(0f, 1f)
        dragFraction = frac
        val totalRows = ((count + safeCols - 1) / safeCols).coerceAtLeast(1)
        val targetRow = (frac * (totalRows - 1)).roundToInt().coerceIn(0, totalRows - 1)
        val targetIdx = (targetRow * safeCols).coerceIn(0, count - 1)
        dragPageNumber = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1) + 1
        val bucketCount = minOf(totalRows - 1, 40).coerceAtLeast(1)
        val bucket = (frac * bucketCount).roundToInt()
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            gridState.scrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .width(28.dp)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(0f) }
            .pointerInput(gridState) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    lastHapticBucket = -1
                    jumpToPointerY(offset.y)
                }
            }
            .pointerInput(gridState) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!latestEnabled) return@detectDragGestures
                        isDragging = true
                        lastHapticBucket = -1
                        jumpToPointerY(startOffset.y)
                    },
                    onDrag = { change, _ ->
                        if (!isDragging) return@detectDragGestures
                        change.consume()
                        jumpToPointerY(change.position.y)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        if (isDragging) {
            val badgeBg = if (glass.dark) Color(0xE61C1E22) else Color(0xEBFFFFFF)
            val badgeHeightPx = with(density) { 26.dp.toPx() }
            val badgeOffsetY = (thumbOffsetPx + ((thumbHeightPx - badgeHeightPx) * 0.5f).roundToInt())
                .coerceIn(0, (trackHeightPx - badgeHeightPx).roundToInt().coerceAtLeast(0))
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentWidth(unbounded = true, align = Alignment.End)
                    .offset {
                        IntOffset(
                            x = -with(density) { 18.dp.roundToPx() },
                            y = badgeOffsetY,
                        )
                    }
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(
                        width = 0.6.dp,
                        color = glass.text.copy(alpha = if (glass.dark) 0.16f else 0.10f),
                        shape = CircleShape,
                    )
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$dragPageNumber / $totalCount",
                    color = glass.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(11.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        // 在右侧 12dp 留白通道正中渲染滑块：静止 4dp（左右各 4dp），拖动 6dp（左右各 3dp），绝不贴边或撞卡片
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(12.dp)
                .offset { IntOffset(x = 0, y = thumbOffsetPx) },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(thumbWidthDp)
                    .height(with(density) { thumbHeightPx.toDp() })
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

