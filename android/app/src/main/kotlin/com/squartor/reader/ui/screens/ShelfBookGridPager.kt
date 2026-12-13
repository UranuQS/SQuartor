package com.squartor.reader.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.layout.PrefetchScheduler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.LocalHomeShelfMorphState
import com.squartor.reader.ShelfMorphCoverAnchor
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.EdgeVeilKind
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeSpec
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.unifiedScrollEdgeBlurFade
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.state.BookImportArrival
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlin.math.ceil
import kotlin.math.floor

internal fun frostedSurfaceColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.68f)
    else Color(0xFF202026).copy(alpha = 0.52f)

internal fun frostedPillColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.76f)
    else Color(0xFF26262E).copy(alpha = 0.62f)

internal fun frostedModalColor(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFFF7F7FA).copy(alpha = 0.96f)
    else Color(0xFF1A1A20).copy(alpha = 0.95f)

internal enum class ShelfViewMode(val label: String) {
    ListView("列表视图"),
    Grid3("九宫格"),
}

internal enum class ShelfBrowseMode(val label: String) {
    PagedFlip("分页切换"),
    ContinuousScroll("连续滚动"),
}

internal enum class ShelfSortMode(val label: String) {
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
    var onChevronFlipRequested: (() -> Unit)? = null

    fun resetToFirstPage() {
        settledPage = 0
        transitioningFromPage = null
        isDraggingOrRebounding = false
        dragOffsetState.floatValue = 0f
    }
}

/**
 * 书架三列画廊分页容器（3×3 = 9 本/页，支持可打断竖向跟手翻页与欠阻尼弹簧吸附）。
 */
internal fun shelfTopScrollEdgeSpec(topInset: Dp): ScrollEdgeSpec = ScrollEdgeSpec(
    kind = EdgeVeilKind.SheetTop,
    topFadeStart = (topInset * 0.22f).coerceAtLeast(6.dp),
    topFadeEnd = topInset + 38.dp,
    bottomFadeSpan = 0.dp,
    bottomFadeInset = 0.dp,
    maxBlur = 9.dp,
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
) {
    val density = LocalDensity.current
    val pages = remember(blocks) { blocks.chunked(9) }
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

    // 三列纯画廊（3×3 = 9 本/页）垂直几何：
    // - 直接铺满与上下胶囊严格对齐的左右 16.dp 全宽画廊舞台，列距 10.5.dp、行距 10.dp；
    // - 每行预留顶部多卷物理叠册空间（5.dp）与底部极简两行信息区（31.5.dp），封面保持 1:1.40 精装比例；
    // - 下一页露在 Dock 后方时同步单列 70% 透明收口。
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
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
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
        val shelfHomeMorphState = LocalHomeShelfMorphState.current
        if (isActiveRenderTarget && shelfHomeMorphState != null) {
            val settledPageBlocks = pages.getOrNull(handle.settledPage.coerceIn(0, maxPageIndex)).orEmpty()
            LaunchedEffect(settledPageBlocks, shelfHomeMorphState) {
                if (!shelfHomeMorphState.isActiveState.value) {
                    val keepKeys = settledPageBlocks.mapTo(HashSet()) { it.key }
                    val staleKeys = shelfHomeMorphState.tab1VisibleCovers.keys.filter { it !in keepKeys }
                    staleKeys.forEach { shelfHomeMorphState.tab1VisibleCovers.remove(it) }
                }
            }
        }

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
            key(pageIdx) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = pageTopDp, start = 16.dp, end = 16.dp)
                        .height(pageContentHeightDp)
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
                            pageIdx == handle.settledPage &&
                            handle.transitioningFromPage == null,
                        activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                        seriesSlotAlpha = seriesSlotAlpha,
                        onBlockPlaced = onBlockPlaced,
                        onBlockClick = onBlockClick,
                        onBlockLongClick = onBlockLongClick,
                    )
                }
            }
        }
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
) {
    val density = LocalDensity.current
    val pages = remember(blocks) { blocks.chunked(3) }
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

    val topDividerDp = topEdgeClearance + 2.dp
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topDividerDp).coerceAtLeast(420.dp)
    val rowSlotHeightDp = (availStageHeightDp / 3f).coerceAtLeast(140.dp)
    val rowVerticalPadDp = ((rowSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 26.dp)
    val pageContentHeightDp = rowSlotHeightDp * 3f
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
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
            key(pageIdx) {
                ShelfBookGridListPageContent(
                    pageIdx = pageIdx,
                    pageBlocks = pageBlocks,
                    allBlockKeys = allBlockKeys,
                    allBlockIndexMap = allBlockIndexMap,
                    recentImportArrival = recentImportArrival,
                    pagePosAnim = pagePosAnim,
                    pageTopDp = pageTopDp,
                    pageContentHeightDp = pageContentHeightDp,
                    pagePitchPx = pagePitchPx,
                    rowSlotHeightDp = rowSlotHeightDp,
                    rowVerticalPadDp = rowVerticalPadDp,
                    rowDividerColor = rowDividerColor,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = isActiveRenderTarget &&
                        pageIdx == handle.settledPage &&
                        handle.transitioningFromPage == null,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                    onEditMeta = onEditMeta,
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
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onEditMeta: (BookEntry) -> Unit,
    topInset: Dp = 0.dp,
) {
    val listState = rememberLazyListState()
    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val topDividerDp = topEdgeClearance + 2.dp
    val dockTopDp = containerHeightDp - dockPillTopFromBottom
    val availStageHeightDp = (dockTopDp - topDividerDp).coerceAtLeast(420.dp)
    val rawSlotHeightDp = (availStageHeightDp / 3f).coerceAtLeast(140.dp)
    // Continuous-scroll 4th-row cover top aligns optically flush with Mini-Dock's visible glass body
    // (+2.5dp compensates for the 22dp capsule shoulder curve & Light-mode transparent rim), 1:1 with Discovery!
    val rowVerticalPadDp = ((rawSlotHeightDp - 158.dp) * 0.5f).coerceIn(14.dp, 24.dp)
    val rowSlotHeightDp = ((availStageHeightDp + 2.5.dp - rowVerticalPadDp) / 3f).coerceAtLeast(140.dp)
    val rowCoverWidthDp = ((rowSlotHeightDp - rowVerticalPadDp * 2).coerceAtLeast(112.dp).value * 0.67f).dp
    val dividerStartIndentDp = rowCoverWidthDp + 20.dp
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
    val rowDividerColor = if (palette.isLight) {
        Color(0xFF3C3C43).copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.11f)
    }

    // Prevent promoted rows (e.g. recently read book jumping to index 0) from flying vertically
    // THROUGH transparent neighbor rows and smearing overlapping text/covers together.
    val prevListIndexByKey = remember { HashMap<String, Int>() }
    val jumpedUpListKeys = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    val currentListKeys = remember(blocks) { blocks.map { it.key } }
    if (prevListIndexByKey.isNotEmpty()) {
        val hasDownwardShift = currentListKeys.indices.any { i ->
            val oldIdx = prevListIndexByKey[currentListKeys[i]]
            oldIdx != null && oldIdx < i
        }
        if (hasDownwardShift) {
            val stamp = android.os.SystemClock.uptimeMillis()
            currentListKeys.forEachIndexed { idx, key ->
                val oldIdx = prevListIndexByKey[key]
                if (oldIdx != null && oldIdx > idx) {
                    jumpedUpListKeys[key] = stamp
                }
            }
        }
    }
    androidx.compose.runtime.SideEffect {
        prevListIndexByKey.clear()
        currentListKeys.forEachIndexed { idx, key -> prevListIndexByKey[key] = idx }
    }
    val powerSave = com.squartor.reader.ui.glass.LocalPowerSaveMode.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val allowDockAutoHide = isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f
    LaunchedEffect(listState, allowDockAutoHide) {
        if (!allowDockAutoHide || sharedTopChromeHost == null) return@LaunchedEffect
        snapshotFlow { !listState.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTop ->
                if (atTop && sharedTopChromeHost.mainDockScrollHidden) {
                    sharedTopChromeHost.mainDockScrollHidden = false
                }
            }
    }
    val dockAutoHideConn = com.squartor.reader.ui.glass.rememberDockAutoHideNestedScrollConnection(
        enabled = allowDockAutoHide && sharedTopChromeHost != null,
        isAtTopProvider = { !listState.canScrollBackward },
        onScrollHiddenChanged = { hide ->
            if (sharedTopChromeHost != null && sharedTopChromeHost.mainDockScrollHidden != hide) {
                sharedTopChromeHost.mainDockScrollHidden = hide
            }
        },
    )
    val listOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.LocalOverscrollFactory provides null,
    ) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = topDividerDp + searchShiftDp,
            bottom = dockPillTopFromBottom + 16.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(dockAutoHideConn)
            .scrollEdgeVeil(
                spec = topVeilSpec,
                enableTop = listState.canScrollBackward,
                enableBottom = false,
                enabled = true,
            )
            .then(listOverscrollMod),
    ) {
        itemsIndexed(
            items = blocks,
            key = { _, block -> block.key },
        ) { rowIdx, block ->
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
            val jumpStamp = jumpedUpListKeys[block.key]
            val jumpRevealAlpha = remember(block.key) { Animatable(1f) }
            LaunchedEffect(jumpStamp) {
                if (jumpStamp != null) {
                    jumpRevealAlpha.snapTo(0f)
                    kotlinx.coroutines.delay(110L)
                    jumpRevealAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    )
                    if (jumpedUpListKeys[block.key] == jumpStamp) {
                        jumpedUpListKeys.remove(block.key)
                    }
                }
            }
            val rowPlacementMod = if (jumpStamp != null) {
                Modifier.animateItem(
                    fadeInSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    fadeOutSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    placementSpec = null,
                )
            } else {
                Modifier.animateItem(
                    fadeInSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    fadeOutSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowSlotHeightDp)
                    .then(rowPlacementMod)
                    .graphicsLayer {
                        val a = jumpRevealAlpha.value
                        if (a < 0.999f) {
                            alpha = a
                            val s = 0.97f + 0.03f * a
                            scaleX = s
                            scaleY = s
                        }
                    },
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
                    onLongClick = onLongClickItem,
                    onEditMeta = onEditMeta,
                )
                if (rowIdx < blocks.lastIndex) {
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
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    topInset: Dp = 0.dp,
) {
    val latestIsActiveTarget = rememberUpdatedState(isActiveRenderTarget)
    val gridState = remember {
        androidx.compose.foundation.lazy.grid.LazyGridState(
            prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                isBusy = { !latestIsActiveTarget.value },
            ),
        )
    }
    val topVeilSpec = remember(topInset) { shelfTopScrollEdgeSpec(topInset) }
    val colGapDp = 10.5.dp
    val rowGapDp = 10.dp
    val stackHeadroomDp = 5.dp
    val captionHeightDp = 31.5.dp
    val topStartDp = topEdgeClearance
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
    // Continuous-scroll 4th-row cover top aligns optically flush with Mini-Dock's visible glass body
    // (+2.5dp compensates for the 22dp capsule shoulder curve & Light-mode transparent rim), 1:1 with Discovery!
    val row4OpticalTopDp = dockTopDp + 2.5.dp
    val continuousSpanDp = (row4OpticalTopDp - topStartDp - stackHeadroomDp).coerceAtLeast(rowCellHeightDp * 3f)
    val continuousRowGapDp = ((continuousSpanDp - rowCellHeightDp * 3f) / 3f).coerceIn(6.dp, 24.dp)
    val basePageTopDp = (row4OpticalTopDp - stackHeadroomDp - (rowCellHeightDp + continuousRowGapDp) * 3f)
        .coerceAtLeast(topStartDp)
    val searchShiftDp = searchSlotHeightDp * searchExpandFractionProvider().coerceIn(0f, 1f)
    val shelfMorphState = LocalHomeShelfMorphState.current
    val shelfPagerTransState = LocalPagerTransitioningState.current
    val liveTileCoords = remember { HashMap<String, Pair<ShelfBookBlock, LayoutCoordinates>>() }

    LaunchedEffect(gridState.isScrollInProgress, isActiveRenderTarget, shelfMorphState) {
        if (!gridState.isScrollInProgress && isActiveRenderTarget && shelfMorphState != null && !shelfMorphState.isActiveState.value) {
            for ((key, entry) in liveTileCoords) {
                val (blk, coords) = entry
                if (!coords.isAttached) continue
                val rect = coords.unclippedBoundsInRoot()
                if (!rect.isEmpty && rect.left >= -4f && rect.top >= -4f) {
                    val lead = blk.books.firstOrNull() ?: continue
                    shelfMorphState.tab1VisibleCovers[key] = ShelfMorphCoverAnchor(
                        blockKey = key,
                        leadBook = lead,
                        bookIds = blk.books.mapTo(HashSet()) { it.id },
                        boundsInRoot = rect,
                        cornerRadiusDp = 10f,
                        coords = coords,
                    )
                }
            }
        }
    }

    val prevGridIndexByKey = remember { HashMap<String, Int>() }
    val jumpedUpGridKeys = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    val currentGridKeys = remember(blocks) { blocks.map { it.key } }
    if (prevGridIndexByKey.isNotEmpty()) {
        val hasDownwardShift = currentGridKeys.indices.any { i ->
            val oldIdx = prevGridIndexByKey[currentGridKeys[i]]
            oldIdx != null && oldIdx < i
        }
        if (hasDownwardShift) {
            val stamp = android.os.SystemClock.uptimeMillis()
            currentGridKeys.forEachIndexed { idx, key ->
                val oldIdx = prevGridIndexByKey[key]
                if (oldIdx != null && oldIdx > idx && (oldIdx - idx) >= 2) {
                    jumpedUpGridKeys[key] = stamp
                }
            }
        }
    }
    androidx.compose.runtime.SideEffect {
        prevGridIndexByKey.clear()
        currentGridKeys.forEachIndexed { idx, key -> prevGridIndexByKey[key] = idx }
    }
    val powerSave = com.squartor.reader.ui.glass.LocalPowerSaveMode.current
    val sharedTopChromeHost = com.squartor.reader.LocalSharedTopChromeHost.current
    val allowDockAutoHide = isActiveRenderTarget && !isSelectionMode && searchExpandFractionProvider() < 0.05f
    LaunchedEffect(gridState, allowDockAutoHide) {
        if (!allowDockAutoHide || sharedTopChromeHost == null) return@LaunchedEffect
        snapshotFlow { !gridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { atTop ->
                if (atTop && sharedTopChromeHost.mainDockScrollHidden) {
                    sharedTopChromeHost.mainDockScrollHidden = false
                }
            }
    }
    val dockAutoHideConn = com.squartor.reader.ui.glass.rememberDockAutoHideNestedScrollConnection(
        enabled = allowDockAutoHide && sharedTopChromeHost != null,
        isAtTopProvider = { !gridState.canScrollBackward },
        onScrollHiddenChanged = { hide ->
            if (sharedTopChromeHost != null && sharedTopChromeHost.mainDockScrollHidden != hide) {
                sharedTopChromeHost.mainDockScrollHidden = hide
            }
        },
    )
    val gridOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.LocalOverscrollFactory provides null,
    ) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        horizontalArrangement = Arrangement.spacedBy(colGapDp),
        verticalArrangement = Arrangement.spacedBy(continuousRowGapDp),
        contentPadding = PaddingValues(
            top = basePageTopDp + searchShiftDp,
            bottom = dockPillTopFromBottom + 16.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(dockAutoHideConn)
            .scrollEdgeVeil(
                spec = topVeilSpec,
                enableTop = gridState.canScrollBackward,
                enableBottom = false,
                enabled = true,
            )
            .then(gridOverscrollMod),
    ) {
        items(
            items = blocks,
            key = { block -> block.key },
        ) { block ->
            val blockSelected = block.books.isNotEmpty() && block.books.all { it.id in selectedBookIds }
            val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
            val cachedBookIds = remember(block) { block.books.mapTo(HashSet()) { it.id } }
            val onCoverPlacedItem = remember(block.key, isActiveRenderTarget, shelfMorphState, shelfPagerTransState, block, cachedBookIds) {
                if (isActiveRenderTarget) {
                    { coords: LayoutCoordinates ->
                        onBlockPlaced(block, coords)
                        liveTileCoords[block.key] = block to coords
                        // 快速惯性滚动期跳过 15 格全树矩阵 unclippedBoundsInRoot() 与对象分配；停稳后由 LaunchedEffect 一次同步
                        if (shelfMorphState != null && coords.isAttached && !gridState.isScrollInProgress) {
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
                                    bookIds = cachedBookIds,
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
            val gridJumpStamp = jumpedUpGridKeys[block.key]
            val gridJumpAlpha = remember(block.key) { Animatable(1f) }
            LaunchedEffect(gridJumpStamp) {
                if (gridJumpStamp != null) {
                    gridJumpAlpha.snapTo(0f)
                    kotlinx.coroutines.delay(100L)
                    gridJumpAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    )
                    if (jumpedUpGridKeys[block.key] == gridJumpStamp) {
                        jumpedUpGridKeys.remove(block.key)
                    }
                }
            }
            val gridPlacementMod = if (gridJumpStamp != null) {
                Modifier.animateItem(
                    fadeInSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    fadeOutSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    placementSpec = null,
                )
            } else {
                Modifier.animateItem(
                    fadeInSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    fadeOutSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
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
                onLongClick = onLongClickItem,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowCellHeightDp)
                    .then(gridPlacementMod)
                    .graphicsLayer {
                        val a = gridJumpAlpha.value
                        if (a < 0.999f) {
                            alpha = a
                            val s = 0.96f + 0.04f * a
                            scaleX = s
                            scaleY = s
                        }
                    },
            )
        }
    }
    }
}

@Immutable
internal data class ShelfTabSwitchKey(
    val tabIndex: Int,
    val selectedTab: String,
    val viewMode: ShelfViewMode,
    val browseMode: ShelfBrowseMode = ShelfBrowseMode.ContinuousScroll,
    val selectedShelf: String = DEFAULT_SHELF_NAME,
)

@Immutable
data class ShelfBatchActions(
    val onSelectAll: () -> Unit,
    val onMoveToShelf: () -> Unit,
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
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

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
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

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
    backdrop: GlassBackdrop?,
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
    val isLight = palette.isLight
    val accentPillBg = if (isLight) palette.primary else lerpColor(palette.primary, Color.White, 0.08f)
    val secondaryPillBg = if (isLight) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.11f)
    val iconSurfaceBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.085f)
    val iconTint = if (isLight) palette.text.copy(alpha = 0.52f) else palette.text.copy(alpha = 0.68f)
    val isFilterOnlyEmpty = !hasSearchQuery && shelfHasAnyBooks && (activeFilterTab == "未读" || activeFilterTab == "在读")

    // True borderless open-canvas empty gallery state (matching Stats empty state & Apple Books):
    // no outer card box, no dull fallback hairline borders on action pills.
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconSurfaceBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        hasSearchQuery -> Icons.Rounded.Search
                        isFilterOnlyEmpty && activeFilterTab == "未读" -> Icons.Rounded.DoneAll
                        isFilterOnlyEmpty && activeFilterTab == "在读" -> Icons.AutoMirrored.Rounded.MenuBook
                        else -> Icons.Rounded.LibraryAdd
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    hasSearchQuery -> "未找到匹配的书籍"
                    isFilterOnlyEmpty && activeFilterTab == "未读" -> "暂无未读书籍"
                    isFilterOnlyEmpty && activeFilterTab == "在读" -> "暂无在读书籍"
                    isAllShelf -> "导入你的第一本书"
                    else -> "当前书架分类暂无书籍"
                },
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text(
                text = when {
                    hasSearchQuery -> "试试切换其他书架标签，或调整书名与作者关键词。"
                    isFilterOnlyEmpty && activeFilterTab == "未读" -> "当前书架里的书籍都已开始阅读或读完。"
                    isFilterOnlyEmpty && activeFilterTab == "在读" -> "当前书架暂无正在阅读的书籍，可从全部书籍中挑选开读。"
                    isAllShelf -> "支持 EPUB、PDF、CBZ、MOBI 与 TXT 本地直读，自动识别系列分卷并保留插画与原书排版。"
                    else -> "可直接导入书籍到当前书架（同步收录于默认书架），或长按已有书籍移入此分类。"
                },
                color = palette.text.copy(alpha = if (isLight) 0.58f else 0.66f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (hasSearchQuery) {
                ShelfDialogPillButton(
                    label = "清除搜索条件",
                    palette = palette,
                    isPrimary = true,
                    onClick = onClearSearch,
                )
            } else if (isFilterOnlyEmpty && onSwitchToAllTab != null) {
                ShelfDialogPillButton(
                    label = "查看全部",
                    palette = palette,
                    isPrimary = true,
                    onClick = onSwitchToAllTab,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .glassPressable(
                                onClick = onImportFiles,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = true,
                                contentDescription = "导入文件",
                            )
                            .clip(CircleShape)
                            .background(accentPillBg)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入文件", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .glassPressable(
                                onClick = onImportFolder,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                                contentDescription = "扫描文件夹",
                            )
                            .clip(CircleShape)
                            .background(secondaryPillBg)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.text, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("扫描文件夹", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
