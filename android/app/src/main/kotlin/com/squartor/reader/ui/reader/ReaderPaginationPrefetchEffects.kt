package com.squartor.reader.ui.reader

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import kotlin.math.abs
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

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
    val directMangaScrollItemLookup: ((Int) -> ScrollStreamItem)? = null,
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

@Composable
internal fun ReaderChapterAndBitmapLookaheadEffect(
    book: BookEntry,
    style: ReadingStyle,
    context: Context,
    contentState: ReaderBookContentState,
    chapterCount: Int,
    currentChapterIndex: Int,
    detectedImageBook: Boolean,
    activeChineseScriptMode: ChineseScriptConversionMode,
    scrollLookaheadAnchorChapter: Int,
    paginationSignature: String,
    footnoteAccentArgb: Int,
    immersiveReady: Boolean,
    isClosing: Boolean,
    suspendLoading: Boolean,
    bypassForCustomViewport: Boolean,
    contentWidthPx: Int,
    contentHeightPx: Int,
    density: Float,
    textArgb: Int,
    chapterBlocksMap: SnapshotStateMap<Int, List<ReaderBlockItem>>,
    chapterImageVersions: SnapshotStateMap<Int, Int>,
    chapterPagesMap: SnapshotStateMap<Int, List<ComposedPage>>,
    chapterPaginatedSigMap: SnapshotStateMap<Int, String>,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    loadImageBytes: suspend (String) -> ByteArray?,
) {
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
    val latestMangaEnhancePreset by rememberUpdatedState(style.mangaEnhancePreset)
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
                latestMangaEnhancePreset.hashCode(),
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
                val isWebComicBook = book.format == BookFormat.webComic
                val isWebNovelBook = book.format == BookFormat.webNovel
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
                    // Restrict GPU super-res pre-baking to immediate neighbors [center-1..center+2]
                    // (~24MB << 64MB LRU) so prefetch can never LRU-thrash or spin on failed pages.
                    val activeEnhancePreset = MangaEnhancePreset.fromStorageKey(latestMangaEnhancePreset)
                    val shouldPrebakeEnhanceHere = isManga &&
                        activeEnhancePreset != MangaEnhancePreset.Off &&
                        !MangaHardwareEnhancer.isRobolectric() &&
                        adj in (center - 1)..(center + 2)
                    val missingImgs = if (adj in bitmapPrefetchSet) {
                        candidateSrcs.filter { src ->
                            val bmp = ReaderImageCache.getBitmap(src)
                            if (bmp == null) {
                                true
                            } else if (shouldPrebakeEnhanceHere) {
                                val enhanceKey = buildEnhancedMangaCacheKey(src, activeEnhancePreset, bmp.width, bmp.height)
                                !MangaHardwareEnhancer.isCachedOrFailed(enhanceKey)
                            } else {
                                false
                            }
                        }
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
                            if (decoded != null && isManga && adj in (center - 1)..(center + 2)) {
                                MangaHardwareEnhancer.prebakeIfEnabled(
                                    sourceKey = src,
                                    sourceBitmap = decoded,
                                    presetStorageKey = latestMangaEnhancePreset,
                                    density = density,
                                )
                            }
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

                // Only bump chapterImageVersions if this chapter was ALREADY paginated with an older
                // aspect ratio; for first-time prefetch we paginate right below using the freshly
                // cached dimensions (preserving adjImgVer == 0 so ReaderPreloadCache.putPages hits!).
                if (decodedAnyNewRatio && chapterPagesMap[adj] != null) {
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
}

@Composable
internal fun ReaderWebComicPrefetchEffect(
    book: BookEntry,
    style: ReadingStyle,
    contentState: ReaderBookContentState,
    chapterCount: Int,
    currentChapterIndex: Int,
    currentPageIndex: Int,
    immersiveReady: Boolean,
    isClosing: Boolean,
    suspendLoading: Boolean,
    bypassForCustomViewport: Boolean,
    chapterBlocksMap: SnapshotStateMap<Int, List<ReaderBlockItem>>,
    chapterImageVersions: SnapshotStateMap<Int, Int>,
    loadChapterBlocks: suspend (BookEntry, Int) -> List<ReaderBlockItem>,
    loadImageBytes: suspend (String) -> ByteArray?,
) {
    // Dedicated sliding-window concurrent comic prefetcher (`BookFormat.webComic`):
    // Keeps [page..page+3, page-1] GPU-decoded hot in ReaderImageCache and [page+4..page+5]
    // concurrently downloaded/unscrambled via HTTP/2 + pooled QuickJS unscramble workers,
    // cancelling stale windows immediately on seekbar scrub or episode jump.
    val latestWebComicPageIndex by rememberUpdatedState(currentPageIndex)
    val latestLoadChapterBlocks by rememberUpdatedState(loadChapterBlocks)
    val latestLoadImageBytes by rememberUpdatedState(loadImageBytes)
    val latestWebComicEnhancePreset by rememberUpdatedState(style.mangaEnhancePreset)
    val webComicDensity = androidx.compose.ui.platform.LocalDensity.current.density
    LaunchedEffect(
        book.id,
        book.format,
        currentChapterIndex,
        immersiveReady,
        isClosing,
        suspendLoading,
        bypassForCustomViewport,
    ) {
        if (book.format != BookFormat.webComic ||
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
            val discoveredNewScrollDims = java.util.concurrent.atomic.AtomicBoolean(false)
            coroutineScope {
                val jobs = ArrayList<Deferred<Unit>>(nearIndices.size + farIndices.size)
                val targetChapter = currentChapterIndex
                for (idx in nearIndices) {
                    val src = allSrcs[idx]
                    if (ReaderImageCache.getBitmap(src) != null) continue
                    jobs.add(
                        async(Dispatchers.IO) {
                            concurrency.withPermit {
                                val prevDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                                val decoded = decodeReaderImageBitmap(src, latestLoadImageBytes)
                                if (decoded != null) {
                                    MangaHardwareEnhancer.prebakeIfEnabled(
                                        sourceKey = src,
                                        sourceBitmap = decoded,
                                        presetStorageKey = latestWebComicEnhancePreset,
                                        density = webComicDensity,
                                    )
                                }
                                if (decoded != null && !style.readingFlow.isPaged) {
                                    // Batch aspect-ratio updates across the whole sliding window so
                                    // Scroll mode triggers AT MOST 1 chapter re-pagination per batch
                                    // instead of 5 back-to-back full-chapter rebuilds mid-fling.
                                    val newDims = NativeStaticLayoutPager.getCachedImageDimensions(src)
                                    if (prevDims == null || newDims != prevDims) {
                                        discoveredNewScrollDims.set(true)
                                    }
                                }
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
                if (!style.readingFlow.isPaged && discoveredNewScrollDims.get()) {
                    chapterImageVersions[targetChapter] = (chapterImageVersions[targetChapter] ?: 0) + 1
                }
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
                                        val decoded = decodeReaderImageBitmap(src, latestLoadImageBytes)
                                        if (decoded != null) {
                                            MangaHardwareEnhancer.prebakeIfEnabled(
                                                sourceKey = src,
                                                sourceBitmap = decoded,
                                                presetStorageKey = latestWebComicEnhancePreset,
                                                density = webComicDensity,
                                            )
                                        }
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }
            }
        }
    }
}
