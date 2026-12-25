package com.squartor.reader.ui.reader

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.squartor.reader.data.ChineseScriptConversionMode
import com.squartor.reader.data.ReaderTtsController
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    val chapterBaseSigMap = remember(book.id) {
        mutableStateMapOf<Int, String>().apply {
            for (chKey in chapterPagesMap.keys) {
                put(chKey, paginationSignature)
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
    // Pinned reflow anchor prevents "floor-ratchet" backward drift across repeated layout switches
    // (e.g. toggling verticalWriting ON/OFF, or tweaking fontSize/margins back and forth):
    // captured on the first style reflow and preserved until the user actually flips/scrolls/jumps.
    val pinnedReflowAnchorRef = remember(book.id) { arrayOfNulls<ReaderLivePageAnchor>(1) }
    val reflowSnappingRef = remember(book.id) { booleanArrayOf(false) }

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
            chapterBaseSigMap.clear()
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
            chapterBaseSigMap.remove(key)
        }

        if (currentBlocksLoaded && chapterPaginatedSigMap[currentChapterIndex] != currentTargetSignature) {
            val prevPagesForChapter = chapterPagesMap[currentChapterIndex]
            val hadPagesBefore = prevPagesForChapter != null
            val prevPagesSize = prevPagesForChapter?.size ?: 0
            val isImageOnlyRepagination = hadPagesBefore && chapterBaseSigMap[currentChapterIndex] == paginationSignature
            val liveAnchor = liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == currentChapterIndex }
            val pinnedAnchorAtStart = pinnedReflowAnchorRef[0]?.takeIf { it.chapterIndex == currentChapterIndex }
            val liveAnchorOffset = liveAnchor?.startCharOffset?.takeIf { it >= 0 }
            val effectiveAnchorOffset = pinnedAnchorAtStart?.startCharOffset?.takeIf { it >= 0 }
                ?: liveAnchorOffset
                ?: if (contentState.anchorChapterIndex == currentChapterIndex) contentState.anchorCharOffset else -1
            val isReflow = hadPagesBefore && (pinnedAnchorAtStart != null || liveAnchor != null || effectiveAnchorOffset >= 0)
            if (isReflow && !isImageOnlyRepagination && pinnedAnchorAtStart == null) {
                pinnedReflowAnchorRef[0] = liveAnchor ?: ReaderLivePageAnchor(
                    chapterIndex = currentChapterIndex,
                    pageIndexInChapter = contentState.pendingTargetPage,
                    startCharOffset = effectiveAnchorOffset,
                    leadImageSrc = null,
                    isImageOnlyPage = false,
                    startsWithImage = false,
                )
            }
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
                // Guard against stale async reflow after rapid flips or image-only re-pagination:
                // 1. If the user has already swiped into another chapter while Dispatchers.Default
                //    was re-paginating the old chapter, silently cache the updated pages WITHOUT
                //    overwriting `pendingReflowTarget` or snapping back!
                // 2. If only an illustration decoded (`isImageOnlyRepagination`) and the chapter's
                //    total page count did not change (`prevPagesSize == pages.size`), skip
                //    `pendingReflowTarget` completely so Branch 4 swaps the refreshed ComposedPage
                //    instances in-place with ZERO scrollToPage / ZERO flashback!
                val latestLive = liveActivePageAnchorRef[0]
                val userLeftChapter = contentState.currentChapterIndex != currentChapterIndex ||
                    (latestLive != null && latestLive.chapterIndex != currentChapterIndex)
                if (!userLeftChapter) {
                    val activePinnedAnchor = pinnedReflowAnchorRef[0]?.takeIf { it.chapterIndex == currentChapterIndex }
                    val freshLiveAnchor = activePinnedAnchor
                        ?: latestLive?.takeIf { it.chapterIndex == currentChapterIndex }
                        ?: liveAnchor
                    val freshAnchorOffset = freshLiveAnchor?.startCharOffset?.takeIf { it >= 0 }
                        ?: effectiveAnchorOffset
                    val isPureImageChapter = pages.isNotEmpty() &&
                        pages.all { p -> p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice } }
                    val skipImageReflow = (isImageOnlyRepagination && prevPagesSize == pages.size) ||
                        (isPureImageChapter && prevPagesSize == pages.size) ||
                        (!style.readingFlow.isPaged && (isPureImageChapter || freshLiveAnchor?.isImageOnlyPage == true))
                    if (!skipImageReflow) {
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
            }
            chapterPagesMap[currentChapterIndex] = pages
            chapterPaginatedSigMap[currentChapterIndex] = currentTargetSignature
            chapterBaseSigMap[currentChapterIndex] = paginationSignature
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

    ReaderChapterAndBitmapLookaheadEffect(
        book = book,
        style = style,
        context = context,
        contentState = contentState,
        chapterCount = chapterCount,
        currentChapterIndex = currentChapterIndex,
        detectedImageBook = detectedImageBook,
        activeChineseScriptMode = activeChineseScriptMode,
        scrollLookaheadAnchorChapter = scrollLookaheadAnchorChapter,
        paginationSignature = paginationSignature,
        footnoteAccentArgb = footnoteAccentArgb,
        immersiveReady = immersiveReady,
        isClosing = isClosing,
        suspendLoading = suspendLoading,
        bypassForCustomViewport = bypassForCustomViewport,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        density = density,
        textArgb = textArgb,
        chapterBlocksMap = chapterBlocksMap,
        chapterImageVersions = chapterImageVersions,
        chapterPagesMap = chapterPagesMap,
        chapterPaginatedSigMap = chapterPaginatedSigMap,
        loadChapterBlocks = loadChapterBlocks,
        loadImageBytes = loadImageBytes,
    )

    val composedPages = chapterPagesMap[currentChapterIndex] ?: emptyList()

    // Direct full-book 1:1 pager for single-page-per-chapter manga/comics:
    // Eliminates the 3-slot [prev, curr, next] HorizontalPager edge wall so rapid consecutive
    // swipes/taps flip through 200+ manga pages continuously without stalling every single page.
    // Derived state prevents background chapterPagesMap prefetch writes from recomposing ReaderScreen!
    val allLoadedChaptersSinglePage by remember(book.id) {
        derivedStateOf { chapterPagesMap.values.none { it.size > 1 } }
    }
    val canUseDirectMangaStream = !bypassForCustomViewport &&
        detectedImageBook &&
        book.format != com.squartor.reader.model.BookFormat.webComic &&
        chapterCount >= 8 &&
        allLoadedChaptersSinglePage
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
    var previousFlowMode by remember(book.id) { mutableStateOf(style.readingFlow) }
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
    val programmaticTurnCountState = remember(book.id) { mutableIntStateOf(0) }
    var activeTurnTargetSlot by remember(book.id) { mutableIntStateOf(-1) }
    var activeTurnJob by remember(book.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }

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
                try {
                    pagerState.scrollToPage(target, 0f)
                } catch (_: kotlinx.coroutines.CancellationException) {
                    // Distinguish real coroutine scope cancellation from Compose MutatorMutex
                    // interruption when a rapid user touch starts mid-snap: never kill the
                    // persistent pager synchronization LaunchedEffect!
                    kotlin.coroutines.coroutineContext.ensureActive()
                }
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
        previousFlowMode.isPaged,
        useCurlStage,
        bypassForCustomViewport,
    ) {
        if (!style.readingFlow.isPaged ||
            bypassForCustomViewport ||
            previousFlowMode.isPaged != style.readingFlow.isPaged
        ) {
            return@LaunchedEffect
        }
        var pendingSnapFromTo: Pair<Int, Int>? = null
        suspend fun applyWindowAndSnap(
            nextWindow: PagerWindowState,
            targetSlot: Int = nextWindow.initialWindowIndex,
        ) {
            val fromSlot = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
            val safeTarget = targetSlot.coerceIn(0, (nextWindow.slots.size - 1).coerceAtLeast(0))
            // Cancel any in-flight tap turn queued in the old window's slot coordinate space so
            // rebasing across chapter boundaries can never animate to a stale slot index.
            if (activeTurnJob != null || activeTurnTargetSlot >= 0) {
                activeTurnJob?.cancel()
                activeTurnJob = null
                activeTurnTargetSlot = -1
            }
            pendingSnapFromTo = if (fromSlot != safeTarget) fromSlot to safeTarget else null
            pagerWindowState = nextWindow
            windowStateRef.value = nextWindow
            snapPagedSlot(safeTarget)
            val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
            if (landed == safeTarget) {
                pendingSnapFromTo = null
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
                pendingSnapFromTo = null
                return@collect
            }
            val directStream = snapshot[8] as Boolean
            @Suppress("UNCHECKED_CAST")
            val spreadSlots = snapshot[9] as List<MangaSpreadSlot>
            val liveComposedPages = chapterPagesMap[contentState.currentChapterIndex] ?: emptyList()

            // Guard: if a window rebuild requested a snap and the pager/curl slot hasn't moved off
            // `expectedFrom` yet, finish snapping BEFORE letting Branch 2 misread the pre-snap slotIdx.
            // If the user already swiped onward to a different slot, clear the stale snap instead of
            // pulling them backward!
            val expectedSnap = pendingSnapFromTo
            if (expectedSnap != null) {
                val (expectedFrom, expectedTargetRaw) = expectedSnap
                val safeExpected = expectedTargetRaw.coerceIn(0, (windowStateRef.value.slots.size - 1).coerceAtLeast(0))
                if (slotIdx == safeExpected) {
                    pendingSnapFromTo = null
                } else if (slotIdx == expectedFrom) {
                    snapPagedSlot(safeExpected)
                    val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
                    if (landed == safeExpected) {
                        pendingSnapFromTo = null
                    }
                    return@collect
                } else {
                    pendingSnapFromTo = null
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
                    val fromSlot = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
                    pendingSnapFromTo = if (fromSlot != targetSlot) fromSlot to targetSlot else null
                    snapPagedSlot(targetSlot)
                    val landed = if (useCurlStage) curlController.currentSlot else pagerState.currentPage
                    if (landed == targetSlot) {
                        pendingSnapFromTo = null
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
                pinnedReflowAnchorRef[0] = null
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

            val currentSlot = pagerWindowState.slots.getOrNull(slotIdx)

            // 2. User swiped across chapter boundary and settled — MUST run BEFORE pendingReflowTarget
            // so a background image-decode reflow from the previous chapter never teleports the user
            // back across the chapter boundary after fast cross-chapter flipping!
            if (currentSlot != null && currentSlot.chapterIndex != pagerWindowState.centerChapterIndex) {
                pinnedReflowAnchorRef[0] = null
                val newCenter = currentSlot.chapterIndex.coerceIn(0, chapterCount - 1)
                val targetPage = currentSlot.pageIndexInChapter
                if (contentState.pendingReflowTarget?.first != newCenter) {
                    contentState.pendingReflowTarget = null
                }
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

            // 3. Style/image reflow completed for current chapter: re-resolve against the LIVE visible
            // pager slot first (never a stale anchor from earlier swipes!) so turning pages mid-reflow
            // NEVER snaps back to an earlier page or previous chapter!
            val reflowTarget = contentState.pendingReflowTarget
            if (reflowTarget != null && reflowTarget.first == contentState.currentChapterIndex && liveComposedPages.isNotEmpty()) {
                val latestLive = liveActivePageAnchorRef[0]
                val slotLeftReflowChapter = currentSlot != null && !currentSlot.isPlaceholder &&
                    currentSlot.chapterIndex != reflowTarget.first
                if (slotLeftReflowChapter || (latestLive != null && latestLive.chapterIndex != reflowTarget.first)) {
                    pinnedReflowAnchorRef[0] = null
                    contentState.pendingReflowTarget = null
                } else {
                    val pinnedAnchor = pinnedReflowAnchorRef[0]?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
                    val liveSlotAnchor = currentSlot?.takeIf {
                        !it.isPlaceholder && it.chapterIndex == contentState.currentChapterIndex && it.page != null
                    }?.let { s ->
                        val p = s.page!!
                        ReaderLivePageAnchor(
                            chapterIndex = s.chapterIndex,
                            pageIndexInChapter = s.pageIndexInChapter,
                            startCharOffset = p.startCharOffset,
                            leadImageSrc = p.elements.filterIsInstance<PageElement.ImageSlice>().firstOrNull()?.imageSrc,
                            isImageOnlyPage = p.elements.isNotEmpty() && p.elements.all { it is PageElement.ImageSlice },
                            startsWithImage = p.elements.firstOrNull() is PageElement.ImageSlice,
                        )
                    }
                    val latestLiveAnchor = pinnedAnchor
                        ?: liveSlotAnchor
                        ?: latestLive?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
                    val targetPage = if (latestLiveAnchor != null) {
                        resolveReflowTargetPageIndex(
                            pages = liveComposedPages,
                            liveAnchor = latestLiveAnchor,
                            chapterIndex = contentState.currentChapterIndex,
                            fallbackAnchorOffset = latestLiveAnchor.startCharOffset.takeIf { it >= 0 } ?: -1,
                            fallbackPageIndex = latestLiveAnchor.pageIndexInChapter,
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
                    reflowSnappingRef[0] = true
                    try {
                        applyWindowAndSnap(nextWindow)
                    } finally {
                        reflowSnappingRef[0] = false
                    }
                    val resolvedSlot = nextWindow.slots.getOrNull(nextWindow.initialWindowIndex)
                    if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                        contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                    }
                    contentState.pendingReflowTarget = null
                    return@collect
                }
            }

            // 4. Same center chapter: update window if curr/prev/next finished paginating or style resized pages
            val targetInCurr = when {
                currentSlot == null || currentSlot.isPlaceholder -> contentState.pendingTargetPage
                liveComposedPages.isNotEmpty() && currentSlot.pageCountInChapter != liveComposedPages.size -> {
                    val pinnedAnchor = pinnedReflowAnchorRef[0]?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
                    val liveAnchor = pinnedAnchor
                        ?: liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == contentState.currentChapterIndex }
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
            val sameTopology = candidateWindow.hasSameWindowTopology(pagerWindowState)
            if (!sameTopology) {
                reflowSnappingRef[0] = true
                try {
                    applyWindowAndSnap(candidateWindow)
                } finally {
                    reflowSnappingRef[0] = false
                }
                val resolvedSlot = candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)
                if (resolvedSlot != null && !resolvedSlot.isPlaceholder) {
                    contentState.pendingTargetPage = resolvedSlot.pageIndexInChapter
                }
            } else if (
                candidateWindow.slots !== pagerWindowState.slots &&
                candidateWindow.slots.getOrNull(candidateWindow.initialWindowIndex)?.page !==
                pagerWindowState.slots.getOrNull(slotIdx)?.page
            ) {
                // Identical slot topology (only page instances refreshed after async image decode):
                // swap window in-place WITHOUT calling snapPagedSlot/scrollToPage so rapid manga flips
                // are never interrupted or teleported back!
                pagerWindowState = candidateWindow
                windowStateRef.value = candidateWindow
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
    val directMangaLearnedAspectRef = remember(book.id) { floatArrayOf(0.72f) }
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
        0
    } else {
        scrollWindowChapters.sumOf { (ch, _) -> chapterImageVersions[ch] ?: 0 }
    }
    val directMangaScrollItemLookup: ((Int) -> ScrollStreamItem)? = remember(
        useDirectMangaScrollStream,
        contentWidthPx,
        contentHeightPx,
        density,
        mangaChapterHeightCache,
        directMangaLearnedAspectRef,
        chapterPagesMap,
        chapterPaginatedSigMap,
        chapterImageVersions,
    ) {
        if (!useDirectMangaScrollStream) {
            null
        } else {
            { ch ->
                // Per-item snapshot lookup: prefetching far-ahead chapters only invalidates that
                // off-screen chapter slot — ZERO ReaderScreen / LazyColumn recomposition mid-scroll!
                @Suppress("UNUSED_VARIABLE")
                val imgVer = chapterImageVersions[ch] ?: 0
                buildSingleDirectMangaScrollStreamItem(
                    chapterIndex = ch,
                    pages = chapterPagesMap[ch],
                    isChapterPaginated = chapterPaginatedSigMap.containsKey(ch),
                    contentWidthPx = contentWidthPx,
                    contentHeightPx = contentHeightPx,
                    density = density,
                    defaultAspect = directMangaLearnedAspectRef[0],
                    cachedChapterHeights = mangaChapterHeightCache,
                    onLearnedAspect = { aspect -> directMangaLearnedAspectRef[0] = aspect },
                )
            }
        }
    }
    val scrollStreamItems = remember(
        useDirectMangaScrollStream,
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
            emptyList()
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
            val firstCh = if (useDirectMangaScrollStream) {
                firstIdx.takeIf { it in 0 until chapterCount }
            } else {
                items.getOrNull(firstIdx)?.chapterIndex
            }
            val lastVisIdx = info.visibleItemsInfo.lastOrNull()?.index
            val lastCh = if (useDirectMangaScrollStream) {
                lastVisIdx?.takeIf { it in 0 until chapterCount }
            } else {
                lastVisIdx?.let { items.getOrNull(it)?.chapterIndex }
            }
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
        previousFlowMode.isPaged,
        scrollStreamItems,
        useDirectMangaScrollStream,
        chapterCount,
        contentState.externalJumpEpoch,
        contentState.pendingReflowTarget,
    ) {
        if (style.readingFlow.isPaged ||
            previousFlowMode.isPaged != style.readingFlow.isPaged ||
            (!useDirectMangaScrollStream && scrollStreamItems.isEmpty()) ||
            (useDirectMangaScrollStream && chapterCount <= 0)
        ) {
            return@LaunchedEffect
        }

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
                    contentState.currentChapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
                } else {
                    scrollStreamItems.indexOfFirst { it.key == targetKey }
                }
                if (targetIdx >= 0) {
                    val targetOffset = if (contentState.pendingTargetPage >= 99999 && detectedImageBook) {
                        100_000
                    } else {
                        0
                    }
                    scrollListState.scrollToItem(targetIdx, targetOffset)
                    scrollAnchorHolder.key = targetKey
                    scrollAnchorHolder.offset = if (targetOffset > 0) scrollListState.firstVisibleItemScrollOffset else 0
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
            val targetIdx = if (useDirectMangaScrollStream) {
                contentState.currentChapterIndex.coerceIn(0, (chapterCount - 1).coerceAtLeast(0))
            } else {
                scrollStreamItems.indexOfFirst { it.key == targetKey }
            }
            if (targetIdx >= 0) {
                reflowSnappingRef[0] = true
                try {
                    scrollListState.scrollToItem(targetIdx, 0)
                } finally {
                    reflowSnappingRef[0] = false
                }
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
            // Never overwrite chapter/page state while an explicit jump (e.g. pull-to-prev/next chapter)
            // or reflow is still pending — otherwise the old stream's idle frame snaps currentChapterIndex
            // right back to the previous chapter on the very first pull!
            if (contentState.handledScrollJumpEpoch != contentState.externalJumpEpoch ||
                contentState.pendingReflowTarget != null
            ) {
                return@collect
            }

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

            if (useDirectMangaScrollStream || appliedScrollStream === scrollStreamItems) {
                val lastStreamIdx = if (useDirectMangaScrollStream) chapterCount - 1 else scrollStreamItems.lastIndex
                val reachesBookEnd = if (useDirectMangaScrollStream) {
                    chapterCount > 0
                } else {
                    scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
                }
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
                val visibleItem = if (useDirectMangaScrollStream) {
                    if (activeStreamIdx in 0 until chapterCount) {
                        ScrollStreamItem.MangaPlaceholder(chapterIndex = activeStreamIdx, naturalHeightPx = 0)
                    } else {
                        null
                    }
                } else {
                    scrollStreamItems.getOrNull(activeStreamIdx)
                }
                if (visibleItem != null) {
                    scrollAnchorHolder.key = visibleItem.key
                    scrollAnchorHolder.offset = if (activeStreamIdx == scrollListState.firstVisibleItemIndex) {
                        scrollListState.firstVisibleItemScrollOffset
                    } else {
                        0
                    }
                    contentState.pendingTargetPage = visibleItem.pageIndexInChapter
                    // WebComic scroll mode isolates a single chapter per stream and steps chapters strictly
                    // via explicit pull-overscroll / TOC / external jumps — never let a stale scroll item
                    // revert `contentState.currentChapterIndex` back to the prior chapter.
                    if (book.format != com.squartor.reader.model.BookFormat.webComic &&
                        visibleItem.chapterIndex != contentState.currentChapterIndex
                    ) {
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
    val visibleScrollItem by remember(useDirectMangaScrollStream, scrollStreamItems, chapterCount) {
        derivedStateOf {
            val lastStreamIdx = if (useDirectMangaScrollStream) chapterCount - 1 else scrollStreamItems.lastIndex
            val reachesBookEnd = if (useDirectMangaScrollStream) {
                chapterCount > 0
            } else {
                scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
            }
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
            if (useDirectMangaScrollStream) {
                if (activeIdx in 0 until chapterCount) {
                    ScrollStreamItem.MangaPlaceholder(chapterIndex = activeIdx, naturalHeightPx = 0)
                } else {
                    null
                }
            } else {
                scrollStreamItems.getOrNull(activeIdx)
            }
        }
    }
    LaunchedEffect(
        style.readingFlow.isPaged,
        previousFlowMode.isPaged,
        useDirectMangaScrollStream,
        scrollStreamItems,
        chapterCount,
        appliedScrollStream,
        contentState.handledScrollJumpEpoch,
        contentState.externalJumpEpoch,
        contentState.pendingReflowTarget,
    ) {
        if (style.readingFlow.isPaged ||
            previousFlowMode.isPaged != style.readingFlow.isPaged ||
            (!useDirectMangaScrollStream && appliedScrollStream !== scrollStreamItems) ||
            contentState.handledScrollJumpEpoch != contentState.externalJumpEpoch ||
            contentState.pendingReflowTarget != null
        ) {
            return@LaunchedEffect
        }
        val lastStreamIdx = if (useDirectMangaScrollStream) chapterCount - 1 else scrollStreamItems.lastIndex
        val reachesBookEnd = if (useDirectMangaScrollStream) {
            chapterCount > 0
        } else {
            scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
        }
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
            if (useDirectMangaScrollStream) {
                if (idx in 0 until chapterCount) {
                    scrollAnchorHolder.key = "scroll-ch-$idx-p-0"
                    scrollAnchorHolder.offset = off
                }
            } else {
                val item = scrollStreamItems.getOrNull(idx)
                if (item != null) {
                    scrollAnchorHolder.key = item.key
                    scrollAnchorHolder.offset = off
                }
            }
        }
    }

    // Sync target position cleanly when switching ReadingFlowMode (cover / slide / curl / scroll)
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
            val liveFlowAnchor = pinnedReflowAnchorRef[0]?.takeIf { it.chapterIndex == activeCh }
                ?: liveActivePageAnchorRef[0]?.takeIf { it.chapterIndex == activeCh }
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

    val isScrollAtBookEnd by remember(style.readingFlow.isPaged, useDirectMangaScrollStream, chapterCount, scrollStreamItems) {
        derivedStateOf {
            !style.readingFlow.isPaged &&
                chapterCount > 0 &&
                (useDirectMangaScrollStream || (
                    scrollStreamItems.isNotEmpty() &&
                        scrollStreamItems.lastOrNull()?.chapterIndex == chapterCount - 1
                    )) &&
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
        book.format,
    ) {
        computeOverallReaderProgress(
            displayChapterIndex = displayChapterIndex,
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            chapterCount = chapterCount,
            isScrollAtBookEnd = isScrollAtBookEnd,
            chapters = book.chapters,
            scopeByComicTrack = book.format == com.squartor.reader.model.BookFormat.webComic,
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
                val pinned = pinnedReflowAnchorRef[0]
                if (pinned != null && pinned.chapterIndex == anchor.first && pinned.startCharOffset >= 0) {
                    contentState.anchorChapterIndex = pinned.chapterIndex
                    contentState.anchorCharOffset = pinned.startCharOffset
                } else {
                    contentState.anchorChapterIndex = anchor.first
                    contentState.anchorCharOffset = anchor.second
                }
            }
        }
    }

    // Clear the pinned reflow anchor the moment the user actively flips, curls, or scrolls to read onward.
    LaunchedEffect(book.id, style.readingFlow, useCurlStage) {
        snapshotFlow {
            val userMoving = if (style.readingFlow.isPaged) {
                (!useCurlStage && pagerState.isScrollInProgress) ||
                    (useCurlStage && curlController.isCurling)
            } else {
                scrollListState.isScrollInProgress
            }
            userMoving && !reflowSnappingRef[0]
        }.distinctUntilChanged().collect { userMoving ->
            if (userMoving) {
                pinnedReflowAnchorRef[0] = null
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
    val latestIsClosingForEffects = rememberUpdatedState(isClosing)
    val latestCurrentBlocksEmptyForEffects = rememberUpdatedState(currentBlocks.isEmpty() && !detectedImageBook)
    LaunchedEffect(book.id, style.readingFlow, useCurlStage) {
        snapshotFlow {
            if (latestIsClosingForEffects.value) return@snapshotFlow null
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

    fun goToPreviousPageOrChapter(tapYRatio: Float = 0.78f) {
        pinnedReflowAnchorRef[0] = null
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
                activeTurnJob?.cancel()
                activeTurnJob = scope.launch {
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
        pinnedReflowAnchorRef[0] = null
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
                activeTurnJob?.cancel()
                activeTurnJob = scope.launch {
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
        pinnedReflowAnchorRef[0] = null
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
        (visibleScrollItem as? ScrollStreamItem.PageBlock)?.page
            ?: chapterPagesMap[displayChapterIndex]?.getOrNull(currentPageIndex)
            ?: composedPages.getOrNull(currentPageIndex)
    }
    val flowModeSwitching = previousFlowMode.isPaged != style.readingFlow.isPaged
    val activeJumpSettled = if (style.readingFlow.isPaged) {
        contentState.handledJumpEpoch == contentState.externalJumpEpoch
    } else {
        contentState.handledScrollJumpEpoch == contentState.externalJumpEpoch
    }
    if (currentActivePageObj != null &&
        !flowModeSwitching &&
        (!style.readingFlow.isPaged || activePagerSlot?.isPlaceholder != true) &&
        activeJumpSettled
    ) {
        val isImageOnly = currentActivePageObj.elements.isNotEmpty() &&
            currentActivePageObj.elements.all { it is PageElement.ImageSlice }
        val startsWithImage = currentActivePageObj.elements.firstOrNull() is PageElement.ImageSlice
        val leadImageSrc = currentActivePageObj.elements
            .filterIsInstance<PageElement.ImageSlice>()
            .firstOrNull()
            ?.imageSrc
        if (pinnedReflowAnchorRef[0] != null && pinnedReflowAnchorRef[0]!!.chapterIndex != displayChapterIndex) {
            pinnedReflowAnchorRef[0] = null
        }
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

    ReaderWebComicPrefetchEffect(
        book = book,
        style = style,
        contentState = contentState,
        chapterCount = chapterCount,
        currentChapterIndex = currentChapterIndex,
        currentPageIndex = currentPageIndex,
        immersiveReady = immersiveReady,
        isClosing = isClosing,
        suspendLoading = suspendLoading,
        bypassForCustomViewport = bypassForCustomViewport,
        chapterBlocksMap = chapterBlocksMap,
        chapterImageVersions = chapterImageVersions,
        loadChapterBlocks = loadChapterBlocks,
        loadImageBytes = loadImageBytes,
    )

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
        directMangaScrollItemLookup = directMangaScrollItemLookup,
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

