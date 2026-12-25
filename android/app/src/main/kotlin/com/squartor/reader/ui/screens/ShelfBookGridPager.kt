package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.EdgeVeilKind
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.ScrollEdgeSpec
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.state.BookImportArrival
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal enum class ShelfViewMode(val label: String) {
    Grid3("三列网格"),
    ListView("列表视图"),
}

internal enum class ShelfBrowseMode(val label: String) {
    PagedFlip("分页切换"),
    ContinuousScroll("连续滚动"),
}

internal enum class ShelfSortMode(val label: String) {
    Manual("手动排序"),
    Recent("按最近阅读"),
    Title("按书名排序"),
    Imported("按导入时间"),
    Progress("按阅读进度"),
}

internal class SeriesModalLiveHolder {
    @Volatile
    var boundsT: Float = 0f

    @Volatile
    var contentAlpha: Float = 0f

    var collapsedToGrid by mutableStateOf(false)

    var dismissedByDoubleBack by mutableStateOf(false)

    @Volatile
    var activeLeadBook: BookEntry? = null

    @Volatile
    var lastSeriesKey: String? = null

    @Volatile
    var lastStackRect: Rect? = null

    val activeOverlayKeyState = mutableStateOf<String?>(null)

    val openTileRects = mutableMapOf<String, Rect>()

    @Volatile
    var topEdgeBlurEnabled: Boolean = false

    @Volatile
    var topEdgeFadeStartPx: Float = 0f

    @Volatile
    var topEdgeFadeEndPx: Float = 0f

    @Volatile
    var bottomEdgeBlurEnabled: Boolean = false

    @Volatile
    var bottomEdgeFadeSpanPx: Float = 0f

    @Volatile
    var bottomEdgeFadeInsetPx: Float = 0f

    @Volatile
    var edgeMaxBlurPx: Float = 0f
}

@Composable
internal fun IsolatedRecomposeScope(content: @Composable () -> Unit) {
    content()
}

internal class ShelfBookGridPagerHandle {
    var settledPage by mutableIntStateOf(0)
    var totalPages by mutableIntStateOf(0)
    var transitioningFromPage by mutableStateOf<Int?>(null)
    var isDraggingOrRebounding by mutableStateOf(false)
    val dragOffsetState = mutableFloatStateOf(0f)
    var resetNonce by mutableIntStateOf(0)
    var onChevronFlipRequested: (() -> Unit)? = null

    fun resetToFirstPage() {
        settledPage = 0
        transitioningFromPage = null
        isDraggingOrRebounding = false
        dragOffsetState.floatValue = 0f
        resetNonce++
    }
}

/**
 * 书架三列画廊分页容器（3×3 = 9 本/页，支持可打断竖向跟手翻页与欠阻尼弹簧吸附）。
 */
internal fun shelfTopScrollEdgeSpec(topInset: Dp): ScrollEdgeSpec = ScrollEdgeSpec(
    kind = EdgeVeilKind.SheetTop,
    topFadeStart = 0.dp,
    topFadeEnd = topInset + 18.dp,
    bottomFadeSpan = 0.dp,
    bottomFadeInset = 0.dp,
    maxBlur = 7.dp,
)

@Composable
internal fun ShelfBookGridPager(
    blocks: List<ShelfBookBlock>,
    recentImportArrival: BookImportArrival = BookImportArrival(),
    handle: ShelfBookGridPagerHandle,
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    shelfBoxTopInRootPx: Float,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    topInset: Dp,
    bottomInset: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onVisualStateChanged: () -> Unit,
    headerScrollState: ShelfHeaderScrollState? = null,
    headerSpacerHeightDp: Dp = 0.dp,
    collapseDistancePx: Float = 0f,
) {
    val density = LocalDensity.current
    val hasHeaderSpacer = headerSpacerHeightDp > 0.dp
    val pages = remember(blocks, hasHeaderSpacer) {
        if (!hasHeaderSpacer) {
            blocks.chunked(9)
        } else if (blocks.isEmpty()) {
            emptyList()
        } else {
            buildList {
                add(blocks.take(6))
                if (blocks.size > 6) {
                    addAll(blocks.drop(6).chunked(9))
                }
            }
        }
    }
    val allBlockKeys = remember(blocks) { blocks.mapTo(HashSet()) { it.key } }
    val allBlockIndexMap = remember(blocks) {
        HashMap<String, Int>(blocks.size * 2).apply {
            blocks.forEachIndexed { i, b -> put(b.key, i) }
        }
    }
    val totalPages = pages.size
    val maxPageIndex = (totalPages - 1).coerceAtLeast(0)

    val flipController = rememberShelfBookGridPageFlipController(
        handle = handle,
        totalPages = totalPages,
        maxPageIndex = maxPageIndex,
        isActiveRenderTarget = isActiveRenderTarget,
        onVisualStateChanged = onVisualStateChanged,
    )
    val pagePosAnim = flipController.pagePosAnim

    if (headerScrollState != null && isActiveRenderTarget) {
        val safeCollapse = collapseDistancePx.coerceAtLeast(1f)
        val livePagerScrollProvider = remember(pagePosAnim, safeCollapse) {
            { pagePosAnim.value.coerceAtLeast(0f) * safeCollapse }
        }
        val scrollToTopPagerAction = remember(flipController) {
            { flipController.animateToPage(0, 0f) }
        }
        androidx.compose.runtime.SideEffect {
            if (headerScrollState.activeScrollPxProvider !== livePagerScrollProvider) {
                headerScrollState.activeScrollPxProvider = livePagerScrollProvider
            }
            if (headerScrollState.activeRealScrollPxProvider !== livePagerScrollProvider) {
                headerScrollState.activeRealScrollPxProvider = livePagerScrollProvider
            }
            if (headerScrollState.activeScrollToTopAction !== scrollToTopPagerAction) {
                headerScrollState.activeScrollToTopAction = scrollToTopPagerAction
            }
            headerScrollState.stickyTuckRequestedState.value = false
        }
    }

    // 三列纯画廊垂直几何（Page 0 位于瀑布流与骑跨筛选条下方呈 2×3 = 6 本，Page 1+ 满屏呈 3×3 = 9 本）：
    // - 严格对齐连续滚动首屏位置（切换「分页切换 ↔ 连续滚动」首屏 0px 跳变）；
    // - 向上拖拽 Page 0 -> Page 1 时 1:1 驱动顶部瀑布流 0.5x 视差淡出与中间筛选条淡淡消失。
    val topStartDp = topEdgeClearance
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topStartDp - 6.dp).coerceAtLeast(380.dp)
    val gridWidthDp = (containerWidthDp - 32.dp).coerceAtLeast(240.dp)
    val colGapDp = 10.5.dp
    val rowGapDp = 10.dp
    val stackHeadroomDp = 5.dp
    val captionHeightDp = 31.5.dp
    val naturalCellWDp = ((gridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
    val maxRowSlotHDp = ((availStageHeightDp - rowGapDp * 2f) / 3f).coerceAtLeast(120.dp)
    val coverHeightDp = minOf(naturalCellWDp * 1.40f, (maxRowSlotHDp - stackHeadroomDp - captionHeightDp).coerceAtLeast(88.dp))
    val rowCellHeightDp = stackHeadroomDp + coverHeightDp + captionHeightDp
    val pageContentHeightDp = (rowCellHeightDp * 3f + rowGapDp * 2f).coerceAtMost(availStageHeightDp)
    val extraStageSlackDp = (availStageHeightDp - pageContentHeightDp).coerceAtLeast(0.dp)
    val basePageTopDp = topStartDp + extraStageSlackDp * 0.30f
    val row3Layout = remember(containerWidthDp, dockTopDp, headerSpacerHeightDp, topStartDp, hasHeaderSpacer) {
        val minFirstTop = if (hasHeaderSpacer) headerSpacerHeightDp else topStartDp
        computeShelfGridRow3DockLayout(
            containerWidthDp = containerWidthDp,
            dockTopDp = dockTopDp,
            minFirstRowTopDp = minFirstTop,
            colGapDp = colGapDp,
            stackHeadroomDp = stackHeadroomDp,
            captionHeightDp = captionHeightDp,
        )
    }
    val page0ContentHeightDp = if (hasHeaderSpacer) {
        row3Layout.rowCellHeightDp * 2f + row3Layout.rowGapDp
    } else {
        pageContentHeightDp
    }
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
    val page0TopDp = (if (hasHeaderSpacer) row3Layout.firstRowTopDp else basePageTopDp) + searchShiftDp
    val pageTopDp = basePageTopDp + searchShiftDp
    val pagePitchDp = (dockTopDp - basePageTopDp + 4.dp).coerceAtLeast(pageContentHeightDp + 14.dp)
    val pagePitchPx = with(density) { pagePitchDp.toPx().coerceAtLeast(1f) }
    val latestPagePitchPx by rememberUpdatedState(pagePitchPx)

    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val hasTopContentOverlap by remember {
        derivedStateOf { pagePosAnim.value > 0.002f }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeVeil(
                spec = topVeilSpec,
                enableTop = hasTopContentOverlap,
                enableBottom = false,
                enabled = true,
            )
            .shelfBookGridVerticalPageFlipGesture(
                totalPages = totalPages,
                maxPageIndex = maxPageIndex,
                handle = handle,
                controller = flipController,
                latestPagePitchPxProvider = { latestPagePitchPx },
                useTanhOverscroll = true,
            ),
    ) {
        val visiblePageRange by remember(maxPageIndex) {
            derivedStateOf {
                val pos = pagePosAnim.value
                val first = (floor(pos).toInt() - 1).coerceAtLeast(0)
                // 静止时也渲染 safePage + 1，让下一页大卡片顶部圆角直接停在 Dock 栏下方并被 Dock 玻璃实时覆盖折射
                val last = (ceil(pos).toInt() + 1).coerceAtMost(maxPageIndex)
                first..last
            }
        }
        for (pageIdx in visiblePageRange) {
            val pageBlocks = pages.getOrNull(pageIdx) ?: continue
            val isHeroFirstPage = hasHeaderSpacer && pageIdx == 0
            val curPageTopDp = if (isHeroFirstPage) page0TopDp else pageTopDp
            val curPageHeightDp = if (isHeroFirstPage) page0ContentHeightDp else pageContentHeightDp
            val curRowsPerPage = if (isHeroFirstPage) 2 else 3
            val curPageEndIdx = if (!hasHeaderSpacer) {
                (pageIdx + 1) * 9
            } else if (pageIdx == 0) {
                6
            } else {
                6 + pageIdx * 9
            }
            key(pageIdx) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = curPageTopDp, start = 16.dp, end = 16.dp)
                        .height(curPageHeightDp)
                        .graphicsLayer {
                            val belowProgress = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                            translationY = (pageIdx.toFloat() - pagePosAnim.value) * pagePitchPx
                            alpha = 1f - 0.30f * belowProgress
                            // ModulateAlpha avoids allocating a 968x1688 offscreen alpha saveLayer
                            // on every Shelf/Tab-switch frame (5x/frame inside Vitro captures).
                            compositingStrategy = if (belowProgress > 0.001f) {
                                CompositingStrategy.ModulateAlpha
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                ) {
                    ShelfBookGridPage(
                        pageIdx = pageIdx,
                        pageBlocks = pageBlocks,
                        allBlockKeys = allBlockKeys,
                        allBlockIndexMap = allBlockIndexMap,
                        recentImportArrival = recentImportArrival,
                        palette = palette,
                        isSelectionMode = isSelectionMode,
                        selectedBookIds = selectedBookIds,
                        trackCoords = isActiveRenderTarget &&
                            pageIdx in handle.settledPage..(handle.settledPage + 1) &&
                            handle.transitioningFromPage == null,
                        activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                        seriesSlotAlpha = seriesSlotAlpha,
                        onBlockPlaced = onBlockPlaced,
                        onBlockClick = onBlockClick,
                        onBlockLongClick = onBlockLongClick,
                        rowsPerPage = curRowsPerPage,
                        pageEndGlobalIndex = curPageEndIdx,
                    )
                }
            }
        }
    }
}

@Immutable
internal data class ShelfListRowMetrics(
    val rowSlotHeightDp: Dp,
    val rowVerticalPadDp: Dp,
    val coverHeightDp: Dp = (rowSlotHeightDp - rowVerticalPadDp * 2).coerceAtLeast(112.dp),
    val coverWidthDp: Dp = (coverHeightDp.value * 0.67f).dp,
)

internal val DEFAULT_SERIES_LIST_ROW_METRICS = ShelfListRowMetrics(
    rowSlotHeightDp = 198.dp,
    rowVerticalPadDp = 20.dp,
)

/**
 * Single source of truth for Bookshelf List & Series Modal List row geometry so
 * cover height, aspect ratio (0.67), vertical breathing padding, and total row pitch
 * match 1:1 across every screen size and density.
 */
internal fun computeShelfListRowMetrics(
    containerHeightDp: Dp,
    topEdgeClearance: Dp,
    dockPillTopFromBottom: Dp,
    isContinuousScroll: Boolean,
    hasHeaderSpacer: Boolean = false,
    headerSpacerHeightDp: Dp = 0.dp,
): ShelfListRowMetrics {
    val topDividerDp = topEdgeClearance + 2.dp
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topDividerDp).coerceAtLeast(420.dp)
    return if (isContinuousScroll) {
        val rawSlotHeightDp = (availStageHeightDp / 3f).coerceAtLeast(140.dp)
        // Continuous-scroll 4th-row cover top aligns flush (+0dp) with Mini-Dock top, 1:1 with Discovery!
        val rowVerticalPadDp = ((rawSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 24.dp)
        val rowSlotHeightDp = ((availStageHeightDp - rowVerticalPadDp) / 3f).coerceAtLeast(140.dp)
        ShelfListRowMetrics(
            rowSlotHeightDp = rowSlotHeightDp,
            rowVerticalPadDp = rowVerticalPadDp,
        )
    } else {
        val page0AvailHeightDp = (dockTopDp - headerSpacerHeightDp).coerceAtLeast(280.dp)
        val rowSlotHeightDp = if (hasHeaderSpacer) {
            minOf(availStageHeightDp / 3f, page0AvailHeightDp / 2f).coerceAtLeast(140.dp)
        } else {
            (availStageHeightDp / 3f).coerceAtLeast(140.dp)
        }
        val rowVerticalPadDp = ((rowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 26.dp)
        ShelfListRowMetrics(
            rowSlotHeightDp = rowSlotHeightDp,
            rowVerticalPadDp = rowVerticalPadDp,
        )
    }
}

/**
 * 书架单列大封面分页切换容器（每页 3 行、上下翻页、大行距 + 同宽细分割线）：
 * - 三行等分顶部分界线至底部 Dock 顶边之间的可视舞台，静止时完整呈递 3 本书、无第 4 行被 Dock 半截切；
 * - 复用网格同源的可打断手势跟手拖拽与欠阻尼弹簧吸附物理，120Hz/144Hz 零重组丝滑上下切页。
 */
@Composable
internal fun ShelfListVerticalPager(
    blocks: List<ShelfBookBlock>,
    recentImportArrival: BookImportArrival = BookImportArrival(),
    handle: ShelfBookGridPagerHandle,
    containerHeightDp: Dp,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onEditMeta: (BookEntry) -> Unit,
    onVisualStateChanged: () -> Unit,
    topInset: Dp = 0.dp,
    headerScrollState: ShelfHeaderScrollState? = null,
    headerSpacerHeightDp: Dp = 0.dp,
    collapseDistancePx: Float = 0f,
) {
    val density = LocalDensity.current
    val hasHeaderSpacer = headerSpacerHeightDp > 0.dp
    val pages = remember(blocks, hasHeaderSpacer) {
        if (!hasHeaderSpacer) {
            blocks.chunked(3)
        } else if (blocks.isEmpty()) {
            emptyList()
        } else {
            buildList {
                add(blocks.take(2))
                if (blocks.size > 2) {
                    addAll(blocks.drop(2).chunked(3))
                }
            }
        }
    }
    val allBlockKeys = remember(blocks) { blocks.mapTo(HashSet()) { it.key } }
    val allBlockIndexMap = remember(blocks) {
        HashMap<String, Int>(blocks.size * 2).apply {
            blocks.forEachIndexed { i, b -> put(b.key, i) }
        }
    }
    val totalPages = pages.size
    val maxPageIndex = (totalPages - 1).coerceAtLeast(0)

    val flipController = rememberShelfBookGridPageFlipController(
        handle = handle,
        totalPages = totalPages,
        maxPageIndex = maxPageIndex,
        isActiveRenderTarget = isActiveRenderTarget,
        onVisualStateChanged = onVisualStateChanged,
    )
    val pagePosAnim = flipController.pagePosAnim

    if (headerScrollState != null && isActiveRenderTarget) {
        val safeCollapse = collapseDistancePx.coerceAtLeast(1f)
        val livePagerScrollProvider = remember(pagePosAnim, safeCollapse) {
            { pagePosAnim.value.coerceAtLeast(0f) * safeCollapse }
        }
        val scrollToTopPagerAction = remember(flipController) {
            { flipController.animateToPage(0, 0f) }
        }
        androidx.compose.runtime.SideEffect {
            if (headerScrollState.activeScrollPxProvider !== livePagerScrollProvider) {
                headerScrollState.activeScrollPxProvider = livePagerScrollProvider
            }
            if (headerScrollState.activeRealScrollPxProvider !== livePagerScrollProvider) {
                headerScrollState.activeRealScrollPxProvider = livePagerScrollProvider
            }
            if (headerScrollState.activeScrollToTopAction !== scrollToTopPagerAction) {
                headerScrollState.activeScrollToTopAction = scrollToTopPagerAction
            }
            headerScrollState.stickyTuckRequestedState.value = false
        }
    }

    val topDividerDp = topEdgeClearance + 2.dp
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topDividerDp).coerceAtLeast(420.dp)
    val listMetrics = computeShelfListRowMetrics(
        containerHeightDp = containerHeightDp,
        topEdgeClearance = topEdgeClearance,
        dockPillTopFromBottom = dockPillTopFromBottom,
        isContinuousScroll = false,
        hasHeaderSpacer = hasHeaderSpacer,
        headerSpacerHeightDp = headerSpacerHeightDp,
    )
    val rowSlotHeightDp = listMetrics.rowSlotHeightDp
    val rowVerticalPadDp = listMetrics.rowVerticalPadDp
    val page0ContentHeightDp = if (hasHeaderSpacer) rowSlotHeightDp * 2f else rowSlotHeightDp * 3f
    val pageContentHeightDp = rowSlotHeightDp * 3f
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
    val page0TopDp = (if (hasHeaderSpacer) headerSpacerHeightDp else topDividerDp) + searchShiftDp
    val pageTopDp = topDividerDp + searchShiftDp
    val pagePitchDp = availStageHeightDp
    val pagePitchPx = with(density) { pagePitchDp.toPx().coerceAtLeast(1f) }
    val latestPagePitchPx by rememberUpdatedState(pagePitchPx)

    val rowDividerColor = if (palette.isLight) {
        Color(0xFF3C3C43).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }

    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val hasTopContentOverlap by remember {
        derivedStateOf { pagePosAnim.value > 0.002f }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeVeil(
                spec = topVeilSpec,
                enableTop = hasTopContentOverlap,
                enableBottom = false,
                enabled = true,
            )
            .shelfBookGridVerticalPageFlipGesture(
                totalPages = totalPages,
                maxPageIndex = maxPageIndex,
                handle = handle,
                controller = flipController,
                latestPagePitchPxProvider = { latestPagePitchPx },
                useTanhOverscroll = true,
            ),
    ) {
        val visiblePageRange by remember(maxPageIndex) {
            derivedStateOf {
                val cur = pagePosAnim.value
                val first = (floor(cur).toInt() - 1).coerceAtLeast(0)
                val last = (ceil(cur).toInt() + 1).coerceAtMost(maxPageIndex)
                first..last
            }
        }

        for (pageIdx in visiblePageRange) {
            val pageBlocks = pages.getOrNull(pageIdx) ?: continue
            val isHeroFirstPage = hasHeaderSpacer && pageIdx == 0
            val curPageTopDp = if (isHeroFirstPage) page0TopDp else pageTopDp
            val curPageHeightDp = if (isHeroFirstPage) page0ContentHeightDp else pageContentHeightDp
            val curPageEndIdx = if (!hasHeaderSpacer) {
                (pageIdx + 1) * 3
            } else if (pageIdx == 0) {
                2
            } else {
                2 + pageIdx * 3
            }
            key(pageIdx) {
                ShelfBookGridListPageContent(
                    pageIdx = pageIdx,
                    pageBlocks = pageBlocks,
                    allBlockKeys = allBlockKeys,
                    allBlockIndexMap = allBlockIndexMap,
                    recentImportArrival = recentImportArrival,
                    pagePosAnim = pagePosAnim,
                    pageTopDp = curPageTopDp,
                    pageContentHeightDp = curPageHeightDp,
                    pagePitchPx = pagePitchPx,
                    rowSlotHeightDp = rowSlotHeightDp,
                    rowVerticalPadDp = rowVerticalPadDp,
                    rowDividerColor = rowDividerColor,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = isActiveRenderTarget &&
                        pageIdx in handle.settledPage..(handle.settledPage + 1) &&
                        handle.transitioningFromPage == null,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                    onEditMeta = onEditMeta,
                    pageEndGlobalIndex = curPageEndIdx,
                )
            }
        }
    }
}

/**
 * 书架单列大封面连续滚动视图（连续滚动浏览模式）：
 * - 复用 `ShelfListRowItem` 与单列大封面、同宽分割线几何；
 * - 支持自由惯性滚动与条目增删重排 `animateItem()`，保留 Hero 锚点与多选回调。
 */
@Composable
internal fun ShelfListContinuousScroll(
    blocks: List<ShelfBookBlock>,
    containerHeightDp: Dp,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    allowStagedReorderAnimation: Boolean = isActiveRenderTarget,
    onVisualStateChanged: (() -> Unit)? = null,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onEditMeta: (BookEntry) -> Unit,
    topInset: Dp = 0.dp,
    sortResetKey: Any = Unit,
    headerScrollState: ShelfHeaderScrollState? = null,
    headerSpacerHeightDp: Dp = 0.dp,
    collapseDistancePx: Float = 0f,
    allowStickyAutoTuck: Boolean = true,
    isManualReorderEnabled: Boolean = false,
    onCommitManualOrder: ((List<String>) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val prevSortResetKeyRef = remember { arrayOf<Any?>(sortResetKey) }
    val sortChangedNow = prevSortResetKeyRef[0] != sortResetKey
    if (sortChangedNow) {
        prevSortResetKeyRef[0] = sortResetKey
        listState.requestScrollToItem(0, 0)
    }
    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val topDividerDp = topEdgeClearance + 2.dp
    val listMetrics = computeShelfListRowMetrics(
        containerHeightDp = containerHeightDp,
        topEdgeClearance = topEdgeClearance,
        dockPillTopFromBottom = dockPillTopFromBottom,
        isContinuousScroll = true,
    )
    val rowVerticalPadDp = listMetrics.rowVerticalPadDp
    val rowSlotHeightDp = listMetrics.rowSlotHeightDp
    val rowCoverWidthDp = listMetrics.coverWidthDp
    val dividerStartIndentDp = rowCoverWidthDp + 20.dp
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
    val rowDividerColor = if (palette.isLight) {
        Color(0xFF3C3C43).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }

    // Two-stage iOS-grade reorder choreography:
    // 1) Visible promoted rows smoothly dissolve out in place (alpha 1->0, scale 1->0.90, lift -14dp)
    //    instead of popping out in 1 frame;
    // 2) Order then commits so neighbors glide cleanly into the freed slot and on-screen top slots reveal smoothly.
    val hasHeaderSpacer = headerSpacerHeightDp > 0.dp
    val headerItemCount = if (hasHeaderSpacer) 1 else 0
    val stagedReorder = rememberStagedShelfReorderBlocks(
        blocks = blocks,
        sortChangedNow = sortChangedNow,
        allowStagedReorderAnimation = allowStagedReorderAnimation,
        skipStagedDissolve = isManualReorderEnabled,
        onReorderVisualChanged = onVisualStateChanged,
        minJumpDistance = 1,
        headerItemCount = headerItemCount,
        firstVisibleItemIndexProvider = { listState.firstVisibleItemIndex },
        visibleItemKeysProvider = { listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key } },
    )
    val displayBlocks = stagedReorder.blocks
    val jumpedUpListKeys = stagedReorder.jumpedUpKeys
    val listManualReorderActive = isManualReorderEnabled && onCommitManualOrder != null
    val listManualReorderState = rememberShelfManualDragReorderState(
        initialBlocks = displayBlocks,
        isGridMode = false,
        listState = listState,
        headerItemCount = headerItemCount,
        onCommitManualOrder = onCommitManualOrder,
        onVisualStateChanged = onVisualStateChanged,
    )
    ShelfManualDragReorderEffects(
        externalBlocks = displayBlocks,
        isManualReorderEnabled = listManualReorderActive,
        reorderState = listManualReorderState,
        topClearanceDp = topEdgeClearance,
        bottomClearanceDp = dockPillTopFromBottom,
    )
    val activeListDisplayBlocks = if (listManualReorderActive ||
        listManualReorderState.draggedKey != null ||
        listManualReorderState.settlingKey != null ||
        listManualReorderState.pendingCommittedOrder != null
    ) {
        listManualReorderState.workingBlocks
    } else {
        displayBlocks
    }
    val listDraggedKey = listManualReorderState.draggedKey
    val listSettlingKey = listManualReorderState.settlingKey
    val listOverlayKey = listDraggedKey ?: listSettlingKey
    val listOverlayBlock = listOverlayKey?.let { key ->
        activeListDisplayBlocks.firstOrNull { it.key == key }
    }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val listOverscroll = rememberTanhVerticalOverscrollState()
    val spacerHeightPx = with(density) { headerSpacerHeightDp.toPx().coerceAtLeast(1f) }
    val liveBaseScrollPxProvider = remember(listState, hasHeaderSpacer, spacerHeightPx, collapseDistancePx) {
        {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                maxOf(spacerHeightPx, collapseDistancePx + 120f)
            }
        }
    }
    val liveScrollPxProvider = remember(liveBaseScrollPxProvider, hasHeaderSpacer, listOverscroll) {
        {
            val baseScrollPx = liveBaseScrollPxProvider()
            val upwardOverscrollPx = if (hasHeaderSpacer) {
                (-listOverscroll.clampedPullPx()).coerceAtLeast(0f)
            } else {
                0f
            }
            baseScrollPx + upwardOverscrollPx
        }
    }
    val listScrollToTopScope = rememberCoroutineScope()
    val listScrollToTopAction = remember(listState, listScrollToTopScope, headerScrollState, sharedTopChromeHost) {
        {
            headerScrollState?.stickyTuckRequestedState?.value = false
            sharedTopChromeHost?.let {
                it.mainDockScrollHidden = false
                it.mainDockScrollHintState.floatValue = 0f
                it.mainDockScrollTracking = false
            }
            listScrollToTopScope.launch {
                if (listState.firstVisibleItemIndex > 18) {
                    listState.scrollToItem(14, 0)
                }
                listState.animateScrollToItem(0, 0)
            }
            Unit
        }
    }
    if (isActiveRenderTarget && headerScrollState != null) {
        androidx.compose.runtime.SideEffect {
            if (headerScrollState.activeScrollPxProvider !== liveScrollPxProvider) {
                headerScrollState.activeScrollPxProvider = liveScrollPxProvider
            }
            if (headerScrollState.activeRealScrollPxProvider !== liveBaseScrollPxProvider) {
                headerScrollState.activeRealScrollPxProvider = liveBaseScrollPxProvider
            }
            if (headerScrollState.activeScrollToTopAction !== listScrollToTopAction) {
                headerScrollState.activeScrollToTopAction = listScrollToTopAction
            }
        }
    }
    LaunchedEffect(listState, isActiveRenderTarget, headerScrollState, hasHeaderSpacer, listOverscroll) {
        if (!isActiveRenderTarget || headerScrollState == null) return@LaunchedEffect
        snapshotFlow {
            val upwardPx = if (hasHeaderSpacer) (-listOverscroll.clampedPullPx()).coerceAtLeast(0f).roundToInt() else 0
            listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset + upwardPx
        }.distinctUntilChanged().collect { tick ->
            headerScrollState.scrollBakeTickPx.floatValue = tick.toFloat()
        }
    }
    var listSortResetInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(sortResetKey) {
        if (!listSortResetInitialized) {
            listSortResetInitialized = true
            return@LaunchedEffect
        }
        sharedTopChromeHost?.let {
            it.mainDockScrollHidden = false
            it.mainDockScrollHintState.floatValue = 0f
            it.mainDockScrollTracking = false
        }
        headerScrollState?.stickyTuckRequestedState?.value = false
        listState.scrollToItem(0, 0)
        androidx.compose.runtime.withFrameNanos { }
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.scrollToItem(0, 0)
        }
    }
    val stickyAutoTuckConn = rememberShelfStickyFilterAutoTuckConnection(
        enabled = allowStickyAutoTuck && isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f && headerScrollState != null,
        collapseDistancePx = collapseDistancePx,
        readScrollYPx = liveScrollPxProvider,
        onTuckChanged = { tucked ->
            headerScrollState?.stickyTuckRequestedState?.value = tucked
        },
    )
    val dockAutoCompactConn = com.squartor.reader.ui.glass.rememberDockAutoHideNestedScrollConnection(
        enabled = isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f && sharedTopChromeHost != null,
        isAtTopProvider = { !listState.canScrollBackward },
        onScrollHiddenChanged = { hide ->
            if (sharedTopChromeHost != null && sharedTopChromeHost.mainDockScrollHidden != hide) {
                sharedTopChromeHost.mainDockScrollHidden = hide
            }
        },
        isHiddenProvider = { sharedTopChromeHost?.mainDockScrollHidden == true },
        onScrollHintChanged = { p, trk ->
            sharedTopChromeHost?.let {
                it.mainDockScrollHintState.floatValue = p
                it.mainDockScrollTracking = trk
            }
        },
    )
    val listOverscrollMod = Modifier.applyTanhVerticalOverscroll(listOverscroll)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPlaced { listManualReorderState.dragContainerCoordsHolder[0] = it }
            .shelfManualDragReorderPointerInput(
                enabled = listManualReorderActive,
                isGridMode = false,
                reorderState = listManualReorderState,
            ),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.LocalOverscrollFactory provides null,
        ) {
            LazyColumn(
                state = listState,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                userScrollEnabled = listDraggedKey == null && listSettlingKey == null,
                contentPadding = PaddingValues(
                    top = if (hasHeaderSpacer) searchShiftDp else topDividerDp + searchShiftDp,
                    bottom = dockPillTopFromBottom + 18.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(stickyAutoTuckConn)
                    .nestedScroll(dockAutoCompactConn)
                    .scrollEdgeVeil(
                        spec = topVeilSpec,
                        enableTop = listState.canScrollBackward,
                        enableBottom = false,
                        enabled = true,
                    )
                    .then(listOverscrollMod),
            ) {
                if (hasHeaderSpacer) {
                    item(key = SHELF_HEADER_SPACER_ITEM_KEY, contentType = "shelf_header_spacer") {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerSpacerHeightDp),
                        )
                    }
                }
                itemsIndexed(
                    items = activeListDisplayBlocks,
                    key = { _, block -> block.key },
                    contentType = { _, _ -> "shelf_list_block" },
                ) { rowIdx, block ->
                    val isHiddenInSlot = listDraggedKey == block.key || listSettlingKey == block.key
                    val blockSelected = block.books.isNotEmpty() && block.books.all { it.id in selectedBookIds }
                    val blockPartial = !blockSelected && block.books.any { it.id in selectedBookIds }
                    val onCoverPlacedItem = remember(block, isActiveRenderTarget) {
                        { coords: LayoutCoordinates ->
                            if (isActiveRenderTarget) {
                                onBlockPlaced(block, coords)
                            }
                        }
                    }
                    val onClickItem = remember(block) {
                        { bounds: Rect? -> onBlockClick(block, bounds) }
                    }
                    val onLongClickItem = remember(block) {
                        { onBlockLongClick(block) }
                    }
                    // Strictly per-tile dissolve/jump gating: ONLY the promoted book(s) allocate
                    // Animatable / LaunchedEffect / graphicsLayer — untouched rows skip 100% of churn!
                    val isDissolvingOut = block.key in stagedReorder.dissolvingKeys
                    val jumpStamp = jumpedUpListKeys[block.key]
                    val reorderEffectMod = if (isDissolvingOut || jumpStamp != null) {
                        val dissolveOutProgress = remember(block.key) { Animatable(1f) }
                        LaunchedEffect(isDissolvingOut) {
                            if (isDissolvingOut) {
                                dissolveOutProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = SHELF_REORDER_DISSOLVE_SPEC,
                                )
                            } else {
                                dissolveOutProgress.snapTo(1f)
                            }
                        }
                        val jumpRevealAlpha = remember(block.key) { Animatable(1f) }
                        LaunchedEffect(jumpStamp) {
                            if (jumpStamp != null) {
                                jumpRevealAlpha.snapTo(0f)
                                kotlinx.coroutines.delay(110L)
                                jumpRevealAlpha.animateTo(
                                    targetValue = 1f,
                                    animationSpec = SHELF_REORDER_LIST_JUMP_REVEAL_SPEC,
                                )
                                if (jumpedUpListKeys[block.key] == jumpStamp) {
                                    jumpedUpListKeys.remove(block.key)
                                }
                            }
                        }
                        Modifier.graphicsLayer {
                            val d = dissolveOutProgress.value.coerceIn(0f, 1f)
                            val a = jumpRevealAlpha.value.coerceIn(0f, 1f)
                            val effAlpha = d * a
                            if (effAlpha < 0.999f) {
                                alpha = effAlpha
                                if (d < 0.999f) {
                                    val s = 0.90f + 0.10f * d
                                    scaleX = s
                                    scaleY = s
                                    translationY = -(1f - d) * 14.dp.toPx()
                                } else {
                                    val s = 0.97f + 0.03f * a
                                    scaleX = s
                                    scaleY = s
                                    translationY = 0f
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                    val rowPlacementMod = when {
                        isHiddenInSlot -> Modifier.graphicsLayer { alpha = 0f }
                        jumpStamp != null || stagedReorder.suppressPlacementAnim -> Modifier.animateItem(
                            fadeInSpec = if (stagedReorder.suppressPlacementAnim) null else SHELF_REORDER_FADE_IN_SPEC,
                            fadeOutSpec = if (stagedReorder.suppressPlacementAnim) null else SHELF_REORDER_FADE_OUT_SPEC,
                            placementSpec = null,
                        )
                        else -> Modifier.animateItem(
                            fadeInSpec = SHELF_REORDER_FADE_IN_SPEC,
                            fadeOutSpec = SHELF_REORDER_FADE_OUT_SPEC,
                            placementSpec = SHELF_REORDER_PLACEMENT_SPEC,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowSlotHeightDp)
                            .onPlaced { coords ->
                                if (listManualReorderActive) {
                                    listManualReorderState.recordItemBounds(block.key, coords)
                                }
                            }
                            .then(rowPlacementMod)
                            .then(reorderEffectMod),
                    ) {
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
                            onLongClick = if (listManualReorderActive) ({}) else onLongClickItem,
                            onEditMeta = onEditMeta,
                            showDragHandle = listManualReorderActive,
                        )
                        if (rowIdx < activeListDisplayBlocks.lastIndex && !isHiddenInSlot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = dividerStartIndentDp)
                                    .height(0.5.dp)
                                    .background(rowDividerColor),
                            )
                        }
                    }
                }
            }
        }

        if (listOverlayBlock != null &&
            listManualReorderState.draggedItemSize.width > 0 &&
            listManualReorderState.draggedItemSize.height > 0
        ) {
            val overlaySelected = listOverlayBlock.books.isNotEmpty() && listOverlayBlock.books.all { it.id in selectedBookIds }
            val overlayPartial = !overlaySelected && listOverlayBlock.books.any { it.id in selectedBookIds }
            ShelfFloatingDraggedListRow(
                overlayBlock = listOverlayBlock,
                listMetrics = listMetrics,
                reorderState = listManualReorderState,
                palette = palette,
                isSelectionMode = isSelectionMode,
                isSelected = overlaySelected,
                isPartial = overlayPartial,
                activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                seriesSlotAlpha = seriesSlotAlpha,
            )
        }
    }
}

internal data class ShelfGridRow3DockLayout(
    val rowCellHeightDp: Dp,
    val rowGapDp: Dp,
    val firstRowTopDp: Dp,
)

/**
 * Computes 3-column continuous-scroll grid row metrics so that with the tall adaptive waterfall header:
 * - Row 1 starts cleanly below the straddling filter capsule (`>= minFirstRowTopDp`),
 * - Rows 1 & 2 sit fully visible in the open canvas, and
 * - Row 3's cover optical top aligns pixel-for-pixel flush (`+0dp`) with the bottom Dock's upper edge.
 */
internal fun computeShelfGridRow3DockLayout(
    containerWidthDp: Dp,
    dockTopDp: Dp,
    minFirstRowTopDp: Dp,
    colGapDp: Dp = 10.5.dp,
    stackHeadroomDp: Dp = 5.dp,
    captionHeightDp: Dp = 31.5.dp,
): ShelfGridRow3DockLayout {
    val gridWidthDp = (containerWidthDp - 32.dp).coerceAtLeast(240.dp)
    val naturalCellWDp = ((gridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
    val availForTwoRowsDp = (dockTopDp - minFirstRowTopDp - stackHeadroomDp).coerceAtLeast(260.dp)
    val baseGapDp = 12.dp
    val maxCellHForTwoRowsDp = ((availForTwoRowsDp - baseGapDp * 2f) / 2f).coerceAtLeast(136.dp)
    val coverHeightDp = minOf(
        naturalCellWDp * 1.40f,
        (maxCellHForTwoRowsDp - stackHeadroomDp - captionHeightDp).coerceAtLeast(92.dp),
    )
    val rowCellHeightDp = stackHeadroomDp + coverHeightDp + captionHeightDp
    val slackDp = (availForTwoRowsDp - rowCellHeightDp * 2f).coerceAtLeast(16.dp)
    val continuousRowGapDp = (slackDp / 2.2f).coerceIn(10.dp, 22.dp)
    val firstRowTopDp = (dockTopDp - stackHeadroomDp - (rowCellHeightDp + continuousRowGapDp) * 2f)
        .coerceAtLeast(minFirstRowTopDp)
    return ShelfGridRow3DockLayout(
        rowCellHeightDp = rowCellHeightDp,
        rowGapDp = continuousRowGapDp,
        firstRowTopDp = firstRowTopDp,
    )
}

/**
 * 书架三列纯画廊连续滚动视图（连续滚动浏览模式）：
 * - 复用 `ShelfUnifiedTrayBookCell` 与标准 3 列间距几何；
 * - 保留 Home->Shelf 形变封面锚点、Reader Hero 锚点与增删重排 `animateItem()`。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfGridContinuousScroll(
    blocks: List<ShelfBookBlock>,
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    allowStagedReorderAnimation: Boolean = isActiveRenderTarget,
    onVisualStateChanged: (() -> Unit)? = null,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    topInset: Dp = 0.dp,
    sortResetKey: Any = Unit,
    headerScrollState: ShelfHeaderScrollState? = null,
    headerSpacerHeightDp: Dp = 0.dp,
    collapseDistancePx: Float = 0f,
    allowStickyAutoTuck: Boolean = true,
    isManualReorderEnabled: Boolean = false,
    onCommitManualOrder: ((List<String>) -> Unit)? = null,
) {
    val latestIsActiveTarget = rememberUpdatedState(isActiveRenderTarget)
    val density = LocalDensity.current
    val gridState = remember {
        androidx.compose.foundation.lazy.grid.LazyGridState(
            prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                isBusy = { !latestIsActiveTarget.value },
            ),
        )
    }
    val prevSortResetKeyRef = remember { arrayOf<Any?>(sortResetKey) }
    val sortChangedNow = prevSortResetKeyRef[0] != sortResetKey
    if (sortChangedNow) {
        prevSortResetKeyRef[0] = sortResetKey
        gridState.requestScrollToItem(0, 0)
    }
    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val colGapDp = 10.5.dp
    val stackHeadroomDp = 5.dp
    val captionHeightDp = 31.5.dp
    val topStartDp = topEdgeClearance
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val hasHeaderSpacer = headerSpacerHeightDp > 0.dp
    val row3Layout = remember(containerWidthDp, dockTopDp, headerSpacerHeightDp, topStartDp, hasHeaderSpacer) {
        val minFirstTop = if (hasHeaderSpacer) headerSpacerHeightDp else topStartDp
        computeShelfGridRow3DockLayout(
            containerWidthDp = containerWidthDp,
            dockTopDp = dockTopDp,
            minFirstRowTopDp = minFirstTop,
            colGapDp = colGapDp,
            stackHeadroomDp = stackHeadroomDp,
            captionHeightDp = captionHeightDp,
        )
    }
    val naturalGridWidthDp = (containerWidthDp - 32.dp).coerceAtLeast(240.dp)
    val naturalCellWDp = ((naturalGridWidthDp - colGapDp * 2f) / 3f).coerceAtLeast(70.dp)
    val naturalRowCellHeightDp = stackHeadroomDp + naturalCellWDp * 1.40f + captionHeightDp
    val rowCellHeightDp = if (hasHeaderSpacer) row3Layout.rowCellHeightDp else naturalRowCellHeightDp
    val continuousRowGapDp = if (hasHeaderSpacer) row3Layout.rowGapDp else 12.dp
    val basePageTopDp = if (hasHeaderSpacer) row3Layout.firstRowTopDp else topStartDp
    val effectiveGridHeaderSpacerDp = if (hasHeaderSpacer) row3Layout.firstRowTopDp else 0.dp
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)

    val gridHeaderItemCount = if (hasHeaderSpacer) 1 else 0
    val stagedGridReorder = rememberStagedShelfReorderBlocks(
        blocks = blocks,
        sortChangedNow = sortChangedNow,
        allowStagedReorderAnimation = allowStagedReorderAnimation,
        skipStagedDissolve = isManualReorderEnabled,
        onReorderVisualChanged = onVisualStateChanged,
        minJumpDistance = 2,
        headerItemCount = gridHeaderItemCount,
        firstVisibleItemIndexProvider = { gridState.firstVisibleItemIndex },
        visibleItemKeysProvider = { gridState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key } },
    )
    val displayGridBlocks = stagedGridReorder.blocks
    val jumpedUpGridKeys = stagedGridReorder.jumpedUpKeys
    val gridManualReorderActive = isManualReorderEnabled && onCommitManualOrder != null
    val gridManualReorderState = rememberShelfManualDragReorderState(
        initialBlocks = displayGridBlocks,
        isGridMode = true,
        gridState = gridState,
        headerItemCount = gridHeaderItemCount,
        onCommitManualOrder = onCommitManualOrder,
        onVisualStateChanged = onVisualStateChanged,
    )
    ShelfManualDragReorderEffects(
        externalBlocks = displayGridBlocks,
        isManualReorderEnabled = gridManualReorderActive,
        reorderState = gridManualReorderState,
        topClearanceDp = topEdgeClearance,
        bottomClearanceDp = dockPillTopFromBottom,
    )
    val activeGridDisplayBlocks = if (gridManualReorderActive ||
        gridManualReorderState.draggedKey != null ||
        gridManualReorderState.settlingKey != null ||
        gridManualReorderState.pendingCommittedOrder != null
    ) {
        gridManualReorderState.workingBlocks
    } else {
        displayGridBlocks
    }
    val gridDraggedKey = gridManualReorderState.draggedKey
    val gridSettlingKey = gridManualReorderState.settlingKey
    val gridOverlayKey = gridDraggedKey ?: gridSettlingKey
    val gridOverlayBlock = gridOverlayKey?.let { key ->
        activeGridDisplayBlocks.firstOrNull { it.key == key }
    }
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val gridOverscroll = rememberTanhVerticalOverscrollState()
    val gridSpacerHeightDp = (effectiveGridHeaderSpacerDp - continuousRowGapDp).coerceAtLeast(1.dp)
    val spacerHeightPx = with(density) { effectiveGridHeaderSpacerDp.toPx().coerceAtLeast(1f) }
    val liveGridBaseScrollPxProvider = remember(gridState, hasHeaderSpacer, spacerHeightPx, collapseDistancePx) {
        {
            if (gridState.firstVisibleItemIndex == 0) {
                gridState.firstVisibleItemScrollOffset.toFloat()
            } else {
                maxOf(spacerHeightPx, collapseDistancePx + 120f)
            }
        }
    }
    val liveGridScrollPxProvider = remember(liveGridBaseScrollPxProvider, hasHeaderSpacer, gridOverscroll) {
        {
            val baseScrollPx = liveGridBaseScrollPxProvider()
            val upwardOverscrollPx = if (hasHeaderSpacer) {
                (-gridOverscroll.clampedPullPx()).coerceAtLeast(0f)
            } else {
                0f
            }
            baseScrollPx + upwardOverscrollPx
        }
    }
    val gridScrollToTopScope = rememberCoroutineScope()
    val gridScrollToTopAction = remember(gridState, gridScrollToTopScope, headerScrollState, sharedTopChromeHost) {
        {
            headerScrollState?.stickyTuckRequestedState?.value = false
            sharedTopChromeHost?.let {
                it.mainDockScrollHidden = false
                it.mainDockScrollHintState.floatValue = 0f
                it.mainDockScrollTracking = false
            }
            gridScrollToTopScope.launch {
                if (gridState.firstVisibleItemIndex > 36) {
                    gridState.scrollToItem(24, 0)
                }
                gridState.animateScrollToItem(0, 0)
            }
            Unit
        }
    }
    if (isActiveRenderTarget && headerScrollState != null) {
        androidx.compose.runtime.SideEffect {
            if (headerScrollState.activeScrollPxProvider !== liveGridScrollPxProvider) {
                headerScrollState.activeScrollPxProvider = liveGridScrollPxProvider
            }
            if (headerScrollState.activeRealScrollPxProvider !== liveGridBaseScrollPxProvider) {
                headerScrollState.activeRealScrollPxProvider = liveGridBaseScrollPxProvider
            }
            if (headerScrollState.activeScrollToTopAction !== gridScrollToTopAction) {
                headerScrollState.activeScrollToTopAction = gridScrollToTopAction
            }
        }
    }
    LaunchedEffect(gridState, isActiveRenderTarget, headerScrollState, hasHeaderSpacer, gridOverscroll) {
        if (!isActiveRenderTarget || headerScrollState == null) return@LaunchedEffect
        snapshotFlow {
            val upwardPx = if (hasHeaderSpacer) (-gridOverscroll.clampedPullPx()).coerceAtLeast(0f).roundToInt() else 0
            gridState.firstVisibleItemIndex * 100_000 + gridState.firstVisibleItemScrollOffset + upwardPx
        }.distinctUntilChanged().collect { tick ->
            headerScrollState.scrollBakeTickPx.floatValue = tick.toFloat()
        }
    }
    var gridSortResetInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(sortResetKey) {
        if (!gridSortResetInitialized) {
            gridSortResetInitialized = true
            return@LaunchedEffect
        }
        sharedTopChromeHost?.let {
            it.mainDockScrollHidden = false
            it.mainDockScrollHintState.floatValue = 0f
            it.mainDockScrollTracking = false
        }
        headerScrollState?.stickyTuckRequestedState?.value = false
        gridState.scrollToItem(0, 0)
        androidx.compose.runtime.withFrameNanos { }
        if (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0) {
            gridState.scrollToItem(0, 0)
        }
    }
    val stickyAutoTuckConn = rememberShelfStickyFilterAutoTuckConnection(
        enabled = allowStickyAutoTuck && isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f && headerScrollState != null,
        collapseDistancePx = collapseDistancePx,
        readScrollYPx = liveGridScrollPxProvider,
        onTuckChanged = { tucked ->
            headerScrollState?.stickyTuckRequestedState?.value = tucked
        },
    )
    val dockAutoCompactConn = com.squartor.reader.ui.glass.rememberDockAutoHideNestedScrollConnection(
        enabled = isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f && sharedTopChromeHost != null,
        isAtTopProvider = { !gridState.canScrollBackward },
        onScrollHiddenChanged = { hide ->
            if (sharedTopChromeHost != null && sharedTopChromeHost.mainDockScrollHidden != hide) {
                sharedTopChromeHost.mainDockScrollHidden = hide
            }
        },
        isHiddenProvider = { sharedTopChromeHost?.mainDockScrollHidden == true },
        onScrollHintChanged = { p, trk ->
            sharedTopChromeHost?.let {
                it.mainDockScrollHintState.floatValue = p
                it.mainDockScrollTracking = trk
            }
        },
    )
    val gridOverscrollMod = Modifier.applyTanhVerticalOverscroll(gridOverscroll)
    val gridTopPadDp = if (hasHeaderSpacer) searchShiftDp else basePageTopDp + searchShiftDp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPlaced { gridManualReorderState.dragContainerCoordsHolder[0] = it }
            .shelfManualDragReorderPointerInput(
                enabled = gridManualReorderActive,
                isGridMode = true,
                reorderState = gridManualReorderState,
            ),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.LocalOverscrollFactory provides null,
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                userScrollEnabled = gridDraggedKey == null && gridSettlingKey == null,
                horizontalArrangement = Arrangement.spacedBy(colGapDp),
                verticalArrangement = Arrangement.spacedBy(continuousRowGapDp),
                contentPadding = PaddingValues(
                    top = gridTopPadDp,
                    bottom = dockPillTopFromBottom + 18.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(stickyAutoTuckConn)
                    .nestedScroll(dockAutoCompactConn)
                    .scrollEdgeVeil(
                        spec = topVeilSpec,
                        enableTop = gridState.canScrollBackward,
                        enableBottom = false,
                        enabled = true,
                    )
                    .then(gridOverscrollMod),
            ) {
                if (hasHeaderSpacer) {
                    item(
                        key = SHELF_HEADER_SPACER_ITEM_KEY,
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "shelf_header_spacer",
                    ) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gridSpacerHeightDp),
                        )
                    }
                }
                items(
                    items = activeGridDisplayBlocks,
                    key = { block -> block.key },
                    contentType = { "shelf_grid_block" },
                ) { block ->
                    val isHiddenInSlot = gridDraggedKey == block.key || gridSettlingKey == block.key
                    val blockSelected = block.books.isNotEmpty() && block.books.all { it.id in selectedBookIds }
                    val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
                    val onCoverPlacedItem = remember(block.key, isActiveRenderTarget, block) {
                        if (isActiveRenderTarget) {
                            { coords: LayoutCoordinates -> onBlockPlaced(block, coords) }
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
                    // Strictly per-tile dissolve/jump gating: ONLY the promoted book(s) allocate
                    // Animatable / LaunchedEffect / graphicsLayer — the other 17 sliding tiles skip
                    // all composition & coroutine churn and glide purely on LazyVerticalGrid animateItem!
                    val isGridDissolvingOut = block.key in stagedGridReorder.dissolvingKeys
                    val gridJumpStamp = jumpedUpGridKeys[block.key]
                    val gridReorderEffectMod = if (isGridDissolvingOut || gridJumpStamp != null) {
                        val gridDissolveProgress = remember(block.key) { Animatable(1f) }
                        LaunchedEffect(isGridDissolvingOut) {
                            if (isGridDissolvingOut) {
                                gridDissolveProgress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = SHELF_REORDER_DISSOLVE_SPEC,
                                )
                            } else {
                                gridDissolveProgress.snapTo(1f)
                            }
                        }
                        val gridJumpAlpha = remember(block.key) { Animatable(1f) }
                        LaunchedEffect(gridJumpStamp) {
                            if (gridJumpStamp != null) {
                                gridJumpAlpha.snapTo(0f)
                                kotlinx.coroutines.delay(100L)
                                gridJumpAlpha.animateTo(
                                    targetValue = 1f,
                                    animationSpec = SHELF_REORDER_GRID_JUMP_REVEAL_SPEC,
                                )
                                if (jumpedUpGridKeys[block.key] == gridJumpStamp) {
                                    jumpedUpGridKeys.remove(block.key)
                                }
                            }
                        }
                        Modifier.graphicsLayer {
                            val d = gridDissolveProgress.value.coerceIn(0f, 1f)
                            val a = gridJumpAlpha.value.coerceIn(0f, 1f)
                            val effAlpha = d * a
                            if (effAlpha < 0.999f) {
                                alpha = effAlpha
                                if (d < 0.999f) {
                                    val s = 0.88f + 0.12f * d
                                    scaleX = s
                                    scaleY = s
                                    translationY = -(1f - d) * 14.dp.toPx()
                                } else {
                                    val s = 0.96f + 0.04f * a
                                    scaleX = s
                                    scaleY = s
                                    translationY = 0f
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                    val gridPlacementMod = when {
                        isHiddenInSlot -> Modifier.graphicsLayer { alpha = 0f }
                        gridJumpStamp != null || stagedGridReorder.suppressPlacementAnim -> Modifier.animateItem(
                            fadeInSpec = if (stagedGridReorder.suppressPlacementAnim) null else SHELF_REORDER_FADE_IN_SPEC,
                            fadeOutSpec = if (stagedGridReorder.suppressPlacementAnim) null else SHELF_REORDER_FADE_OUT_SPEC,
                            placementSpec = null,
                        )
                        else -> Modifier.animateItem(
                            fadeInSpec = SHELF_REORDER_FADE_IN_SPEC,
                            fadeOutSpec = SHELF_REORDER_FADE_OUT_SPEC,
                            placementSpec = SHELF_REORDER_PLACEMENT_SPEC,
                        )
                    }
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
                        onLongClick = if (gridManualReorderActive) ({}) else onLongClickItem,
                        isReorderMode = gridManualReorderActive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowCellHeightDp)
                            .onPlaced { coords ->
                                if (gridManualReorderActive) {
                                    gridManualReorderState.recordItemBounds(block.key, coords)
                                }
                            }
                            .then(gridPlacementMod)
                            .then(gridReorderEffectMod),
                    )
                }
            }
        }

        if (gridOverlayBlock != null &&
            gridManualReorderState.draggedItemSize.width > 0 &&
            gridManualReorderState.draggedItemSize.height > 0
        ) {
            val overlaySelected = gridOverlayBlock.books.isNotEmpty() && gridOverlayBlock.books.all { it.id in selectedBookIds }
            val overlayPartial = !overlaySelected && gridOverlayBlock.books.any { it.id in selectedBookIds }
            ShelfFloatingDraggedGridTile(
                overlayBlock = gridOverlayBlock,
                reorderState = gridManualReorderState,
                palette = palette,
                isSelectionMode = isSelectionMode,
                isSelected = overlaySelected,
                isPartial = overlayPartial,
                activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                seriesSlotAlpha = seriesSlotAlpha,
            )
        }
    }
}

private const val SHELF_REORDER_DISSOLVE_MS = 240L
private val SHELF_REORDER_FADE_IN_SPEC = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
private val SHELF_REORDER_FADE_OUT_SPEC = tween<Float>(durationMillis = 160, easing = FastOutSlowInEasing)
private val SHELF_REORDER_PLACEMENT_SPEC = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
private val SHELF_REORDER_DISSOLVE_SPEC = tween<Float>(
    durationMillis = SHELF_REORDER_DISSOLVE_MS.toInt(),
    easing = FastOutSlowInEasing,
)
private val SHELF_REORDER_GRID_JUMP_REVEAL_SPEC = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
private val SHELF_REORDER_LIST_JUMP_REVEAL_SPEC = tween<Float>(durationMillis = 190, easing = FastOutSlowInEasing)

@Immutable
private data class StagedShelfReorderState(
    val blocks: List<ShelfBookBlock>,
    val dissolvingKeys: Set<String>,
    val jumpedUpKeys: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Long>,
    val suppressPlacementAnim: Boolean,
)

@Composable
private fun rememberStagedShelfReorderBlocks(
    blocks: List<ShelfBookBlock>,
    sortChangedNow: Boolean,
    allowStagedReorderAnimation: Boolean = true,
    skipStagedDissolve: Boolean = false,
    onReorderVisualChanged: (() -> Unit)? = null,
    minJumpDistance: Int,
    headerItemCount: Int,
    firstVisibleItemIndexProvider: () -> Int,
    visibleItemKeysProvider: () -> Set<Any>,
): StagedShelfReorderState {
    val incomingKeys = remember(blocks) { blocks.map { it.key } }
    var committedKeyOrder by remember { mutableStateOf(incomingKeys) }
    var dissolvingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingReorderGen by remember { mutableIntStateOf(0) }
    var visualDirtyGen by remember { mutableIntStateOf(0) }
    val jumpedUpKeys = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    val latestOnReorderVisualChanged by rememberUpdatedState(onReorderVisualChanged)

    // Offscreen / tab-prepare reorders commit immediately with placementSpec = null so
    // MainTabsPagerHost Prepare Frame 0 records the exact final new order (zero 1st-entry
    // double-reorder and zero stale pre-reorder tab bitmap promotion on subsequent switches!).
    if (sortChangedNow || !allowStagedReorderAnimation) {
        if (committedKeyOrder != incomingKeys) {
            committedKeyOrder = incomingKeys
        }
        if (dissolvingKeys.isNotEmpty()) {
            dissolvingKeys = emptySet()
            pendingReorderGen++
        }
        if (jumpedUpKeys.isNotEmpty()) {
            jumpedUpKeys.clear()
        }
    } else if (skipStagedDissolve) {
        if (committedKeyOrder != incomingKeys) {
            committedKeyOrder = incomingKeys
        }
        if (dissolvingKeys.isNotEmpty()) {
            dissolvingKeys = emptySet()
            pendingReorderGen++
        }
        if (jumpedUpKeys.isNotEmpty()) {
            jumpedUpKeys.clear()
        }
    } else if (incomingKeys != committedKeyOrder) {
        val isPurePermutation = incomingKeys.size == committedKeyOrder.size &&
            incomingKeys.toSet() == committedKeyOrder.toSet()
        if (!isPurePermutation) {
            committedKeyOrder = incomingKeys
            visualDirtyGen++
            if (dissolvingKeys.isNotEmpty()) {
                dissolvingKeys = emptySet()
                pendingReorderGen++
            }
        } else if (dissolvingKeys.isEmpty()) {
            val oldIndexByKey = HashMap<String, Int>(committedKeyOrder.size)
            committedKeyOrder.forEachIndexed { idx, key -> oldIndexByKey[key] = idx }
            val hasDownwardShift = incomingKeys.indices.any { i ->
                val oldIdx = oldIndexByKey[incomingKeys[i]]
                oldIdx != null && oldIdx < i
            }
            if (hasDownwardShift) {
                val firstVisibleBookIdx = (firstVisibleItemIndexProvider() - headerItemCount).coerceAtLeast(0)
                val promotedKeys = ArrayList<String>(4)
                incomingKeys.forEachIndexed { newIdx, key ->
                    val oldIdx = oldIndexByKey[key]
                    if (oldIdx != null &&
                        oldIdx > newIdx &&
                        (oldIdx - newIdx >= minJumpDistance || newIdx < firstVisibleBookIdx)
                    ) {
                        promotedKeys.add(key)
                    }
                }
                val visibleNow = visibleItemKeysProvider()
                val visiblePromoted = promotedKeys.filterTo(HashSet()) { it in visibleNow }
                if (visiblePromoted.isNotEmpty()) {
                    dissolvingKeys = visiblePromoted
                    pendingReorderGen++
                } else {
                    val stamp = android.os.SystemClock.uptimeMillis()
                    promotedKeys.forEach { k -> jumpedUpKeys[k] = stamp }
                    committedKeyOrder = incomingKeys
                    visualDirtyGen++
                }
            } else {
                committedKeyOrder = incomingKeys
                visualDirtyGen++
            }
        }
    } else if (dissolvingKeys.isNotEmpty()) {
        dissolvingKeys = emptySet()
        pendingReorderGen++
    }

    val latestIncomingKeys by rememberUpdatedState(incomingKeys)
    LaunchedEffect(pendingReorderGen) {
        val activeDissolving = dissolvingKeys
        if (activeDissolving.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(SHELF_REORDER_DISSOLVE_MS + 16L)
        val targetKeys = latestIncomingKeys
        val stamp = android.os.SystemClock.uptimeMillis()
        activeDissolving.forEach { k -> jumpedUpKeys[k] = stamp }
        committedKeyOrder = targetKeys
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        dissolvingKeys = emptySet()
        kotlinx.coroutines.delay(360L)
        activeDissolving.forEach { k ->
            if (jumpedUpKeys[k] == stamp) {
                jumpedUpKeys.remove(k)
            }
        }
        // Invalidate Shelf's offscreen tab snapshot ONCE AFTER the staged reorder & placement glide
        // finish (never on Frame 0 of the glide; liveTabEpochProvider already invalidates on snapHash!).
        latestOnReorderVisualChanged?.invoke()
    }

    LaunchedEffect(visualDirtyGen) {
        if (visualDirtyGen == 0) return@LaunchedEffect
        if (allowStagedReorderAnimation) {
            kotlinx.coroutines.delay(380L)
            latestOnReorderVisualChanged?.invoke()
        } else {
            latestOnReorderVisualChanged?.invoke()
        }
    }

    val stagedBlocks = remember(blocks, committedKeyOrder) {
        if (committedKeyOrder == incomingKeys) {
            blocks
        } else {
            val byKey = HashMap<String, ShelfBookBlock>(blocks.size)
            blocks.forEach { byKey[it.key] = it }
            committedKeyOrder.mapNotNull { byKey[it] }
        }
    }
    return StagedShelfReorderState(
        blocks = stagedBlocks,
        dissolvingKeys = dissolvingKeys,
        jumpedUpKeys = jumpedUpKeys,
        suppressPlacementAnim = sortChangedNow || !allowStagedReorderAnimation,
    )
}

@Immutable
internal data class ShelfTabSwitchKey(
    val tabIndex: Int,
    val selectedTab: String,
    val viewMode: ShelfViewMode,
    val browseMode: ShelfBrowseMode = ShelfBrowseMode.ContinuousScroll,
    val selectedShelf: String = DEFAULT_SHELF_NAME,
    val sortMode: ShelfSortMode = ShelfSortMode.Recent,
    val sortAscending: Boolean = false,
)

@Immutable
data class ShelfBatchActions(
    val onSelectAll: () -> Unit,
    val onMoveToShelf: () -> Unit,
    val onOpenReadingStatus: () -> Unit = {},
    val onEditSingleBook: () -> Unit = {},
    val onMergeSeries: () -> Unit,
    val onDelete: () -> Unit,
    val onExit: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
internal class TransitionGatedGridPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyGridPrefetchStrategy = LazyGridPrefetchStrategy(),
) : LazyGridPrefetchStrategy {
    override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyGridPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal class TransitionGatedListPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyListPrefetchStrategy = LazyListPrefetchStrategy(),
) : LazyListPrefetchStrategy {
    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@Composable
internal fun EmptyShelfPlaceholder(
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    isAllShelf: Boolean,
    hasSearchQuery: Boolean,
    onClearSearch: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    activeFilterTab: String = DEFAULT_SHELF_NAME,
    shelfHasAnyBooks: Boolean = false,
    onSwitchToAllTab: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isShelvedTabEmpty = !hasSearchQuery && activeFilterTab == "搁置"
    val isFilterOnlyEmpty = !hasSearchQuery && shelfHasAnyBooks && (activeFilterTab == "未读" || activeFilterTab == "在读")
    val emptyIcon = when {
        hasSearchQuery -> SquartorIcons.Search
        isShelvedTabEmpty -> SquartorIcons.Archive
        isFilterOnlyEmpty && activeFilterTab == "未读" -> SquartorIcons.DoneAll
        isFilterOnlyEmpty && activeFilterTab == "在读" -> SquartorIcons.MenuBook
        else -> SquartorIcons.LibraryAdd
    }
    val emptyHeadline = when {
        hasSearchQuery -> "未找到匹配的书籍"
        isShelvedTabEmpty -> "暂无搁置书籍"
        isFilterOnlyEmpty && activeFilterTab == "未读" -> "暂无未读书籍"
        isFilterOnlyEmpty && activeFilterTab == "在读" -> "暂无在读书籍"
        isAllShelf -> "导入你的第一本书"
        else -> "当前书架分类暂无书籍"
    }
    val emptySubtitle = when {
        hasSearchQuery -> "试试切换其他书架标签，或调整书名与作者关键词。"
        isShelvedTabEmpty -> "长按书架或系列中的书籍即可手动加入搁置，保留进度且不再占用在读与未读列表。"
        isFilterOnlyEmpty && activeFilterTab == "未读" -> "当前书架里的书籍都已开始阅读或读完。"
        isFilterOnlyEmpty && activeFilterTab == "在读" -> "当前书架暂无正在阅读的书籍，可从全部书籍中挑选开读。"
        isAllShelf -> "支持 EPUB、PDF、CBZ、MOBI 与 TXT 本地直读，自动识别系列分卷并保留插画与原书排版。"
        else -> "可直接导入书籍到当前书架（同步收录于默认书架），或长按已有书籍移入此分类。"
    }
    val primaryAction = when {
        hasSearchQuery -> AppleEmptyStateAction(label = "清除搜索条件", onClick = onClearSearch)
        (isShelvedTabEmpty || isFilterOnlyEmpty) && shelfHasAnyBooks && onSwitchToAllTab != null ->
            AppleEmptyStateAction(label = "查看全部", onClick = onSwitchToAllTab)
        else -> AppleEmptyStateAction(label = "导入文件", icon = SquartorIcons.UploadFile, onClick = onImportFiles)
    }
    val secondaryAction = if (!hasSearchQuery && !((isShelvedTabEmpty || isFilterOnlyEmpty) && shelfHasAnyBooks && onSwitchToAllTab != null)) {
        AppleEmptyStateAction(label = "扫描文件夹", icon = SquartorIcons.FolderOpen, onClick = onImportFolder)
    } else {
        null
    }

    val activeShelfPalette = LocalShelfAccentPalette.current?.value ?: palette
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        AppleEmptyStateView(
            icon = emptyIcon,
            headline = emptyHeadline,
            subtitle = emptySubtitle,
            palette = activeShelfPalette,
            primaryAction = primaryAction,
            secondaryAction = secondaryAction,
        )
    }
}
