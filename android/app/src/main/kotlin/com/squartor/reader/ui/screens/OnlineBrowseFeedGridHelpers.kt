package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 1:1 Shelf-parity vertical snap-paging container (`分页切换`) for Online Comic & Light Novel feeds:
 * - Grid3: 3×3 = 9 covers per vertical page, matching [ShelfBookGridPager] physics, geometry & Dock-behind peek;
 * - Cover-rich ListView: 3 rows per vertical page, matching [ShelfListVerticalPager];
 * - Coverless Text-Only List: adaptive 3–4 fixed-height rows per vertical page so no row clips behind the Dock.
 */
@Composable
internal fun OnlineBrowseVerticalSnapPager(
    pagerKey: String,
    activeComics: List<VeneraComicSummary>,
    activeNovelSummaries: List<com.squartor.reader.novel.OnlineNovelSummary>,
    novelController: OnlineLightNovelBrowseController,
    savedWebComicsByKey: Map<String, BookEntry>,
    savedWebNovelsByKey: Map<String, BookEntry>,
    columnsCount: Int,
    isNovelTarget: Boolean,
    isCoverlessNovelFeed: Boolean,
    activePageHasNext: Boolean,
    activeNextPageNumber: Int,
    activeLoading: Boolean,
    metrics: OnlineBrowseFeedGridMetrics,
    repo: VeneraSourceRepository,
    novelRepo: com.squartor.reader.novel.LegadoSourceRepository?,
    palette: AppPalette,
    heroSlotAlphaProvider: (String) -> Float,
    liveComicCoverRects: HashMap<String, Pair<Any, Rect>>,
    activeFeedScrollCheckRef: Array<(() -> Boolean)?>,
    onOpenItem: (
        comic: VeneraComicSummary,
        absIdx: Int,
        originRect: Rect,
        coverBmp: Bitmap?,
        originContainerRect: Rect?,
        hasCoverlessTopDivider: Boolean,
        hasCoverlessBottomDivider: Boolean,
        isCoverlessRowLaunch: Boolean,
        showCoverlessSourceBadge: Boolean,
        coverlessSlotHeightDp: Dp?,
        restingSlotAlpha: Float,
    ) -> Unit,
    onLoadNextRemotePage: () -> Unit,
) {
    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val pagerHandle = remember(pagerKey) { ShelfBookGridPagerHandle() }
    SideEffect { activeFeedScrollCheckRef[0] = { pagerHandle.isDraggingOrRebounding } }

    val coverlessRowsPerPage = remember(activeComics, isCoverlessNovelFeed, metrics.listAvailStageHeightDp) {
        if (isCoverlessNovelFeed) {
            computeCoverlessRowsPerPagedScreen(activeComics, metrics.listAvailStageHeightDp.value)
        } else {
            3
        }
    }
    val slotsPerPage = when {
        columnsCount == 3 -> 9
        isCoverlessNovelFeed -> coverlessRowsPerPage
        else -> 3
    }
    val pages = remember(activeComics.size, activePageHasNext, slotsPerPage, columnsCount) {
        buildOnlineVerticalPagedSlots(
            itemCount = activeComics.size,
            hasNextRemotePage = activePageHasNext,
            slotsPerPage = slotsPerPage,
            appendNextSlotSentinel = columnsCount == 3,
        )
    }
    val totalPages = pages.size
    val maxPageIndex = (totalPages - 1).coerceAtLeast(0)

    val flipController = rememberShelfBookGridPageFlipController(
        handle = pagerHandle,
        totalPages = totalPages,
        maxPageIndex = maxPageIndex,
        isActiveRenderTarget = true,
        onVisualStateChanged = {},
    )
    val pagePosAnim = flipController.pagePosAnim

    val coverlessRowSlotHeightDp = (metrics.listAvailStageHeightDp / coverlessRowsPerPage.toFloat()).coerceAtLeast(104.dp)
    val pageTopDp = if (columnsCount == 3) {
        metrics.gridBasePageTopDp + metrics.searchShiftDp
    } else {
        metrics.listTopDividerDp + metrics.searchShiftDp
    }
    val pageContentHeightDp = when {
        columnsCount == 3 -> metrics.gridPageContentHeightDp
        isCoverlessNovelFeed -> coverlessRowSlotHeightDp * coverlessRowsPerPage.toFloat()
        else -> metrics.listRowSlotHeightDp * 3f
    }
    val pagePitchDp = if (columnsCount == 3) {
        metrics.gridPagePitchDp
    } else {
        metrics.listAvailStageHeightDp
    }
    val pagePitchPx = with(density) { pagePitchDp.toPx().coerceAtLeast(1f) }
    val latestPagePitchPx by rememberUpdatedState(pagePitchPx)

    val topVeilSpec = remember(metrics.topInset) { shelfTopScrollEdgeSpec(metrics.topInset) }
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
                handle = pagerHandle,
                controller = flipController,
                latestPagePitchPxProvider = { latestPagePitchPx },
                useTanhOverscroll = true,
            ),
    ) {
        val visiblePageRange by remember(maxPageIndex) {
            derivedStateOf {
                val pos = pagePosAnim.value
                val first = (floor(pos).toInt() - 1).coerceAtLeast(0)
                val last = (ceil(pos).toInt() + 1).coerceAtMost(maxPageIndex)
                first..last
            }
        }

        for (pageIdx in visiblePageRange) {
            val pageSlots = pages.getOrNull(pageIdx) ?: continue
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
                            compositingStrategy = if (belowProgress > 0.001f) {
                                CompositingStrategy.ModulateAlpha
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                ) {
                    if (columnsCount == 3) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(metrics.rowGapDp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            for (row in 0 until 3) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(metrics.colGapDp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(metrics.rowCellHeightDp),
                                ) {
                                    for (col in 0 until 3) {
                                        val slotPos = row * 3 + col
                                        val slotVal = pageSlots.getOrNull(slotPos)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(metrics.rowCellHeightDp),
                                        ) {
                                            when {
                                                slotVal == null -> Unit
                                                slotVal == ONLINE_PAGED_NEXT_SLOT_SENTINEL -> {
                                                    OnlineComicNextPageDeckCard(
                                                        nextPageNumber = activeNextPageNumber,
                                                        isLoading = activeLoading,
                                                        palette = palette,
                                                        coverHeightDp = metrics.coverHeightDp,
                                                        stackHeadroomDp = metrics.stackHeadroomDp,
                                                        captionHeightDp = metrics.captionHeightDp,
                                                        rowCellHeightDp = metrics.rowCellHeightDp,
                                                        onClick = onLoadNextRemotePage,
                                                    )
                                                }
                                                else -> {
                                                    val comic = activeComics.getOrNull(slotVal)
                                                    if (comic != null) {
                                                        key("${comic.sourceKey}::${comic.id}") {
                                                            OnlineComicGridCard(
                                                                comic = comic,
                                                                repo = repo,
                                                                novelRepo = novelRepo,
                                                                isLightNovel = isNovelTarget,
                                                                palette = palette,
                                                                coverHeightDp = metrics.coverHeightDp,
                                                                stackHeadroomDp = metrics.stackHeadroomDp,
                                                                captionHeightDp = metrics.captionHeightDp,
                                                                rowCellHeightDp = metrics.rowCellHeightDp,
                                                                showSourceInSubtitle = false,
                                                                heroSlotAlphaProvider = heroSlotAlphaProvider,
                                                                liveCoverRects = liveComicCoverRects,
                                                                onSelect = { originRect, coverBmp ->
                                                                    val belowNow = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                                                                    val slotAlpha = (1f - 0.30f * belowNow).coerceIn(0.4f, 1f)
                                                                    onOpenItem(comic, slotVal, originRect, coverBmp, null, true, true, false, false, null, slotAlpha)
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val baseRowHeightDp = if (isCoverlessNovelFeed) coverlessRowSlotHeightDp else metrics.listRowSlotHeightDp
                        val showListNextFooter = activePageHasNext && pageIdx == maxPageIndex
                        val isFullFinalPageWithFooter = showListNextFooter && pageSlots.size >= slotsPerPage
                        val footerBarHeightDp = 52.dp
                        val rowHeightDp = if (isFullFinalPageWithFooter) {
                            ((pageContentHeightDp - footerBarHeightDp) / pageSlots.size.coerceAtLeast(1).toFloat())
                                .coerceAtLeast(if (isCoverlessNovelFeed) 92.dp else 140.dp)
                        } else {
                            baseRowHeightDp
                        }
                        val rowVerticalPadDp = if (!isCoverlessNovelFeed && isFullFinalPageWithFooter) {
                            ((rowHeightDp - 158.dp) * 0.5f).coerceIn(10.dp, metrics.listRowVerticalPadDp)
                        } else {
                            metrics.listRowVerticalPadDp
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            pageSlots.forEachIndexed { rowIdx, slotVal ->
                                val showRowDivider = if (isCoverlessNovelFeed) {
                                    rowIdx < pageSlots.lastIndex || pageIdx < maxPageIndex
                                } else {
                                    rowIdx < pageSlots.lastIndex
                                }
                                val comic = activeComics.getOrNull(slotVal) ?: return@forEachIndexed
                                val comicKey = "${comic.sourceKey}::${comic.id}"
                                val novelSum = if (isNovelTarget) {
                                    activeNovelSummaries.getOrNull(slotVal)
                                        ?: novelController.novelBySummaryKey[comicKey]
                                } else {
                                    null
                                }
                                key(comicKey) {
                                    if (isCoverlessNovelFeed) {
                                        OnlineNovelTextOnlyListRow(
                                            comic = comic,
                                            novelSummary = novelSum,
                                            existingBook = savedWebNovelsByKey[comicKey],
                                            showDivider = showRowDivider,
                                            dividerColor = metrics.listRowDividerColor,
                                            showSourceBadge = false,
                                            palette = palette,
                                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                                            liveRowRects = liveComicCoverRects,
                                            slotHeightDp = rowHeightDp,
                                            onSelect = { rowRect ->
                                                val belowNow = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                                                val slotAlpha = (1f - 0.30f * belowNow).coerceIn(0.4f, 1f)
                                                onOpenItem(
                                                    comic,
                                                    slotVal,
                                                    rowRect,
                                                    null,
                                                    rowRect.takeIf { it.width >= 32f && it.height >= 32f },
                                                    rowIdx > 0,
                                                    showRowDivider,
                                                    true,
                                                    false,
                                                    rowHeightDp,
                                                    slotAlpha,
                                                )
                                            },
                                        )
                                    } else {
                                        OnlineComicListRow(
                                            comic = comic,
                                            existingBook = if (isNovelTarget) savedWebNovelsByKey[comicKey] else savedWebComicsByKey[comicKey],
                                            cardHeight = rowHeightDp,
                                            rowVerticalPad = rowVerticalPadDp,
                                            showDivider = showRowDivider,
                                            dividerStartIndentDp = metrics.listDividerStartIndentDp,
                                            dividerColor = metrics.listRowDividerColor,
                                            showSourceBadge = false,
                                            repo = repo,
                                            novelRepo = novelRepo,
                                            isLightNovel = isNovelTarget,
                                            novelSummary = novelSum,
                                            palette = palette,
                                            heroSlotAlphaProvider = heroSlotAlphaProvider,
                                            liveCoverRects = liveComicCoverRects,
                                            onSelect = { originRect, coverBmp ->
                                                val belowNow = (pageIdx.toFloat() - pagePosAnim.value).coerceIn(0f, 1f)
                                                val slotAlpha = (1f - 0.30f * belowNow).coerceIn(0.4f, 1f)
                                                onOpenItem(comic, slotVal, originRect, coverBmp, null, true, true, false, false, null, slotAlpha)
                                            },
                                        )
                                    }
                                }
                            }
                            if (showListNextFooter) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (isFullFinalPageWithFooter) footerBarHeightDp else 56.dp)
                                        .padding(top = if (isFullFinalPageWithFooter) 2.dp else 10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier
                                            .height(36.dp)
                                            .glassPressable(
                                                onClick = onLoadNextRemotePage,
                                                shape = CircleShape,
                                                tier = GlassPressTier.CapsuleItem,
                                                isDarkSurface = isDark,
                                            )
                                            .ios27GlassSurface(
                                                shape = CircleShape,
                                                palette = palette,
                                                style = readingStyle,
                                                variant = Ios27GlassVariant.SubtlePill,
                                                backdrop = null,
                                                showContrastBorder = false,
                                            )
                                            .padding(start = 18.dp, end = 12.dp),
                                    ) {
                                        Text(
                                            text = "下一页 · 第 $activeNextPageNumber 页",
                                            color = palette.text.copy(alpha = 0.86f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(
                                                fontFeatureSettings = "tnum",
                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            ),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = palette.text.copy(alpha = 0.62f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
