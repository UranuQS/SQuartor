package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import com.squartor.reader.comic.VeneraComicComment
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.comic.VeneraComicSummary
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.WaterfallCoverBackdropHostState
import com.squartor.reader.ui.glass.WaterfallFixedCoverBackdrop
import com.squartor.reader.ui.glass.WaterfallWaveLiquidGlassCurtain
import com.squartor.reader.ui.glass.rememberWaterfallCoverBackdropHostState
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
internal class OnlineDetailMainBodyDerived(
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

internal data class DetailBackdropAndWaveMetrics(
    val fixedBackdropHeightDp: androidx.compose.ui.unit.Dp,
    val ctaTopDp: androidx.compose.ui.unit.Dp,
    val ctaBottomDp: androidx.compose.ui.unit.Dp,
    val meltStartYDp: androidx.compose.ui.unit.Dp,
    val floorEndYDp: androidx.compose.ui.unit.Dp,
    val waveCurtainHeightDp: androidx.compose.ui.unit.Dp,
)

/**
 * Single source of truth for Detail's pinned portrait height and curved-wave Liquid Glass melt
 * runway (shared by Detail body and all tap-prewarm call sites so GPU bake keys match 1:1).
 *
 * Guarantees [DetailBackdropAndWaveMetrics.fixedBackdropHeightDp] strictly exceeds
 * [DetailBackdropAndWaveMetrics.waveCurtainHeightDp] (`+4.dp` margin) so `bakedBlurLayer` never
 * terminates early inside `WaterfallWaveLiquidGlassCurtain` on shorter displays.
 */
internal fun computeDetailBackdropAndWaveMetrics(
    windowHeightDp: androidx.compose.ui.unit.Dp,
    headerMetrics: DetailLayout1HeaderMetrics,
    heroCoverWidthDp: androidx.compose.ui.unit.Dp,
): DetailBackdropAndWaveMetrics {
    val coverHeightDp = heroCoverWidthDp / 0.71f
    val ctaTopDp = headerMetrics.coverTopDp + coverHeightDp + 16.dp
    val ctaBottomDp = ctaTopDp + 48.dp
    val meltStartYDp = ctaTopDp - 14.dp
    val floorEndYDp = ctaBottomDp + 74.dp
    val waveCurtainHeightDp = floorEndYDp + 18.dp
    val fixedBackdropHeightDp = maxOf(windowHeightDp * 0.61f, waveCurtainHeightDp + 4.dp)
    return DetailBackdropAndWaveMetrics(
        fixedBackdropHeightDp = fixedBackdropHeightDp,
        ctaTopDp = ctaTopDp,
        ctaBottomDp = ctaBottomDp,
        meltStartYDp = meltStartYDp,
        floorEndYDp = floorEndYDp,
        waveCurtainHeightDp = waveCurtainHeightDp,
    )
}

/**
 * C0-continuous scroll offset across `detail_top_header` (`index = 0`) and the first few lower
 * directory/comment rows so synopsis-less books (where `topHeaderHeightPx < waveCurtainHeightPx`)
 * continue sliding the curved-wave curtain smoothly off the top of the viewport without freezing.
 */
internal fun computeDetailEffectiveScrollOffsetPx(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    topHeaderHeightPx: Float,
    leadingLowerItemHeightsPx: IntArray,
    waveCurtainHeightPx: Float,
): Float {
    val safeOffset = firstVisibleItemScrollOffset.coerceAtLeast(0).toFloat()
    if (firstVisibleItemIndex <= 0) return safeOffset
    val safeTopH = topHeaderHeightPx.coerceAtLeast(0f)
    if (firstVisibleItemIndex == 1) return safeTopH + safeOffset
    val maxTracked = leadingLowerItemHeightsPx.size
    if (firstVisibleItemIndex <= maxTracked) {
        var acc = safeTopH
        for (idx in 1 until firstVisibleItemIndex) {
            acc += leadingLowerItemHeightsPx[idx].coerceAtLeast(0).toFloat()
        }
        return acc + safeOffset
    }
    var acc = safeTopH
    for (idx in 1 until maxTracked) {
        acc += leadingLowerItemHeightsPx[idx].coerceAtLeast(0).toFloat()
    }
    return maxOf(acc, waveCurtainHeightPx + 1f) + safeOffset
}

/**
 * Exact 1:1 horizon-locked stretchy header scale when pulling down at the top (`pullPx > 0`):
 * anchored to `TransformOrigin(0.5f, 0f)`, `y = 0` stays flush with the top edge (zero white/black
 * gap) and the sharp portrait feature at `y = waveAnchorPx` tracks the downward-gliding curved
 * glass wave crest at `y = waveAnchorPx + pullPx` with zero aspect distortion.
 */
internal fun computeDetailBackdropPullScale(
    pullPx: Float,
    waveAnchorPx: Float,
): Float {
    if (pullPx <= 0.25f) return 1f
    val anchor = waveAnchorPx.coerceAtLeast(1f)
    return (1f + pullPx / anchor).coerceAtMost(1.45f)
}

/**
 * Computes the top edge of Detail's solid L0 `canvasBg` sheet (`z = 1`), anchored strictly to the
 * bottom of the curved-wave curtain (where both `auroraWave` and `prismCloud` melts are guaranteed
 * 100% solid `canvasBg`) and moving 1:1 with both vertical scroll and overscroll pull.
 */
internal fun computeDetailCanvasSheetTopYPx(
    waveCurtainHeightPx: Float,
    scrollOffsetPx: Float,
    overscrollPullPx: Float,
    viewportHeightPx: Float,
): Float = (waveCurtainHeightPx - scrollOffsetPx + overscrollPullPx - 2f)
    .coerceIn(0f, viewportHeightPx.coerceAtLeast(0f))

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
    heroOpenSettledState: androidx.compose.runtime.State<Boolean>,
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
    onTagTapMenu: ((sourceKey: String, namespace: String, tag: String, anchorBoundsInRoot: Rect, edgeMask: com.squartor.reader.ui.glass.TagStripEdgeMask?) -> Unit)? = null,
    hiddenTagKey: String? = null,
    hiddenTagAlphaProvider: (() -> Float)? = null,
    onHiddenTagBoundsUpdated: ((Rect) -> Unit)? = null,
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
    commentRepliesMap: Map<String, CommentRepliesThreadState> = emptyMap(),
    onToggleCommentReplies: ((VeneraComicComment) -> Unit)? = null,
    onLoadMoreCommentReplies: ((VeneraComicComment) -> Unit)? = null,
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
                val infoNow = lazyListState.layoutInfo
                pagerCtrl.pinLowerTabFillHeightPxState.floatValue = (
                    (infoNow.viewportEndOffset - infoNow.viewportStartOffset).toFloat() -
                        topVisibleThresholdPx -
                        infoNow.afterContentPadding.toFloat()
                    ).coerceAtLeast(0f)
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

    val detailOverscroll = rememberTanhVerticalOverscrollState(
        maxPullDp = 88.dp,
        resetKey = summaryKey,
    )

    // Calm idle vertical breathing runs ONLY when resting at the top of the page AFTER post-settle
    // close-freeze & Hero pyramid HardwareBitmap promotion finishes (~700ms), so 37Hz live wave
    // shader ticks never collide with idle `toImageBitmap()` promotions on the landing tail.
    val bannerBreathingReadyState = remember(launch.launchId) { mutableStateOf(false) }
    LaunchedEffect(launch.launchId, heroOpenSettledState) {
        if (!heroOpenSettledState.value) {
            snapshotFlow { heroOpenSettledState.value }.first { it }
        }
        delay(700L)
        bannerBreathingReadyState.value = true
    }
    val bannerFlowActiveState = remember(
        lazyListState,
        detailOverscroll,
        heroOpenSettledState,
        bannerBreathingReadyState,
        isClosing,
        isReaderOpen,
    ) {
        derivedStateOf {
            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode ==
                com.squartor.reader.ui.glass.LabWaterfallMode.Dynamic &&
                heroOpenSettledState.value &&
                bannerBreathingReadyState.value &&
                !isClosing &&
                !isReaderOpen &&
                !lazyListState.isScrollInProgress &&
                lazyListState.firstVisibleItemIndex == 0 &&
                lazyListState.firstVisibleItemScrollOffset == 0 &&
                abs(detailOverscroll.pullPxState.value) <= 0.5f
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
    val detailBackdropMetrics = remember(windowHeightDp, detailHeaderMetrics, heroCoverWidthDp) {
        computeDetailBackdropAndWaveMetrics(
            windowHeightDp = windowHeightDp,
            headerMetrics = detailHeaderMetrics,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val predictedTopHeaderHeightPx = remember(detailHeaderMetrics, heroCoverWidthDp, density) {
        with(density) {
            (detailHeaderMetrics.coverTopDp + heroCoverWidthDp / 0.71f + 16.dp + 48.dp + 14.dp + 58.dp).toPx()
        }
    }
    val topHeaderHeightPxState = remember(summaryKey) { mutableFloatStateOf(0f) }
    val leadingLowerItemHeightsPx = remember(summaryKey, derived.effectiveLowerTab) { IntArray(4) }
    val fixedBackdropHeightDp = detailBackdropMetrics.fixedBackdropHeightDp
    val backdropHostState = rememberWaterfallCoverBackdropHostState(
        flowActiveState = bannerFlowActiveState,
    )
    val readingStyle = LocalReadingStyle.current
    val activeWaterfallFilter = readingStyle.activeWaterfallFilter(!theme.isDark)
    val waveAnchorPx = with(density) { detailHeaderMetrics.waterfallBackdropHeightDp.toPx() }
    val pinnedHeaderFadeDistPx = with(density) { 28.dp.toPx() }
    val meltStartYDp = detailBackdropMetrics.meltStartYDp
    val floorEndYDp = detailBackdropMetrics.floorEndYDp
    val waveCurtainHeightDp = detailBackdropMetrics.waveCurtainHeightDp
    val waveCurtainHeightPx = with(density) { waveCurtainHeightDp.toPx() }
    val scrollOffsetPxProvider: () -> Float = {
        val visibleItems = lazyListState.layoutInfo.visibleItemsInfo
        for (i in visibleItems.indices) {
            val item = visibleItems[i]
            val idx = item.index
            if (idx in leadingLowerItemHeightsPx.indices && item.size > 0) {
                leadingLowerItemHeightsPx[idx] = item.size
            }
        }
        val topH = topHeaderHeightPxState.floatValue.takeIf { it > 1f }
            ?: leadingLowerItemHeightsPx[0].takeIf { it > 0 }?.toFloat()
            ?: predictedTopHeaderHeightPx
        computeDetailEffectiveScrollOffsetPx(
            firstVisibleItemIndex = lazyListState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = lazyListState.firstVisibleItemScrollOffset,
            topHeaderHeightPx = topH,
            leadingLowerItemHeightsPx = leadingLowerItemHeightsPx,
            waveCurtainHeightPx = waveCurtainHeightPx,
        )
    }
    val isOpeningScaleCacheEligible = !isClosing &&
        !suppressCloseHeroFlight &&
        launch.originRect != Rect.Zero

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
        // Stays nailed in place while the user scrolls up, stretches seamlessly from top-center
        // during pull-down overscroll, and feeds its pre-blurred GraphicsLayer into the wave curtain.
        WaterfallFixedCoverBackdrop(
            hostState = backdropHostState,
            coverBitmap = coverBmp,
            seedColor = theme.auraPrimary,
            canvasBg = theme.canvasBg,
            isLight = !theme.isDark,
            filterMode = activeWaterfallFilter,
            waveAnchorY = detailHeaderMetrics.waterfallBackdropHeightDp,
            waveLayerHeightDp = waveCurtainHeightDp,
            meltStartY = meltStartYDp,
            floorEndY = floorEndYDp,
            backdropAlphaProvider = {
                val visualScrollY = (scrollOffsetPxProvider() - detailOverscroll.clampedPullPx()).coerceAtLeast(0f)
                val fadeStart = waveAnchorPx
                val fadeEnd = waveAnchorPx + with(density) { 36.dp.toPx() }
                if (visualScrollY <= fadeStart) {
                    1f
                } else {
                    (1f - (visualScrollY - fadeStart) / (fadeEnd - fadeStart).coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(fixedBackdropHeightDp)
                .align(Alignment.TopCenter)
                .clipToBounds()
                .graphicsLayer {
                    val pull = detailOverscroll.clampedPullPx()
                    val pullScale = computeDetailBackdropPullScale(pull, waveAnchorPx)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = pullScale
                    scaleY = pullScale
                },
        )

        // Scroll-coupled curved-wave Liquid Glass curtain hoisted as a strict sibling BEHIND LazyColumn
        // (z = 0.5, between backdrop and lower solid canvasBg sheet):
        // - Exact 1:1 visual geometry, scroll, & rubber-band overscroll tracking
        //   (`translationY = -scrollOffsetPx + overscrollPullPx`), seamlessly handing off at its
        //   100% solid `canvasBg` floor (`waveCurtainHeightDp - 2px`) to the `z = 1` canvasBg sheet.
        // - Keeps `LazyColumn` 100% RenderEffect-free so the ENTIRE Detail foreground (Hero Cover,
        //   Title, Tags, CTA, Tabs, Group Pills, Range Tabs, and ALL Chapter Pills) can safely use
        //   ONE 1.0x Offscreen layer during Hero Open scaling with ZERO Android 16 HWUI flush cascade!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(waveCurtainHeightDp)
                .align(Alignment.TopStart)
                .graphicsLayer {
                    val scrollY = scrollOffsetPxProvider()
                    val pull = detailOverscroll.clampedPullPx()
                    translationY = -scrollY + pull
                    val visualScrollY = (scrollY - pull).coerceAtLeast(0f)
                    alpha = if (visualScrollY >= size.height) {
                        0f
                    } else {
                        computePinnedDetailTopHeaderAlpha(
                            hideBehindTopBar = pagerCtrl.hidePinnedTopHeaderBehindBarState.value,
                            dividerBottomInRootPx = pagerCtrl.dividerBottomInRootPxState.floatValue,
                            topVisibleThresholdPx = topVisibleThresholdPx,
                            fadeDistancePx = pinnedHeaderFadeDistPx,
                        )
                    }
                }
                .clipToBounds(),
        ) {
            WaterfallWaveLiquidGlassCurtain(
                hostState = backdropHostState,
                seedColor = theme.auraPrimary,
                canvasBg = theme.canvasBg,
                isLight = !theme.isDark,
                palette = theme.palette,
                waveAnchorY = detailHeaderMetrics.waterfallBackdropHeightDp,
                meltStartY = meltStartYDp,
                floorEndY = floorEndYDp,
                scrollOffsetPxProvider = {
                    (scrollOffsetPxProvider() - detailOverscroll.clampedPullPx()).coerceAtLeast(0f)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Solid opaque L0 canvas sheet anchored strictly to the bottom of the curved-wave curtain
        // (`waveCurtainHeightPx - scrollOffset + overscrollPull - 2px`, where the extended wave
        // dissolve is guaranteed 100% solid `canvasBg`), so synopsis-less books never get horizontally
        // sliced across the fade AND the pinned portrait never bleeds behind chapters or comments.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val scrollY = scrollOffsetPxProvider()
                    val pull = detailOverscroll.clampedPullPx()
                    val sheetTopY = computeDetailCanvasSheetTopYPx(
                        waveCurtainHeightPx = waveCurtainHeightDp.toPx(),
                        scrollOffsetPx = scrollY,
                        overscrollPullPx = pull,
                        viewportHeightPx = size.height,
                    )
                    if (sheetTopY < size.height) {
                        drawRect(
                            color = theme.canvasBg,
                            topLeft = Offset(0f, sheetTopY),
                            size = Size(size.width, size.height - sheetTopY),
                        )
                    }
                },
        )

        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            LazyColumn(
                state = lazyListState,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                contentPadding = PaddingValues(bottom = navBottom + 88.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(detailOverscroll.nestedScrollConnection)
                    .then(
                        ClearFlyingDetailSemanticsElement(
                            heroOpenSettledState = heroOpenSettledState,
                            isClosing = isClosing,
                        ),
                    )
                    .graphicsLayer {
                        translationY = detailOverscroll.clampedPullPx()
                        // RenderEffect-free Detail foreground (Header + Tabs + Chapter Grid): isolate
                        // into a single 1.0x hardware Offscreen layer throughout the ENTIRE Hero Open
                        // scaling window until `FULLY_EXPANDED_THRESHOLD` (`scale == 1.0f`) so Skia
                        // rasterizes all CJK glyphs & pills ONCE instead of thrashing AtlasTextOp
                        // during the `0.985..0.999` landing tail!
                        val useLazyOpenScaleLayer = isOpeningScaleCacheEligible &&
                            heroProgress.value < com.squartor.reader.HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                            !lazyListState.isScrollInProgress
                        compositingStrategy = if (useLazyOpenScaleLayer) {
                            androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    },
            ) {
            item(key = "detail_top_header") {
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
                    windowWidthPx = windowWidthPx,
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
                    onTagTapMenu = onTagTapMenu,
                    hiddenTagKey = hiddenTagKey,
                    hiddenTagAlphaProvider = hiddenTagAlphaProvider,
                    onHiddenTagBoundsUpdated = onHiddenTagBoundsUpdated,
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
                    useHeaderOpenScaleCacheProvider = { false },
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
                heroOpenSettledState = heroOpenSettledState,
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
                commentRepliesMap = commentRepliesMap,
                onToggleCommentReplies = onToggleCommentReplies,
                onLoadMoreCommentReplies = onLoadMoreCommentReplies,
                onStartReading = onStartReading,
            )
            if (pagerCtrl.pinLowerTabAtTopState.value) {
                val fillHeightPx = pagerCtrl.pinLowerTabFillHeightPxState.floatValue
                    .takeIf { it > 0.5f }
                    ?: 0f
                if (fillHeightPx > 0.5f) {
                    item(key = "lower_scroll_pin_fill") {
                        androidx.compose.foundation.layout.Spacer(
                            modifier = Modifier.height(with(density) { fillHeightPx.toDp() }),
                        )
                    }
                }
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
    windowWidthPx: Float,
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
    onTagTapMenu: ((sourceKey: String, namespace: String, tag: String, anchorBoundsInRoot: Rect, edgeMask: com.squartor.reader.ui.glass.TagStripEdgeMask?) -> Unit)? = null,
    hiddenTagKey: String? = null,
    hiddenTagAlphaProvider: (() -> Float)? = null,
    onHiddenTagBoundsUpdated: ((Rect) -> Unit)? = null,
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
    @Suppress("UNUSED_PARAMETER") backdropHostState: WaterfallCoverBackdropHostState,
    @Suppress("UNUSED_PARAMETER") scrollOffsetPxProvider: () -> Float,
    onTopHeaderHeightPxChanged: (Float) -> Unit,
    useHeaderOpenScaleCacheProvider: () -> Boolean = { false },
) {
    val headerMetrics = remember(windowHeightDp, topInset, heroCoverWidthDp) {
        computeDetailLayout1HeaderMetrics(
            windowHeightDp = windowHeightDp,
            topInset = topInset,
            heroCoverWidthDp = heroCoverWidthDp,
        )
    }
    val waveCurtainHeightDp = remember(windowHeightDp, headerMetrics, heroCoverWidthDp) {
        computeDetailBackdropAndWaveMetrics(
            windowHeightDp = windowHeightDp,
            headerMetrics = headerMetrics,
            heroCoverWidthDp = heroCoverWidthDp,
        ).waveCurtainHeightDp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.height > 0) {
                    onTopHeaderHeightPxChanged(coords.size.height.toFloat())
                }
            }
            .drawBehind {
                val overlapStartY = (waveCurtainHeightDp.toPx() - 2f).coerceAtLeast(0f)
                if (size.height > overlapStartY) {
                    drawRect(
                        color = canvasBg,
                        topLeft = Offset(0f, overlapStartY),
                        size = Size(size.width, size.height - overlapStartY),
                    )
                }
            }
            .clipToBounds(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    // Cold-book Frame 0..2 glyph-atlas protection: while Waterfall backdrop/wave
                    // GPU pre-bake is still finishing (outer Box Offscreen inactive), isolate the
                    // pure text/chips/CTA foreground Column into a 1.0x Offscreen layer so Skia
                    // rasterizes hero glyphs once instead of thrashing glyph atlas tiles every frame!
                    compositingStrategy = if (useHeaderOpenScaleCacheProvider()) {
                        androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                },
        ) {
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
                windowWidthPx = windowWidthPx,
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
                onTagTapMenu = onTagTapMenu,
                hiddenTagKey = hiddenTagKey,
                hiddenTagAlphaProvider = hiddenTagAlphaProvider,
                onHiddenTagBoundsUpdated = onHiddenTagBoundsUpdated,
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
                windowWidthPx = windowWidthPx,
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

private data class ClearFlyingDetailSemanticsElement(
    val heroOpenSettledState: androidx.compose.runtime.State<Boolean>,
    val isClosing: Boolean,
) : ModifierNodeElement<ClearFlyingDetailSemanticsNode>() {
    override fun create() = ClearFlyingDetailSemanticsNode(heroOpenSettledState, isClosing)
    override fun update(node: ClearFlyingDetailSemanticsNode) {
        val changed = node.heroOpenSettledState !== heroOpenSettledState || node.isClosing != isClosing
        node.heroOpenSettledState = heroOpenSettledState
        node.isClosing = isClosing
        if (changed) {
            node.refreshClearedState()
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "clearFlyingDetailSemantics"
        properties["cleared"] = !heroOpenSettledState.value || isClosing
    }
}

private class ClearFlyingDetailSemanticsNode(
    var heroOpenSettledState: androidx.compose.runtime.State<Boolean>,
    var isClosing: Boolean,
) : Modifier.Node(), SemanticsModifierNode, ObserverModifierNode {
    private var cachedCleared: Boolean = !heroOpenSettledState.value || isClosing

    override fun onAttach() {
        refreshClearedState()
    }

    override fun onObservedReadsChanged() {
        refreshClearedState()
    }

    fun refreshClearedState() {
        var next = false
        observeReads {
            next = !heroOpenSettledState.value || isClosing
        }
        if (next != cachedCleared) {
            cachedCleared = next
            invalidateSemantics()
        }
    }

    override val shouldClearDescendantSemantics: Boolean get() = cachedCleared
    override fun SemanticsPropertyReceiver.applySemantics() {
        if (cachedCleared) hideFromAccessibility()
    }
}

