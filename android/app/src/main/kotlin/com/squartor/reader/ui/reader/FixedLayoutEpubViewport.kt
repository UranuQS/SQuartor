package com.squartor.reader.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.squartor.reader.ui.glass.CoverAssetCache
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import java.io.ByteArrayInputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal const val FIXED_LAYOUT_VIRTUAL_HOST = "squartor-fxl.local"

/**
 * 进程级固定版式页位图 LRU 缓存（按字节上限 48MB，约可常驻 8~14 页高清整页画面），
 * 退出再重新进入书籍时当前页 0ms 命中，彻底避免二次打开白屏或闪烁。
 */
internal object FixedLayoutPageBitmapCache {
    private val maxKb = 48 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }
    private val sharedAssetCache = object : LruCache<String, ByteArray>(24 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }

    fun pageKey(bookId: String, renderWidthPx: Int, spineIndex: Int): String =
        "$bookId|$renderWidthPx|$spineIndex"

    fun getPage(bookId: String, renderWidthPx: Int, spineIndex: Int): ImageBitmap? =
        cache.get(pageKey(bookId, renderWidthPx, spineIndex))

    fun putPage(bookId: String, renderWidthPx: Int, spineIndex: Int, bmp: ImageBitmap) {
        cache.put(pageKey(bookId, renderWidthPx, spineIndex), bmp)
    }

    fun getOrLoadSharedAsset(
        epubArchiveSource: String,
        bookDir: String,
        entryPath: String,
        isCacheableStaticAsset: Boolean,
    ): ByteArray? {
        if (!isCacheableStaticAsset) {
            return EpubStreamEngine.readEpubEntryBytes(epubArchiveSource, entryPath, bookDir)
        }
        val key = "$epubArchiveSource|$entryPath"
        sharedAssetCache.get(key)?.let { return it }
        val loaded = EpubStreamEngine.readEpubEntryBytes(epubArchiveSource, entryPath, bookDir) ?: return null
        if (loaded.size <= 4 * 1024 * 1024) {
            sharedAssetCache.put(key, loaded)
        }
        return loaded
    }

    fun clearAll() {
        cache.evictAll()
        sharedAssetCache.evictAll()
    }
}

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
 * - 替换原书固定 pixel viewport，使离屏光栅化 WebView 严格按目标画布尺寸布局；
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
  window.addEventListener('load',function(){
    fit();
    var mark=function(){
      fit();
      requestAnimationFrame(function(){
        requestAnimationFrame(function(){
          window.__sqFxlPainted=true;
        });
      });
    };
    if(document.fonts&&document.fonts.ready){
      document.fonts.ready.then(mark,mark);
    }else{
      mark();
    }
  });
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

/**
 * 纯函数计算固定版式分页模式下页面卡片在阅读器根坐标系中的精确落点矩形，
 * 供 Hero 展开/收起动画在 Frame 0 零延迟对齐，彻底消除开书动画封面跳变。
 */
internal fun computeFixedLayoutPagedCardRect(
    screenWidthPx: Int,
    screenHeightPx: Int,
    topPadPx: Float,
    bottomPadPx: Float,
    horizontalPadPx: Float,
    pageAspect: Float,
): Rect {
    val availW = (screenWidthPx.toFloat() - horizontalPadPx * 2f).coerceAtLeast(1f)
    val availH = (screenHeightPx.toFloat() - topPadPx - bottomPadPx).coerceAtLeast(1f)
    val safeAspect = pageAspect.coerceIn(0.45f, 1.85f)
    val fittedW: Float
    val fittedH: Float
    if (availW / availH > safeAspect) {
        fittedH = availH
        fittedW = availH * safeAspect
    } else {
        fittedW = availW
        fittedH = availW / safeAspect
    }
    val left = horizontalPadPx + (availW - fittedW) * 0.5f
    val top = topPadPx + (availH - fittedH) * 0.5f
    return Rect(left, top, left + fittedW, top + fittedH)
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

private class OffscreenRasterizerWebView(context: Context) : WebView(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

/**
 * 单例离屏 WebView 光栅化控制器：
 * - 整本书仅复用 1 个离屏软件图层 WebView，CSS 与内嵌字体只加载一次，翻页零新建/销毁开销；
 * - 渲染完成后生成高清 `ImageBitmap` 写入 LRU 缓存，前台 `HorizontalPager` / `LazyColumn` 全程纯 144Hz GPU 贴图。
 */
private class FixedLayoutOffscreenRasterizer {
    var webView: WebView? = null
    var pendingFinished: CompletableDeferred<Unit>? = null

    suspend fun renderPageToBitmap(
        url: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        awaitIdleBeforeDraw: (suspend () -> Unit)? = null,
    ): ImageBitmap? {
        val wv = webView ?: return null
        val safeW = targetWidthPx.coerceIn(240, 1440)
        val safeH = targetHeightPx.coerceIn(240, 2400)
        awaitIdleBeforeDraw?.invoke()
        val done = CompletableDeferred<Unit>()
        pendingFinished = done
        withContext(Dispatchers.Main) {
            if (wv.width != safeW || wv.height != safeH) {
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(safeW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(safeH, View.MeasureSpec.EXACTLY),
                )
                wv.layout(0, 0, safeW, safeH)
            }
            wv.loadUrl(url)
        }
        withTimeoutOrNull(2500L) { done.await() }
        // 等待内嵌 @font-face 字体、背景图与 2 帧排版绘制完成（最多 600ms，缓存页通常 25ms 内即就绪）
        var waitedMs = 0
        while (waitedMs < 600) {
            val painted = withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    wv.evaluateJavascript("window.__sqFxlPainted ? '1' : '0'") { raw ->
                        if (cont.isActive) cont.resume(raw?.contains("1") == true)
                    }
                }
            }
            if (painted) break
            delay(25L)
            waitedMs += 25
        }
        withTimeoutOrNull(180L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { cont ->
                    wv.postVisualStateCallback(
                        System.nanoTime(),
                        object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                if (cont.isActive) cont.resume(Unit)
                            }
                        },
                    )
                }
            }
        }
        delay(16L)
        // 在后台线程分配并清白位图，避免 5MB+ 内存分配占用主线程帧预算
        val bmp = withContext(Dispatchers.Default) {
            runCatching {
                Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(AndroidColor.WHITE)
                }
            }.getOrNull()
        } ?: return null
        // 严格等待翻页/滚动动画静止后再在主线程执行 wv.draw，确保 144Hz 翻页零掉帧
        awaitIdleBeforeDraw?.invoke()
        val drawn = withContext(Dispatchers.Main) {
            runCatching {
                if (webView !== wv) return@runCatching false
                val canvas = Canvas(bmp)
                wv.draw(canvas)
                bmp.prepareToDraw()
                true
            }.getOrDefault(false)
        }
        if (!drawn) {
            bmp.recycle()
            return null
        }
        return bmp.asImageBitmap()
    }
}

@SuppressLint("SetJavaScriptEnabled")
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
    val rasterizer = remember(book.id, fxlState.epubArchiveSource) { FixedLayoutOffscreenRasterizer() }
    var rasterizerAttached by remember(book.id) { mutableStateOf(false) }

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

    // 无论是否命中缓存，都等 300ms Hero 弹射动画落位后再挂载离屏光栅化 WebView，
    // 确保开书飞行全程 144Hz 满帧，绝不被 Chromium 初始化卡住主线程！
    var heroFlightSettled by remember(book.id) { mutableStateOf(immersiveReady) }
    LaunchedEffect(book.id, immersiveReady) {
        if (immersiveReady) {
            heroFlightSettled = true
        } else if (!heroFlightSettled) {
            delay(330L)
            heroFlightSettled = true
        }
    }
    val shouldMountRasterizer = !isClosing && (immersiveReady || heroFlightSettled)

    // 顺序光栅化队列：当前页最高优先，翻页静止后再后台预渲染前后多页（+1/-1/+2/+3/+4/-2），
    // 翻页动画期间绝不抢占主线程绘制，144Hz 丝滑翻页 + 预热页 0ms 瞬出！
    LaunchedEffect(
        book.id,
        rasterizerAttached,
        renderWidthPx,
        renderHeightPx,
        style.readingFlow.isPaged,
        isClosing,
    ) {
        if (!rasterizerAttached || isClosing) return@LaunchedEffect
        val isUserScrolling: () -> Boolean = {
            if (style.readingFlow.isPaged) {
                fxlState.pagerState.isScrollInProgress
            } else {
                fxlState.scrollListState.isScrollInProgress
            }
        }
        suspend fun awaitScrollIdle(extraSettleMs: Long) {
            while (true) {
                ensureActive()
                if (isUserScrolling()) {
                    snapshotFlow { !isUserScrolling() }.first { it }
                }
                if (extraSettleMs > 0L) {
                    delay(extraSettleMs)
                    if (isUserScrolling()) continue
                }
                break
            }
        }
        snapshotFlow { fxlState.currentSpineIndex }.distinctUntilChanged().collectLatest { center ->
            val offsets = if (style.readingFlow.isPaged) {
                listOf(0, 1, -1, 2, 3, 4, -2)
            } else {
                listOf(0, 1, 2, -1, 3, 4, -2)
            }
            for (offset in offsets) {
                ensureActive()
                val idx = center + offset
                if (idx !in 0 until fxlState.totalPages) continue
                if (FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, idx) != null) {
                    if (!reportedReady && idx == fxlState.currentSpineIndex) {
                        withFrameNanos { }
                        reportedReady = true
                        latestOnFirstContentReady()
                    }
                    continue
                }
                val isVisiblePriority = offset == 0 || (!style.readingFlow.isPaged && offset == 1)
                val settleMs = if (isVisiblePriority) 0L else 140L
                val entryHref = fxlState.meta.spineEntryHrefs.getOrNull(idx) ?: continue
                val clean = EpubMediaAndResourceReader.normalizeEpubHref(entryHref.substringBefore('#'))
                val url = "https://$FIXED_LAYOUT_VIRTUAL_HOST/$clean"
                val rendered = rasterizer.renderPageToBitmap(
                    url = url,
                    targetWidthPx = renderWidthPx,
                    targetHeightPx = renderHeightPx,
                    awaitIdleBeforeDraw = { awaitScrollIdle(settleMs) },
                )
                if (rendered != null) {
                    FixedLayoutPageBitmapCache.putPage(book.id, renderWidthPx, idx, rendered)
                    if (idx == 0) {
                        ReaderImageCache.putBitmap(fxlHeroSrcId, rendered)
                    }
                    bitmapTick++
                    if (!reportedReady && idx == fxlState.currentSpineIndex) {
                        // 等 Compose 把刚画好的位图提交到画面后再启动 Hero 淡出交接，零白框闪烁
                        withFrameNanos { }
                        reportedReady = true
                        latestOnFirstContentReady()
                    }
                }
            }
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
        // 唯一离屏软件图层光栅化 WebView：位于不透明阅读背景正后方、保持在屏内坐标 (0,0) 与 alpha=1f，
        // 让 Chromium 保持全速排版与字体加载（绝不被后台节流），同时用户完全不可见，也不进入前台 144Hz 翻页与 Hero 冻结层！
        if (shouldMountRasterizer) {
            val renderWDp = with(LocalDensity.current) { renderWidthPx.toDp() }
            val renderHDp = with(LocalDensity.current) { renderHeightPx.toDp() }
            AndroidView(
                factory = { ctx ->
                    OffscreenRasterizerWebView(ctx).apply {
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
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
                                val isSharedStaticAsset = mime == "text/css" || mime.startsWith("font/")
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
                                rasterizer.pendingFinished?.complete(Unit)
                            }
                        }
                        rasterizer.webView = this
                        rasterizerAttached = true
                    }
                },
                onRelease = { wv ->
                    rasterizerAttached = false
                    if (rasterizer.webView === wv) {
                        rasterizer.webView = null
                    }
                    rasterizer.pendingFinished?.complete(Unit)
                    wv.stopLoading()
                    wv.webViewClient = WebViewClient()
                    wv.loadUrl("about:blank")
                    wv.destroy()
                },
                modifier = Modifier.size(width = renderWDp, height = renderHDp),
            )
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

        // 前台 144Hz 纯 GPU Compose 渲染层（完全不含 WebView！）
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
                val pageBmp = remember(book.id, renderWidthPx, pageIndex, bitmapTick) {
                    FixedLayoutPageBitmapCache.getPage(book.id, renderWidthPx, pageIndex)
                }
                val displayBmp = pageBmp ?: if (pageIndex == 0) coverFallbackThumb else null
                val hideForHeroFlight = pageIndex == 0 &&
                    (heroHiddenCoverSrc == fxlHeroSrcId || heroHiddenCoverSrc == PREDICTED_COVER_TARGET_SENTINEL)
                BoxWithConstraints(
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
                            .background(Color.White)
                            .border(
                                width = 0.5.dp,
                                color = if (isPaperDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(3.dp),
                            ),
                    ) {
                        FixedLayoutBitmapSlot(
                            bitmap = displayBmp,
                            pageIndex = pageIndex,
                            mutedColor = readerPaper.muted,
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
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "第 ${pageIndex + 1} 页",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        var showSpinner by remember(pageIndex) { mutableStateOf(false) }
        LaunchedEffect(pageIndex) {
            delay(280L)
            showSpinner = true
        }
        if (showSpinner) {
            CircularProgressIndicator(
                color = mutedColor.copy(alpha = 0.45f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private fun emptyForbiddenResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

private fun emptyNotFoundResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
