package com.squartor.reader.ui.reader

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.HapticFeedbackConstants
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.data.EpubMediaAndResourceReader
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.glassSceneBackdrop
import java.io.ByteArrayInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun BoxScope.FixedLayoutEpubStageLayer(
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
    density: Float,
    view: View,
    interaction: ReaderInteractionState,
    fxlState: FixedLayoutReaderState,
    onFirstContentReady: () -> Unit,
    onPostBackdropDraw: ((DrawScope) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val appCacheDir = LocalContext.current.cacheDir
    val latestOnFirstContentReady by rememberUpdatedState(onFirstContentReady)
    val latestOnHeroCoverTargetChanged by rememberUpdatedState(onHeroCoverTargetChanged)
    var reportedReady by remember(book.id) { mutableStateOf(false) }

    val pageW = fxlState.meta.defaultViewportWidth.takeIf { it > 0 } ?: 1024
    val pageH = fxlState.meta.defaultViewportHeight.takeIf { it > 0 } ?: 1448
    val pageAspect = (pageW.toFloat() / pageH.toFloat()).coerceIn(0.45f, 1.85f)

    // 高清光栅化分辨率（与屏幕宽 1:1 对齐，最大 1080px 兼顾清晰度与瞬时渲染速度）
    val renderWidthPx = screenWidthPx.coerceIn(720, 1080)
    val renderHeightPx = (renderWidthPx.toFloat() / pageAspect).roundToInt().coerceIn(720, 2048)

    val topPadDp = safeTop + 20.dp
    val bottomPadDp = safeBottom + 28.dp
    val horizPadDp = 8.dp
    val topPadPx = with(LocalDensity.current) { topPadDp.toPx() }
    val bottomPadPx = with(LocalDensity.current) { bottomPadDp.toPx() }
    val horizPadPx = with(LocalDensity.current) { horizPadDp.toPx() }

    val coverFallbackThumb = remember(book.id, book.coverPath, CoverAssetCache.versionTick) {
        CoverAssetCache.getThumb(book.id)
    }

    // 同步在 Frame 0 上报固定版式第 0 页的精确落位矩形，让 Hero 封面放大动画沿单条丝滑轨迹精准落位，零跳变；
    // 同时把封面位图登记进 ReaderImageCache，确保 Hero 无缝交接 2 帧内干净撤掉浮层。
    val fxlCoverTargetRect = remember(screenWidthPx, screenHeightPx, topPadPx, bottomPadPx, horizPadPx, pageAspect) {
        computeFixedLayoutPagedCardRect(
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            topPadPx = topPadPx,
            bottomPadPx = bottomPadPx,
            horizontalPadPx = horizPadPx,
            pageAspect = pageAspect,
        )
    }
    val fxlHeroSrcId = "fxl-cover-${book.id}"
    val page0CachedOrFallback = FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, 0) ?: coverFallbackThumb
    if (fxlState.currentSpineIndex == 0 && style.readingFlow.isPaged && page0CachedOrFallback != null) {
        if (ReaderImageCache.getBitmap(fxlHeroSrcId) == null) {
            ReaderImageCache.putBitmap(fxlHeroSrcId, page0CachedOrFallback)
        }
    }
    val lastReportedHeroRef = remember(book.id) { arrayOfNulls<Pair<String?, Rect?>>(1) }
    val activeHeroPair: Pair<String?, Rect?> = if (
        fxlState.currentSpineIndex == 0 &&
        style.readingFlow.isPaged &&
        page0CachedOrFallback != null
    ) {
        fxlHeroSrcId to fxlCoverTargetRect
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
    val workerCount = 2
    val rasterizers = remember(book.id, fxlState.epubArchiveSource) {
        List(workerCount) { FixedLayoutOffscreenRasterizer() }
    }
    val fxlDrawMutex = remember(book.id) { Mutex() }
    val workerAttached = remember(book.id) { mutableStateListOf(false, false) }
    val inFlightPages = remember(book.id) { mutableSetOf<Int>() }
    val workerSignals = remember(book.id) { List(workerCount) { Channel<Unit>(Channel.CONFLATED) } }
    val notifyAllWorkers = remember(book.id) {
        {
            for (ch in workerSignals) {
                ch.trySend(Unit)
            }
        }
    }
    val scrollDirRef = remember(book.id) { intArrayOf(1) }
    val lastCenterRef = remember(book.id) { intArrayOf(fxlState.currentSpineIndex) }

    // 封面第 0 页或已命中缓存的页面在 Frame 0 立刻宣告就绪；
    // 未缓存的内页冷打开时，保持 Hero 封面平稳居中展示，等真实页图画好并提交一帧后再宣告就绪，
    // 彻底消除“未画完就过早淡入空白白框、导致封面四周闪出白边再突变”的双重跳变！
    val initialPageCachedOrCover = fxlState.currentSpineIndex == 0 ||
        FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, fxlState.currentSpineIndex) != null
    LaunchedEffect(book.id, initialPageCachedOrCover) {
        if (!reportedReady && initialPageCachedOrCover) {
            reportedReady = true
            latestOnFirstContentReady()
        } else if (!reportedReady) {
            // 安全兜底上限，防止异常损坏页无限等待
            delay(2600L)
            if (!reportedReady) {
                reportedReady = true
                latestOnFirstContentReady()
            }
        }
    }

    // 无论是否命中缓存，都等 Hero 弹射动画落位后再挂载离屏光栅化 WebView，
    // 确保开书飞行全程 144Hz 满帧，绝不被 Chromium 初始化卡住主线程！
    var heroFlightSettled by remember(book.id) { mutableStateOf(immersiveReady) }
    LaunchedEffect(book.id, immersiveReady) {
        if (immersiveReady) {
            heroFlightSettled = true
        } else if (!heroFlightSettled) {
            delay(if (initialPageCachedOrCover) 420L else 340L)
            heroFlightSettled = true
        }
    }
    val shouldMountRasterizer = !isClosing && (immersiveReady || heroFlightSettled)
    // 第二个 WebView 错峰 180ms 挂载，避免双实例在同一帧或相邻帧同时初始化
    var shouldMountSecondWorker by remember(book.id) { mutableStateOf(false) }
    LaunchedEffect(shouldMountRasterizer, workerAttached[0]) {
        if (shouldMountRasterizer && workerAttached[0] && !shouldMountSecondWorker) {
            delay(180L)
            shouldMountSecondWorker = true
        }
    }

    // 监听当前页变化与阅读方向，实时唤醒 2 路光栅化工作协程
    LaunchedEffect(book.id, fxlState.currentSpineIndex, workerAttached[0], workerAttached[1]) {
        val cur = fxlState.currentSpineIndex
        val prev = lastCenterRef[0]
        if (cur != prev) {
            scrollDirRef[0] = if (cur > prev) 1 else -1
            lastCenterRef[0] = cur
        }
        notifyAllWorkers()
    }

    // 双 WebView 并行动态优先级调度队列：
    // - 屏内可见页（当前页 + 滚动模式下一页）最高优并行渲染，滚动期间照常后台解码加载、就绪立显；
    // - 按阅读方向提前预热多达 8 页（+1..+8 / -1..-3），快速连续翻页零白屏等待；
    // - 正常滑过相邻页时不取消即将画完的页面（避免重复丢弃成果），仅在跨页远跳（>6 页）时立刻抢占新视口。
    for (workerIdx in 0 until workerCount) {
        LaunchedEffect(
            book.id,
            workerIdx,
            workerAttached[workerIdx],
            renderWidthPx,
            renderHeightPx,
            style.readingFlow.isPaged,
            isClosing,
        ) {
            if (!workerAttached[workerIdx] || isClosing) return@LaunchedEffect
            val rasterizer = rasterizers[workerIdx]
            val isPaged = style.readingFlow.isPaged
            val isMotionActive: () -> Boolean = {
                fxlState.programmaticMoveCount > 0 ||
                    fxlState.curlController.isCurling ||
                    if (isPaged) {
                        fxlState.pagerState.isScrollInProgress ||
                            abs(fxlState.pagerState.currentPageOffsetFraction) > 0.002f
                    } else {
                        fxlState.scrollListState.isScrollInProgress
                    }
            }
            suspend fun awaitMotionQuiet(quietMs: Long) {
                while (true) {
                    if (isMotionActive()) {
                        snapshotFlow { !isMotionActive() }.first { it }
                    }
                    delay(quietMs)
                    if (!isMotionActive()) return
                }
            }
            fun pickNextPage(): Pair<Int, Boolean>? {
                val center = fxlState.currentSpineIndex
                val forward = scrollDirRef[0] >= 0
                if (!isPaged) {
                    // Scroll mode displays 1-2 pages simultaneously on screen: prioritize EVERY visible
                    // item immediately with zero motion-quiet gate so bottom half never spins!
                    val visibleIndices = fxlState.scrollListState.layoutInfo.visibleItemsInfo
                        .map { it.index }
                        .filter { it in 0 until fxlState.totalPages }
                    val visibleSet = if (visibleIndices.isNotEmpty()) {
                        visibleIndices
                    } else {
                        listOf(center, (center + 1).coerceAtMost(fxlState.totalPages - 1)).distinct()
                    }
                    for (idx in visibleSet) {
                        if (idx in inFlightPages) continue
                        if (FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, idx) != null) {
                            if (!reportedReady && idx == fxlState.currentSpineIndex) {
                                reportedReady = true
                                latestOnFirstContentReady()
                            }
                            continue
                        }
                        return idx to true
                    }
                }
                val offsets = when {
                    forward && isPaged -> intArrayOf(0, 1, -1, 2, 3, 4, -2)
                    forward && !isPaged -> intArrayOf(0, 1, 2, -1, 3, 4, -2)
                    !forward && isPaged -> intArrayOf(0, -1, 1, -2, -3, -4, 2)
                    else -> intArrayOf(0, -1, 1, -2, -3, -4, 2)
                }
                for (offset in offsets) {
                    val idx = center + offset
                    if (idx !in 0 until fxlState.totalPages) continue
                    if (idx in inFlightPages) continue
                    if (FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, idx) != null) {
                        if (!reportedReady && idx == fxlState.currentSpineIndex) {
                            reportedReady = true
                            latestOnFirstContentReady()
                        }
                        continue
                    }
                    val isVisibleNow = offset == 0 || (!isPaged && offset == 1)
                    return idx to isVisibleNow
                }
                return null
            }

            while (true) {
                ensureActive()
                val next = pickNextPage()
                if (next == null) {
                    workerSignals[workerIdx].receive()
                    continue
                }
                val (idx, isVisibleNow) = next
                inFlightPages.add(idx)
                try {
                    val entryHref = fxlState.meta.spineEntryHrefs.getOrNull(idx) ?: continue
                    val clean = EpubMediaAndResourceReader.normalizeEpubHref(entryHref.substringBefore('#'))
                    val url = "https://$FIXED_LAYOUT_VIRTUAL_HOST/$clean"
                    // Fast IO-only path (disk bitmap cache ~8ms + pure-image spine decode ~12ms):
                    // 0ms main-thread cost, so run immediately even mid-scroll/mid-turn!
                    var rendered: ImageBitmap? = FixedLayoutPageBitmapCache.tryLoadDiskPage(
                        cacheDir = appCacheDir,
                        bookId = book.id,
                        epubArchiveSource = fxlState.epubArchiveSource,
                        renderWidthPx = renderWidthPx,
                        spineIndex = idx,
                    ) ?: tryFastDecodePureImageSpinePage(
                        epubArchiveSource = fxlState.epubArchiveSource,
                        bookDir = fxlState.bookDir,
                        spineEntryHref = entryHref,
                        targetWidthPx = renderWidthPx,
                        targetHeightPx = renderHeightPx,
                    )
                    if (rendered == null) {
                        if (!isVisibleNow) {
                            // Gate WebView `loadUrl()` + `draw()` strictly after page motion settles
                            // so background prefetch never steals VSync from active turns.
                            awaitMotionQuiet(if (isPaged) 180L else 70L)
                            ensureActive()
                        }
                        coroutineScope {
                            var farJumpWatcher: Job? = null
                            val renderJob = launch {
                                rendered = rasterizer.renderPageToBitmap(
                                    url = url,
                                    targetWidthPx = renderWidthPx,
                                    targetHeightPx = renderHeightPx,
                                    drawMutex = fxlDrawMutex,
                                    awaitIdleBeforeDraw = if (isVisibleNow) null else {
                                        { awaitMotionQuiet(if (isPaged) 130L else 50L) }
                                    },
                                    postDrawQuietMs = if (isVisibleNow) 0L else 36L,
                                    diskCacheDir = appCacheDir,
                                    epubArchiveSource = fxlState.epubArchiveSource,
                                    spineIndex = idx,
                                )
                            }
                            farJumpWatcher = launch {
                                snapshotFlow { fxlState.currentSpineIndex }.first { cur ->
                                    abs(cur - idx) > 6
                                }
                                renderJob.cancel()
                            }
                            renderJob.join()
                            farJumpWatcher.cancel()
                        }
                    }
                    val finalBmp = rendered
                    if (finalBmp != null) {
                        FixedLayoutPageBitmapCache.putPage(book.id, renderWidthPx, idx, finalBmp)
                        if (idx == 0) {
                            ReaderImageCache.putBitmap(fxlHeroSrcId, finalBmp)
                        }
                        if (abs(idx - fxlState.currentSpineIndex) <= 1 || !isPaged) {
                            bitmapTick++
                        }
                        if (!reportedReady && idx == fxlState.currentSpineIndex) {
                            withFrameNanos { }
                            reportedReady = true
                            latestOnFirstContentReady()
                        }
                    }
                } finally {
                    inFlightPages.remove(idx)
                    notifyAllWorkers()
                }
            }
        }
    }

    // Auto-dismiss Chrome bar once user starts swiping, curling, or scrolling manually
    LaunchedEffect(style.readingFlow, fxlState) {
        snapshotFlow {
            val moving = if (style.readingFlow == ReadingFlowMode.curl) {
                fxlState.curlController.isCurling
            } else if (style.readingFlow.isPaged) {
                fxlState.pagerState.isScrollInProgress && fxlState.programmaticMoveCount == 0
            } else {
                fxlState.scrollListState.isScrollInProgress && fxlState.programmaticMoveCount == 0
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
    val isRtl = fxlState.meta.pageProgressionRtl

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
                isMangaRtl = isRtl,
            )
        ) {
            ReaderTapAction.PreviousPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                fxlState.goToPreviousPage(tapYRatio = tapYRatio)
            }
            ReaderTapAction.NextPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                fxlState.goToNextPage(tapYRatio = tapYRatio)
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
        loupeActive = false,
    )

    val footerAlphaState = animateFloatAsState(
        targetValue = if (interaction.overlayState == ReaderOverlayState.None) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "fxlFooterAlpha",
    )
    val footerVisible by remember { derivedStateOf { footerAlphaState.value > 0.01f } }
    val footerHorizontalPadding = maxOf(style.pageMargin.dp, 20.dp)
    val footerBottomPadding = maxOf(navBarBottom + 4.dp, 10.dp)
    val footerAccentColor = if (isPaperDark) effectiveGlassPalette.primarySoft else effectiveGlassPalette.accentText
    val hasBookmarkHere = remember(book.bookmarks, fxlState.displayChapterIndex, fxlState.mappedChapterTuple.second) {
        val (ch, pg, _) = fxlState.mappedChapterTuple
        book.bookmarks.any { it.chapterIndex == ch && it.page == pg }
    }

    val zoomScaleAnim = remember { Animatable(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var wasScrollingOnDown by remember { mutableStateOf(false) }
    LaunchedEffect(fxlState.currentSpineIndex) {
        if (zoomScaleAnim.value > 1.01f || panOffset != Offset.Zero) {
            zoomScaleAnim.snapTo(1f)
            panOffset = Offset.Zero
            fxlState.zoomScale = 1f
        }
    }

    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        // 双路离屏软件图层光栅化 WebView 池：位于不透明阅读背景正后方、保持在屏内坐标 (0,0) 与 alpha=1f，
        // 让 Chromium 保持全速并发排版与解图（绝不被后台节流），同时用户完全不可见，也不进入前台 144Hz 翻页层！
        if (shouldMountRasterizer) {
            val renderWDp = with(LocalDensity.current) { renderWidthPx.toDp() }
            val renderHDp = with(LocalDensity.current) { renderHeightPx.toDp() }
            for (workerIdx in 0 until workerCount) {
                if (workerIdx == 1 && !shouldMountSecondWorker) continue
                val worker = rasterizers[workerIdx]
                AndroidView(
                    factory = { ctx ->
                        FixedLayoutWebViewPool.acquire(ctx).apply {
                            // 使用硬件默认图层 (LAYER_TYPE_NONE)：彻底消除 Chromium 每次后台 invalidate 触发
                            // ViewRootImpl 在 UI 线程做 40~60ms 全屏软件光栅化 + 6.6MB 纹理上传的双重开销！
                            setLayerType(View.LAYER_TYPE_NONE, null)
                            setBackgroundColor(AndroidColor.WHITE)
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            overScrollMode = View.OVER_SCROLL_NEVER
                            isClickable = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = false
                                allowFileAccess = false
                                allowContentAccess = false
                                builtInZoomControls = false
                                displayZoomControls = false
                                useWideViewPort = true
                                loadWithOverviewMode = false
                                textZoom = 100
                                cacheMode = WebSettings.LOAD_DEFAULT
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                blockNetworkLoads = false
                            }
                            addJavascriptInterface(worker.jsBridge, "__sqFxlBridge")
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val uri = request?.url ?: return emptyForbiddenResponse()
                                    if (!FIXED_LAYOUT_VIRTUAL_HOST.equals(uri.host, ignoreCase = true)) {
                                        return emptyForbiddenResponse()
                                    }
                                    val rawPath = uri.path?.trimStart('/').orEmpty()
                                    if (rawPath.isEmpty()) return emptyNotFoundResponse()
                                    val mime = EpubStreamEngine.resolveEpubResourceMimeType(rawPath)
                                    val isHtmlDoc = mime == "application/xhtml+xml" || mime == "text/html"
                                    val isSharedStaticAsset = mime == "text/css" ||
                                        mime.startsWith("font/") ||
                                        mime.startsWith("image/") ||
                                        mime.startsWith("application/font") ||
                                        mime == "application/vnd.ms-opentype"
                                    val bytes = FixedLayoutPageBitmapCache.getOrLoadSharedAsset(
                                        epubArchiveSource = fxlState.epubArchiveSource,
                                        bookDir = fxlState.bookDir,
                                        entryPath = rawPath,
                                        isCacheableStaticAsset = isSharedStaticAsset,
                                    ) ?: return emptyNotFoundResponse()
                                    val finalBytes = if (isHtmlDoc) {
                                        val rawText = bytes.toString(Charsets.UTF_8)
                                        val vp = EpubStreamEngine.parseFixedLayoutViewport(rawText)
                                        val pw = vp?.first ?: pageW
                                        val ph = vp?.second ?: pageH
                                        injectFixedLayoutFitMarkup(
                                            rawHtml = rawText,
                                            pageWidth = pw,
                                            pageHeight = ph,
                                            isXhtml = mime == "application/xhtml+xml",
                                        ).toByteArray(Charsets.UTF_8)
                                    } else {
                                        bytes
                                    }
                                    val headers = mapOf(
                                        "Access-Control-Allow-Origin" to "*",
                                        "Cache-Control" to if (isSharedStaticAsset) "public, max-age=86400" else "no-store",
                                    )
                                    return WebResourceResponse(
                                        mime,
                                        if (isHtmlDoc || mime == "text/css" || mime == "image/svg+xml") "UTF-8" else null,
                                        200,
                                        "OK",
                                        headers,
                                        ByteArrayInputStream(finalBytes),
                                    )
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val expected = worker.targetUrl
                                    if (expected == null || url.isNullOrEmpty() || url.substringBefore('#') == expected.substringBefore('#')) {
                                        worker.pendingFinished?.complete(Unit)
                                    }
                                }
                            }
                            worker.webView = this
                            workerAttached[workerIdx] = true
                        }
                    },
                    onRelease = { wv ->
                        workerAttached[workerIdx] = false
                        if (worker.webView === wv) {
                            worker.webView = null
                        }
                        worker.pendingFinished?.complete(Unit)
                        worker.pendingPainted?.complete(Unit)
                        FixedLayoutWebViewPool.release(wv)
                    },
                    modifier = Modifier.size(width = renderWDp, height = renderHDp),
                )
            }
        }

        // 不透明前景阅读舞台（完全遮盖后方光栅化 WebView，144Hz 纯 GPU 渲染！）
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                            .pointerInput(style.readingFlow, fxlState) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    wasScrollingOnDown = if (style.readingFlow == ReadingFlowMode.curl) {
                                        fxlState.curlController.isCurling
                                    } else if (style.readingFlow.isPaged) {
                                        fxlState.pagerState.isScrollInProgress && fxlState.programmaticMoveCount == 0
                                    } else {
                                        fxlState.scrollListState.isScrollInProgress && fxlState.programmaticMoveCount == 0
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
                                            fxlState.zoomScale = newScale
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
                            .pointerInput(style.readingFlow.isPaged, style.tapPageTurnEnabled, style.reverseTapPageTurn, screenWidthPx) {
                                val touchSlop = viewConfiguration.touchSlop
                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                                    val startPos = down.position
                                    val downTime = down.uptimeMillis
                                    val pointerId = down.id
                                    var cancelled = false
                                    var upPos = startPos
                                    var upTime = downTime
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        if (event.changes.count { it.pressed } > 1) {
                                            cancelled = true
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                        if (change == null || change.isConsumed) {
                                            cancelled = true
                                            break
                                        }
                                        if (!change.pressed) {
                                            upPos = change.position
                                            upTime = change.uptimeMillis
                                            break
                                        }
                                        if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                            cancelled = true
                                            break
                                        }
                                    }
                                    if (!cancelled &&
                                        upTime - downTime <= longPressTimeout &&
                                        hypot(upPos.x - startPos.x, upPos.y - startPos.y) <= touchSlop
                                    ) {
                                        if (wasScrollingOnDown) {
                                            wasScrollingOnDown = false
                                        } else {
                                            handleTapLocal(upPos.x, upPos.y)
                                        }
                                    }
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {

        // 前台 144Hz 纯 GPU Compose 渲染层（完整支持 覆盖 / 平移 / 仿真 / 滚动 4 模式 + 模式切换柔和交叉溶出！）
        val isZoomed by remember { derivedStateOf { zoomScaleAnim.value > 1.02f } }
        val densityLocal = LocalDensity.current
        val availWPx = (screenWidthPx - horizPadPx * 2f).coerceAtLeast(1f)
        val availHPx = (screenHeightPx - topPadPx - bottomPadPx).coerceAtLeast(1f)
        val availAspect = availWPx / availHPx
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
        val (coverShadowBrush, coverShadowBrushRtl) = rememberCustomCoverShadowBrushes()
        val fxlModeKey = when {
            !style.readingFlow.isPaged -> 2
            style.readingFlow == ReadingFlowMode.curl -> 1
            else -> 0
        }

        @Composable
        fun RenderFixedLayoutPagedCard(
            pageIndex: Int,
            animateFadeIn: Boolean = true,
        ) {
            val pageBmp = remember(book.id, renderWidthPx, pageIndex, bitmapTick) {
                FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, pageIndex)
            }
            val displayBmp = pageBmp ?: if (pageIndex == 0) coverFallbackThumb else null
            val hideForHeroFlight = pageIndex == 0 &&
                (heroHiddenCoverSrc == fxlHeroSrcId || heroHiddenCoverSrc == PREDICTED_COVER_TARGET_SENTINEL)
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
                        .shadow(
                            elevation = if (isPaperDark) 10.dp else 4.dp,
                            shape = RoundedCornerShape(3.dp),
                            clip = false,
                        )
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White),
                ) {
                    FixedLayoutBitmapSlot(
                        bitmap = displayBmp,
                        pageIndex = pageIndex,
                        mutedColor = readerPaper.muted,
                        animateFadeIn = animateFadeIn,
                    )
                }
            }
        }

        AnimatedContent(
            targetState = fxlModeKey,
            transitionSpec = {
                fadeIn(
                    animationSpec = tween(durationMillis = 240, delayMillis = 50, easing = FastOutSlowInEasing),
                ) togetherWith fadeOut(
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                )
            },
            label = "fxlFlowModeCrossfade",
            modifier = Modifier.fillMaxSize(),
        ) { modeKey ->
            when (modeKey) {
                1 -> {
                    CustomBitmapCurlPageStage(
                        curlController = fxlState.curlController,
                        totalPages = fxlState.totalPages,
                        overlayActive = !allowsViewportScroll || isZoomed,
                        isRtl = isRtl,
                        readerPaper = readerPaper,
                        contentVersion = bitmapTick,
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
                        RenderFixedLayoutPagedCard(pageIndex = pageIndex, animateFadeIn = false)
                    }
                }
                0 -> {
                    val fxlPagerFlingBehavior = PagerDefaults.flingBehavior(
                        state = fxlState.pagerState,
                        snapAnimationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 460f,
                        ),
                    )
                    HorizontalPager(
                        state = fxlState.pagerState,
                        reverseLayout = isRtl,
                        flingBehavior = fxlPagerFlingBehavior,
                        beyondViewportPageCount = if (immersiveReady || isClosing) 1 else 0,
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
                                    pagerState = fxlState.pagerState,
                                    pageIndex = pageIndex,
                                    isRtl = isRtl,
                                    backgroundColor = readerPaper.background,
                                )
                                .customPagedCoverOverlay(
                                    readingFlow = style.readingFlow,
                                    pagerState = fxlState.pagerState,
                                    pageIndex = pageIndex,
                                    isRtl = isRtl,
                                    density = density,
                                    edgeTextColor = readerPaper.text,
                                    coverShadowBrush = coverShadowBrush,
                                    coverShadowBrushRtl = coverShadowBrushRtl,
                                ),
                        ) {
                            RenderFixedLayoutPagedCard(pageIndex)
                        }
                    }
                }
                else -> {
                    val itemHeightDp = with(LocalDensity.current) {
                        (screenWidthPx.toFloat() / pageAspect).coerceAtLeast(180f).toDp()
                    }
                    LazyColumn(
                        state = fxlState.scrollListState,
                        userScrollEnabled = allowsViewportScroll,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(
                            top = safeTop + 12.dp,
                            bottom = safeBottom + 44.dp,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(
                            count = fxlState.totalPages,
                            key = { idx -> "fxl-scroll-$idx" },
                        ) { pageIndex ->
                            val pageBmp = remember(book.id, renderWidthPx, pageIndex, bitmapTick) {
                                FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, pageIndex)
                            }
                            val displayBmp = pageBmp ?: if (pageIndex == 0) coverFallbackThumb else null
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeightDp)
                                    .background(Color.White),
                            ) {
                                FixedLayoutBitmapSlot(
                                    bitmap = displayBmp,
                                    pageIndex = pageIndex,
                                    mutedColor = readerPaper.muted,
                                )
                            }
                        }
                        item(key = "fxl-book-end") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                            ) {
                                Text(
                                    text = "— 全书完 —",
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

        if (footerVisible) {
            ReaderPaperFooter(
                clockText = clockText,
                isPaperDark = isPaperDark,
                currentPage = fxlState.currentSpineIndex + 1,
                pageCount = fxlState.totalPages.coerceAtLeast(1),
                currentChapter = fxlState.displayChapterIndex + 1,
                chapterCount = book.chapters.size.coerceAtLeast(1),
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
}

@Composable
private fun FixedLayoutBitmapSlot(
    bitmap: ImageBitmap?,
    pageIndex: Int,
    mutedColor: Color,
    animateFadeIn: Boolean = true,
) {
    val initiallyReady = remember(pageIndex, animateFadeIn) { !animateFadeIn || bitmap != null }
    val fadeAlpha = remember(pageIndex, animateFadeIn) { Animatable(if (initiallyReady) 1f else 0f) }
    LaunchedEffect(pageIndex, bitmap != null, animateFadeIn) {
        if (bitmap != null) {
            if (!animateFadeIn || initiallyReady) {
                fadeAlpha.snapTo(1f)
            } else if (fadeAlpha.value < 0.99f) {
                fadeAlpha.animateTo(1f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
            }
        } else {
            fadeAlpha.snapTo(if (animateFadeIn) 0f else 1f)
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "第 ${pageIndex + 1} 页",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (animateFadeIn) fadeAlpha.value else 1f },
        )
    } else {
        var showSpinner by remember(pageIndex) { mutableStateOf(false) }
        LaunchedEffect(pageIndex) {
            delay(280L)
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

private fun emptyForbiddenResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

private fun emptyNotFoundResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
