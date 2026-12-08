package com.squartor.reader.ui.reader

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.withFrameNanos
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.ReaderTtsController
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun resolveReaderHorizontalMarginPx(
    pageMarginDp: Float,
    density: Float,
    isMangaMode: Boolean,
): Int = if (isMangaMode) 0 else (pageMarginDp * density).roundToInt()

/**
 * Resolves follow-up chapter indices (`N+1`, plus `N+2` when page `N` leaves bottom viewport space)
 * that must be preloaded & bitmap-decoded on Frame 0 in manga scroll mode so the Hero open freeze
 * snapshot renders BOTH page N and the visible portion of page N+1 seamlessly with zero blank gap.
 */
internal fun resolveInitialScrollPreloadChapters(
    currentChapterIndex: Int,
    chapterCount: Int,
    isMangaMode: Boolean,
    isScrollMode: Boolean,
    firstPageHeightPx: Int = 0,
    screenHeightPx: Int = 0,
): List<Int> {
    if (!isMangaMode || !isScrollMode || chapterCount <= 1) return emptyList()
    val out = ArrayList<Int>(2)
    val next1 = currentChapterIndex + 1
    if (next1 in 0 until chapterCount) {
        out.add(next1)
    }
    val next2 = currentChapterIndex + 2
    if (next2 in 0 until chapterCount &&
        (firstPageHeightPx <= 0 || screenHeightPx <= 0 || firstPageHeightPx < screenHeightPx * 0.72f)
    ) {
        out.add(next2)
    }
    return out
}

internal data class ReaderScrollFooterFadeSpec(
    val hasBackdrop: Boolean,
    val topFadePaddingDp: Float,
    val midStopAlpha: Float,
    val bottomStopAlpha: Float,
    val useLegibleTextShadow: Boolean,
)

/**
 * Pure JVM-testable bottom footer atmospheric fade spec:
 * - Novel scroll mode keeps its original opaque paper fade (`12.dp`, `0.88f -> 1.0f`) untouched.
 * - Manga scroll mode uses a whisper-thin edge feather (`6.dp`, peak `<= 0.26f` Light / `<= 0.36f`
 *   Dark) paired with `glassLegibleTextShadow` so manga faces/panels stay vivid down to the edge.
 */
internal fun resolveReaderScrollFooterFadeSpec(
    isScrollMode: Boolean,
    isMangaMode: Boolean,
    isPaperDark: Boolean,
): ReaderScrollFooterFadeSpec {
    if (!isScrollMode) {
        return ReaderScrollFooterFadeSpec(
            hasBackdrop = false,
            topFadePaddingDp = 0f,
            midStopAlpha = 0f,
            bottomStopAlpha = 0f,
            useLegibleTextShadow = false,
        )
    }
    if (!isMangaMode) {
        return ReaderScrollFooterFadeSpec(
            hasBackdrop = true,
            topFadePaddingDp = 12f,
            midStopAlpha = 0.88f,
            bottomStopAlpha = 1.0f,
            useLegibleTextShadow = false,
        )
    }
    return ReaderScrollFooterFadeSpec(
        hasBackdrop = true,
        topFadePaddingDp = 6f,
        midStopAlpha = if (isPaperDark) 0.18f else 0.12f,
        bottomStopAlpha = if (isPaperDark) 0.36f else 0.26f,
        useLegibleTextShadow = true,
    )
}

/**
 * Pure JVM-testable helper converting novel chapter blocks (text + footnote spans) for offline
 * Traditional <-> Simplified reading while preserving exact `[start, end)` character offsets and
 * never altering image blocks.
 */
internal fun convertReaderBlocksForScript(
    blocks: List<ReaderBlockItem>,
    mode: ChineseScriptConversionMode,
): List<ReaderBlockItem> {
    if (mode == ChineseScriptConversionMode.Original || blocks.isEmpty()) return blocks
    var anyChanged = false
    val out = ArrayList<ReaderBlockItem>(blocks.size)
    for (block in blocks) {
        val isPureImage = block.kind.equals("image", ignoreCase = true) ||
            (!block.imageSrc.isNullOrBlank() && block.text.isBlank())
        if (isPureImage) {
            out.add(block)
            continue
        }
        val (convertedText, convertedSpans) = TraditionalSimplifiedConverter.convertWithSpans(
            text = block.text,
            spans = block.inlineSpans,
            mode = mode,
        )
        if (convertedText !== block.text || convertedSpans !== block.inlineSpans) {
            anyChanged = true
            out.add(block.copy(text = convertedText, inlineSpans = convertedSpans))
        } else {
            out.add(block)
        }
    }
    return if (anyChanged) out else blocks
}

/**
 * 漫画全书直通滚动流：为全书 0 until chapterCount 每一页保留稳定索引（index == chapterIndex），
 * 已分页章节直接输出等比 PageBlock，未分页章节输出同 key 占位块，已分页空白页输出 0px 占位。
 * 彻底消除滑窗头部裁切导致的索引偏移、LazyColumn 夹紧回弹与停滑后闪烁。
 */
internal fun buildDirectMangaScrollStreamItems(
    chapterCount: Int,
    chapterPagesLookup: (Int) -> List<ComposedPage>?,
    isChapterPaginated: (Int) -> Boolean,
    contentWidthPx: Int,
    contentHeightPx: Int,
    density: Float,
    cachedChapterHeights: MutableMap<Int, Int>? = null,
    aspectRatioProvider: ((String) -> Float)? = null,
): List<ScrollStreamItem> {
    if (chapterCount <= 0) return emptyList()
    val minHeightPx = (64f * density).roundToInt().coerceAtLeast(1)
    var learnedAspect: Float? = null
    if (aspectRatioProvider == null) {
        outer@ for (ch in 0 until chapterCount) {
            val pages = chapterPagesLookup(ch) ?: continue
            for (p in pages) {
                for (el in p.elements) {
                    if (el is PageElement.ImageSlice) {
                        val cached = NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                            ?: ReaderImageCache.getBitmap(el.imageSrc)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
                            }
                        if (cached != null) {
                            learnedAspect = cached
                            break@outer
                        }
                    }
                }
            }
        }
    }
    val defaultAspect = (learnedAspect ?: 0.72f).coerceIn(0.25f, 4.0f)
    val defaultPlaceholderHeightPx = (contentWidthPx.toFloat() / defaultAspect)
        .roundToInt()
        .coerceAtLeast(minHeightPx)
    val resolveAspect: (String) -> Float = aspectRatioProvider ?: { src ->
        NativeStaticLayoutPager.getCachedAspectRatio(src)
            ?: ReaderImageCache.getBitmap(src)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
            }
            ?: defaultAspect
    }

    val out = ArrayList<ScrollStreamItem>(chapterCount)
    for (ch in 0 until chapterCount) {
        val pages = chapterPagesLookup(ch)
        if (pages == null) {
            out.add(
                ScrollStreamItem.MangaPlaceholder(
                    chapterIndex = ch,
                    naturalHeightPx = cachedChapterHeights?.get(ch) ?: defaultPlaceholderHeightPx,
                ),
            )
            continue
        }
        if (pages.isEmpty()) {
            val h = if (isChapterPaginated(ch)) 0 else (cachedChapterHeights?.get(ch) ?: defaultPlaceholderHeightPx)
            out.add(ScrollStreamItem.MangaPlaceholder(chapterIndex = ch, naturalHeightPx = h))
            continue
        }
        val p = pages.first()
        if (p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice }) {
            var cursorY = 0f
            val stitchedElements = ArrayList<PageElement>(p.elements.size)
            for (el in p.elements) {
                if (el is PageElement.ImageSlice) {
                    val aspect = resolveAspect(el.imageSrc).coerceIn(0.25f, 4.0f)
                    val imgHeightPx = (contentWidthPx.toFloat() / aspect)
                        .roundToInt()
                        .coerceAtLeast(minHeightPx)
                        .toFloat()
                    stitchedElements.add(el.copy(yOffset = cursorY, height = imgHeightPx))
                    cursorY += imgHeightPx
                }
            }
            val naturalPx = cursorY.roundToInt().coerceAtLeast(minHeightPx)
            cachedChapterHeights?.set(ch, naturalPx)
            out.add(
                ScrollStreamItem.PageBlock(
                    chapterIndex = ch,
                    pageIndexInChapter = 0,
                    pageCountInChapter = 1,
                    page = p.copy(elements = stitchedElements),
                    naturalHeightPx = naturalPx,
                ),
            )
        } else {
            val maxBottom = p.elements.maxOfOrNull { it.yOffset + it.height } ?: contentHeightPx.toFloat()
            val naturalPx = maxBottom.roundToInt().coerceIn(minHeightPx, contentHeightPx.coerceAtLeast(minHeightPx))
            cachedChapterHeights?.set(ch, naturalPx)
            out.add(
                ScrollStreamItem.PageBlock(
                    chapterIndex = ch,
                    pageIndexInChapter = 0,
                    pageCountInChapter = 1,
                    page = p,
                    naturalHeightPx = naturalPx,
                ),
            )
        }
    }
    return out
}

internal fun resolveScrollWindowChapters(
    chapterCount: Int,
    windowStartChapter: Int,
    centerChapter: Int,
    furthestVisibleChapter: Int,
    isMangaMode: Boolean,
    chapterPagesLookup: (Int) -> List<ComposedPage>?,
    isChapterPaginated: (Int) -> Boolean,
    mangaForwardCount: Int = 12,
): List<Pair<Int, List<ComposedPage>>> {
    if (chapterCount <= 0) return emptyList()
    val safeCenter = centerChapter.coerceIn(0, chapterCount - 1)
    val currPages = chapterPagesLookup(safeCenter)
    if (currPages.isNullOrEmpty() && !isChapterPaginated(safeCenter)) return emptyList()

    val effectiveStart = windowStartChapter.coerceIn(0, safeCenter)
    val targetEnd = if (isMangaMode) {
        (maxOf(safeCenter, furthestVisibleChapter) + mangaForwardCount).coerceAtMost(chapterCount - 1)
    } else {
        (safeCenter + 1).coerceAtMost(chapterCount - 1)
    }

    val back = ArrayList<Pair<Int, List<ComposedPage>>>((safeCenter - effectiveStart).coerceAtLeast(0))
    for (ch in (safeCenter - 1) downTo effectiveStart) {
        val p = chapterPagesLookup(ch)
        if (p == null) {
            break
        } else if (p.isEmpty()) {
            if (isChapterPaginated(ch)) continue else break
        } else {
            back.add(0, ch to p)
        }
    }

    val forward = ArrayList<Pair<Int, List<ComposedPage>>>((targetEnd - safeCenter).coerceAtLeast(0))
    for (ch in (safeCenter + 1)..targetEnd) {
        val p = chapterPagesLookup(ch)
        if (p == null) {
            break
        } else if (p.isEmpty()) {
            if (isChapterPaginated(ch)) continue else break
        } else {
            forward.add(ch to p)
        }
    }

    val out = ArrayList<Pair<Int, List<ComposedPage>>>(back.size + 1 + forward.size)
    out.addAll(back)
    if (!currPages.isNullOrEmpty()) {
        out.add(safeCenter to currPages)
    }
    out.addAll(forward)
    return out
}

/**
 * 仅在列表头部发生增删（导致当前可见项索引偏移）时返回补偿后的目标索引；
 * 纯尾部追加新章节时返回 null，避免触发无意义的 scrollToItem 打断或回弹用户的滚动。
 */
internal fun computeScrollWindowRebaseIndex(
    previousStream: List<ScrollStreamItem>,
    nextStream: List<ScrollStreamItem>,
    currentFirstVisibleIndex: Int,
): Int? {
    val currentKey = previousStream.getOrNull(currentFirstVisibleIndex)?.key ?: return null
    val newIdx = nextStream.indexOfFirst { it.key == currentKey }
    return if (newIdx >= 0 && newIdx != currentFirstVisibleIndex) newIdx else null
}

internal fun buildReaderScrollStreamItems(
    chapterPagesInOrder: List<Pair<Int, List<ComposedPage>>>,
    chapters: List<ReaderChapter>,
    contentWidthPx: Int,
    contentHeightPx: Int,
    paragraphSpacingPx: Int,
    density: Float,
    isMangaMode: Boolean,
    aspectRatioProvider: ((String) -> Float)? = null,
): List<ScrollStreamItem> {
    val learnedMangaAspect = if (isMangaMode && aspectRatioProvider == null) {
        var found: Float? = null
        outer@ for ((_, pages) in chapterPagesInOrder) {
            for (p in pages) {
                for (el in p.elements) {
                    if (el is PageElement.ImageSlice) {
                        val cached = NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                            ?: ReaderImageCache.getBitmap(el.imageSrc)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
                            }
                        if (cached != null) {
                            found = cached
                            break@outer
                        }
                    }
                }
            }
        }
        found ?: 0.75f
    } else {
        0.75f
    }
    val resolveAspect: (String) -> Float = aspectRatioProvider ?: { src ->
        NativeStaticLayoutPager.getCachedAspectRatio(src)
            ?: ReaderImageCache.getBitmap(src)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
            }
            ?: learnedMangaAspect
    }
    val out = ArrayList<ScrollStreamItem>()
    val minHeightPx = (64f * density).roundToInt().coerceAtLeast(1)
    for ((chIdx, pages) in chapterPagesInOrder) {
        if (pages.isEmpty()) continue
        if (chIdx > 0 && !isMangaMode) {
            val chTitle = chapters.getOrNull(chIdx)?.title ?: "第 ${chIdx + 1} 章"
            out.add(
                ScrollStreamItem.ChapterDivider(
                    chapterIndex = chIdx,
                    chapterTitle = chTitle,
                    pageCountInChapter = pages.size,
                ),
            )
        }
        pages.forEachIndexed { pIdx, p ->
            if (isMangaMode && p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice }) {
                var cursorY = 0f
                val stitchedElements = ArrayList<PageElement>(p.elements.size)
                for (el in p.elements) {
                    if (el is PageElement.ImageSlice) {
                        val aspect = resolveAspect(el.imageSrc).coerceIn(0.25f, 4.0f)
                        val imgHeightPx = (contentWidthPx.toFloat() / aspect)
                            .roundToInt()
                            .coerceAtLeast(minHeightPx)
                            .toFloat()
                        stitchedElements.add(
                            el.copy(
                                yOffset = cursorY,
                                height = imgHeightPx,
                            ),
                        )
                        cursorY += imgHeightPx
                    }
                }
                val naturalPx = cursorY.roundToInt().coerceAtLeast(minHeightPx)
                out.add(
                    ScrollStreamItem.PageBlock(
                        chapterIndex = chIdx,
                        pageIndexInChapter = pIdx,
                        pageCountInChapter = pages.size,
                        page = p.copy(elements = stitchedElements),
                        naturalHeightPx = naturalPx,
                    ),
                )
            } else {
                val maxBottom = p.elements.maxOfOrNull { it.yOffset + it.height } ?: contentHeightPx.toFloat()
                val extraGapPx = if (isMangaMode) 0 else paragraphSpacingPx
                val naturalPx = (maxBottom.roundToInt() + extraGapPx)
                    .coerceIn(minHeightPx, contentHeightPx.coerceAtLeast(minHeightPx))
                out.add(
                    ScrollStreamItem.PageBlock(
                        chapterIndex = chIdx,
                        pageIndexInChapter = pIdx,
                        pageCountInChapter = pages.size,
                        page = p,
                        naturalHeightPx = naturalPx,
                    ),
                )
            }
        }
    }
    return out
}

/**
 * Stable state holder for chapter navigation cursors, cached chapter blocks, bidirectional
 * manga detection signals, and image decode version counters.
 */
@Stable
internal data class ReaderBookContentState(
    val chapterCount: Int,
    val currentChapterIndexState: MutableIntState,
    val pendingTargetPageState: MutableIntState,
    val anchorChapterIndexState: MutableIntState,
    val anchorCharOffsetState: MutableIntState,
    val pendingReflowTargetState: MutableState<Pair<Int, Int>?>,
    val pendingAnchorJumpState: MutableState<PendingAnchorJump?>,
    val previousJumpOriginState: MutableState<Pair<Int, Int>?>,
    val externalJumpEpochState: MutableIntState,
    val handledJumpEpochState: MutableIntState,
    val handledScrollJumpEpochState: MutableIntState,
    val pendingTtsAutoChapterState: MutableState<Int?>,
    val bookStaticManga: Boolean,
    val observedChapterSignals: SnapshotStateMap<Int, BookMangaDetector.ChapterContentSignal>,
    val chapterBlocksMap: SnapshotStateMap<Int, List<ReaderBlockItem>>,
    val chapterImageVersions: SnapshotStateMap<Int, Int>,
    val detectedImageBook: Boolean,
    val activeChineseScriptMode: ChineseScriptConversionMode,
    val currentBlocks: List<ReaderBlockItem>,
    val currentChapterTitle: String,
) {
    var currentChapterIndex: Int
        get() = currentChapterIndexState.intValue
        set(value) {
            currentChapterIndexState.intValue = value
        }

    var pendingTargetPage: Int
        get() = pendingTargetPageState.intValue
        set(value) {
            pendingTargetPageState.intValue = value
        }

    var anchorChapterIndex: Int
        get() = anchorChapterIndexState.intValue
        set(value) {
            anchorChapterIndexState.intValue = value
        }

    var anchorCharOffset: Int
        get() = anchorCharOffsetState.intValue
        set(value) {
            anchorCharOffsetState.intValue = value
        }

    var pendingReflowTarget: Pair<Int, Int>?
        get() = pendingReflowTargetState.value
        set(value) {
            pendingReflowTargetState.value = value
        }

    var pendingAnchorJump: PendingAnchorJump?
        get() = pendingAnchorJumpState.value
        set(value) {
            pendingAnchorJumpState.value = value
        }

    var previousJumpOrigin: Pair<Int, Int>?
        get() = previousJumpOriginState.value
        set(value) {
            previousJumpOriginState.value = value
        }

    var externalJumpEpoch: Int
        get() = externalJumpEpochState.intValue
        set(value) {
            externalJumpEpochState.intValue = value
        }

    var handledJumpEpoch: Int
        get() = handledJumpEpochState.intValue
        set(value) {
            handledJumpEpochState.intValue = value
        }

    var handledScrollJumpEpoch: Int
        get() = handledScrollJumpEpochState.intValue
        set(value) {
            handledScrollJumpEpochState.intValue = value
        }

    var pendingTtsAutoChapter: Int?
        get() = pendingTtsAutoChapterState.value
        set(value) {
            pendingTtsAutoChapterState.value = value
        }

    fun requestExternalJump(targetChapter: Int, targetPage: Int) {
        val clamped = targetChapter.coerceIn(0, chapterCount - 1)
        currentChapterIndex = clamped
        pendingTargetPage = targetPage.coerceAtLeast(0)
        anchorChapterIndex = clamped
        anchorCharOffset = -1
        pendingReflowTarget = null
        pendingAnchorJump = null
        externalJumpEpoch += 1
    }

    fun recordChapterBlocks(chIdx: Int, blocks: List<ReaderBlockItem>) {
        chapterBlocksMap[chIdx] = blocks
        observedChapterSignals[chIdx] = BookMangaDetector.classifyChapterBlocks(blocks)
    }

    fun notifyImageDecoded(src: String) {
        chapterBlocksMap.forEach { (chIdx, blocks) ->
            val hasImg = blocks.any { b ->
                b.imageSrc == src || (b.kind.equals("image", ignoreCase = true) && b.text == src)
            }
            if (hasImg) {
                chapterImageVersions[chIdx] = (chapterImageVersions[chIdx] ?: 0) + 1
            }
        }
    }
}

/**
 * Coordinates chapter block loading, Frame-0 `ReaderPreloadCache` synchronous seeding,
 * bidirectional `BookMangaDetector` runtime signals, Traditional/Simplified script resolution,
 * and current-chapter image pre-decoding.
 */
@Composable
internal fun rememberReaderBookContentState(
    book: BookEntry,
    style: ReadingStyle,
    suspendLoading: Boolean = false,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    loadImageBytes: suspend (String) -> ByteArray?,
    initialAnchorCharOffset: Int = -1,
): ReaderBookContentState {
    val chapterCount = book.chapters.size.coerceAtLeast(1)
    val currentChapterIndexState = remember(book.id) {
        val initCh = book.currentChapterIndex.coerceIn(0, chapterCount - 1)
        mutableIntStateOf(initCh)
    }
    val pendingTargetPageState = remember(book.id) {
        mutableIntStateOf(book.currentPage.coerceAtLeast(0))
    }
    val anchorChapterIndexState = remember(book.id) {
        mutableIntStateOf(book.currentChapterIndex.coerceIn(0, chapterCount - 1))
    }
    val anchorCharOffsetState = rememberSaveable(book.id) {
        mutableIntStateOf(if (initialAnchorCharOffset >= 0) initialAnchorCharOffset else -1)
    }
    val pendingReflowTargetState = remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val pendingAnchorJumpState = remember(book.id) {
        mutableStateOf<PendingAnchorJump?>(
            if (initialAnchorCharOffset >= 0) {
                PendingAnchorJump(
                    chapterIndex = book.currentChapterIndex.coerceIn(0, chapterCount - 1),
                    charOffset = initialAnchorCharOffset,
                    fallbackPage = book.currentPage.coerceAtLeast(0),
                )
            } else {
                null
            },
        )
    }
    val previousJumpOriginState = remember(book.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    val externalJumpEpochState = remember(book.id) { mutableIntStateOf(1) }
    val handledJumpEpochState = remember(book.id) { mutableIntStateOf(0) }
    val handledScrollJumpEpochState = remember(book.id) { mutableIntStateOf(0) }
    val pendingTtsAutoChapterState = remember(book.id) { mutableStateOf<Int?>(null) }

    // Frame-0 metadata detector + bidirectional runtime signal tracker.
    // Never one-way locks a light novel into Manga Mode from cover/frontispiece/color-insert chapters.
    val bookStaticManga = remember(
        book.id,
        book.format,
        book.chapters,
        book.wordCount,
        book.pureTextCharCount,
    ) {
        BookMangaDetector.isMangaBook(book)
    }
    val observedChapterSignals = remember(book.id) {
        mutableStateMapOf<Int, BookMangaDetector.ChapterContentSignal>()
    }
    val chapterBlocksMap = remember(book.id) {
        mutableStateMapOf<Int, List<ReaderBlockItem>>().apply {
            val initCh = currentChapterIndexState.intValue
            ReaderPreloadCache.getBlocks(book.id, initCh)?.let { blocks ->
                put(initCh, blocks)
                observedChapterSignals[initCh] = BookMangaDetector.classifyChapterBlocks(blocks)
            }
            val initialFollowUps = resolveInitialScrollPreloadChapters(
                currentChapterIndex = initCh,
                chapterCount = chapterCount,
                isMangaMode = bookStaticManga,
                isScrollMode = !style.readingFlow.isPaged,
            )
            for (adj in initialFollowUps) {
                ReaderPreloadCache.getBlocks(book.id, adj)?.let { blocks ->
                    put(adj, blocks)
                    observedChapterSignals[adj] = BookMangaDetector.classifyChapterBlocks(blocks)
                }
            }
        }
    }
    val chapterImageVersions = remember(book.id) { mutableStateMapOf<Int, Int>() }
    val lastLoadedSourcePathState = remember(book.id) { mutableStateOf(book.sourcePath) }
    val detectedImageBook by remember(
        book.id,
        book.format,
        book.chapters,
        book.wordCount,
        book.pureTextCharCount,
    ) {
        derivedStateOf {
            BookMangaDetector.resolveRuntimeMangaMode(book, observedChapterSignals)
        }
    }

    val currentChapterIndex = currentChapterIndexState.intValue
    val rawCurrentChapterTitle = book.chapters.getOrNull(currentChapterIndex)?.title ?: book.title
    val currentBlocks = chapterBlocksMap[currentChapterIndex] ?: emptyList()

    val activeChineseScriptMode = remember(style.chineseScriptMode, detectedImageBook) {
        if (detectedImageBook) {
            ChineseScriptConversionMode.Original
        } else {
            ChineseScriptConversionMode.fromStorageKey(style.chineseScriptMode)
        }
    }
    val currentChapterTitle = remember(rawCurrentChapterTitle, activeChineseScriptMode) {
        TraditionalSimplifiedConverter.convert(rawCurrentChapterTitle, activeChineseScriptMode)
    }

    val contentState = ReaderBookContentState(
        chapterCount = chapterCount,
        currentChapterIndexState = currentChapterIndexState,
        pendingTargetPageState = pendingTargetPageState,
        anchorChapterIndexState = anchorChapterIndexState,
        anchorCharOffsetState = anchorCharOffsetState,
        pendingReflowTargetState = pendingReflowTargetState,
        pendingAnchorJumpState = pendingAnchorJumpState,
        previousJumpOriginState = previousJumpOriginState,
        externalJumpEpochState = externalJumpEpochState,
        handledJumpEpochState = handledJumpEpochState,
        handledScrollJumpEpochState = handledScrollJumpEpochState,
        pendingTtsAutoChapterState = pendingTtsAutoChapterState,
        bookStaticManga = bookStaticManga,
        observedChapterSignals = observedChapterSignals,
        chapterBlocksMap = chapterBlocksMap,
        chapterImageVersions = chapterImageVersions,
        detectedImageBook = detectedImageBook,
        activeChineseScriptMode = activeChineseScriptMode,
        currentBlocks = currentBlocks,
        currentChapterTitle = currentChapterTitle,
    )

    // Load current chapter blocks immediately and prune only far-away entries;
    // adjacent/lookahead chapters are prefetched by the persistent non-cancelling lookahead pipeline below.
    LaunchedEffect(book.id, book.sourcePath, book.sourceUri, suspendLoading, currentChapterIndex) {
        if (lastLoadedSourcePathState.value != book.sourcePath) {
            lastLoadedSourcePathState.value = book.sourcePath
            chapterBlocksMap.clear()
            observedChapterSignals.clear()
            currentChapterIndexState.intValue = book.currentChapterIndex.coerceIn(0, chapterCount - 1)
            pendingTargetPageState.intValue = book.currentPage.coerceAtLeast(0)
        }
        if (suspendLoading) return@LaunchedEffect

        val distantBlockKeys = chapterBlocksMap.keys.filter { abs(it - currentChapterIndex) > 10 }
        distantBlockKeys.forEach { chapterBlocksMap.remove(it) }

        val existingCurrent = chapterBlocksMap[currentChapterIndex]
        val existingIsTransientError = existingCurrent != null &&
            com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(existingCurrent)
        if (existingCurrent == null || existingCurrent.isEmpty() || existingIsTransientError) {
            val cachedBlocks = ReaderPreloadCache.getBlocks(book.id, currentChapterIndex)
                ?.takeIf { it.isNotEmpty() && !com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(it) }
            val loaded = cachedBlocks
                ?: withContext(Dispatchers.IO) {
                    loadChapterBlocks(book, currentChapterIndex)
                }.also { blocks ->
                    if (blocks.isNotEmpty() && !com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(blocks)) {
                        ReaderPreloadCache.putBlocks(book.id, currentChapterIndex, blocks)
                    }
                }
            if (loaded.isNotEmpty() || existingCurrent == null) {
                contentState.recordChapterBlocks(currentChapterIndex, loaded)
            }
        } else if (!observedChapterSignals.containsKey(currentChapterIndex)) {
            observedChapterSignals[currentChapterIndex] = BookMangaDetector.classifyChapterBlocks(existingCurrent)
        }
    }

    // Pre-decode image blocks in the current chapter so aspect ratios and cover pages are ready immediately
    LaunchedEffect(currentBlocks, suspendLoading) {
        if (suspendLoading) return@LaunchedEffect
        val imageSrcs = currentBlocks.mapNotNull { b ->
            b.imageSrc?.takeIf { it.isNotBlank() } ?: if (b.kind.equals("image", ignoreCase = true)) b.text else null
        }
        if (imageSrcs.isNotEmpty() && imageSrcs.any { ReaderImageCache.getBitmap(it) == null }) {
            // Defer off-page pre-decoding past initial Hero open on text books; for manga decode immediately on Frame 0.
            val waitMs = if (detectedImageBook) 0L else 700L
            if (waitMs > 0L) delay(waitMs)
            val newlyDecoded = ArrayList<String>()
            withContext(Dispatchers.IO) {
                for (src in imageSrcs.take(2)) {
                    ensureActive()
                    if (ReaderImageCache.getBitmap(src) == null) {
                        val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                        val prevDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                        val decoded = decodeReaderImageBitmap(src, loadImageBytes)
                        val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                        val newDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                        val ratioChanged = prevRatio == null && newRatio != null && abs(newRatio - 0.75f) > 0.025f
                        val smallIntrinsicDiscovered = prevDims == null && newDims != null &&
                            (minOf(newDims.first, newDims.second) < 120 || maxOf(newDims.first, newDims.second) < 360)
                        if (decoded != null && (ratioChanged || smallIntrinsicDiscovered)) {
                            newlyDecoded.add(src)
                        }
                    }
                }
            }
            newlyDecoded.forEach { src -> contentState.notifyImageDecoded(src) }
        }
    }

    return contentState
}

/**
 * Stable callback holder keeping action references constant across recompositions so
 * [ReaderPaginationRuntime] structural equality never breaks child composable skipping.
 */
@Stable
internal class ReaderPaginationActionsHolder {
    var goToPreviousPageOrChapter: (Float) -> Unit = {}
    var goToNextPageOrChapter: (Float) -> Unit = {}
    var recordJumpOriginIfNeeded: () -> Unit = {}
    var requestAnchorJump: (targetChapter: Int, targetCharOffset: Int, fallbackPage: Int, targetImageSrc: String?, recordOrigin: Boolean) -> Unit =
        { _, _, _, _, _ -> }
    var jumpToBookmark: (BookBookmark) -> Unit = {}
}

/**
 * Snapshot of the live pagination, pager/curl/scroll state machine, progress tracking,
 * and programmatic page-turn / anchor-jump actions produced by [rememberReaderPaginationPipeline].
 */
@Stable
internal data class ReaderPaginationRuntime(
    val paginationSignature: String,
    val currentChapterImgVer: Int,
    val currentTargetSignature: String,
    val chapterPagesMap: SnapshotStateMap<Int, List<ComposedPage>>,
    val chapterPaginatedSigMap: SnapshotStateMap<Int, String>,
    val composedPages: List<ComposedPage>,
    val canUseDirectMangaStream: Boolean,
    val isMangaRtlActive: Boolean,
    val activeMangaSpreadSlots: List<MangaSpreadSlot>,
    val useCurlStage: Boolean,
    val pagerWindowState: PagerWindowState,
    val pagerState: PagerState,
    val scrollListState: LazyListState,
    val curlController: ReaderCurlController,
    val activePagedSlotIdx: Int,
    val activePagerSlot: PagerWindowSlot?,
    val scrollStreamItems: List<ScrollStreamItem>,
    val visibleScrollItem: ScrollStreamItem?,
    val displayChapterIndex: Int,
    val pageCount: Int,
    val currentPageIndex: Int,
    val displayChapterTitle: String,
    val currentActivePageObj: ComposedPage?,
    val overallProgress: Double,
    val returnToPositionLabel: String?,
    val programmaticTurnCountState: MutableIntState,
    val actions: ReaderPaginationActionsHolder,
) {
    val programmaticTurnCount: Int
        get() = programmaticTurnCountState.intValue

    fun goToPreviousPageOrChapter(tapYRatio: Float = 0.78f) = actions.goToPreviousPageOrChapter(tapYRatio)
    fun goToNextPageOrChapter(tapYRatio: Float = 0.78f) = actions.goToNextPageOrChapter(tapYRatio)
    fun recordJumpOriginIfNeeded() = actions.recordJumpOriginIfNeeded()
    fun requestAnchorJump(
        targetChapter: Int,
        targetCharOffset: Int,
        fallbackPage: Int = 0,
        targetImageSrc: String? = null,
        recordOrigin: Boolean = true,
    ) = actions.requestAnchorJump(targetChapter, targetCharOffset, fallbackPage, targetImageSrc, recordOrigin)

    fun jumpToBookmark(bm: BookBookmark) = actions.jumpToBookmark(bm)
}

/**
 * Runs the complete pagination, Frame-0 `onFirstContentReady` manga preload, persistent
 * non-cancelling lookahead + bitmap prefetch pipeline, paged/curl/scroll synchronization
 * state machines, anchor capture, and settled reading progress reporter.
 */
@Composable
internal fun rememberReaderPaginationPipeline(
    book: BookEntry,
    style: ReadingStyle,
    context: Context,
    scope: CoroutineScope,
    contentState: ReaderBookContentState,
    screenWidthPx: Int,
    screenHeightPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    contentHeightPx: Int,
    paragraphSpacingPx: Int,
    density: Float,
    textArgb: Int,
    footnoteAccentArgb: Int,
    immersiveReady: Boolean,
    isClosing: Boolean,
    suspendLoading: Boolean = false,
    bypassForCustomViewport: Boolean = false,
    localTtsController: ReaderTtsController?,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    loadImageBytes: suspend (String) -> ByteArray?,
    onFirstContentReady: () -> Unit,
    onProgressChanged: (chapterIndex: Int, page: Int, pageCount: Int, progress: Double) -> Unit,
): ReaderPaginationRuntime {
    val chapterCount = contentState.chapterCount
    val currentChapterIndex = contentState.currentChapterIndex
    val detectedImageBook = contentState.detectedImageBook
    val activeChineseScriptMode = contentState.activeChineseScriptMode
    val currentBlocks = contentState.currentBlocks
    val currentChapterTitle = contentState.currentChapterTitle
    val chapterBlocksMap = contentState.chapterBlocksMap
    val chapterImageVersions = contentState.chapterImageVersions

    val paginationSignature = remember(
        book.id,
        style.fontSize,
        style.fontWeightValue,
        style.lineHeight,
        style.paragraphSpacing,
        style.letterSpacing,
        style.pageMargin,
        style.verticalMargin,
        topMarginPx,
        style.firstLineIndent,
        style.dimJapaneseText,
        style.hideJapaneseText,
        style.verticalWriting,
        style.fontPath,
        contentWidthPx,
        contentHeightPx,
        textArgb,
        activeChineseScriptMode,
    ) {
        val baseSig = ReaderPreloadCache.buildPaginationSignature(
            bookId = book.id,
            style = style,
            topMarginPx = topMarginPx,
            contentWidthPx = contentWidthPx,
            contentHeightPx = contentHeightPx,
            textArgb = textArgb,
        )
        // Keep exact baseSig in Original mode so Hero Frame-0 ReaderPreloadCache hits 100%.
        if (activeChineseScriptMode == ChineseScriptConversionMode.Original) {
            baseSig
        } else {
            "$baseSig|${activeChineseScriptMode.storageKey}"
        }
    }

    // Persist paginated pages across style/image reflows so visible pages never flash to spinner
    val initialChapterImgVer = chapterImageVersions[currentChapterIndex] ?: 0
    val initialTargetSignature = "$paginationSignature#$initialChapterImgVer#$footnoteAccentArgb"
    val chapterPagesMap = remember(book.id) {
        mutableStateMapOf<Int, List<ComposedPage>>().apply {
            ReaderPreloadCache.getPages(book.id, currentChapterIndex, initialTargetSignature)?.let { cachedPages ->
                put(currentChapterIndex, cachedPages)
                val initialPendingJump = contentState.pendingAnchorJump
                if (initialPendingJump != null && initialPendingJump.chapterIndex == currentChapterIndex && cachedPages.isNotEmpty()) {
                    val exactPage = resolvePageIndexForAnchor(
                        pages = cachedPages,
                        charOffset = initialPendingJump.charOffset,
                        fallbackPage = initialPendingJump.fallbackPage,
                        targetImageSrc = initialPendingJump.targetImageSrc,
                    )
                    contentState.pendingTargetPage = exactPage
                    contentState.pendingAnchorJump = null
                }
            }
            val initialFollowUps = resolveInitialScrollPreloadChapters(
                currentChapterIndex = currentChapterIndex,
                chapterCount = chapterCount,
                isMangaMode = detectedImageBook,
                isScrollMode = !style.readingFlow.isPaged,
            )
            for (adj in initialFollowUps) {
                val adjVer = chapterImageVersions[adj] ?: 0
                val adjSig = "$paginationSignature#$adjVer#$footnoteAccentArgb"
                ReaderPreloadCache.getPages(book.id, adj, adjSig)?.let { put(adj, it) }
            }
        }
    }
    val chapterPaginatedSigMap = remember(book.id) {
        mutableStateMapOf<Int, String>().apply {
            for (chKey in chapterPagesMap.keys) {
                val chVer = chapterImageVersions[chKey] ?: 0
                put(chKey, "$paginationSignature#$chVer#$footnoteAccentArgb")
            }
        }
    }
    val currentChapterImgVer = chapterImageVersions[currentChapterIndex] ?: 0
    val currentTargetSignature = "$paginationSignature#$currentChapterImgVer#$footnoteAccentArgb"
    val currentBlocksLoaded = chapterBlocksMap.containsKey(currentChapterIndex)
    val lastPaginatedSourcePathState = remember(book.id) { mutableStateOf(book.sourcePath) }
    val lastPaginatedBlocksNonEmptyState = remember(book.id) { mutableStateOf(currentBlocks.isNotEmpty()) }

    val prevChapterImgVer = chapterImageVersions[currentChapterIndex - 1] ?: 0
    val nextChapterImgVer = chapterImageVersions[currentChapterIndex + 1] ?: 0
    val liveActivePageAnchorRef = remember(book.id) { arrayOfNulls<ReaderLivePageAnchor>(1) }

    val scrollBackBuffer = if (detectedImageBook) 4 else 1
    var scrollWindowStartChapter by remember(book.id) {
        mutableIntStateOf((currentChapterIndex - scrollBackBuffer).coerceAtLeast(0))
    }
    var scrollLookaheadAnchorChapter by remember(book.id) {
        mutableIntStateOf(currentChapterIndex)
    }
    var activeScrollLockedStart by remember(book.id) {
        mutableStateOf<Int?>(null)
    }

    LaunchedEffect(
        book.id,
        book.sourcePath,
        book.sourceUri,
        suspendLoading,
        currentChapterIndex,
        currentBlocksLoaded,
        currentBlocks,
        currentTargetSignature,
        prevChapterImgVer,
        nextChapterImgVer,
    ) {
        val sourceChanged = lastPaginatedSourcePathState.value != book.sourcePath
        val blocksJustPopulated = !lastPaginatedBlocksNonEmptyState.value && currentBlocks.isNotEmpty()
        if (sourceChanged || blocksJustPopulated) {
            lastPaginatedSourcePathState.value = book.sourcePath
            lastPaginatedBlocksNonEmptyState.value = currentBlocks.isNotEmpty()
            chapterPagesMap.clear()
            chapterPaginatedSigMap.clear()
            if (sourceChanged) {
                contentState.pendingTargetPage = book.currentPage.coerceAtLeast(0)
                contentState.externalJumpEpoch += 1
            }
        }
        if (suspendLoading) return@LaunchedEffect
        // 漫画保持半径必须大于前瞻偏移量（+12），否则会与预加载形成「刚加载就被淘汰再重加载」的死循环。
        val keepRadius = if (detectedImageBook) 28 else 6
        val keepAnchor = if (detectedImageBook && !style.readingFlow.isPaged) {
            scrollLookaheadAnchorChapter
        } else {
            currentChapterIndex
        }
        val distantPageKeys = chapterPagesMap.keys.filter { key ->
            abs(key - currentChapterIndex) > keepRadius && abs(key - keepAnchor) > keepRadius
        }
        distantPageKeys.forEach { key ->
            chapterPagesMap.remove(key)
            chapterPaginatedSigMap.remove(key)
        }

        if (currentBlocksLoaded && chapterPaginatedSigMap[currentChapterIndex] != currentTargetSignature) {
            val hadPagesBefore = chapterPagesMap.containsKey(currentChapterIndex)
            val liveAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == currentChapterIndex }
            val liveAnchorOffset = liveAnchor?.startCharOffset?.takeIf { it >= 0 }
            val effectiveAnchorOffset = liveAnchorOffset
                ?: if (contentState.anchorChapterIndex == currentChapterIndex) contentState.anchorCharOffset else -1
            val isReflow = hadPagesBefore && (liveAnchor != null || effectiveAnchorOffset >= 0)
            val pages = (if (currentBlocks.isNotEmpty()) {
                ReaderPreloadCache.getPages(book.id, currentChapterIndex, currentTargetSignature)
            } else {
                null
            })
                ?: withContext(Dispatchers.Default) {
                    val effectiveBlocks = convertReaderBlocksForScript(currentBlocks, activeChineseScriptMode)
                    NativeStaticLayoutPager.paginateChapter(
                        context = context,
                        chapterIndex = currentChapterIndex,
                        chapterTitle = currentChapterTitle,
                        blocks = effectiveBlocks,
                        style = style,
                        contentWidthPx = contentWidthPx,
                        contentHeightPx = contentHeightPx,
                        density = density,
                        textColorArgb = textArgb,
                        footnoteAccentArgb = footnoteAccentArgb,
                    )
                }.also { computed ->
                    if (currentBlocks.isNotEmpty() && currentChapterImgVer == 0) {
                        ReaderPreloadCache.putPages(book.id, currentChapterIndex, currentTargetSignature, computed)
                    }
                }
            val pendingJump = contentState.pendingAnchorJump
            if (pendingJump != null && pendingJump.chapterIndex == currentChapterIndex) {
                val resolvedPage = resolvePageIndexForAnchor(
                    pages = pages,
                    charOffset = pendingJump.charOffset,
                    fallbackPage = pendingJump.fallbackPage,
                    targetImageSrc = pendingJump.targetImageSrc,
                )
                contentState.pendingTargetPage = resolvedPage
                contentState.pendingReflowTarget = currentChapterIndex to resolvedPage
                contentState.pendingAnchorJump = null
            } else if (isReflow) {
                // Re-read the LIVE anchor AFTER background `Dispatchers.Default` pagination finishes!
                // If the user flipped pages (e.g. Page 0 -> Page 2 image) while image reflow ran,
                // using the pre-pagination `liveAnchor` would teleport the user back to Page 0!
                val freshLiveAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == currentChapterIndex }
                    ?: liveAnchor
                val freshAnchorOffset = freshLiveAnchor?.startCharOffset?.takeIf { it >= 0 }
                    ?: effectiveAnchorOffset
                val isPureImageChapter = pages.isNotEmpty() &&
                    pages.all { p -> p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice } }
                val skipScrollModeImageReflow = !style.readingFlow.isPaged &&
                    (isPureImageChapter || freshLiveAnchor?.isImageOnlyPage == true)
                if (!skipScrollModeImageReflow) {
                    val anchoredPage = resolveReflowTargetPageIndex(
                        pages = pages,
                        liveAnchor = freshLiveAnchor,
                        chapterIndex = currentChapterIndex,
                        fallbackAnchorOffset = freshAnchorOffset,
                        fallbackPageIndex = freshLiveAnchor?.pageIndexInChapter ?: contentState.pendingTargetPage,
                    )
                    contentState.pendingTargetPage = anchoredPage
                    contentState.pendingReflowTarget = currentChapterIndex to anchoredPage
                }
            }
            chapterPagesMap[currentChapterIndex] = pages
            chapterPaginatedSigMap[currentChapterIndex] = currentTargetSignature
            if (contentState.pendingTtsAutoChapter == currentChapterIndex && pages.isNotEmpty()) {
                contentState.pendingTtsAutoChapter = null
                val fullText = buildLogicalChapterTextForTts(pages)
                if (fullText.isNotBlank()) {
                    localTtsController?.startChapter(currentChapterIndex, fullText, 0)
                }
            }
        }
    }

    val currentPagesForReady = chapterPagesMap[currentChapterIndex]
    val isInitialContentReady = (currentPagesForReady != null && currentPagesForReady.isNotEmpty()) ||
        (currentBlocksLoaded && currentBlocks.isEmpty() && chapterPaginatedSigMap[currentChapterIndex] == currentTargetSignature)
    val latestOnFirstContentReady by rememberUpdatedState(onFirstContentReady)
    var reportedContentReady by remember(book.id) { mutableStateOf(false) }
    LaunchedEffect(book.id, isInitialContentReady) {
        if (isInitialContentReady && !reportedContentReady) {
            val targetIdx = contentState.pendingTargetPage.coerceIn(0, (currentPagesForReady?.lastIndex ?: 0).coerceAtLeast(0))
            val pageImageSrcs = currentPagesForReady?.getOrNull(targetIdx)
                ?.elements
                ?.filterIsInstance<PageElement.ImageSlice>()
                ?.map { it.imageSrc }
                ?.distinct()
                .orEmpty()
            var mutatedScrollViewportBeforeReady = false
            if (pageImageSrcs.isNotEmpty()) {
                val decodedNow = withTimeoutOrNull(700L) {
                    withContext(Dispatchers.IO) {
                        pageImageSrcs.mapNotNull { src ->
                            if (ReaderImageCache.getBitmap(src) == null) {
                                val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                                val prevDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                                val decoded = decodeReaderImageBitmap(src, loadImageBytes)
                                val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                                val newDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                                val ratioChanged = prevRatio == null || (newRatio != null && abs(newRatio - prevRatio) > 0.015f)
                                val smallIntrinsicDiscovered = prevDims == null && newDims != null &&
                                    (minOf(newDims.first, newDims.second) < 120 || maxOf(newDims.first, newDims.second) < 360)
                                if (decoded != null && (ratioChanged || smallIntrinsicDiscovered)) {
                                    src
                                } else {
                                    null
                                }
                            } else {
                                null
                            }
                        }
                    }
                }.orEmpty()
                if (decodedNow.isNotEmpty()) {
                    mutatedScrollViewportBeforeReady = true
                    decodedNow.forEach { src -> contentState.notifyImageDecoded(src) }
                    withTimeoutOrNull(300L) {
                        snapshotFlow {
                            val ver = chapterImageVersions[currentChapterIndex] ?: 0
                            val targetSig = "$paginationSignature#$ver#$footnoteAccentArgb"
                            chapterPaginatedSigMap[currentChapterIndex] == targetSig
                        }.first { it }
                    }
                }
            }
            // Manga scroll mode Frame-0 fix: load, decode & paginate visible follow-up page(s) (N+1 / N+2)
            // BEFORE firing onFirstContentReady() so MainHeroTransitions' Hero freeze snapshot contains
            // BOTH page N (top ~70%) AND page N+1 (bottom ~30%) seamlessly from Frame 0 with zero blank band.
            if (detectedImageBook && !style.readingFlow.isPaged) {
                val firstImgSrc = pageImageSrcs.firstOrNull()
                val firstAspect = firstImgSrc?.let { src ->
                    NativeStaticLayoutPager.getCachedAspectRatio(src)
                        ?: ReaderImageCache.getBitmap(src)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                            (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
                        }
                } ?: 0.72f
                val firstPageHeightPx = (contentWidthPx.toFloat() / firstAspect).roundToInt().coerceAtLeast(1)
                val followUpChapters = resolveInitialScrollPreloadChapters(
                    currentChapterIndex = currentChapterIndex,
                    chapterCount = chapterCount,
                    isMangaMode = true,
                    isScrollMode = true,
                    firstPageHeightPx = firstPageHeightPx,
                    screenHeightPx = screenHeightPx,
                )
                if (followUpChapters.isNotEmpty()) {
                    withTimeoutOrNull(480L) {
                        for (adj in followUpChapters) {
                            ensureActive()
                            val adjBlocks = chapterBlocksMap[adj]
                                ?: ReaderPreloadCache.getBlocks(book.id, adj)?.also { contentState.recordChapterBlocks(adj, it) }
                                ?: withContext(Dispatchers.IO) {
                                    loadChapterBlocks(book, adj).also { loaded ->
                                        if (!com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(loaded)) {
                                            ReaderPreloadCache.putBlocks(book.id, adj, loaded)
                                        }
                                    }
                                }.also { loaded ->
                                    contentState.recordChapterBlocks(adj, loaded)
                                }
                            val adjImgSrcs = adjBlocks.mapNotNull { b ->
                                b.imageSrc?.takeIf { it.isNotBlank() }
                                    ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                            }.take(2)
                            var decodedFollowUp = false
                            if (adjImgSrcs.isNotEmpty()) {
                                withContext(Dispatchers.IO) {
                                    for (src in adjImgSrcs) {
                                        ensureActive()
                                        if (ReaderImageCache.getBitmap(src) == null) {
                                            if (decodeReaderImageBitmap(src, loadImageBytes) != null) {
                                                decodedFollowUp = true
                                            }
                                        }
                                    }
                                }
                            }
                            val adjImgVer = chapterImageVersions[adj] ?: 0
                            val adjTargetSig = "$paginationSignature#$adjImgVer#$footnoteAccentArgb"
                            if (chapterPaginatedSigMap[adj] != adjTargetSig || chapterPagesMap[adj].isNullOrEmpty()) {
                                val adjPages = ReaderPreloadCache.getPages(book.id, adj, adjTargetSig)
                                    ?: withContext(Dispatchers.Default) {
                                        val adjTitle = book.chapters.getOrNull(adj)?.title ?: book.title
                                        NativeStaticLayoutPager.paginateChapter(
                                            context = context,
                                            chapterIndex = adj,
                                            chapterTitle = adjTitle,
                                            blocks = adjBlocks,
                                            style = style,
                                            contentWidthPx = contentWidthPx,
                                            contentHeightPx = contentHeightPx,
                                            density = density,
                                            textColorArgb = textArgb,
                                            footnoteAccentArgb = footnoteAccentArgb,
                                        )
                                    }.also { computed ->
                                        if (adjImgVer == 0) {
                                            ReaderPreloadCache.putPages(book.id, adj, adjTargetSig, computed)
                                        }
                                    }
                                chapterPagesMap[adj] = adjPages
                                chapterPaginatedSigMap[adj] = adjTargetSig
                                mutatedScrollViewportBeforeReady = true
                            } else if (decodedFollowUp) {
                                mutatedScrollViewportBeforeReady = true
                            }
                        }
                    }
                }
                // Let LazyColumn commit & lay out page N + N+1 into the frame before Hero freeze layer captures.
                if (mutatedScrollViewportBeforeReady) {
                    withFrameNanos { }
                }
            }
            reportedContentReady = true
            latestOnFirstContentReady()
        }
    }

    // Persistent non-cancelling chapter + bitmap lookahead pipeline:
    // Keyed on book/style rather than currentChapterIndex so rapid manga page turns never cancel
    // in-flight ZIP reads or JPEG decodes; re-reads latestCenterChapter on every step so large
    // TOC/seekbar jumps pivot immediately after the single active item completes.
    val latestCenterChapter by rememberUpdatedState(currentChapterIndex)
    val latestDetectedImageBook by rememberUpdatedState(detectedImageBook)
    val latestIsScrollMode by rememberUpdatedState(!style.readingFlow.isPaged)
    val latestScrollLookaheadAnchor by rememberUpdatedState(scrollLookaheadAnchorChapter)
    val latestLoadChapterBlocks by rememberUpdatedState(loadChapterBlocks)
    val latestLoadImageBytes by rememberUpdatedState(loadImageBytes)
    LaunchedEffect(
        book.id,
        paginationSignature,
        footnoteAccentArgb,
        immersiveReady,
        isClosing,
        suspendLoading,
        bypassForCustomViewport,
    ) {
        if (!immersiveReady || isClosing || suspendLoading || bypassForCustomViewport) return@LaunchedEffect
        // Let the Hero landing settle cleanly once before starting background lookahead.
        delay(if (latestDetectedImageBook) 35L else 120L)
        snapshotFlow {
            val c = latestCenterChapter
            val scrollAnchor = if (latestIsScrollMode && latestDetectedImageBook) {
                latestScrollLookaheadAnchor
            } else {
                c
            }
            listOf(
                c,
                scrollAnchor,
                if (latestDetectedImageBook) 1 else 0,
                if (latestIsScrollMode) 1 else 0,
                chapterImageVersions[c - 1] ?: 0,
                chapterImageVersions[c + 1] ?: 0,
            )
        }.conflate().collect { _ ->
            while (true) {
                ensureActive()
                val isManga = latestDetectedImageBook
                val isMangaScroll = isManga && latestIsScrollMode
                val center = if (isMangaScroll) {
                    latestScrollLookaheadAnchor.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
                } else {
                    latestCenterChapter
                }
                val isWebComicBook = book.format == com.squartor.reader.model.BookFormat.webComic
                val isWebNovelBook = book.format == com.squartor.reader.model.BookFormat.webNovel
                val lookaheadOffsets = when {
                    isWebComicBook -> listOf(0, 1)
                    isWebNovelBook -> listOf(1, 2, 3)
                    isMangaScroll -> listOf(0, 1, 2, -1, 3, 4, -2, 5, 6, 7, 8, -3, 9, 10, 11, 12, -4)
                    isManga -> listOf(1, 2, 3, -1, 4, 5, 6, -2)
                    else -> listOf(1, -1)
                }
                val bitmapPrefetchSet = when {
                    isWebComicBook -> setOf(center, center + 1)
                    isWebNovelBook -> setOf(center + 1)
                    isMangaScroll -> setOf(
                        center, center + 1, center + 2, center - 1,
                        center + 3, center + 4, center - 2, center + 5, center + 6,
                    )
                    isManga -> setOf(center + 1, center + 2, center + 3, center - 1, center + 4)
                    else -> setOf(center + 1, center - 1)
                }

                // Find highest-priority chapter needing pagination, bitmap pre-decode, or dimension peek.
                var nextTarget: Int? = null
                var needsPaginate = false
                var uncachedBitmaps: List<String> = emptyList()
                var uncachedDimPeeks: List<String> = emptyList()
                for (offset in lookaheadOffsets) {
                    val adj = center + offset
                    if (adj !in 0 until chapterCount) continue
                    val adjImgVer = chapterImageVersions[adj] ?: 0
                    val adjTargetSig = "$paginationSignature#$adjImgVer#$footnoteAccentArgb"
                    val sigMissing = chapterPaginatedSigMap[adj] != adjTargetSig
                    val existingBlocks = chapterBlocksMap[adj]
                    val candidateSrcs = if (existingBlocks != null) {
                        val takeCount = when {
                            isWebComicBook && adj != center -> 2
                            isManga -> 4
                            else -> 2
                        }
                        existingBlocks.mapNotNull { b ->
                            b.imageSrc?.takeIf { it.isNotBlank() }
                                ?: if (b.kind.equals("image", ignoreCase = true)) b.text else null
                        }.take(takeCount)
                    } else {
                        emptyList()
                    }
                    val missingImgs = if (adj in bitmapPrefetchSet) {
                        candidateSrcs.filter { ReaderImageCache.getBitmap(it) == null }
                    } else {
                        emptyList()
                    }
                    val missingDims = if (isMangaScroll && adj !in bitmapPrefetchSet) {
                        candidateSrcs.filter { NativeStaticLayoutPager.getCachedAspectRatio(it) == null }
                    } else {
                        emptyList()
                    }
                    if (sigMissing || missingImgs.isNotEmpty() || missingDims.isNotEmpty()) {
                        nextTarget = adj
                        needsPaginate = sigMissing
                        uncachedBitmaps = missingImgs
                        uncachedDimPeeks = missingDims
                        break
                    }
                }
                val adj = nextTarget ?: break

                val existingBlocks = chapterBlocksMap[adj]
                val adjBlocks = existingBlocks ?: withContext(Dispatchers.IO) {
                    ReaderPreloadCache.getBlocks(book.id, adj)
                        ?.takeIf { !com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(it) }
                        ?: latestLoadChapterBlocks(book, adj).also { loaded ->
                            if (!com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(loaded)) {
                                ReaderPreloadCache.putBlocks(book.id, adj, loaded)
                            }
                        }
                }.also { loaded ->
                    contentState.recordChapterBlocks(adj, loaded)
                }

                // Pre-decode upcoming page bitmaps (or header-only dimensions for far-ahead scroll pages)
                // BEFORE paginateChapter so both ReaderImageCache and aspect-ratio cache are already warm.
                val allAdjSrcs = adjBlocks.mapNotNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text else null
                }.take(if (isManga) 4 else 2)
                val imgsToDecode = if (adj in bitmapPrefetchSet) {
                    if (uncachedBitmaps.isNotEmpty()) {
                        uncachedBitmaps
                    } else {
                        allAdjSrcs.filter { ReaderImageCache.getBitmap(it) == null }
                    }
                } else {
                    emptyList()
                }
                val dimsToPeek = if (isMangaScroll && adj !in bitmapPrefetchSet) {
                    if (uncachedDimPeeks.isNotEmpty()) {
                        uncachedDimPeeks
                    } else {
                        allAdjSrcs.filter { NativeStaticLayoutPager.getCachedAspectRatio(it) == null }
                    }
                } else {
                    emptyList()
                }
                var decodedAnyNewRatio = false
                if (imgsToDecode.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        for (src in imgsToDecode) {
                            ensureActive()
                            val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                            val prevDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                            val decoded = decodeReaderImageBitmap(src, latestLoadImageBytes)
                            val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
                            val newDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                            val ratioChanged = prevRatio == null || (newRatio != null && abs(newRatio - prevRatio) > 0.015f)
                            val smallIntrinsicDiscovered = prevDims == null && newDims != null &&
                                (minOf(newDims.first, newDims.second) < 120 || maxOf(newDims.first, newDims.second) < 360)
                            if (decoded != null && (ratioChanged || smallIntrinsicDiscovered)) {
                                decodedAnyNewRatio = true
                            }
                        }
                    }
                } else if (dimsToPeek.isNotEmpty()) {
                    for (src in dimsToPeek) {
                        ensureActive()
                        if (peekReaderImageDimensions(src, latestLoadImageBytes)) {
                            decodedAnyNewRatio = true
                        }
                    }
                }

                if (decodedAnyNewRatio) {
                    chapterImageVersions[adj] = (chapterImageVersions[adj] ?: 0) + 1
                }
                val adjImgVer = chapterImageVersions[adj] ?: 0
                val adjTargetSig = "$paginationSignature#$adjImgVer#$footnoteAccentArgb"
                if (needsPaginate || decodedAnyNewRatio || chapterPaginatedSigMap[adj] != adjTargetSig) {
                    val rawAdjTitle = book.chapters.getOrNull(adj)?.title ?: book.title
                    val adjTitle = TraditionalSimplifiedConverter.convert(rawAdjTitle, activeChineseScriptMode)
                    val adjPages = withContext(Dispatchers.Default) {
                        val effectiveAdjBlocks = convertReaderBlocksForScript(adjBlocks, activeChineseScriptMode)
                        NativeStaticLayoutPager.paginateChapter(
                            context = context,
                            chapterIndex = adj,
                            chapterTitle = adjTitle,
                            blocks = effectiveAdjBlocks,
                            style = style,
                            contentWidthPx = contentWidthPx,
                            contentHeightPx = contentHeightPx,
                            density = density,
                            textColorArgb = textArgb,
                            footnoteAccentArgb = footnoteAccentArgb,
                        )
                    }
                    chapterPagesMap[adj] = adjPages
                    chapterPaginatedSigMap[adj] = adjTargetSig
                    if (adjImgVer == 0) {
                        ReaderPreloadCache.putPages(book.id, adj, adjTargetSig, adjPages)
                    }
                }
            }
        }
    }

    val composedPages = chapterPagesMap[currentChapterIndex] ?: emptyList()
    val prevChapterPages = if (currentChapterIndex > 0) chapterPagesMap[currentChapterIndex - 1] else null
    val nextChapterPages = if (currentChapterIndex < chapterCount - 1) chapterPagesMap[currentChapterIndex + 1] else null

    // Direct full-book 1:1 pager for single-page-per-chapter manga/comics:
    // Eliminates the 3-slot [prev, curr, next] HorizontalPager edge wall so rapid consecutive
    // swipes/taps flip through 200+ manga pages continuously without stalling every single page.
    val canUseDirectMangaStream = !bypassForCustomViewport &&
        detectedImageBook &&
        book.format != com.squartor.reader.model.BookFormat.webComic &&
        chapterCount >= 8 &&
        chapterPagesMap.values.none { it.size > 1 }
    val isVerticalTextActive = !detectedImageBook && style.verticalWriting
    val isMangaRtlActive = (detectedImageBook && style.mangaRtlEnabled) || isVerticalTextActive
    val isLandscapeScreen = screenWidthPx > screenHeightPx
    val isMangaLandscapeDualPageActive = canUseDirectMangaStream &&
        style.mangaDoublePageLandscape &&
        style.readingFlow.isPaged &&
        isLandscapeScreen
    val mangaAspectVersion = if (isMangaLandscapeDualPageActive) {
        chapterImageVersions.values.sum()
    } else {
        0
    }
    val activeMangaSpreadSlots: List<MangaSpreadSlot> = remember(
        isMangaLandscapeDualPageActive,
        chapterCount,
        style.mangaRtlEnabled,
        mangaAspectVersion,
        chapterBlocksMap.size,
    ) {
        if (!isMangaLandscapeDualPageActive) {
            emptyList()
        } else {
            val aspects = List(chapterCount) { chIdx ->
                val blocks = chapterBlocksMap[chIdx]
                val imgSrc = blocks?.firstNotNullOfOrNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }
                if (imgSrc != null) {
                    NativeStaticLayoutPager.getCachedAspectRatio(imgSrc) ?: 0.72f
                } else {
                    0.72f
                }
            }
            buildMangaSpreadSlots(
                pageAspectRatios = aspects,
                rtl = style.mangaRtlEnabled,
                singleCoverPage0 = true,
            )
        }
    }
    // Curl stage supports both LTR and RTL (vertical writing / RTL manga); only landscape dual-page spreads route via HorizontalPager.
    val useCurlStage = style.readingFlow == ReadingFlowMode.curl &&
        activeMangaSpreadSlots.isEmpty()

    fun buildPagerWindow(
        centerChapter: Int,
        targetPageInCenter: Int,
        directStream: Boolean = canUseDirectMangaStream,
        spreadSlots: List<MangaSpreadSlot> = activeMangaSpreadSlots,
    ): PagerWindowState {
        if (bypassForCustomViewport) {
            return PagerWindowState(
                centerChapterIndex = 0,
                prevCount = 0,
                currCount = 1,
                nextCount = 0,
                prevPlaceholder = false,
                currPlaceholder = true,
                nextPlaceholder = false,
                initialWindowIndex = 0,
                slots = listOf(
                    PagerWindowSlot(
                        chapterIndex = 0,
                        pageIndexInChapter = 0,
                        pageCountInChapter = 1,
                        page = null,
                    ),
                ),
                isDirectChapterStream = false,
            )
        }
        if (directStream) {
            val safeCenter = centerChapter.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
            if (spreadSlots.isNotEmpty()) {
                val slots = ArrayList<PagerWindowSlot>(spreadSlots.size)
                for (spread in spreadSlots) {
                    slots.add(
                        PagerWindowSlot(
                            chapterIndex = spread.primaryPageIndex,
                            pageIndexInChapter = 0,
                            pageCountInChapter = 1,
                            page = null,
                            isPlaceholder = false,
                        ),
                    )
                }
                val initSlot = findSpreadSlotIndexForPage(spreadSlots, safeCenter)
                return PagerWindowState(
                    centerChapterIndex = safeCenter,
                    prevCount = initSlot,
                    currCount = 1,
                    nextCount = (slots.size - 1 - initSlot).coerceAtLeast(0),
                    prevPlaceholder = false,
                    currPlaceholder = false,
                    nextPlaceholder = false,
                    initialWindowIndex = initSlot,
                    slots = slots,
                    isDirectChapterStream = true,
                )
            }
            val slots = ArrayList<PagerWindowSlot>(chapterCount)
            for (chIdx in 0 until chapterCount) {
                slots.add(
                    PagerWindowSlot(
                        chapterIndex = chIdx,
                        pageIndexInChapter = 0,
                        pageCountInChapter = 1,
                        page = null,
                        isPlaceholder = false,
                    ),
                )
            }
            return PagerWindowState(
                centerChapterIndex = safeCenter,
                prevCount = safeCenter,
                currCount = 1,
                nextCount = (chapterCount - 1 - safeCenter).coerceAtLeast(0),
                prevPlaceholder = false,
                currPlaceholder = false,
                nextPlaceholder = false,
                initialWindowIndex = safeCenter,
                slots = slots,
                isDirectChapterStream = true,
            )
        }
        val currPages = chapterPagesMap[centerChapter]
        val prevLoaded = if (centerChapter > 0) chapterPagesMap[centerChapter - 1] else null
        val nextLoaded = if (centerChapter < chapterCount - 1) chapterPagesMap[centerChapter + 1] else null

        val slots = ArrayList<PagerWindowSlot>()
        var prevCount = 0
        var prevPlaceholder = false
        if (centerChapter > 0) {
            if (!prevLoaded.isNullOrEmpty()) {
                prevLoaded.forEachIndexed { idx, p ->
                    slots.add(PagerWindowSlot(centerChapter - 1, idx, prevLoaded.size, p, isPlaceholder = false))
                }
                prevCount = prevLoaded.size
            } else {
                // Always reserve a placeholder slot when centerChapter > 0 so backward swipe never deadlocks
                slots.add(PagerWindowSlot(centerChapter - 1, 99999, 1, null, isPlaceholder = true))
                prevCount = 1
                prevPlaceholder = true
            }
        }

        var currCount = 0
        var currPlaceholder = false
        val clampedInCenter: Int
        if (!currPages.isNullOrEmpty()) {
            currPages.forEachIndexed { idx, p ->
                slots.add(PagerWindowSlot(centerChapter, idx, currPages.size, p, isPlaceholder = false))
            }
            currCount = currPages.size
            clampedInCenter = when {
                targetPageInCenter >= 99999 -> currPages.size - 1
                else -> targetPageInCenter.coerceIn(0, currPages.size - 1)
            }
        } else {
            slots.add(PagerWindowSlot(centerChapter, targetPageInCenter.coerceAtLeast(0), 1, null, isPlaceholder = true))
            currCount = 1
            currPlaceholder = true
            clampedInCenter = 0
        }

        var nextCount = 0
        var nextPlaceholder = false
        if (centerChapter < chapterCount - 1) {
            if (!nextLoaded.isNullOrEmpty()) {
                nextLoaded.forEachIndexed { idx, p ->
                    slots.add(PagerWindowSlot(centerChapter + 1, idx, nextLoaded.size, p, isPlaceholder = false))
                }
                nextCount = nextLoaded.size
            } else {
                slots.add(PagerWindowSlot(centerChapter + 1, 0, 1, null, isPlaceholder = true))
                nextCount = 1
                nextPlaceholder = true
            }
        }

        val initialWindowIdx = (prevCount + clampedInCenter).coerceIn(0, (slots.size - 1).coerceAtLeast(0))
        return PagerWindowState(
            centerChapterIndex = centerChapter,
            prevCount = prevCount,
            currCount = currCount,
            nextCount = nextCount,
            prevPlaceholder = prevPlaceholder,
            currPlaceholder = currPlaceholder,
            nextPlaceholder = nextPlaceholder,
            initialWindowIndex = initialWindowIdx,
            slots = slots,
            isDirectChapterStream = false,
        )
    }

    // Decouple PagerState from layout/window rebuilds so PagerState is NEVER destroyed mid-book
    var pagerWindowState by remember(book.id) {
        mutableStateOf(buildPagerWindow(currentChapterIndex, contentState.pendingTargetPage))
    }
    val windowStateRef = remember(book.id) { mutableStateOf(pagerWindowState) }
    windowStateRef.value = pagerWindowState

    val pagerState = remember(book.id) {
        PagerState(
            currentPage = windowStateRef.value.initialWindowIndex,
            currentPageOffsetFraction = 0f,
            pageCount = { windowStateRef.value.slots.size.coerceAtLeast(1) },
        )
    }
    val scrollListState = rememberLazyListState()
    val curlController = rememberReaderCurlController(bookId = book.id, pagerState = pagerState)
    curlController.onNeedChapterJump = { forward ->
        if (forward && contentState.currentChapterIndex < chapterCount - 1) {
            contentState.requestExternalJump(contentState.currentChapterIndex + 1, 0)
        } else if (!forward && contentState.currentChapterIndex > 0) {
            contentState.requestExternalJump(contentState.currentChapterIndex - 1, 99999)
        }
    }
    LaunchedEffect(useCurlStage, contentState.externalJumpEpoch) {
        if (!useCurlStage || contentState.handledJumpEpoch != contentState.externalJumpEpoch) {
            curlController.cancelImmediate()
        }
    }
    var previousUseCurlStage by remember(book.id) { mutableStateOf(useCurlStage) }
    LaunchedEffect(useCurlStage) {
        val prev = previousUseCurlStage
        previousUseCurlStage = useCurlStage
        if (prev != useCurlStage && style.readingFlow.isPaged) {
            val slotCount = windowStateRef.value.slots.size.coerceAtLeast(1)
            val maxSlot = slotCount - 1
            if (useCurlStage) {
                curlController.totalSlots = slotCount
                curlController.snapToSlot(pagerState.currentPage.coerceIn(0, maxSlot))
            } else {
                curlController.cancelImmediate()
                pagerState.scrollToPage(curlController.currentSlot.coerceIn(0, maxSlot), 0f)
            }
        }
    }

    val activePagedSlotIdx = if (useCurlStage) {
        curlController.currentSlot
    } else {
        pagerState.currentPage
    }
    suspend fun snapPagedSlot(slot: Int) {
        val currentWin = windowStateRef.value
        val slotCount = currentWin.slots.size.coerceAtLeast(1)
        val target = slot.coerceIn(0, slotCount - 1)
        if (useCurlStage) {
            curlController.totalSlots = slotCount
            curlController.snapToSlot(target)
        } else if (pagerState.currentPage != target || abs(pagerState.currentPageOffsetFraction) > 0.001f) {
            pagerState.requestScrollToPage(target, 0f)
            if (pagerState.currentPage != target || abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                pagerState.scrollToPage(target, 0f)
            }
        }
    }

    // Live mid-fling chapter sync for direct full-manga stream:
    // Observes slot index via snapshotFlow so rapid flicks never cancel/restart coroutines mid-swipe.
    LaunchedEffect(
        book.id,
        pagerWindowState.isDirectChapterStream,
        style.readingFlow,
        useCurlStage,
        chapterCount,
        activeMangaSpreadSlots,
    ) {
        if (!style.readingFlow.isPaged || !pagerWindowState.isDirectChapterStream) return@LaunchedEffect
        snapshotFlow {
            val slotIdx = if (useCurlStage) {
                curlController.currentSlot
            } else {
                pagerState.currentPage
            }
            Triple(contentState.handledJumpEpoch == contentState.externalJumpEpoch, slotIdx, contentState.currentChapterIndex)
        }.distinctUntilChanged().collect { (jumpsSynced, slotIdx, curCh) ->
            if (!jumpsSynced) return@collect
            val mappedCh = activeMangaSpreadSlots.getOrNull(slotIdx)?.primaryPageIndex ?: slotIdx
            val targetCh = mappedCh.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
            if (curCh != targetCh) {
                contentState.currentChapterIndex = targetCh
                contentState.pendingTargetPage = 0
            }
        }
    }

    // Single unified persistent state machine for Paged mode window synchronization:
    // Keyed ONLY on stable structural modes (bookId / readingFlow / useCurlStage) and observing all
    // chapter/page/window mutations inside snapshotFlow so cross-chapter commits or async background
    // image decodes NEVER cancel an in-flight snapPagedSlot and leave a stale slotIdx behind.
    val latestCanUseDirectMangaStream = rememberUpdatedState(canUseDirectMangaStream)
    val latestActiveMangaSpreadSlots = rememberUpdatedState(activeMangaSpreadSlots)
    LaunchedEffect(
        book.id,
        style.readingFlow,
        useCurlStage,
        bypassForCustomViewport,
    ) {
        if (!style.readingFlow.isPaged || bypassForCustomViewport) return@LaunchedEffect
        var pendingSnapSlot: Int? = null
        suspend fun applyWindowAndSnap(
            nextWindow: PagerWindowState,
            targetSlot: Int = nextWindow.initialWindowIndex,
        ) {
            val safeTarget = targetSlot.coerceIn(0, (nextWindow.slots.size - 1).coerceAtLeast(0))
            pendingSnapSlot = safeTarget
            pagerWindowState = nextWindow
            windowStateRef.value = nextWindow
            snapPagedSlot(safeTarget)
            val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
            if (landed == safeTarget) {
                pendingSnapSlot = null
            }
        }

        snapshotFlow {
            val busy = (!useCurlStage && pagerState.isScrollInProgress) ||
                (useCurlStage && curlController.isCurling)
            val slotIdx = if (useCurlStage) {
                curlController.currentSlot
            } else {
                pagerState.currentPage
            }
            val curCh = contentState.currentChapterIndex
            val currPages = chapterPagesMap[curCh]
            val prevPages = if (curCh > 0) chapterPagesMap[curCh - 1] else null
            val nextPages = if (curCh < chapterCount - 1) chapterPagesMap[curCh + 1] else null
            val directStream = latestCanUseDirectMangaStream.value
            val spreadSlots = latestActiveMangaSpreadSlots.value
            // Read all reactive sync inputs inside snapshotFlow so every mutation triggers collection
            // sequentially without cancelling the coroutine.
            listOf(
                busy,
                slotIdx,
                curCh,
                contentState.externalJumpEpoch,
                contentState.pendingReflowTarget,
                currPages,
                prevPages,
                nextPages,
                directStream,
                spreadSlots,
                pagerWindowState,
            )
        }.distinctUntilChanged().collect { snapshot ->
            val busy = snapshot[0] as Boolean
            val slotIdx = snapshot[1] as Int
            if (busy) {
                pendingSnapSlot = null
                return@collect
            }
            val directStream = snapshot[8] as Boolean
            @Suppress("UNCHECKED_CAST")
            val spreadSlots = snapshot[9] as List<MangaSpreadSlot>
            val liveComposedPages = chapterPagesMap[contentState.currentChapterIndex] ?: emptyList()

            // Guard: if a window rebuild requested a snap and the pager/curl slot hasn't settled onto it yet,
            // finish snapping BEFORE letting Branch 3 misread the pre-snap slotIdx as a cross-chapter swipe.
            val expectedSnap = pendingSnapSlot
            if (expectedSnap != null) {
                val safeExpected = expectedSnap.coerceIn(0, (windowStateRef.value.slots.size - 1).coerceAtLeast(0))
                if (slotIdx != safeExpected) {
                    snapPagedSlot(safeExpected)
                    val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
                    if (landed == safeExpected) {
                        pendingSnapSlot = null
                    }
                    return@collect
                } else {
                    pendingSnapSlot = null
                }
            }

            // 0. Direct full-book manga stream fast-path: ZERO window rebuild or scrollToPage on normal flips!
            if (directStream) {
                val expectedDirectSlots = if (spreadSlots.isNotEmpty()) {
                    spreadSlots.size
                } else {
                    chapterCount
                }
                val spreadTopologyChanged = spreadSlots.isNotEmpty() && (
                    pagerWindowState.slots.size != spreadSlots.size ||
                        pagerWindowState.slots.indices.any { idx ->
                            pagerWindowState.slots[idx].chapterIndex != spreadSlots[idx].primaryPageIndex
                        }
                    )
                if (!pagerWindowState.isDirectChapterStream ||
                    pagerWindowState.slots.size != expectedDirectSlots ||
                    spreadTopologyChanged
                ) {
                    val nextWindow = buildPagerWindow(
                        centerChapter = contentState.currentChapterIndex,
                        targetPageInCenter = 0,
                        directStream = true,
                        spreadSlots = spreadSlots,
                    )
                    applyWindowAndSnap(nextWindow)
                    contentState.handledJumpEpoch = contentState.externalJumpEpoch
                    contentState.pendingReflowTarget = null
                    contentState.pendingTargetPage = 0
                    return@collect
                }
                if (contentState.handledJumpEpoch != contentState.externalJumpEpoch) {
                    val targetSlot = if (spreadSlots.isNotEmpty()) {
                        findSpreadSlotIndexForPage(spreadSlots, contentState.currentChapterIndex)
                    } else {
                        contentState.currentChapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
                    }
                    pendingSnapSlot = targetSlot
                    snapPagedSlot(targetSlot)
                    val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
                    if (landed == targetSlot) {
                        pendingSnapSlot = null
                    }
                    contentState.handledJumpEpoch = contentState.externalJumpEpoch
                    contentState.pendingReflowTarget = null
                    contentState.pendingTargetPage = 0
                    return@collect
                }
                if (contentState.pendingReflowTarget != null) {
                    contentState.pendingReflowTarget = null
                }
                val mappedSettledCh = spreadSlots.getOrNull(slotIdx)?.primaryPageIndex ?: slotIdx
                val settledCh = mappedSettledCh.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
                if (contentState.currentChapterIndex != settledCh) {
                    contentState.currentChapterIndex = settledCh
                }
                contentState.pendingTargetPage = 0
                return@collect
            }

            // 1. Explicit external jump (TOC, Bookmark, Seekbar, initial open, mode switch)
            if (contentState.handledJumpEpoch != contentState.externalJumpEpoch) {
                val nextWindow = buildPagerWindow(
                    centerChapter = contentState.currentChapterIndex,
                    targetPageInCenter = contentState.pendingTargetPage,
                    directStream = false,
                    spreadSlots = spreadSlots,
                )
                applyWindowAndSnap(nextWindow)
                if (!nextWindow.currPlaceholder) {
                    contentState.handledJumpEpoch = contentState.externalJumpEpoch
                    contentState.pendingReflowTarget = null
                    val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                    if (resolvedSlot != null) {
                        contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                    }
                }
                return@collect
            }

            // 2. Style/image reflow completed for current chapter: re-resolve against the LATEST live
            // anchor so turning to an illustration page mid-reflow NEVER snaps back to an earlier page!
            val reflowTarget = contentState.pendingReflowTarget
            if (reflowTarget != null && reflowTarget.first == contentState.currentChapterIndex && liveComposedPages.isNotEmpty()) {
                val latestLiveAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
                val targetPage = if (latestLiveAnchor != null) {
                    resolveReflowTargetPageIndex(
                        pages = liveComposedPages,
                        liveAnchor = latestLiveAnchor,
                        chapterIndex = contentState.currentChapterIndex,
                        fallbackAnchorOffset = latestLiveAnchor.startCharOffset.takeIf { it >= 0 } ?: -1,
                        fallbackPageIndex = reflowTarget.second,
                    ).coerceIn(0, liveComposedPages.size - 1)
                } else {
                    reflowTarget.second.coerceIn(0, liveComposedPages.size - 1)
                }
                val nextWindow = buildPagerWindow(
                    centerChapter = contentState.currentChapterIndex,
                    targetPageInCenter = targetPage,
                    directStream = false,
                    spreadSlots = spreadSlots,
                )
                applyWindowAndSnap(nextWindow)
                val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                    contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                }
                contentState.pendingReflowTarget = null
                return@collect
            }

            val currentSlot = pagerWindowState.slots.getOrNull(slotIdx)

            // 3. User swiped across chapter boundary and settled
            if (currentSlot != null && currentSlot.chapterIndex != pagerWindowState.centerChapterIndex) {
                val newCenter = currentSlot.chapterIndex.coerceIn(0, chapterCount - 1)
                val targetPage = currentSlot.pageIndexInChapter
                contentState.currentChapterIndex = newCenter
                contentState.pendingTargetPage = targetPage
                val nextWindow = buildPagerWindow(
                    centerChapter = newCenter,
                    targetPageInCenter = targetPage,
                    directStream = false,
                    spreadSlots = spreadSlots,
                )
                applyWindowAndSnap(nextWindow)
                if (nextWindow.currPlaceholder) {
                    contentState.externalJumpEpoch += 1
                } else {
                    val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                    if (resolvedSlot != null) {
                        contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                    }
                }
                return@collect
            }

            // 4. Same center chapter: update window if curr/prev/next finished paginating or style resized pages
            val targetInCurr = when {
                currentSlot == null || currentSlot.isPlaceholder -> contentState.pendingTargetPage
                liveComposedPages.isNotEmpty() && currentSlot.pageCountInChapter != liveComposedPages.size -> {
                    val liveAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
                    val effectiveOffset = liveAnchor?.startCharOffset?.takeIf { it >= 0 }
                        ?: if (contentState.anchorChapterIndex == contentState.currentChapterIndex) contentState.anchorCharOffset else -1
                    val fallbackPage = if (liveAnchor != null) {
                        liveAnchor.pageIndexInChapter
                    } else {
                        val ratio = if (currentSlot.pageCountInChapter <= 1) {
                            0f
                        } else {
                            currentSlot.pageIndexInChapter.toFloat() / (currentSlot.pageCountInChapter - 1).toFloat()
                        }
                        (ratio * (liveComposedPages.size - 1).coerceAtLeast(0)).roundToInt()
                    }
                    resolveReflowTargetPageIndex(
                        pages = liveComposedPages,
                        liveAnchor = liveAnchor,
                        chapterIndex = contentState.currentChapterIndex,
                        fallbackAnchorOffset = effectiveOffset,
                        fallbackPageIndex = fallbackPage,
                    )
                }
                else -> currentSlot.pageIndexInChapter
            }

            val candidateWindow = buildPagerWindow(
                centerChapter = contentState.currentChapterIndex,
                targetPageInCenter = targetInCurr,
                directStream = false,
                spreadSlots = spreadSlots,
            )
            if (!candidateWindow.hasSameWindowTopology(pagerWindowState) ||
                candidateWindow.slots !== pagerWindowState.slots &&
                candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)?.page !==
                pagerWindowState.slots.getOrNull(slotIdx)?.page
            ) {
                applyWindowAndSnap(candidateWindow)
                val resolvedSlot = candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)
                if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                    contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                }
            } else if (currentSlot != null && !currentSlot.isPlaceholder) {
                contentState.pendingTargetPage = currentSlot.pageIndexInChapter
            }
        }
    }

    // Continuous scroll stream:
    // - Direct full-book 1:1 stream for single-page-per-chapter manga (index == chapterIndex ALWAYS;
    //   ZERO head trimming, ZERO index shift, ZERO scrollToItem rebase, ZERO post-scroll flicker!).
    // - Non-shrinking rolling window for novels and multi-page-per-chapter manga.
    val useDirectMangaScrollStream = !style.readingFlow.isPaged && canUseDirectMangaStream
    val mangaChapterHeightCache = remember(book.id, contentWidthPx) { HashMap<Int, Int>() }
    val effectiveScrollWindowStart = activeScrollLockedStart
        ?.let { maxOf(scrollWindowStartChapter, it) }
        ?: scrollWindowStartChapter
    val scrollWindowChapters: List<Pair<Int, List<ComposedPage>>> = if (useDirectMangaScrollStream) {
        emptyList()
    } else if (book.format == com.squartor.reader.model.BookFormat.webComic) {
        // Online comics isolate each chapter's scroll stream cleanly; chapter boundaries use the
        // rubber-band pull-to-next/prev-chapter overscroll gesture instead of concatenating 2000+ images.
        val curPages = chapterPagesMap[currentChapterIndex]
        if (!curPages.isNullOrEmpty()) listOf(currentChapterIndex to curPages) else emptyList()
    } else {
        resolveScrollWindowChapters(
            chapterCount = chapterCount,
            windowStartChapter = effectiveScrollWindowStart,
            centerChapter = currentChapterIndex,
            furthestVisibleChapter = scrollLookaheadAnchorChapter,
            isMangaMode = detectedImageBook,
            chapterPagesLookup = { ch -> chapterPagesMap[ch] },
            isChapterPaginated = { ch -> chapterPaginatedSigMap.containsKey(ch) },
        )
    }
    val scrollWindowImgVersion = if (useDirectMangaScrollStream) {
        chapterImageVersions.values.sum()
    } else {
        scrollWindowChapters.sumOf { (ch, _) -> chapterImageVersions[ch] ?: 0 }
    }
    val directMangaPagesSnapshot = if (useDirectMangaScrollStream) {
        ArrayList<Pair<Int, List<ComposedPage>?>>(chapterCount).apply {
            for (ch in 0 until chapterCount) {
                add(ch to chapterPagesMap[ch])
            }
        }
    } else {
        emptyList()
    }
    val directMangaPaginatedCount = if (useDirectMangaScrollStream) chapterPaginatedSigMap.size else 0
    val scrollStreamItems = remember(
        useDirectMangaScrollStream,
        chapterCount,
        directMangaPagesSnapshot,
        directMangaPaginatedCount,
        scrollWindowChapters,
        scrollWindowImgVersion,
        contentWidthPx,
        contentHeightPx,
        paragraphSpacingPx,
        density,
        detectedImageBook,
        book.chapters,
    ) {
        if (useDirectMangaScrollStream) {
            buildDirectMangaScrollStreamItems(
                chapterCount = chapterCount,
                chapterPagesLookup = { ch -> chapterPagesMap[ch] },
                isChapterPaginated = { ch -> chapterPaginatedSigMap.containsKey(ch) },
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                density = density,
                cachedChapterHeights = mangaChapterHeightCache,
            )
        } else {
            buildReaderScrollStreamItems(
                chapterPagesInOrder = scrollWindowChapters,
                chapters = book.chapters,
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                paragraphSpacingPx = paragraphSpacingPx,
                density = density,
                isMangaMode = detectedImageBook,
            )
        }
    }

    val scrollStreamItemsRef = remember(book.id) { mutableStateOf(scrollStreamItems) }
    scrollStreamItemsRef.value = scrollStreamItems
    val scrollAnchorHolder = remember(book.id) { ScrollAnchorHolder() }
    var appliedScrollStream by remember(book.id) { mutableStateOf<List<ScrollStreamItem>>(emptyList()) }

    // Live scroll progress tracker: tracks visible viewport chapter during drags/flings for lookahead.
    // Never trims head items forward when stopping scroll (prevents LazyColumn index-clamp feedback flicker).
    LaunchedEffect(
        book.id,
        style.readingFlow.isPaged,
        detectedImageBook,
        useDirectMangaScrollStream,
    ) {
        if (style.readingFlow.isPaged) return@LaunchedEffect
        snapshotFlow {
            val info = scrollListState.layoutInfo
            val items = scrollStreamItemsRef.value
            val firstIdx = scrollListState.firstVisibleItemIndex
            val firstCh = items.getOrNull(firstIdx)?.chapterIndex
            val lastVisIdx = info.visibleItemsInfo.lastOrNull()?.index
            val lastCh = lastVisIdx?.let { items.getOrNull(it)?.chapterIndex }
            Triple(firstCh, lastCh, scrollListState.isScrollInProgress)
        }.distinctUntilChanged().collect { (firstCh, lastCh, scrolling) ->
            if (useDirectMangaScrollStream) {
                val targetAnchor = if (scrolling) (lastCh ?: firstCh) else firstCh
                if (targetAnchor != null && targetAnchor != scrollLookaheadAnchorChapter) {
                    scrollLookaheadAnchorChapter = targetAnchor
                }
                return@collect
            }
            if (scrolling) {
                if (activeScrollLockedStart == null) {
                    activeScrollLockedStart = appliedScrollStream.firstOrNull()?.chapterIndex
                        ?: scrollStreamItemsRef.value.firstOrNull()?.chapterIndex
                }
                val furthest = lastCh ?: firstCh
                if (furthest != null && furthest > scrollLookaheadAnchorChapter) {
                    scrollLookaheadAnchorChapter = furthest
                }
            } else {
                if (activeScrollLockedStart != null) {
                    activeScrollLockedStart = null
                }
                if (firstCh != null) {
                    val liveFurthest = lastCh ?: firstCh
                    if (liveFurthest != scrollLookaheadAnchorChapter) {
                        scrollLookaheadAnchorChapter = liveFurthest
                    }
                    // Only expand head backward when scrolling up toward the top; never shrink/trim head forward!
                    if (contentState.handledScrollJumpEpoch == contentState.externalJumpEpoch &&
                        contentState.pendingReflowTarget == null
                    ) {
                        val desiredStart = (firstCh - scrollBackBuffer).coerceAtLeast(0)
                        if (desiredStart < scrollWindowStartChapter) {
                            scrollWindowStartChapter = desiredStart
                        }
                    }
                }
            }
        }
    }

    // Maintain seamless scroll position across scroll stream updates & handle explicit jumps / reflow in Scroll mode.
    // Uses snapshotFlow for scrollListState.isScrollInProgress so scrolling NEVER recomposes ReaderScreen.
    LaunchedEffect(
        style.readingFlow,
        scrollStreamItems,
        useDirectMangaScrollStream,
        contentState.externalJumpEpoch,
        contentState.pendingReflowTarget,
    ) {
        if (style.readingFlow.isPaged || scrollStreamItems.isEmpty()) return@LaunchedEffect

        if (contentState.handledScrollJumpEpoch != contentState.externalJumpEpoch) {
            activeScrollLockedStart = null
            val desiredJumpStart = if (useDirectMangaScrollStream) {
                0
            } else {
                (contentState.currentChapterIndex - scrollBackBuffer).coerceAtLeast(0)
            }
            if (scrollWindowStartChapter != desiredJumpStart) {
                scrollWindowStartChapter = desiredJumpStart
            }
            if (scrollLookaheadAnchorChapter != contentState.currentChapterIndex) {
                scrollLookaheadAnchorChapter = contentState.currentChapterIndex
            }
            val currCount = if (useDirectMangaScrollStream) 1 else composedPages.size
            if (currCount > 0) {
                val resolvedPage = if (contentState.pendingTargetPage >= 99999) {
                    currCount - 1
                } else {
                    contentState.pendingTargetPage.coerceIn(0, currCount - 1)
                }
                val targetKey = "scroll-ch-${contentState.currentChapterIndex}-p-$resolvedPage"
                val targetIdx = if (useDirectMangaScrollStream) {
                    contentState.currentChapterIndex.coerceIn(0, scrollStreamItems.lastIndex)
                } else {
                    scrollStreamItems.indexOfFirst { it.key == targetKey }
                }
                if (targetIdx >= 0) {
                    scrollListState.scrollToItem(targetIdx, 0)
                    scrollAnchorHolder.key = targetKey
                    scrollAnchorHolder.offset = 0
                    contentState.pendingTargetPage = resolvedPage
                    contentState.handledScrollJumpEpoch = contentState.externalJumpEpoch
                    contentState.pendingReflowTarget = null
                    appliedScrollStream = scrollStreamItems
                }
            }
            return@LaunchedEffect
        }

        val reflowTarget = contentState.pendingReflowTarget
        if (reflowTarget != null && reflowTarget.first == contentState.currentChapterIndex && composedPages.isNotEmpty()) {
            val resolvedPage = reflowTarget.second.coerceIn(0, composedPages.size - 1)
            val targetKey = "scroll-ch-${contentState.currentChapterIndex}-p-$resolvedPage"
            val targetIdx = scrollStreamItems.indexOfFirst { it.key == targetKey }
            if (targetIdx >= 0) {
                scrollListState.scrollToItem(targetIdx, 0)
                scrollAnchorHolder.key = targetKey
                scrollAnchorHolder.offset = 0
                contentState.pendingTargetPage = resolvedPage
                contentState.pendingReflowTarget = null
                appliedScrollStream = scrollStreamItems
                return@LaunchedEffect
            }
        }

        if (useDirectMangaScrollStream) {
            // Direct 1:1 manga stream never shifts item indices (index == chapterIndex), so never call scrollToItem!
            appliedScrollStream = scrollStreamItems
        } else if (appliedScrollStream !== scrollStreamItems) {
            // Pure tail appends keep all earlier item indices intact; only compensate when head prepended while idle.
            val liveIdx = scrollListState.firstVisibleItemIndex
            val liveOffset = scrollListState.firstVisibleItemScrollOffset
            val rebaseIdx = computeScrollWindowRebaseIndex(
                previousStream = appliedScrollStream,
                nextStream = scrollStreamItems,
                currentFirstVisibleIndex = liveIdx,
            )
            if (rebaseIdx == null) {
                appliedScrollStream = scrollStreamItems
            } else if (!scrollListState.isScrollInProgress) {
                scrollListState.scrollToItem(rebaseIdx, liveOffset)
                appliedScrollStream = scrollStreamItems
            }
        }

        snapshotFlow { scrollListState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) return@collect

            if (!useDirectMangaScrollStream && appliedScrollStream !== scrollStreamItems) {
                val liveIdx = scrollListState.firstVisibleItemIndex
                val liveOffset = scrollListState.firstVisibleItemScrollOffset
                val rebaseIdx = computeScrollWindowRebaseIndex(
                    previousStream = appliedScrollStream,
                    nextStream = scrollStreamItems,
                    currentFirstVisibleIndex = liveIdx,
                )
                if (rebaseIdx != null) {
                    scrollListState.scrollToItem(rebaseIdx, liveOffset)
                }
                appliedScrollStream = scrollStreamItems
            }

            if (appliedScrollStream === scrollStreamItems) {
                val lastStreamIdx = scrollStreamItems.lastIndex
                val reachesBookEnd = scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
                val visItems = scrollListState.layoutInfo.visibleItemsInfo
                val activeStreamIdx = if (
                    reachesBookEnd &&
                    lastStreamIdx >= 0 &&
                    !scrollListState.canScrollForward &&
                    visItems.isNotEmpty() &&
                    visItems.last().index >= lastStreamIdx
                ) {
                    lastStreamIdx
                } else {
                    scrollListState.firstVisibleItemIndex
                }
                val visibleItem = scrollStreamItems.getOrNull(activeStreamIdx)
                if (visibleItem != null) {
                    scrollAnchorHolder.key = visibleItem.key
                    scrollAnchorHolder.offset = if (activeStreamIdx == scrollListState.firstVisibleItemIndex) {
                        scrollListState.firstVisibleItemScrollOffset
                    } else {
                        0
                    }
                    contentState.pendingTargetPage = visibleItem.pageIndexInChapter
                    if (visibleItem.chapterIndex != contentState.currentChapterIndex) {
                        contentState.currentChapterIndex = visibleItem.chapterIndex
                    }
                    if (!useDirectMangaScrollStream) {
                        val desiredStart = (visibleItem.chapterIndex - scrollBackBuffer).coerceAtLeast(0)
                        if (desiredStart < scrollWindowStartChapter) {
                            scrollWindowStartChapter = desiredStart
                        }
                    }
                }
            }
        }
    }

    // Keep anchor updated live during settled user scroll via snapshotFlow (ZERO composition reads / ZERO 144Hz recompositions!)
    val visibleScrollItem by remember(scrollStreamItems, chapterCount) {
        derivedStateOf {
            val lastStreamIdx = scrollStreamItems.lastIndex
            val reachesBookEnd = scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
            val visItems = scrollListState.layoutInfo.visibleItemsInfo
            val activeIdx = if (
                reachesBookEnd &&
                lastStreamIdx >= 0 &&
                !scrollListState.canScrollForward &&
                visItems.isNotEmpty() &&
                visItems.last().index >= lastStreamIdx
            ) {
                lastStreamIdx
            } else {
                scrollListState.firstVisibleItemIndex
            }
            scrollStreamItems.getOrNull(activeIdx)
        }
    }
    LaunchedEffect(
        style.readingFlow.isPaged,
        scrollStreamItems,
        chapterCount,
        appliedScrollStream,
        contentState.handledScrollJumpEpoch,
        contentState.externalJumpEpoch,
        contentState.pendingReflowTarget,
    ) {
        if (style.readingFlow.isPaged ||
            appliedScrollStream !== scrollStreamItems ||
            contentState.handledScrollJumpEpoch != contentState.externalJumpEpoch ||
            contentState.pendingReflowTarget != null
        ) {
            return@LaunchedEffect
        }
        val lastStreamIdx = scrollStreamItems.lastIndex
        val reachesBookEnd = scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
        snapshotFlow {
            val visItems = scrollListState.layoutInfo.visibleItemsInfo
            val atBottomEnd = reachesBookEnd &&
                lastStreamIdx >= 0 &&
                !scrollListState.canScrollForward &&
                visItems.isNotEmpty() &&
                visItems.last().index >= lastStreamIdx
            if (atBottomEnd) {
                lastStreamIdx to 0
            } else {
                scrollListState.firstVisibleItemIndex to scrollListState.firstVisibleItemScrollOffset
            }
        }.collect { (idx, off) ->
            val item = scrollStreamItems.getOrNull(idx)
            if (item != null) {
                scrollAnchorHolder.key = item.key
                scrollAnchorHolder.offset = off
            }
        }
    }

    // Sync target position cleanly when switching ReadingFlowMode (cover / slide / curl / scroll)
    var previousFlowMode by remember { mutableStateOf(style.readingFlow) }
    LaunchedEffect(style.readingFlow) {
        val prevFlow = previousFlowMode
        previousFlowMode = style.readingFlow
        if (prevFlow != style.readingFlow) {
            val prevUsedCurl = prevFlow == ReadingFlowMode.curl && !isMangaRtlActive && activeMangaSpreadSlots.isEmpty()
            if (useCurlStage && prevFlow.isPaged) {
                curlController.totalSlots = windowStateRef.value.slots.size.coerceAtLeast(1)
                curlController.snapToSlot(pagerState.currentPage)
            } else if (style.readingFlow.isPaged && prevUsedCurl) {
                pagerState.scrollToPage(curlController.currentSlot, 0f)
            }
        }
        if (style.readingFlow.isPaged && !useCurlStage && abs(pagerState.currentPageOffsetFraction) > 0.001f) {
            pagerState.scrollToPage(pagerState.currentPage, 0f)
        }
        if (prevFlow.isPaged != style.readingFlow.isPaged) {
            val prevUsedCurl = prevFlow == ReadingFlowMode.curl && !isMangaRtlActive && activeMangaSpreadSlots.isEmpty()
            val slotIdx = if (prevUsedCurl) curlController.currentSlot else pagerState.currentPage
            val slot = pagerWindowState.slots.getOrNull(slotIdx)
            val activeCh = if (!style.readingFlow.isPaged) {
                slot?.chapterIndex ?: contentState.currentChapterIndex
            } else {
                visibleScrollItem?.chapterIndex ?: contentState.currentChapterIndex
            }.coerceIn(0, chapterCount - 1)
            val chPages = chapterPagesMap[activeCh]
            val fallbackFlowSwitchPage = if (!style.readingFlow.isPaged) {
                slot?.takeIf { !it.isPlaceholder }?.pageIndexInChapter ?: contentState.pendingTargetPage
            } else {
                visibleScrollItem?.pageIndexInChapter ?: contentState.pendingTargetPage
            }
            val liveFlowAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == activeCh }
            val activePage = if (!chPages.isNullOrEmpty()) {
                resolveReflowTargetPageIndex(
                    pages = chPages,
                    liveAnchor = liveFlowAnchor,
                    chapterIndex = activeCh,
                    fallbackAnchorOffset = if (contentState.anchorChapterIndex == activeCh) contentState.anchorCharOffset else -1,
                    fallbackPageIndex = fallbackFlowSwitchPage,
                )
            } else {
                fallbackFlowSwitchPage
            }
            contentState.currentChapterIndex = activeCh
            contentState.pendingTargetPage = activePage.coerceAtLeast(0)
            contentState.externalJumpEpoch += 1
        }
    }

    val activePagerSlot = pagerWindowState.slots.getOrNull(activePagedSlotIdx)
    val displayChapterIndex = if (style.readingFlow.isPaged) {
        activePagerSlot?.chapterIndex ?: currentChapterIndex
    } else {
        visibleScrollItem?.chapterIndex ?: currentChapterIndex
    }
    val pageCount = if (style.readingFlow.isPaged) {
        if (activePagerSlot != null && !activePagerSlot.isPlaceholder) {
            activePagerSlot.pageCountInChapter.coerceAtLeast(1)
        } else {
            composedPages.size.coerceAtLeast(1)
        }
    } else {
        (visibleScrollItem?.pageCountInChapter ?: composedPages.size).coerceAtLeast(1)
    }
    val currentPageIndex = if (style.readingFlow.isPaged) {
        val rawPage = if (activePagerSlot != null && !activePagerSlot.isPlaceholder) {
            activePagerSlot.pageIndexInChapter
        } else {
            contentState.pendingTargetPage
        }
        rawPage.coerceIn(0, pageCount - 1)
    } else {
        (visibleScrollItem?.pageIndexInChapter ?: contentState.pendingTargetPage).coerceIn(0, pageCount - 1)
    }

    val displayChapterTitle = if (detectedImageBook && (contentState.bookStaticManga || canUseDirectMangaStream)) {
        val activeSpread = if (style.readingFlow.isPaged && activeMangaSpreadSlots.isNotEmpty()) {
            activeMangaSpreadSlots.getOrNull(activePagedSlotIdx)
        } else {
            null
        }
        if (activeSpread != null && activeSpread.isPaired) {
            val firstP = activeSpread.pageIndices.first() + 1
            val secondP = activeSpread.pageIndices.last() + 1
            "第 $firstP-$secondP / ${chapterCount.coerceAtLeast(1)} 页"
        } else {
            "第 ${displayChapterIndex + 1} / ${chapterCount.coerceAtLeast(1)} 页"
        }
    } else {
        val rawTitle = book.chapters.getOrNull(displayChapterIndex)?.title ?: book.title
        TraditionalSimplifiedConverter.convert(rawTitle, activeChineseScriptMode)
    }

    val isScrollAtBookEnd by remember(style.readingFlow.isPaged, chapterCount, scrollStreamItems) {
        derivedStateOf {
            !style.readingFlow.isPaged &&
                chapterCount > 0 &&
                scrollStreamItems.isNotEmpty() &&
                scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1 &&
                !scrollListState.canScrollForward
        }
    }

    val overallProgress = remember(
        displayChapterIndex,
        currentPageIndex,
        pageCount,
        chapterCount,
        isScrollAtBookEnd,
        book.chapters,
    ) {
        computeOverallReaderProgress(
            displayChapterIndex = displayChapterIndex,
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            chapterCount = chapterCount,
            isScrollAtBookEnd = isScrollAtBookEnd,
            chapters = book.chapters,
        )
    }

    // Persistent snapshotFlow observers for anchor capture & deferred progress reporting:
    // Never cancel/restart coroutines on every page flip or scroll-item crossing!
    val latestDisplayChapterForEffects = rememberUpdatedState(displayChapterIndex)
    val latestCurrentPageForEffects = rememberUpdatedState(currentPageIndex)
    val latestPageCountForEffects = rememberUpdatedState(pageCount)
    val latestOverallProgressForEffects = rememberUpdatedState(overallProgress)
    val latestComposedPagesForEffects = rememberUpdatedState(composedPages)
    val latestActivePagerSlotForEffects = rememberUpdatedState(activePagerSlot)
    val latestVisibleScrollItemForEffects = rememberUpdatedState(visibleScrollItem)
    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)

    LaunchedEffect(book.id, style.readingFlow, useCurlStage, paginationSignature) {
        snapshotFlow {
            val settled = if (style.readingFlow.isPaged) {
                !pagerState.isScrollInProgress &&
                    (!useCurlStage || !curlController.isCurling) &&
                    contentState.handledJumpEpoch == contentState.externalJumpEpoch
            } else {
                !scrollListState.isScrollInProgress && contentState.handledScrollJumpEpoch == contentState.externalJumpEpoch
            }
            val ch = latestDisplayChapterForEffects.value
            val pg = latestCurrentPageForEffects.value
            val upToDate = chapterPaginatedSigMap[ch]?.startsWith(paginationSignature) == true
            if (settled && upToDate && contentState.pendingReflowTarget == null) {
                val pageObj = if (style.readingFlow.isPaged) {
                    latestActivePagerSlotForEffects.value?.takeIf { !it.isPlaceholder }?.page
                } else {
                    (latestVisibleScrollItemForEffects.value as? ScrollStreamItem.PageBlock)?.page
                } ?: chapterPagesMap[ch]?.getOrNull(pg)
                if (pageObj != null) ch to pageObj.startCharOffset else null
            } else {
                null
            }
        }.distinctUntilChanged().collect { anchor ->
            if (anchor != null) {
                contentState.anchorChapterIndex = anchor.first
                contentState.anchorCharOffset = anchor.second
            }
        }
    }

    // Immediately persist explicit user chapter jumps (TOC / page-wheel / chapter-step) so exiting Reader
    // right after jumping to a new chapter NEVER loses the newly selected chapter on Detail or Home!
    LaunchedEffect(book.id, contentState.externalJumpEpoch) {
        if (contentState.externalJumpEpoch > 1 && !suspendLoading) {
            val targetCh = contentState.currentChapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
            val targetPg = contentState.pendingTargetPage.coerceAtLeast(0)
            val knownPages = chapterPagesMap[targetCh]?.size?.coerceAtLeast(1) ?: 1
            val safePg = targetPg.coerceIn(0, knownPages - 1)
            latestOnProgressChanged(targetCh, safePg, knownPages, -1.0)
        }
    }

    // Report reading progress once scroll/curl settles (eliminates mid-swipe ViewModel StateFlow recomposition churn
    // and avoids bogus intermediate chapter/page reports while an external jump, style reflow, or source recovery is pending)
    val latestSuspendLoadingForEffects = rememberUpdatedState(suspendLoading)
    val latestCurrentBlocksEmptyForEffects = rememberUpdatedState(currentBlocks.isEmpty() && !detectedImageBook)
    LaunchedEffect(book.id, style.readingFlow, useCurlStage) {
        snapshotFlow {
            if (latestSuspendLoadingForEffects.value) return@snapshotFlow null
            if (latestCurrentBlocksEmptyForEffects.value) return@snapshotFlow null
            if (latestComposedPagesForEffects.value.isEmpty()) return@snapshotFlow null
            if (contentState.pendingReflowTarget != null) return@snapshotFlow null
            val settled = if (style.readingFlow.isPaged) {
                !pagerState.isScrollInProgress &&
                    (!useCurlStage || !curlController.isCurling) &&
                    contentState.handledJumpEpoch == contentState.externalJumpEpoch
            } else {
                !scrollListState.isScrollInProgress && contentState.handledScrollJumpEpoch == contentState.externalJumpEpoch
            }
            if (!settled) return@snapshotFlow null
            ReaderProgressReportSnapshot(
                chapterIndex = latestDisplayChapterForEffects.value,
                pageIndex = latestCurrentPageForEffects.value,
                pageCount = latestPageCountForEffects.value,
                overallProgress = latestOverallProgressForEffects.value,
            )
        }.distinctUntilChanged().collect { snap ->
            if (snap != null) {
                latestOnProgressChanged(snap.chapterIndex, snap.pageIndex, snap.pageCount, snap.overallProgress)
            }
        }
    }

    val programmaticTurnCountState = remember(book.id) { mutableIntStateOf(0) }
    var activeTurnTargetSlot by remember(book.id) { mutableIntStateOf(-1) }

    fun goToPreviousPageOrChapter(tapYRatio: Float = 0.78f) {
        if (useCurlStage) {
            curlController.animateTurn(forward = false, tapYRatio = tapYRatio)
            return
        }
        if (style.readingFlow.isPaged || isVerticalTextActive) {
            val baseSlot = if (programmaticTurnCountState.intValue > 0 && activeTurnTargetSlot >= 0) {
                activeTurnTargetSlot
            } else {
                pagerState.currentPage
            }
            val prevSlot = baseSlot - 1
            if (prevSlot >= 0) {
                activeTurnTargetSlot = prevSlot
                scope.launch {
                    programmaticTurnCountState.intValue += 1
                    try {
                        pagerState.animateScrollToPage(
                            page = prevSlot,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 460f,
                            ),
                        )
                    } finally {
                        programmaticTurnCountState.intValue = (programmaticTurnCountState.intValue - 1).coerceAtLeast(0)
                        if (programmaticTurnCountState.intValue == 0) activeTurnTargetSlot = -1
                    }
                }
            } else if (contentState.currentChapterIndex > 0) {
                contentState.requestExternalJump(contentState.currentChapterIndex - 1, 99999)
            }
        } else {
            scope.launch {
                val stepPx = contentHeightPx * 0.84f
                if (scrollListState.canScrollBackward) {
                    programmaticTurnCountState.intValue += 1
                    try {
                        scrollListState.animateScrollBy(
                            value = -stepPx,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 420f,
                            ),
                        )
                    } finally {
                        programmaticTurnCountState.intValue = (programmaticTurnCountState.intValue - 1).coerceAtLeast(0)
                    }
                } else if (contentState.currentChapterIndex > 0) {
                    contentState.requestExternalJump(contentState.currentChapterIndex - 1, 99999)
                }
            }
        }
    }

    fun goToNextPageOrChapter(tapYRatio: Float = 0.78f) {
        if (useCurlStage) {
            curlController.animateTurn(forward = true, tapYRatio = tapYRatio)
            return
        }
        if (style.readingFlow.isPaged || isVerticalTextActive) {
            val totalWindowSlots = pagerWindowState.slots.size
            val baseSlot = if (programmaticTurnCountState.intValue > 0 && activeTurnTargetSlot >= 0) {
                activeTurnTargetSlot
            } else {
                pagerState.currentPage
            }
            val nextSlot = baseSlot + 1
            if (nextSlot < totalWindowSlots) {
                activeTurnTargetSlot = nextSlot
                scope.launch {
                    programmaticTurnCountState.intValue += 1
                    try {
                        pagerState.animateScrollToPage(
                            page = nextSlot,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 460f,
                            ),
                        )
                    } finally {
                        programmaticTurnCountState.intValue = (programmaticTurnCountState.intValue - 1).coerceAtLeast(0)
                        if (programmaticTurnCountState.intValue == 0) activeTurnTargetSlot = -1
                    }
                }
            } else if (contentState.currentChapterIndex < chapterCount - 1) {
                contentState.requestExternalJump(contentState.currentChapterIndex + 1, 0)
            }
        } else {
            scope.launch {
                val stepPx = contentHeightPx * 0.84f
                if (scrollListState.canScrollForward) {
                    programmaticTurnCountState.intValue += 1
                    try {
                        scrollListState.animateScrollBy(
                            value = stepPx,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 420f,
                            ),
                        )
                    } finally {
                        programmaticTurnCountState.intValue = (programmaticTurnCountState.intValue - 1).coerceAtLeast(0)
                    }
                } else if (contentState.currentChapterIndex < chapterCount - 1) {
                    contentState.requestExternalJump(contentState.currentChapterIndex + 1, 0)
                }
            }
        }
    }

    fun recordJumpOriginIfNeeded() {
        if (contentState.previousJumpOrigin == null) {
            contentState.previousJumpOrigin = displayChapterIndex to currentPageIndex
        }
    }

    fun requestAnchorJump(
        targetChapter: Int,
        targetCharOffset: Int,
        fallbackPage: Int = 0,
        targetImageSrc: String? = null,
        recordOrigin: Boolean = true,
    ) {
        if (recordOrigin) {
            recordJumpOriginIfNeeded()
        }
        val clamped = targetChapter.coerceIn(0, chapterCount - 1)
        val cachedPages = chapterPagesMap[clamped]
        val sigReady = chapterPaginatedSigMap[clamped]?.startsWith(paginationSignature) == true
        if (!cachedPages.isNullOrEmpty() && sigReady) {
            val resolvedPage = resolvePageIndexForAnchor(
                pages = cachedPages,
                charOffset = targetCharOffset,
                fallbackPage = fallbackPage,
                targetImageSrc = targetImageSrc,
            )
            contentState.requestExternalJump(clamped, resolvedPage)
            if (targetCharOffset >= 0) {
                contentState.anchorCharOffset = targetCharOffset
            }
        } else {
            contentState.pendingAnchorJump = PendingAnchorJump(
                chapterIndex = clamped,
                charOffset = targetCharOffset,
                fallbackPage = fallbackPage.coerceAtLeast(0),
                targetImageSrc = targetImageSrc,
            )
            contentState.currentChapterIndex = clamped
            contentState.pendingTargetPage = fallbackPage.coerceAtLeast(0)
            contentState.anchorChapterIndex = clamped
            contentState.anchorCharOffset = targetCharOffset
            contentState.pendingReflowTarget = null
            contentState.externalJumpEpoch += 1
        }
    }

    fun jumpToBookmark(bm: BookBookmark) {
        requestAnchorJump(
            targetChapter = bm.chapterIndex,
            targetCharOffset = bm.charOffset,
            fallbackPage = bm.page,
            recordOrigin = true,
        )
    }

    val returnToPositionLabel = remember(contentState.previousJumpOrigin, displayChapterIndex, currentPageIndex, detectedImageBook) {
        val origin = contentState.previousJumpOrigin ?: return@remember null
        if (origin.first == displayChapterIndex && origin.second == currentPageIndex) {
            null
        } else if (detectedImageBook) {
            "回到第 ${origin.first + 1} 页"
        } else if (origin.first == displayChapterIndex) {
            "回到第 ${origin.second + 1} 页"
        } else {
            "回到第 ${origin.first + 1} 章 · 第 ${origin.second + 1} 页"
        }
    }

    val currentActivePageObj: ComposedPage? = if (style.readingFlow.isPaged) {
        activePagerSlot?.page ?: composedPages.getOrNull(currentPageIndex)
    } else {
        (visibleScrollItem as? ScrollStreamItem.PageBlock)?.page ?: composedPages.getOrNull(currentPageIndex)
    }
    if (currentActivePageObj != null &&
        displayChapterIndex == currentChapterIndex &&
        contentState.handledJumpEpoch == contentState.externalJumpEpoch &&
        contentState.pendingReflowTarget == null
    ) {
        val isImageOnly = currentActivePageObj.elements.isNotEmpty() &&
            currentActivePageObj.elements.all { it is PageElement.ImageSlice }
        val startsWithImage = currentActivePageObj.elements.firstOrNull() is PageElement.ImageSlice
        val leadImageSrc = currentActivePageObj.elements
            .filterIsInstance<PageElement.ImageSlice>()
            .firstOrNull()
            ?.imageSrc
        liveActivePageAnchorRef[0] = ReaderLivePageAnchor(
            chapterIndex = displayChapterIndex,
            pageIndexInChapter = currentPageIndex,
            startCharOffset = currentActivePageObj.startCharOffset,
            leadImageSrc = leadImageSrc,
            isImageOnlyPage = isImageOnly,
            startsWithImage = startsWithImage,
        )
    }

    val actionsHolder = remember(book.id) { ReaderPaginationActionsHolder() }
    actionsHolder.goToPreviousPageOrChapter = { tapY -> goToPreviousPageOrChapter(tapY) }
    actionsHolder.goToNextPageOrChapter = { tapY -> goToNextPageOrChapter(tapY) }
    actionsHolder.recordJumpOriginIfNeeded = { recordJumpOriginIfNeeded() }
    actionsHolder.requestAnchorJump = { ch, off, fb, img, rec -> requestAnchorJump(ch, off, fb, img, rec) }
    actionsHolder.jumpToBookmark = { bm -> jumpToBookmark(bm) }

    // Dedicated sliding-window concurrent comic prefetcher (`BookFormat.webComic`):
    // Keeps [page..page+3, page-1] GPU-decoded hot in ReaderImageCache and [page+4..page+5]
    // concurrently downloaded/unscrambled via HTTP/2 + pooled QuickJS unscramble workers,
    // cancelling stale windows immediately on seekbar scrub or episode jump.
    val latestWebComicPageIndex by rememberUpdatedState(currentPageIndex)
    LaunchedEffect(
        book.id,
        book.format,
        currentChapterIndex,
        immersiveReady,
        isClosing,
        suspendLoading,
        bypassForCustomViewport,
    ) {
        if (book.format != com.squartor.reader.model.BookFormat.webComic ||
            !immersiveReady ||
            isClosing ||
            suspendLoading ||
            bypassForCustomViewport
        ) {
            return@LaunchedEffect
        }
        val concurrency = Semaphore(4)
        snapshotFlow {
            val pageIdx = latestWebComicPageIndex
            val blocks = chapterBlocksMap[currentChapterIndex]
            pageIdx to (blocks?.size ?: 0)
        }.distinctUntilChanged().collectLatest { (pageIdx, blockCount) ->
            if (blockCount <= 0) return@collectLatest
            val blocks = chapterBlocksMap[currentChapterIndex] ?: return@collectLatest
            val allSrcs = blocks.mapNotNull { b ->
                b.imageSrc?.takeIf { it.isNotBlank() }
                    ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
            }
            if (allSrcs.isEmpty()) return@collectLatest
            val nearIndices = buildList {
                for (offset in listOf(0, 1, 2, 3, -1)) {
                    val idx = pageIdx + offset
                    if (idx in allSrcs.indices) add(idx)
                }
            }
            val farIndices = buildList {
                for (offset in listOf(4, 5)) {
                    val idx = pageIdx + offset
                    if (idx in allSrcs.indices) add(idx)
                }
            }
            coroutineScope {
                val jobs = ArrayList<Deferred<Unit>>(nearIndices.size + farIndices.size)
                for (idx in nearIndices) {
                    val src = allSrcs[idx]
                    if (ReaderImageCache.getBitmap(src) != null) continue
                    jobs.add(
                        async(Dispatchers.IO) {
                            concurrency.withPermit {
                                decodeReaderImageBitmap(src, latestLoadImageBytes)
                                Unit
                            }
                        },
                    )
                }
                for (idx in farIndices) {
                    val src = allSrcs[idx]
                    if (ReaderImageCache.getBitmap(src) != null ||
                        com.squartor.reader.comic.WebComicStreamEngine.peekCachedComicPageFile(src) != null
                    ) {
                        continue
                    }
                    jobs.add(
                        async(Dispatchers.IO) {
                            concurrency.withPermit {
                                com.squartor.reader.comic.WebComicStreamEngine.resolveComicPageForDisplay(src)
                                Unit
                            }
                        },
                    )
                }
                jobs.awaitAll()
            }
            val nextCh = currentChapterIndex + 1
            if (nextCh < chapterCount && pageIdx >= (allSrcs.size - 4).coerceAtLeast(0)) {
                val nextBlocks = chapterBlocksMap[nextCh] ?: withContext(Dispatchers.IO) {
                    ReaderPreloadCache.getBlocks(book.id, nextCh)
                        ?: latestLoadChapterBlocks(book, nextCh).also { loaded ->
                            if (loaded.isNotEmpty() && !com.squartor.reader.novel.WebNovelStreamEngine.isTransientLoadError(loaded)) {
                                ReaderPreloadCache.putBlocks(book.id, nextCh, loaded)
                            }
                        }
                }.also { loaded ->
                    if (loaded.isNotEmpty()) contentState.recordChapterBlocks(nextCh, loaded)
                }
                val nextSrcs = nextBlocks.mapNotNull { b ->
                    b.imageSrc?.takeIf { it.isNotBlank() }
                        ?: if (b.kind.equals("image", ignoreCase = true)) b.text.takeIf { it.isNotBlank() } else null
                }.take(3)
                if (nextSrcs.isNotEmpty()) {
                    coroutineScope {
                        nextSrcs.map { src ->
                            async(Dispatchers.IO) {
                                concurrency.withPermit {
                                    if (ReaderImageCache.getBitmap(src) == null) {
                                        decodeReaderImageBitmap(src, latestLoadImageBytes)
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }
            }
        }
    }

    return ReaderPaginationRuntime(
        paginationSignature = paginationSignature,
        currentChapterImgVer = currentChapterImgVer,
        currentTargetSignature = currentTargetSignature,
        chapterPagesMap = chapterPagesMap,
        chapterPaginatedSigMap = chapterPaginatedSigMap,
        composedPages = composedPages,
        canUseDirectMangaStream = canUseDirectMangaStream,
        isMangaRtlActive = isMangaRtlActive,
        activeMangaSpreadSlots = activeMangaSpreadSlots,
        useCurlStage = useCurlStage,
        pagerWindowState = pagerWindowState,
        pagerState = pagerState,
        scrollListState = scrollListState,
        curlController = curlController,
        activePagedSlotIdx = activePagedSlotIdx,
        activePagerSlot = activePagerSlot,
        scrollStreamItems = scrollStreamItems,
        visibleScrollItem = visibleScrollItem,
        displayChapterIndex = displayChapterIndex,
        pageCount = pageCount,
        currentPageIndex = currentPageIndex,
        displayChapterTitle = displayChapterTitle,
        currentActivePageObj = currentActivePageObj,
        overallProgress = overallProgress,
        returnToPositionLabel = returnToPositionLabel,
        programmaticTurnCountState = programmaticTurnCountState,
        actions = actionsHolder,
    )
}

internal data class ReaderLivePageAnchor(
    val chapterIndex: Int,
    val pageIndexInChapter: Int,
    val startCharOffset: Int,
    val leadImageSrc: String?,
    val isImageOnlyPage: Boolean,
    val startsWithImage: Boolean = false,
)

/**
 * Resolves the target page index after background image decoding / style reflow without
 * teleporting image-only or image-leading pages (such as light novel illustration galleries or
 * mixed illustration + caption pages sharing an identical `startCharOffset` with the preceding
 * text page) back to an earlier page.
 */
internal fun resolveReflowTargetPageIndex(
    pages: List<ComposedPage>,
    liveAnchor: ReaderLivePageAnchor?,
    chapterIndex: Int,
    fallbackAnchorOffset: Int,
    fallbackPageIndex: Int,
): Int {
    if (pages.isEmpty()) return 0
    val matchingAnchor = liveAnchor?.takeIf { it.chapterIndex == chapterIndex }
    if (matchingAnchor != null && (matchingAnchor.isImageOnlyPage || matchingAnchor.startsWithImage)) {
        val targetSrc = matchingAnchor.leadImageSrc
        if (!targetSrc.isNullOrBlank()) {
            val matchedIdx = pages.indexOfFirst { page ->
                page.elements.any { it is PageElement.ImageSlice && it.imageSrc == targetSrc }
            }
            if (matchedIdx >= 0) return matchedIdx
        }
        if (matchingAnchor.isImageOnlyPage) {
            return matchingAnchor.pageIndexInChapter.coerceIn(0, pages.lastIndex)
        }
    }
    val allPureImagePages = pages.all { p ->
        p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice }
    }
    if (allPureImagePages) {
        val keep = matchingAnchor?.pageIndexInChapter ?: fallbackPageIndex
        return keep.coerceIn(0, pages.lastIndex)
    }
    val effectiveOffset = matchingAnchor?.startCharOffset?.takeIf { it >= 0 } ?: fallbackAnchorOffset
    if (effectiveOffset >= 0) {
        return NativeStaticLayoutPager.findPageIndexForCharOffset(pages, effectiveOffset)
            .coerceIn(0, pages.lastIndex)
    }
    val keep = matchingAnchor?.pageIndexInChapter ?: fallbackPageIndex
    return keep.coerceIn(0, pages.lastIndex)
}
