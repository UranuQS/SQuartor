package com.squartor.reader.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.data.EpubFixedLayoutMetadata
import com.squartor.reader.data.EpubMediaAndResourceReader
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import java.io.ByteArrayInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal const val FIXED_LAYOUT_VIRTUAL_HOST = "squartor-fxl.local"

/**
 * 在已有书籍目录（`BookEntry.chapters`）与固定版式全书书脊页列表（`spineEntryHrefs`）之间做双向映射：
 * 即使书籍早前已导入（按目录合并成较少的章节），打开后也能精确按全书每一页渲染、定位、跳转与续读。
 */
internal class FixedLayoutChapterMapper(
    chapters: List<ReaderChapter>,
    val spineEntryHrefs: List<String>,
) {
    val totalSpinePages: Int = spineEntryHrefs.size.coerceAtLeast(1)
    private val chapterCount: Int = chapters.size.coerceAtLeast(1)
    private val chapterStartSpine: IntArray

    init {
        val normalizedSpine = spineEntryHrefs.map { normalizeHrefKey(it) }
        val spineBasenames = normalizedSpine.map { EpubMediaAndResourceReader.posixBasename(it) }
        val starts = IntArray(chapterCount)
        var lastFound = 0
        for (i in 0 until chapterCount) {
            val rawHref = chapters.getOrNull(i)?.href.orEmpty()
            val clean = normalizeHrefKey(rawHref)
            var matched = -1
            if (clean.isNotEmpty()) {
                matched = normalizedSpine.indexOfFirst { it == clean }
                if (matched < 0) {
                    val suffix = "/$clean"
                    matched = normalizedSpine.indexOfFirst { it.endsWith(suffix) || clean.endsWith("/$it") }
                }
                if (matched < 0) {
                    val base = EpubMediaAndResourceReader.posixBasename(clean)
                    if (base.isNotEmpty()) {
                        matched = spineBasenames.indexOfFirst { it == base }
                    }
                }
            }
            if (matched >= 0) {
                starts[i] = matched.coerceIn(0, totalSpinePages - 1)
                lastFound = starts[i]
            } else {
                starts[i] = if (i == 0) 0 else lastFound
            }
        }
        chapterStartSpine = starts
    }

    fun resolveInitialSpineIndex(book: BookEntry): Int {
        val chIdx = book.currentChapterIndex.coerceIn(0, chapterCount - 1)
        val base = chapterStartSpine[chIdx]
        return (base + book.currentPage.coerceAtLeast(0)).coerceIn(0, totalSpinePages - 1)
    }

    fun mapChapterToSpine(chapterIndex: Int, pageInChapter: Int = 0): Int {
        val chIdx = chapterIndex.coerceIn(0, chapterCount - 1)
        return (chapterStartSpine[chIdx] + pageInChapter.coerceAtLeast(0)).coerceIn(0, totalSpinePages - 1)
    }

    fun mapSpineToChapterAndPage(spineIndex: Int): Triple<Int, Int, Int> {
        val safeSpine = spineIndex.coerceIn(0, totalSpinePages - 1)
        var resolvedCh = 0
        for (i in 0 until chapterCount) {
            if (chapterStartSpine[i] <= safeSpine) {
                resolvedCh = i
            } else {
                break
            }
        }
        val start = chapterStartSpine[resolvedCh]
        var nextStart = totalSpinePages
        for (i in (resolvedCh + 1) until chapterCount) {
            if (chapterStartSpine[i] > start) {
                nextStart = chapterStartSpine[i]
                break
            }
        }
        val pageInChapter = (safeSpine - start).coerceAtLeast(0)
        val pagesInChapter = (nextStart - start).coerceAtLeast(1)
        return Triple(resolvedCh, pageInChapter, pagesInChapter)
    }

    companion object {
        private fun normalizeHrefKey(raw: String): String =
            EpubMediaAndResourceReader.normalizeEpubHref(
                EpubMediaAndResourceReader.decodeLooseUriComponent(
                    raw.substringBefore('#').substringBefore('?').trim(),
                ),
            ).lowercase()
    }
}

private val fxlViewportTagReplaceRegex =
    Regex("""<meta\b[^>]*\bname\s*=\s*["']viewport["'][^>]*>""", RegexOption.IGNORE_CASE)

/**
 * 为固定版式 EPUB 页面注入等比缩放与无溢出适配样式/脚本：
 * - 替换原书固定 pixel viewport，使 WebView 严格按组件尺寸布局；
 * - 按 `Math.min(vw / pageW, vh / pageH)` 居中缩放 `body`，保留底图、内嵌字体与绝对坐标文字 100% 原始排版；
 * - `.xhtml` 使用合法 XML `<![CDATA[...]]>`，避免自闭合 `<div .../>` 在 HTML5 模式下错位。
 */
internal fun injectFixedLayoutFitMarkup(
    rawHtml: String,
    pageWidth: Int,
    pageHeight: Int,
    isXhtml: Boolean,
): String {
    val safeW = pageWidth.coerceIn(200, 12000)
    val safeH = pageHeight.coerceIn(200, 12000)
    val viewportMeta = if (isXhtml) {
        """<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>"""
    } else {
        """<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">"""
    }
    val styleTag = """<style id="squartor-fxl-fit" type="text/css">html{margin:0!important;padding:0!important;width:100%!important;height:100%!important;overflow:hidden!important;background:#ffffff!important;-webkit-text-size-adjust:none!important;}body{margin:0!important;padding:0!important;overflow:hidden!important;background:#ffffff;}</style>"""
    val jsBody = """
(function(){
  var pw=$safeW,ph=$safeH;
  function fit(){
    var b=document.body;
    if(!b)return;
    var vw=window.innerWidth||document.documentElement.clientWidth||pw;
    var vh=window.innerHeight||document.documentElement.clientHeight||ph;
    if(vw<=0||vh<=0)return;
    var s=Math.min(vw/pw,vh/ph);
    var tx=(vw-pw*s)*0.5;
    var ty=(vh-ph*s)*0.5;
    b.style.position='fixed';
    b.style.left=tx+'px';
    b.style.top=ty+'px';
    b.style.width=pw+'px';
    b.style.height=ph+'px';
    b.style.margin='0';
    b.style.padding='0';
    b.style.overflow='hidden';
    b.style.transformOrigin='0 0';
    b.style.webkitTransformOrigin='0 0';
    b.style.transform='scale('+s+')';
    b.style.webkitTransform='scale('+s+')';
  }
  window.addEventListener('DOMContentLoaded',fit);
  window.addEventListener('load',fit);
  window.addEventListener('resize',fit);
  fit();
})();
""".trimIndent()
    val scriptTag = if (isXhtml) {
        "<script type=\"text/javascript\">//<![CDATA[\n$jsBody\n//]]></script>"
    } else {
        "<script type=\"text/javascript\">\n$jsBody\n</script>"
    }
    val stripped = fxlViewportTagReplaceRegex.replace(rawHtml, "")
    val injection = "$viewportMeta\n$styleTag\n$scriptTag\n"
    val headClose = stripped.indexOf("</head>", ignoreCase = true)
    if (headClose >= 0) {
        return stripped.substring(0, headClose) + injection + stripped.substring(headClose)
    }
    val bodyOpen = stripped.indexOf("<body", ignoreCase = true)
    if (bodyOpen >= 0) {
        return stripped.substring(0, bodyOpen) + "<head>$injection</head>" + stripped.substring(bodyOpen)
    }
    return "$injection$stripped"
}

@Stable
internal class FixedLayoutReaderState(
    val epubArchiveSource: String,
    val bookDir: String,
    val meta: EpubFixedLayoutMetadata,
    val mapper: FixedLayoutChapterMapper,
    val pagerState: PagerState,
    val scrollListState: LazyListState,
    private val scope: CoroutineScope,
    initialSpineIndex: Int,
) {
    var currentSpineIndex by mutableIntStateOf(initialSpineIndex.coerceIn(0, mapper.totalSpinePages - 1))
    var zoomScale by mutableFloatStateOf(1f)
    var isPagedMode by mutableStateOf(true)
    var programmaticMoveCount by mutableIntStateOf(0)

    val totalPages: Int get() = mapper.totalSpinePages
    val mappedChapterTuple: Triple<Int, Int, Int>
        get() = mapper.mapSpineToChapterAndPage(currentSpineIndex)
    val displayChapterIndex: Int get() = mappedChapterTuple.first
    val displayPageTitle: String get() = "第 ${currentSpineIndex + 1} / $totalPages 页"
    val overallProgress: Double
        get() = ((currentSpineIndex + 1).toDouble() / totalPages.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)

    fun jumpToSpinePage(targetIndex: Int, animated: Boolean = false) {
        val safe = targetIndex.coerceIn(0, totalPages - 1)
        currentSpineIndex = safe
        scope.launch {
            programmaticMoveCount++
            try {
                if (isPagedMode) {
                    if (animated && abs(pagerState.currentPage - safe) <= 2) {
                        pagerState.animateScrollToPage(safe)
                    } else {
                        pagerState.scrollToPage(safe)
                    }
                } else {
                    scrollListState.scrollToItem(safe, 0)
                }
            } finally {
                programmaticMoveCount = (programmaticMoveCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun jumpToChapter(chapterIndex: Int, pageInChapter: Int = 0) {
        val target = mapper.mapChapterToSpine(chapterIndex, pageInChapter)
        jumpToSpinePage(target, animated = false)
    }

    fun goToNextPage() {
        if (currentSpineIndex < totalPages - 1) {
            jumpToSpinePage(currentSpineIndex + 1, animated = true)
        }
    }

    fun goToPreviousPage() {
        if (currentSpineIndex > 0) {
            jumpToSpinePage(currentSpineIndex - 1, animated = true)
        }
    }
}

@Composable
internal fun rememberFixedLayoutReaderState(
    book: BookEntry,
    epubArchiveSource: String,
    meta: EpubFixedLayoutMetadata,
    style: ReadingStyle,
    onProgressChanged: (chapterIndex: Int, page: Int, pageCount: Int, progress: Double) -> Unit,
): FixedLayoutReaderState {
    val scope = rememberCoroutineScope()
    val mapper = remember(book.id, book.chapters, meta.spineEntryHrefs) {
        FixedLayoutChapterMapper(book.chapters, meta.spineEntryHrefs)
    }
    val initialSpine = remember(book.id, mapper) {
        mapper.resolveInitialSpineIndex(book)
    }
    val pagerState = remember(book.id, meta.spineEntryHrefs.size) {
        PagerState(
            currentPage = initialSpine,
            currentPageOffsetFraction = 0f,
            pageCount = { meta.spineEntryHrefs.size.coerceAtLeast(1) },
        )
    }
    val scrollListState = rememberLazyListState(initialFirstVisibleItemIndex = initialSpine)
    val state = remember(book.id, epubArchiveSource, meta) {
        FixedLayoutReaderState(
            epubArchiveSource = epubArchiveSource,
            bookDir = book.bookDir,
            meta = meta,
            mapper = mapper,
            pagerState = pagerState,
            scrollListState = scrollListState,
            scope = scope,
            initialSpineIndex = initialSpine,
        )
    }

    val isPaged = style.readingFlow.isPaged
    LaunchedEffect(isPaged) {
        val prev = state.isPagedMode
        state.isPagedMode = isPaged
        if (prev != isPaged) {
            state.jumpToSpinePage(state.currentSpineIndex, animated = false)
        }
    }

    // Sync active spine index from HorizontalPager or LazyColumn
    LaunchedEffect(state, isPaged) {
        if (isPaged) {
            snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentSpineIndex != clamped) {
                    state.currentSpineIndex = clamped
                }
            }
        } else {
            snapshotFlow { scrollListState.firstVisibleItemIndex }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentSpineIndex != clamped) {
                    state.currentSpineIndex = clamped
                }
            }
        }
    }

    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)
    LaunchedEffect(state.currentSpineIndex, state.totalPages) {
        val (chIdx, pageInCh, pagesInCh) = state.mappedChapterTuple
        latestOnProgressChanged(chIdx, pageInCh, pagesInCh, state.overallProgress)
    }

    return state
}

@Composable
internal fun BoxScope.FixedLayoutEpubStageLayer(
    book: BookEntry,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    effectiveGlassPalette: AppPalette,
    isPaperDark: Boolean,
    activeReaderBackdrop: GlassBackdrop?,
    immersiveReady: Boolean,
    isClosing: Boolean,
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
    val latestOnFirstContentReady by rememberUpdatedState(onFirstContentReady)
    var reportedReady by remember(book.id) { mutableStateOf(false) }

    LaunchedEffect(book.id) {
        delay(320L)
        if (!reportedReady) {
            reportedReady = true
            latestOnFirstContentReady()
        }
    }

    // Auto-dismiss Chrome bar once user starts swiping or scrolling manually
    LaunchedEffect(style.readingFlow.isPaged, fxlState) {
        snapshotFlow {
            val moving = if (style.readingFlow.isPaged) {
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

    fun handleTapLocalX(localX: Float) {
        if (!immersiveReady || isClosing) return
        if (interaction.overlayState != ReaderOverlayState.None &&
            interaction.overlayState != ReaderOverlayState.Chrome
        ) {
            interaction.overlayState = ReaderOverlayState.None
            return
        }
        val chromeWasOpen = interaction.overlayState == ReaderOverlayState.Chrome
        val ratio = (localX / screenWidthPx.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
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
                fxlState.goToPreviousPage()
            }
            ReaderTapAction.NextPage -> {
                if (chromeWasOpen) interaction.overlayState = ReaderOverlayState.None
                fxlState.goToNextPage()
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

    val pageW = fxlState.meta.defaultViewportWidth.takeIf { it > 0 } ?: 1024
    val pageH = fxlState.meta.defaultViewportHeight.takeIf { it > 0 } ?: 1448
    val pageAspect = (pageW.toFloat() / pageH.toFloat()).coerceIn(0.45f, 1.85f)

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

    // Pinch-to-zoom & pan state (reset automatically when switching pages)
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

    // Gesture handlers live on the PARENT Box (never as a sibling on top!) so HorizontalPager & LazyColumn
    // receive all native 144Hz drags/flings directly, while unconsumed single taps respond in 0ms!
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
                        .glassBackdrop(activeReaderBackdrop)
                        .background(readerPaper.background)
                } else {
                    Modifier.background(readerPaper.background)
                },
            )
            .then(
                if (!isClosing) {
                    Modifier
                        .pointerInput(style.readingFlow.isPaged, fxlState) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                wasScrollingOnDown = if (style.readingFlow.isPaged) {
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
                                        // 0ms instant response — zero double-tap delay!
                                        handleTapLocalX(upPos.x)
                                    }
                                }
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        if (style.readingFlow.isPaged) {
            val isZoomed by remember { derivedStateOf { zoomScaleAnim.value > 1.02f } }
            HorizontalPager(
                state = fxlState.pagerState,
                reverseLayout = isRtl,
                beyondViewportPageCount = 1,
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
                val entryHref = fxlState.meta.spineEntryHrefs.getOrNull(pageIndex) ?: return@HorizontalPager
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = safeTop + 20.dp,
                            bottom = safeBottom + 28.dp,
                            start = 8.dp,
                            end = 8.dp,
                        ),
                ) {
                    val availW = maxWidth
                    val availH = maxHeight
                    val fittedW: Dp
                    val fittedH: Dp
                    if (availW / availH > pageAspect) {
                        fittedH = availH
                        fittedW = availH * pageAspect
                    } else {
                        fittedW = availW
                        fittedH = availW / pageAspect
                    }
                    Box(
                        modifier = Modifier
                            .size(width = fittedW, height = fittedH)
                            .shadow(
                                elevation = if (isPaperDark) 10.dp else 4.dp,
                                shape = RoundedCornerShape(3.dp),
                                clip = false,
                            )
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White)
                            .border(
                                width = 0.5.dp,
                                color = if (isPaperDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(3.dp),
                            ),
                    ) {
                        FixedLayoutEpubWebPage(
                            epubArchiveSource = fxlState.epubArchiveSource,
                            bookDir = fxlState.bookDir,
                            entryHref = entryHref,
                            defaultPageWidth = pageW,
                            defaultPageHeight = pageH,
                            onPageLoaded = {
                                if (!reportedReady && pageIndex == fxlState.currentSpineIndex) {
                                    reportedReady = true
                                    latestOnFirstContentReady()
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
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
                    val entryHref = fxlState.meta.spineEntryHrefs.getOrNull(pageIndex) ?: return@items
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeightDp)
                            .background(Color.White),
                    ) {
                        FixedLayoutEpubWebPage(
                            epubArchiveSource = fxlState.epubArchiveSource,
                            bookDir = fxlState.bookDir,
                            entryHref = entryHref,
                            defaultPageWidth = pageW,
                            defaultPageHeight = pageH,
                            onPageLoaded = {
                                if (!reportedReady && pageIndex == fxlState.currentSpineIndex) {
                                    reportedReady = true
                                    latestOnFirstContentReady()
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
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

private class NonInteractiveFixedLayoutWebView(context: Context) : WebView(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun FixedLayoutEpubWebPage(
    epubArchiveSource: String,
    bookDir: String,
    entryHref: String,
    defaultPageWidth: Int,
    defaultPageHeight: Int,
    onPageLoaded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnPageLoaded by rememberUpdatedState(onPageLoaded)
    val pageUrl = remember(entryHref) {
        val clean = EpubMediaAndResourceReader.normalizeEpubHref(entryHref.substringBefore('#'))
        "https://$FIXED_LAYOUT_VIRTUAL_HOST/$clean"
    }

    AndroidView(
        factory = { ctx ->
            NonInteractiveFixedLayoutWebView(ctx).apply {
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
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    blockNetworkLoads = false
                }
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
                        val bytes = EpubStreamEngine.readEpubEntryBytes(epubArchiveSource, rawPath, bookDir)
                            ?: return emptyNotFoundResponse()
                        val mime = EpubStreamEngine.resolveEpubResourceMimeType(rawPath)
                        val isHtmlDoc = mime == "application/xhtml+xml" || mime == "text/html"
                        val finalBytes = if (isHtmlDoc) {
                            val rawText = bytes.toString(Charsets.UTF_8)
                            val vp = EpubStreamEngine.parseFixedLayoutViewport(rawText)
                            val pw = vp?.first ?: defaultPageWidth
                            val ph = vp?.second ?: defaultPageHeight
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
                            "Cache-Control" to "no-store",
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
                        latestOnPageLoaded()
                    }
                }
                tag = pageUrl
                loadUrl(pageUrl)
            }
        },
        update = { webView ->
            if (webView.tag != pageUrl) {
                webView.tag = pageUrl
                webView.loadUrl(pageUrl)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            webView.loadUrl("about:blank")
            webView.destroy()
        },
        modifier = modifier,
    )
}

private fun emptyForbiddenResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

private fun emptyNotFoundResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
