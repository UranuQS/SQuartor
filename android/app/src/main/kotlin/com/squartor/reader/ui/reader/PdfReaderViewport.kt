package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.PdfPageBitmapCache
import com.squartor.reader.data.PdfRenderSession
import com.squartor.reader.data.PdfStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
internal class PdfReaderState(
    val bookId: String,
    val sourcePath: String,
    val bookDir: String,
    val sourceUri: String?,
    val pagerState: PagerState,
    val scrollListState: LazyListState,
    val curlController: ReaderCurlController,
    private val scope: CoroutineScope,
    initialPageIndex: Int,
    initialTotalPages: Int,
    initialAspectRatio: Float,
) {
    var totalPages by mutableIntStateOf(initialTotalPages.coerceAtLeast(1))
    var currentPageIndex by mutableIntStateOf(initialPageIndex.coerceIn(0, initialTotalPages.coerceAtLeast(1) - 1))
    var defaultAspectRatio by mutableFloatStateOf(initialAspectRatio.coerceIn(0.35f, 2.6f))
    var session by mutableStateOf<PdfRenderSession?>(null)
    var sessionFailed by mutableStateOf(false)
    var zoomScale by mutableFloatStateOf(1f)
    var isPagedMode by mutableStateOf(true)
    var isCurlMode by mutableStateOf(false)
    var programmaticMoveCount by mutableIntStateOf(0)
    private var activeTurnJob: Job? = null
    private var activeTurnTargetPage: Int = -1

    val displayPageTitle: String get() = "第 ${currentPageIndex + 1} / $totalPages 页"
    val overallProgress: Double
        get() = ((currentPageIndex + 1).toDouble() / totalPages.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)

    fun jumpToPage(targetIndex: Int, animated: Boolean = false, tapYRatio: Float = 0.78f) {
        val safe = targetIndex.coerceIn(0, totalPages - 1)
        if (isCurlMode) {
            if (animated && abs(curlController.currentSlot - safe) == 1) {
                curlController.animateTurn(forward = safe > curlController.currentSlot, tapYRatio = tapYRatio)
                return
            }
            activeTurnJob?.cancel()
            activeTurnJob = null
            activeTurnTargetPage = -1
            currentPageIndex = safe
            curlController.cancelImmediate()
            curlController.snapToSlot(safe)
            return
        }
        programmaticMoveCount++
        activeTurnTargetPage = safe
        currentPageIndex = safe
        activeTurnJob?.cancel()
        activeTurnJob = scope.launch {
            try {
                if (isPagedMode) {
                    if (animated && abs(pagerState.currentPage - safe) <= 2) {
                        pagerState.animateScrollToPage(
                            page = safe,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 460f,
                            ),
                        )
                    } else {
                        pagerState.scrollToPage(safe)
                    }
                } else {
                    scrollListState.scrollToItem(safe, 0)
                }
            } finally {
                programmaticMoveCount = (programmaticMoveCount - 1).coerceAtLeast(0)
                if (programmaticMoveCount == 0) {
                    activeTurnTargetPage = -1
                }
            }
        }
    }

    fun goToNextPage(tapYRatio: Float = 0.78f) {
        if (isCurlMode) {
            curlController.animateTurn(forward = true, tapYRatio = tapYRatio)
            return
        }
        val base = if (programmaticMoveCount > 0 && activeTurnTargetPage >= 0) {
            activeTurnTargetPage
        } else if (isPagedMode) {
            pagerState.currentPage
        } else {
            currentPageIndex
        }
        if (base < totalPages - 1) {
            jumpToPage(base + 1, animated = true, tapYRatio = tapYRatio)
        }
    }

    fun goToPreviousPage(tapYRatio: Float = 0.78f) {
        if (isCurlMode) {
            curlController.animateTurn(forward = false, tapYRatio = tapYRatio)
            return
        }
        val base = if (programmaticMoveCount > 0 && activeTurnTargetPage >= 0) {
            activeTurnTargetPage
        } else if (isPagedMode) {
            pagerState.currentPage
        } else {
            currentPageIndex
        }
        if (base > 0) {
            jumpToPage(base - 1, animated = true, tapYRatio = tapYRatio)
        }
    }
}

@Composable
internal fun rememberPdfReaderState(
    book: BookEntry,
    style: ReadingStyle,
    onProgressChanged: (chapterIndex: Int, page: Int, pageCount: Int, progress: Double) -> Unit,
): PdfReaderState {
    val scope = rememberCoroutineScope()
    val initialTotal = book.chapters.size.coerceAtLeast(1)
    val initialPage = book.currentChapterIndex.coerceIn(0, initialTotal - 1)
    val cachedAspect = remember(book.id, book.sourcePath) {
        PdfStreamEngine.getCachedDefaultAspect(book.sourcePath)
            ?: CoverAssetCache.getThumb(book.id)?.let { bmp ->
                if (bmp.width > 0 && bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else null
            }
            ?: 0.707f
    }

    val stateHolder = remember(book.id, book.sourcePath) {
        arrayOfNulls<PdfReaderState>(1)
    }
    val pagerState = remember(book.id, book.sourcePath) {
        PagerState(
            currentPage = initialPage,
            currentPageOffsetFraction = 0f,
            pageCount = { stateHolder[0]?.totalPages ?: initialTotal },
        )
    }
    val scrollListState = rememberLazyListState(initialFirstVisibleItemIndex = initialPage)
    val curlController = rememberReaderCurlController(bookId = book.id, pagerState = pagerState)
    val state = remember(book.id, book.sourcePath) {
        PdfReaderState(
            bookId = book.id,
            sourcePath = book.sourcePath,
            bookDir = book.bookDir,
            sourceUri = book.sourceUri,
            pagerState = pagerState,
            scrollListState = scrollListState,
            curlController = curlController,
            scope = scope,
            initialPageIndex = initialPage,
            initialTotalPages = initialTotal,
            initialAspectRatio = cachedAspect,
        ).also { stateHolder[0] = it }
    }

    // Open persistent PdfRenderer session off the main thread and release cleanly on dispose
    LaunchedEffect(book.id, book.sourcePath, book.bookDir, book.sourceUri) {
        val opened = withContext(Dispatchers.IO) {
            PdfRenderSession.open(
                sourcePath = book.sourcePath,
                bookDir = book.bookDir,
                sourceUri = book.sourceUri,
                bookId = book.id,
            )
        }
        if (opened != null) {
            state.totalPages = opened.pageCount.coerceAtLeast(1)
            state.defaultAspectRatio = opened.defaultAspectRatio
            state.currentPageIndex = state.currentPageIndex.coerceIn(0, state.totalPages - 1)
            curlController.totalSlots = state.totalPages
            if (state.isCurlMode) {
                curlController.snapToSlot(state.currentPageIndex)
            }
            state.session = opened
            state.sessionFailed = false
        } else {
            state.sessionFailed = true
        }
    }
    DisposableEffect(state) {
        onDispose {
            val active = state.session
            state.session = null
            if (active != null) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    active.close()
                }
            }
        }
    }

    val isPaged = style.readingFlow.isPaged
    val isCurl = style.readingFlow == ReadingFlowMode.curl
    LaunchedEffect(isPaged, isCurl) {
        val prevPaged = state.isPagedMode
        val prevCurl = state.isCurlMode
        state.isPagedMode = isPaged
        state.isCurlMode = isCurl
        if (prevCurl && !isCurl) {
            curlController.cancelImmediate()
        }
        if (isCurl) {
            curlController.totalSlots = state.totalPages
            curlController.snapToSlot(state.currentPageIndex)
        }
        if (prevPaged != isPaged || prevCurl != isCurl) {
            state.jumpToPage(state.currentPageIndex, animated = false)
        }
    }

    LaunchedEffect(state, isPaged, isCurl) {
        if (isCurl) {
            snapshotFlow { curlController.currentSlot }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentPageIndex != clamped) {
                    state.currentPageIndex = clamped
                }
            }
        } else if (isPaged) {
            snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentPageIndex != clamped) {
                    state.currentPageIndex = clamped
                }
            }
        } else {
            snapshotFlow {
                val lastPageIdx = (state.totalPages - 1).coerceAtLeast(0)
                val visItems = scrollListState.layoutInfo.visibleItemsInfo
                val lastVisibleIdx = visItems.lastOrNull()?.index ?: -1
                if (!scrollListState.canScrollForward && visItems.isNotEmpty() && lastVisibleIdx >= lastPageIdx) {
                    lastPageIdx
                } else {
                    scrollListState.firstVisibleItemIndex.coerceIn(0, lastPageIdx)
                }
            }.distinctUntilChanged().collect { clamped ->
                if (state.currentPageIndex != clamped) {
                    state.currentPageIndex = clamped
                }
            }
        }
    }

    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)
    var lastReportedPdfKey by remember(book.id) {
        mutableStateOf(
            if (initialPage == book.currentChapterIndex) {
                initialPage to initialTotal
            } else {
                null
            },
        )
    }
    LaunchedEffect(state.currentPageIndex, state.totalPages) {
        val key = state.currentPageIndex to state.totalPages
        if (lastReportedPdfKey == key) return@LaunchedEffect
        snapshotFlow {
            !pagerState.isScrollInProgress &&
                !scrollListState.isScrollInProgress &&
                !curlController.isCurling &&
                state.programmaticMoveCount == 0
        }.first { it }
        val settledKey = state.currentPageIndex to state.totalPages
        if (lastReportedPdfKey == settledKey) return@LaunchedEffect
        lastReportedPdfKey = settledKey
        latestOnProgressChanged(state.currentPageIndex, 0, 1, state.overallProgress)
    }
    DisposableEffect(book.id, state) {
        onDispose {
            val finalKey = state.currentPageIndex to state.totalPages
            if (lastReportedPdfKey != finalKey) {
                lastReportedPdfKey = finalKey
                latestOnProgressChanged(state.currentPageIndex, 0, 1, state.overallProgress)
            }
        }
    }

    return state
}

@Composable
internal fun BoxScope.PdfReaderStageLayer(
    book: BookEntry,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    effectiveGlassPalette: AppPalette,
    isPaperDark: Boolean,
    activeReaderBackdrop: GlassSceneBackdrop?,
    paperWipeState: ReaderPaperWipeState? = null,
    immersiveReady: Boolean,
    isClosing: Boolean,
    heroHiddenCoverSrc: String?,
    onHeroCoverTargetChanged: (imageSrc: String?, targetRect: Rect?) -> Unit,
    clockText: String,
    screenWidthPx: Int,
    screenHeightPx: Int,
    navBarBottom: Dp,
    safeTop: Dp,
    safeBottom: Dp,
    view: View,
    interaction: ReaderInteractionState,
    pdfState: PdfReaderState,
    mangaLoupeState: MangaLoupeState,
    readerRootCoordsHolder: Array<LayoutCoordinates?>,
    onFirstContentReady: () -> Unit,
    onPostBackdropDraw: ((DrawScope) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val latestOnFirstContentReady by rememberUpdatedState(onFirstContentReady)
    val latestOnHeroCoverTargetChanged by rememberUpdatedState(onHeroCoverTargetChanged)
    var reportedReady by remember(book.id) { mutableStateOf(false) }

    val renderWidthPx = screenWidthPx.coerceIn(720, 1080)
    val defaultAspect = pdfState.defaultAspectRatio.coerceIn(0.45f, 1.85f)

    val topPadDp = safeTop + 20.dp
    val bottomPadDp = safeBottom + 28.dp
    val horizPadDp = 8.dp
    val topPadPx = with(LocalDensity.current) { topPadDp.toPx() }
    val bottomPadPx = with(LocalDensity.current) { bottomPadDp.toPx() }
    val horizPadPx = with(LocalDensity.current) { horizPadDp.toPx() }

    val coverFallbackThumb = remember(book.id, book.coverPath, CoverAssetCache.versionTick) {
        CoverAssetCache.getThumb(book.id)
    }

    val pdfHeroSrcId = "pdf-cover-${book.id}"
    val pdfCoverTargetRect = remember(screenWidthPx, screenHeightPx, topPadPx, bottomPadPx, horizPadPx, defaultAspect) {
        computeFixedLayoutPagedCardRect(
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            topPadPx = topPadPx,
            bottomPadPx = bottomPadPx,
            horizontalPadPx = horizPadPx,
            pageAspect = defaultAspect,
        )
    }
    val page0CachedOrFallback = PdfPageBitmapCache.getPage(book.id, renderWidthPx, 0) ?: coverFallbackThumb
    if (pdfState.currentPageIndex == 0 && style.readingFlow.isPaged && page0CachedOrFallback != null) {
        if (ReaderImageCache.getBitmap(pdfHeroSrcId) == null) {
            ReaderImageCache.putBitmap(pdfHeroSrcId, page0CachedOrFallback)
        }
    }
    val lastReportedHeroRef = remember(book.id) { arrayOfNulls<Pair<String?, Rect?>>(1) }
    val activeHeroPair: Pair<String?, Rect?> = if (
        pdfState.currentPageIndex == 0 &&
        style.readingFlow.isPaged &&
        page0CachedOrFallback != null
    ) {
        pdfHeroSrcId to pdfCoverTargetRect
    } else {
        null to null
    }
    SideEffect {
        if (lastReportedHeroRef[0] != activeHeroPair) {
            lastReportedHeroRef[0] = activeHeroPair
            latestOnHeroCoverTargetChanged(activeHeroPair.first, activeHeroPair.second)
        }
    }

    var bitmapTick by remember(book.id) { mutableIntStateOf(0) }
    var aspectTick by remember(book.id) { mutableIntStateOf(0) }

    val initialPageCachedOrCover = pdfState.currentPageIndex == 0 ||
        PdfPageBitmapCache.getPage(book.id, renderWidthPx, pdfState.currentPageIndex) != null
    LaunchedEffect(book.id, initialPageCachedOrCover, pdfState.sessionFailed) {
        if (!reportedReady && (initialPageCachedOrCover || pdfState.sessionFailed)) {
            reportedReady = true
            latestOnFirstContentReady()
        } else if (!reportedReady) {
            delay(2000L)
            if (!reportedReady) {
                reportedReady = true
                latestOnFirstContentReady()
            }
        }
    }

    // 100% 后台 IO 预渲染队列（PdfRenderer 全程在 IO 线程渲染，0ms 占用主线程！）：
    // 开书 Hero 飞行期 (!immersiveReady) 最多只渲染当前单页（且首页命中封面缩略图时延后至落地后升级 1080p），
    // 落地后 (immersiveReady) 再预渲染前后邻页，彻底消除在读页打开 PDF 漫画时的 46MB 位图洪峰与 8 次重组掉帧。
    LaunchedEffect(
        book.id,
        pdfState.session,
        renderWidthPx,
        style.readingFlow.isPaged,
        immersiveReady,
        isClosing,
    ) {
        val activeSession = pdfState.session ?: return@LaunchedEffect
        if (isClosing) return@LaunchedEffect
        snapshotFlow { pdfState.currentPageIndex }.distinctUntilChanged().collectLatest { center ->
            val offsets = if (!immersiveReady) {
                if (center == 0 && coverFallbackThumb != null) emptyList() else listOf(0)
            } else if (style.readingFlow.isPaged) {
                listOf(0, 1, -1, 2)
            } else {
                listOf(0, 1, 2, -1)
            }
            for (offset in offsets) {
                ensureActive()
                val idx = center + offset
                if (idx !in 0 until activeSession.pageCount) continue
                if (PdfPageBitmapCache.getPage(book.id, renderWidthPx, idx) != null) {
                    if (!reportedReady && idx == pdfState.currentPageIndex) {
                        withFrameNanos { }
                        reportedReady = true
                        latestOnFirstContentReady()
                    }
                    continue
                }
                // Pace background off-screen PDFium renders so native C++ rasterization & bitmap
                // allocation never saturate CPU/GC concurrently with Hero landing or page turn frames.
                if (offset != 0) {
                    delay(if (abs(offset) == 1) 60L else 120L)
                    ensureActive()
                }
                val prevAspect = activeSession.getCachedAspectRatio(idx)
                val rendered = activeSession.renderPageBitmap(idx, renderWidthPx)
                if (rendered != null) {
                    PdfPageBitmapCache.putPage(book.id, renderWidthPx, idx, rendered)
                    if (idx == 0) {
                        ReaderImageCache.putBitmap(pdfHeroSrcId, rendered)
                    }
                    // Only trigger Compose invalidation for visible/adjacent pages (|offset| <= 1);
                    // farther pre-renders stay warm in PdfPageBitmapCache with 0 UI redraw cost.
                    if (abs(offset) <= 1) {
                        bitmapTick++
                    }
                    val nextAspect = activeSession.getCachedAspectRatio(idx)
                    if (!style.readingFlow.isPaged && abs(nextAspect - prevAspect) > 0.01f) {
                        aspectTick++
                    }
                    if (!reportedReady && idx == pdfState.currentPageIndex) {
                        withFrameNanos { }
                        reportedReady = true
                        latestOnFirstContentReady()
                    }
                }
            }
            // In scroll mode, pre-peek aspect ratios for a few extra pages ahead only AFTER Hero settles
            if (immersiveReady && !style.readingFlow.isPaged) {
                delay(240L)
                var anyAspectChanged = false
                for (ahead in 5..10) {
                    ensureActive()
                    val idx = center + ahead
                    if (idx !in 0 until activeSession.pageCount) break
                    val prevAspect = activeSession.getCachedAspectRatio(idx)
                    val nextAspect = activeSession.getPageAspectRatio(idx)
                    if (abs(nextAspect - prevAspect) > 0.01f) {
                        anyAspectChanged = true
                    }
                }
                if (anyAspectChanged) {
                    aspectTick++
                }
            }
        }
    }

    // Auto-dismiss Chrome bar once user manually swipes, curls, or scrolls
    LaunchedEffect(style.readingFlow, pdfState) {
        snapshotFlow {
            val moving = if (style.readingFlow == ReadingFlowMode.curl) {
                pdfState.curlController.isCurling
            } else if (style.readingFlow.isPaged) {
                pdfState.pagerState.isScrollInProgress && pdfState.programmaticMoveCount == 0
            } else {
                pdfState.scrollListState.isScrollInProgress && pdfState.programmaticMoveCount == 0
            }
            moving && interaction.overlayState == ReaderOverlayState.Chrome
        }.collect { shouldDismiss ->
            if (shouldDismiss) {
                interaction.overlayState = ReaderOverlayState.None
            }
        }
    }

    val latestTapPageTurnEnabled by rememberUpdatedState(style.tapPageTurnEnabled)
    val latestReverseTapPageTurn by rememberUpdatedState(style.reverseTapPageTurn)
    val latestMangaRtlEnabled by rememberUpdatedState(style.mangaRtlEnabled)
    val latestLoupeEnabled by rememberUpdatedState(style.mangaLoupeEnabled)
    val activeEnhancePreset = remember(style.mangaEnhancePreset) {
        MangaEnhancePreset.fromStorageKey(style.mangaEnhancePreset)
    }
    val pdfEnhanceEnabled = activeEnhancePreset != MangaEnhancePreset.Off
    val pageCoordsMap = remember(book.id) { HashMap<Int, LayoutCoordinates>() }
    val stageCoordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun handleTapLocal(localX: Float, localY: Float) {
        if (!immersiveReady || isClosing) return
        if (interaction.overlayState != ReaderOverlayState.None &&
            interaction.overlayState != ReaderOverlayState.Chrome
        ) {
            interaction.overlayState = ReaderOverlayState.None
            return
        }
        val chromeWasOpen = interaction.overlayState == ReaderOverlayState.Chrome
        val ratio = (localX / screenWidthPx.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val tapYRatio = (localY / screenHeightPx.toFloat().coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
        when (
            resolveReaderTapAction(
                tapXRatio = ratio,
                tapPageTurnEnabled = latestTapPageTurnEnabled,
                reverseTapPageTurn = latestReverseTapPageTurn,
                isMangaRtl = latestMangaRtlEnabled,
            )
        ) {
            ReaderTapAction.PreviousPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                pdfState.goToPreviousPage(tapYRatio = tapYRatio)
            }
            ReaderTapAction.NextPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                pdfState.goToNextPage(tapYRatio = tapYRatio)
            }
            ReaderTapAction.ToggleChrome -> {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                interaction.overlayState = if (chromeWasOpen) {
                    ReaderOverlayState.None
                } else {
                    ReaderOverlayState.Chrome
                }
            }
            ReaderTapAction.None -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
            }
        }
    }

    val allowsViewportScroll = allowsReaderViewportScroll(
        isClosing = isClosing,
        overlayState = interaction.overlayState,
        isFootnoteOpen = interaction.activeFootnote != null,
        selectionLocked = false,
        loupeActive = mangaLoupeState.isActive,
    )

    val footerAlphaState = animateFloatAsState(
        targetValue = if (interaction.overlayState == ReaderOverlayState.None) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "pdfFooterAlpha",
    )
    val footerVisible by remember { derivedStateOf { footerAlphaState.value > 0.01f } }
    val footerHorizontalPadding = maxOf(style.pageMargin.dp, 20.dp)
    val footerBottomPadding = maxOf(navBarBottom + 4.dp, 10.dp)
    val footerAccentColor = if (isPaperDark) effectiveGlassPalette.primarySoft else effectiveGlassPalette.accentText
    val hasBookmarkHere = remember(book.bookmarks, pdfState.currentPageIndex) {
        book.bookmarks.any { it.chapterIndex == pdfState.currentPageIndex }
    }

    // Gentle night-mode eye-care filter: dims harsh pure-white PDF glare by ~14% on dark paper while keeping true colors
    val pageColorFilter = remember(isPaperDark) {
        if (!isPaperDark) {
            null
        } else {
            val s = 0.86f
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        s, 0f, 0f, 0f, 0f,
                        0f, s, 0f, 0f, 0f,
                        0f, 0f, s * 0.96f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
    }
    val pageBackingColor = if (isPaperDark) Color(0xFFDADADA) else Color.White

    val zoomScaleAnim = remember { Animatable(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var wasScrollingOnDown by remember { mutableStateOf(false) }
    LaunchedEffect(pdfState.currentPageIndex) {
        if (zoomScaleAnim.value > 1.01f || panOffset != Offset.Zero) {
            zoomScaleAnim.snapTo(1f)
            panOffset = Offset.Zero
            pdfState.zoomScale = 1f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { stageCoordsHolder[0] = it }
            .clipToBounds()
            .then(
                if (activeReaderBackdrop != null) {
                    Modifier
                        .drawWithContent {
                            drawContent()
                            onPostBackdropDraw?.invoke(this)
                        }
                        .glassSceneBackdrop(activeReaderBackdrop)
                        .readerPaperWipeStage(paperWipeState)
                        .background(readerPaper.background)
                } else {
                    Modifier
                        .readerPaperWipeStage(paperWipeState)
                        .background(readerPaper.background)
                },
            )
            .then(
                if (!isClosing) {
                    Modifier
                        .pointerInput(style.readingFlow, pdfState) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                wasScrollingOnDown = if (style.readingFlow == ReadingFlowMode.curl) {
                                    pdfState.curlController.isCurling
                                } else if (style.readingFlow.isPaged) {
                                    pdfState.pagerState.isScrollInProgress && pdfState.programmaticMoveCount == 0
                                } else {
                                    pdfState.scrollListState.isScrollInProgress && pdfState.programmaticMoveCount == 0
                                }
                            }
                        }
                        .pointerInput(style.readingFlow.isPaged, screenWidthPx, screenHeightPx) {
                            if (!style.readingFlow.isPaged) return@pointerInput
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val startPos = down.position
                                var draggingZoomed = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount == 0) break
                                    if (pressedCount >= 2) {
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        val oldScale = zoomScaleAnim.value
                                        val newScale = (oldScale * zoomDelta).coerceIn(1f, 4f)
                                        scope.launch { zoomScaleAnim.snapTo(newScale) }
                                        pdfState.zoomScale = newScale
                                        if (newScale <= 1.02f) {
                                            panOffset = Offset.Zero
                                        } else {
                                            val maxPanX = (screenWidthPx * (newScale - 1f) * 0.5f).coerceAtLeast(0f)
                                            val maxPanY = (screenHeightPx * (newScale - 1f) * 0.5f).coerceAtLeast(0f)
                                            val focusDx = (centroid.x - screenWidthPx * 0.5f) * (1f - newScale / oldScale)
                                            val focusDy = (centroid.y - screenHeightPx * 0.5f) * (1f - newScale / oldScale)
                                            panOffset = Offset(
                                                x = (panOffset.x + panDelta.x + focusDx).coerceIn(-maxPanX, maxPanX),
                                                y = (panOffset.y + panDelta.y + focusDy).coerceIn(-maxPanY, maxPanY),
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (zoomScaleAnim.value > 1.02f) {
                                        if (!draggingZoomed &&
                                            hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop
                                        ) {
                                            draggingZoomed = true
                                        }
                                        if (draggingZoomed) {
                                            val panDelta = change.position - change.previousPosition
                                            val maxPanX = (screenWidthPx * (zoomScaleAnim.value - 1f) * 0.5f).coerceAtLeast(0f)
                                            val maxPanY = (screenHeightPx * (zoomScaleAnim.value - 1f) * 0.5f).coerceAtLeast(0f)
                                            panOffset = Offset(
                                                x = (panOffset.x + panDelta.x).coerceIn(-maxPanX, maxPanX),
                                                y = (panOffset.y + panDelta.y).coerceIn(-maxPanY, maxPanY),
                                            )
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(style.readingFlow.isPaged, style.tapPageTurnEnabled, style.reverseTapPageTurn, style.mangaRtlEnabled, style.mangaLoupeEnabled, screenWidthPx, renderWidthPx) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                                val startPos = down.position
                                val pointerId = down.id
                                var liftedEarly = false
                                var aborted = false
                                var upPos = startPos

                                val finishedBeforeTimeout = withTimeoutOrNull(300L) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        if (event.changes.count { it.pressed } > 1) {
                                            aborted = true
                                            return@withTimeoutOrNull true
                                        }
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                        if (change == null || change.isConsumed) {
                                            aborted = true
                                            return@withTimeoutOrNull true
                                        }
                                        if (!change.pressed) {
                                            liftedEarly = true
                                            upPos = change.position
                                            return@withTimeoutOrNull true
                                        }
                                        if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                            aborted = true
                                            return@withTimeoutOrNull true
                                        }
                                    }
                                }

                                if (aborted) return@awaitEachGesture

                                if (finishedBeforeTimeout == true && liftedEarly) {
                                    if (wasScrollingOnDown) {
                                        wasScrollingOnDown = false
                                    } else {
                                        handleTapLocal(upPos.x, upPos.y)
                                    }
                                    return@awaitEachGesture
                                }

                                // Long-press >= 300ms: activate Liquid Glass Magnifier Loupe on the touched PDF page
                                val canShowLoupe = finishedBeforeTimeout == null &&
                                    latestLoupeEnabled &&
                                    immersiveReady &&
                                    !isClosing &&
                                    !wasScrollingOnDown &&
                                    zoomScaleAnim.value <= 1.02f &&
                                    interaction.overlayState == ReaderOverlayState.None
                                val stageCoords = stageCoordsHolder[0]?.takeIf { it.isAttached }
                                if (canShowLoupe && stageCoords != null) {
                                    val touchInRoot = stageCoords.localToRoot(startPos)
                                    val rootOrigin = readerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot()
                                        ?: Offset.Zero

                                    var targetPageIdx = -1
                                    var targetCoords: LayoutCoordinates? = null
                                    if (style.readingFlow.isPaged) {
                                        val curIdx = pdfState.currentPageIndex
                                        val curCoords = pageCoordsMap[curIdx]?.takeIf { it.isAttached }
                                        if (curCoords != null && curCoords.boundsInRoot().contains(touchInRoot)) {
                                            targetPageIdx = curIdx
                                            targetCoords = curCoords
                                        }
                                    } else {
                                        for ((idx, coords) in pageCoordsMap) {
                                            if (coords.isAttached && coords.boundsInRoot().contains(touchInRoot)) {
                                                targetPageIdx = idx
                                                targetCoords = coords
                                                break
                                            }
                                        }
                                    }

                                    val bmp = if (targetPageIdx >= 0) {
                                        PdfPageBitmapCache.getPage(book.id, renderWidthPx, targetPageIdx)
                                            ?: if (targetPageIdx == 0) coverFallbackThumb else null
                                    } else {
                                        null
                                    }
                                    if (bmp != null && targetCoords != null) {
                                        val imgBoundsOverlay = targetCoords.boundsInRoot().translate(-rootOrigin.x, -rootOrigin.y)
                                        val initialTouchOverlay = touchInRoot - rootOrigin
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        mangaLoupeState.show(
                                            bitmap = bmp,
                                            imageBounds = imgBoundsOverlay,
                                            touchPosition = initialTouchOverlay,
                                        )
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                change.consume()
                                                if (!change.pressed || event.changes.count { it.pressed } > 1) {
                                                    break
                                                }
                                                val liveStage = stageCoordsHolder[0]?.takeIf { it.isAttached }
                                                if (liveStage != null) {
                                                    val liveOrigin = readerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot()
                                                        ?: rootOrigin
                                                    mangaLoupeState.move(liveStage.localToRoot(change.position) - liveOrigin)
                                                }
                                            }
                                        } finally {
                                            mangaLoupeState.dismiss()
                                        }
                                    }
                                }
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        if (pdfState.sessionFailed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
            ) {
                Text(
                    text = "无法打开此 PDF 文档",
                    color = readerPaper.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "文件可能已损坏、被移动，或带有打开密码保护。",
                    color = readerPaper.muted,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val isZoomed by remember { derivedStateOf { zoomScaleAnim.value > 1.02f } }
            val densityLocal = LocalDensity.current
            val availWPx = (screenWidthPx - horizPadPx * 2f).coerceAtLeast(1f)
            val availHPx = (screenHeightPx - topPadPx - bottomPadPx).coerceAtLeast(1f)
            val availAspect = availWPx / availHPx
            val (coverShadowBrush, coverShadowBrushRtl) = rememberCustomCoverShadowBrushes()
            val pdfModeKey = when {
                !style.readingFlow.isPaged -> 2
                style.readingFlow == ReadingFlowMode.curl -> 1
                else -> 0
            }

            @Composable
            fun RenderPdfPagedCard(pageIndex: Int) {
                val pageBmp = remember(book.id, renderWidthPx, pageIndex, bitmapTick) {
                    PdfPageBitmapCache.getPage(book.id, renderWidthPx, pageIndex)
                }
                val displayBmp = pageBmp ?: if (pageIndex == 0) coverFallbackThumb else null
                val pageAspect = remember(pdfState.session, pageIndex, aspectTick, defaultAspect) {
                    (pdfState.session?.getCachedAspectRatio(pageIndex) ?: defaultAspect).coerceIn(0.45f, 1.85f)
                }
                val hideForHeroFlight = pageIndex == 0 &&
                    (heroHiddenCoverSrc == pdfHeroSrcId || heroHiddenCoverSrc == PREDICTED_COVER_TARGET_SENTINEL)
                val fittedWPx: Float
                val fittedHPx: Float
                if (availAspect > pageAspect) {
                    fittedHPx = availHPx
                    fittedWPx = availHPx * pageAspect
                } else {
                    fittedWPx = availWPx
                    fittedHPx = availWPx / pageAspect
                }
                val fittedW = with(densityLocal) { fittedWPx.toDp() }
                val fittedH = with(densityLocal) { fittedHPx.toDp() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = topPadDp,
                            bottom = bottomPadDp,
                            start = horizPadDp,
                            end = horizPadDp,
                        ),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(width = fittedW, height = fittedH)
                            .graphicsLayer {
                                alpha = if (hideForHeroFlight) 0f else 1f
                            }
                            .then(
                                if (immersiveReady && !isClosing) {
                                    Modifier.shadow(
                                        elevation = if (isPaperDark) 10.dp else 4.dp,
                                        shape = RoundedCornerShape(3.dp),
                                        clip = false,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(RoundedCornerShape(3.dp))
                            .background(pageBackingColor)
                            .onGloballyPositioned { coords ->
                                pageCoordsMap[pageIndex] = coords
                            },
                    ) {
                        PdfBitmapSlot(
                            bookId = book.id,
                            bitmap = displayBmp,
                            pageIndex = pageIndex,
                            colorFilter = pageColorFilter,
                            enhanceEnabled = pdfEnhanceEnabled,
                            enhancePreset = activeEnhancePreset,
                            mutedColor = readerPaper.muted,
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = pdfModeKey,
                transitionSpec = {
                    fadeIn(
                        animationSpec = tween(durationMillis = 240, delayMillis = 50, easing = FastOutSlowInEasing),
                    ) togetherWith fadeOut(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    )
                },
                label = "pdfFlowModeCrossfade",
                modifier = Modifier.fillMaxSize(),
            ) { modeKey ->
                when (modeKey) {
                    1 -> {
                        CustomBitmapCurlPageStage(
                            curlController = pdfState.curlController,
                            totalPages = pdfState.totalPages,
                            overlayActive = !allowsViewportScroll || isZoomed,
                            isRtl = style.mangaRtlEnabled,
                            readerPaper = readerPaper,
                            contentVersion = bitmapTick + aspectTick,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val s = zoomScaleAnim.value
                                    scaleX = s
                                    scaleY = s
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                        ) { pageIndex ->
                            RenderPdfPagedCard(pageIndex)
                        }
                    }
                    0 -> {
                        val pdfPagerFlingBehavior = PagerDefaults.flingBehavior(
                            state = pdfState.pagerState,
                            snapAnimationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 460f,
                            ),
                        )
                        HorizontalPager(
                            state = pdfState.pagerState,
                            flingBehavior = pdfPagerFlingBehavior,
                            beyondViewportPageCount = if (immersiveReady || isClosing) 1 else 0,
                            reverseLayout = style.mangaRtlEnabled,
                            userScrollEnabled = allowsViewportScroll && !isZoomed,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val s = zoomScaleAnim.value
                                    scaleX = s
                                    scaleY = s
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                        ) { pageIndex ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .customPagedCoverPageTurn(
                                        readingFlow = style.readingFlow,
                                        pagerState = pdfState.pagerState,
                                        pageIndex = pageIndex,
                                        isRtl = style.mangaRtlEnabled,
                                        backgroundColor = readerPaper.background,
                                    )
                                    .customPagedCoverOverlay(
                                        readingFlow = style.readingFlow,
                                        pagerState = pdfState.pagerState,
                                        pageIndex = pageIndex,
                                        isRtl = style.mangaRtlEnabled,
                                        density = densityLocal.density,
                                        edgeTextColor = readerPaper.text,
                                        coverShadowBrush = coverShadowBrush,
                                        coverShadowBrushRtl = coverShadowBrushRtl,
                                    ),
                            ) {
                                RenderPdfPagedCard(pageIndex)
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = pdfState.scrollListState,
                            userScrollEnabled = allowsViewportScroll,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(
                                top = safeTop + 12.dp,
                                bottom = safeBottom + 44.dp,
                            ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                count = pdfState.totalPages,
                                key = { idx -> "pdf-scroll-$idx" },
                            ) { pageIndex ->
                                val pageBmp = remember(book.id, renderWidthPx, pageIndex, bitmapTick) {
                                    PdfPageBitmapCache.getPage(book.id, renderWidthPx, pageIndex)
                                }
                                val displayBmp = pageBmp ?: if (pageIndex == 0) coverFallbackThumb else null
                                val pageAspect = remember(pdfState.session, pageIndex, aspectTick, defaultAspect) {
                                    (pdfState.session?.getCachedAspectRatio(pageIndex) ?: defaultAspect).coerceIn(0.35f, 2.4f)
                                }
                                val itemHeightDp = with(densityLocal) {
                                    (screenWidthPx.toFloat() / pageAspect).coerceAtLeast(180f).toDp()
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(itemHeightDp)
                                        .background(pageBackingColor)
                                        .onGloballyPositioned { coords ->
                                            pageCoordsMap[pageIndex] = coords
                                        },
                                ) {
                                    PdfBitmapSlot(
                                        bookId = book.id,
                                        bitmap = displayBmp,
                                        pageIndex = pageIndex,
                                        colorFilter = pageColorFilter,
                                        enhanceEnabled = pdfEnhanceEnabled,
                                        enhancePreset = activeEnhancePreset,
                                        mutedColor = readerPaper.muted,
                                    )
                                }
                            }
                            item(key = "pdf-book-end") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                ) {
                                    Text(
                                        text = "— 全文完 —",
                                        color = readerPaper.muted.copy(alpha = 0.65f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (footerVisible) {
            ReaderPaperFooter(
                clockText = clockText,
                isPaperDark = isPaperDark,
                currentPage = 1,
                pageCount = 1,
                currentChapter = pdfState.currentPageIndex + 1,
                chapterCount = pdfState.totalPages.coerceAtLeast(1),
                isBookmarked = hasBookmarkHere,
                readerPaper = readerPaper,
                accentColor = footerAccentColor,
                horizontalPadding = footerHorizontalPadding,
                bottomPadding = footerBottomPadding,
                topFadePadding = 0.dp,
                scrollFadeBrush = null,
                isMangaPageMode = true,
                useLegibleTextShadow = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = footerAlphaState.value },
            )
        }
    }
}

@Composable
private fun PdfBitmapSlot(
    bookId: String,
    bitmap: ImageBitmap?,
    pageIndex: Int,
    colorFilter: ColorFilter?,
    enhanceEnabled: Boolean,
    enhancePreset: MangaEnhancePreset,
    mutedColor: Color,
) {
    val renderBmp = rememberEnhancedMangaBitmap(
        sourceKey = "pdf:$bookId:$pageIndex",
        sourceBitmap = bitmap,
        preset = if (enhanceEnabled) enhancePreset else MangaEnhancePreset.Off,
    )
    if (renderBmp != null) {
        Image(
            bitmap = renderBmp,
            contentDescription = "第 ${pageIndex + 1} 页",
            contentScale = ContentScale.FillBounds,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        var showSpinner by remember(pageIndex) { mutableStateOf(false) }
        LaunchedEffect(pageIndex) {
            delay(260L)
            showSpinner = true
        }
        if (showSpinner) {
            LiquidGlassActivityIndicator(
                color = mutedColor.copy(alpha = 0.45f),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
