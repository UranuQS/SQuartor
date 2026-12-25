package com.squartor.reader.ui.reader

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
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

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
    val useCornerPills: Boolean = false,
)

/**
 * Pure JVM-testable bottom footer atmospheric fade spec:
 * - Novel scroll mode keeps its original opaque paper fade (`12.dp`, `0.88f -> 1.0f`) untouched.
 * - Manga scroll mode removes the full-width bottom scrim completely (`hasBackdrop = false`) and
 *   uses twin compact translucent corner micro-pills (`useCornerPills = true`) so manga pages stay
 *   100% unobstructed edge-to-edge while clock/chapter ink stays crisp on white, dark, and halftone art.
 */
internal fun resolveReaderScrollFooterFadeSpec(
    isScrollMode: Boolean,
    isMangaMode: Boolean,
    @Suppress("UNUSED_PARAMETER") isPaperDark: Boolean,
): ReaderScrollFooterFadeSpec {
    if (!isScrollMode) {
        return ReaderScrollFooterFadeSpec(
            hasBackdrop = false,
            topFadePaddingDp = 0f,
            midStopAlpha = 0f,
            bottomStopAlpha = 0f,
            useLegibleTextShadow = false,
            useCornerPills = false,
        )
    }
    if (!isMangaMode) {
        return ReaderScrollFooterFadeSpec(
            hasBackdrop = true,
            topFadePaddingDp = 12f,
            midStopAlpha = 0.88f,
            bottomStopAlpha = 1.0f,
            useLegibleTextShadow = false,
            useCornerPills = false,
        )
    }
    return ReaderScrollFooterFadeSpec(
        hasBackdrop = false,
        topFadePaddingDp = 0f,
        midStopAlpha = 0f,
        bottomStopAlpha = 0f,
        useLegibleTextShadow = false,
        useCornerPills = true,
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

internal fun buildSingleDirectMangaScrollStreamItem(
    chapterIndex: Int,
    pages: List<ComposedPage>?,
    isChapterPaginated: Boolean,
    contentWidthPx: Int,
    contentHeightPx: Int,
    density: Float,
    defaultAspect: Float = 0.72f,
    cachedChapterHeights: MutableMap<Int, Int>? = null,
    aspectRatioProvider: ((String) -> Float)? = null,
    onLearnedAspect: ((Float) -> Unit)? = null,
): ScrollStreamItem {
    val minHeightPx = (64f * density).roundToInt().coerceAtLeast(1)
    val safeDefaultAspect = defaultAspect.coerceIn(0.06f, 6.0f)
    val defaultPlaceholderHeightPx = (contentWidthPx.toFloat() / safeDefaultAspect)
        .roundToInt()
        .coerceAtLeast(minHeightPx)
    if (pages == null) {
        return ScrollStreamItem.MangaPlaceholder(
            chapterIndex = chapterIndex,
            naturalHeightPx = cachedChapterHeights?.get(chapterIndex) ?: defaultPlaceholderHeightPx,
        )
    }
    if (pages.isEmpty()) {
        val h = if (isChapterPaginated) 0 else (cachedChapterHeights?.get(chapterIndex) ?: defaultPlaceholderHeightPx)
        return ScrollStreamItem.MangaPlaceholder(chapterIndex = chapterIndex, naturalHeightPx = h)
    }
    val resolveAspect: (String) -> Float = aspectRatioProvider ?: { src ->
        val resolved = NativeStaticLayoutPager.getCachedImageDimensions(src)
            ?.takeIf { it.first > 0 && it.second > 0 }
            ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
            ?: NativeStaticLayoutPager.getCachedAspectRatio(src)
            ?: ReaderImageCache.getBitmap(src)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
            }
        if (resolved != null) {
            onLearnedAspect?.invoke(resolved)
            resolved
        } else {
            safeDefaultAspect
        }
    }
    val p = pages.first()
    return if (p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice }) {
        var cursorY = 0f
        val stitchedElements = ArrayList<PageElement>(p.elements.size)
        for (el in p.elements) {
            if (el is PageElement.ImageSlice) {
                val aspect = resolveAspect(el.imageSrc).coerceIn(0.06f, 6.0f)
                val imgHeightPx = (contentWidthPx.toFloat() / aspect)
                    .roundToInt()
                    .coerceAtLeast(minHeightPx)
                    .toFloat()
                stitchedElements.add(el.copy(yOffset = cursorY, height = imgHeightPx))
                cursorY += imgHeightPx
            }
        }
        val naturalPx = cursorY.roundToInt().coerceAtLeast(minHeightPx)
        cachedChapterHeights?.set(chapterIndex, naturalPx)
        ScrollStreamItem.PageBlock(
            chapterIndex = chapterIndex,
            pageIndexInChapter = 0,
            pageCountInChapter = 1,
            page = p.copy(elements = stitchedElements),
            naturalHeightPx = naturalPx,
        )
    } else {
        val maxBottom = p.elements.maxOfOrNull { it.yOffset + it.height } ?: contentHeightPx.toFloat()
        val naturalPx = maxBottom.roundToInt().coerceIn(minHeightPx, contentHeightPx.coerceAtLeast(minHeightPx))
        cachedChapterHeights?.set(chapterIndex, naturalPx)
        ScrollStreamItem.PageBlock(
            chapterIndex = chapterIndex,
            pageIndexInChapter = 0,
            pageCountInChapter = 1,
            page = p,
            naturalHeightPx = naturalPx,
        )
    }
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
    var learnedAspect: Float? = null
    if (aspectRatioProvider == null) {
        outer@ for (ch in 0 until chapterCount) {
            val pages = chapterPagesLookup(ch) ?: continue
            for (p in pages) {
                for (el in p.elements) {
                    if (el is PageElement.ImageSlice) {
                        val cached = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                            ?.takeIf { it.first > 0 && it.second > 0 }
                            ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
                            ?: NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                            ?: ReaderImageCache.getBitmap(el.imageSrc)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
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
    val defaultAspect = (learnedAspect ?: 0.72f).coerceIn(0.06f, 6.0f)
    val out = ArrayList<ScrollStreamItem>(chapterCount)
    for (ch in 0 until chapterCount) {
        out.add(
            buildSingleDirectMangaScrollStreamItem(
                chapterIndex = ch,
                pages = chapterPagesLookup(ch),
                isChapterPaginated = isChapterPaginated(ch),
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx,
                density = density,
                defaultAspect = defaultAspect,
                cachedChapterHeights = cachedChapterHeights,
                aspectRatioProvider = aspectRatioProvider,
            ),
        )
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
                        val cached = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                            ?.takeIf { it.first > 0 && it.second > 0 }
                            ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
                            ?: NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                            ?: ReaderImageCache.getBitmap(el.imageSrc)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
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
        NativeStaticLayoutPager.getCachedImageDimensions(src)
            ?.takeIf { it.first > 0 && it.second > 0 }
            ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
            ?: NativeStaticLayoutPager.getCachedAspectRatio(src)
            ?: ReaderImageCache.getBitmap(src)?.takeIf { it.width > 0 && it.height > 0 }?.let {
                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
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
                        val aspect = resolveAspect(el.imageSrc).coerceIn(0.06f, 6.0f)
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
    val isPagedModeProvider: () -> Boolean = { false },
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
        val pagedNow = isPagedModeProvider()
        chapterBlocksMap.forEach { (chIdx, blocks) ->
            val hasImg = blocks.any { b ->
                b.imageSrc == src || (b.kind.equals("image", ignoreCase = true) && b.text == src)
            }
            if (hasImg) {
                // In Paged mode, pure-image chapters (manga/webcomic) render each image directly inside
                // its viewport slot; skipping redundant chapter re-pagination prevents mid-flip reloads.
                val isPureImageChapter = blocks.isNotEmpty() && blocks.all { b ->
                    b.kind.equals("image", ignoreCase = true) || !b.imageSrc.isNullOrBlank()
                }
                if (!(pagedNow && isPureImageChapter)) {
                    chapterImageVersions[chIdx] = (chapterImageVersions[chIdx] ?: 0) + 1
                }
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

    val latestIsPagedMode = rememberUpdatedState(style.readingFlow.isPaged)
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
        isPagedModeProvider = { latestIsPagedMode.value },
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
