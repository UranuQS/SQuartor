package com.squartor.reader.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect as AndroidRect
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.squartor.reader.data.EpubFixedLayoutMetadata
import com.squartor.reader.data.EpubMediaAndResourceReader
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.decodeHardwareImageFile
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal const val FIXED_LAYOUT_VIRTUAL_HOST = "squartor-fxl.local"

/**
 * 进程级固定版式页位图 LRU 缓存（按设备堆上限动态分配 64MB~128MB，约可常驻 14~22 页高清整页画面），
 * 同时缓存静态 CSS / 字体 / 复用的图片资源（40MB），翻页与二次打开极速命中。
 */
internal object FixedLayoutPageBitmapCache {
    private val maxKb: Int = run {
        val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(128 * 1024)
        (maxHeapKb / 5).coerceIn(64 * 1024, 128 * 1024)
    }
    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }
    private val sharedAssetCache = object : LruCache<String, ByteArray>(40 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = (value.size / 1024).coerceAtLeast(1)
    }
    private val diskWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun pageKey(bookId: String, renderWidthPx: Int, spineIndex: Int): String =
        "$bookId|$renderWidthPx|$spineIndex"

    fun getPage(bookId: String, renderWidthPx: Int, spineIndex: Int): ImageBitmap? =
        cache.get(pageKey(bookId, renderWidthPx, spineIndex))

    fun putPage(bookId: String, renderWidthPx: Int, spineIndex: Int, bmp: ImageBitmap) {
        cache.put(pageKey(bookId, renderWidthPx, spineIndex), bmp)
    }

    internal fun diskPageFile(
        cacheDir: File,
        epubArchiveSource: String,
        renderWidthPx: Int,
        spineIndex: Int,
    ): File {
        val bookHash = sha1Short(epubArchiveSource)
        return File(File(cacheDir, "fxl_pages/${bookHash}_w$renderWidthPx"), "p_$spineIndex.img")
    }

    /**
     * Fast disk cache hit path (~6-12ms direct GPU `Bitmap.Config.HARDWARE` decode on IO thread,
     * zero WebView involvement and zero Main thread draw cost).
     */
    suspend fun tryLoadDiskPage(
        cacheDir: File?,
        bookId: String,
        epubArchiveSource: String,
        renderWidthPx: Int,
        spineIndex: Int,
    ): ImageBitmap? {
        getPage(bookId, renderWidthPx, spineIndex)?.let { return it }
        if (cacheDir == null || epubArchiveSource.isBlank()) return null
        return withContext(Dispatchers.IO) {
            val file = diskPageFile(cacheDir, epubArchiveSource, renderWidthPx, spineIndex)
            if (!file.isFile || file.length() <= 64L) return@withContext null
            val decoded = decodeHardwareImageFile(file = file, maxEdgePx = 2400)
            if (decoded != null) {
                decoded.asImageBitmap().also { putPage(bookId, renderWidthPx, spineIndex, it) }
            } else {
                runCatching { file.delete() }
                null
            }
        }
    }

    /**
     * Persists a freshly rasterized software [Bitmap] asynchronously on `Dispatchers.IO` and
     * recycles [softwareBitmap] cleanly once written so UI display incurs 0ms encoding latency.
     */
    fun persistDiskPageAsyncAndRecycle(
        cacheDir: File,
        epubArchiveSource: String,
        renderWidthPx: Int,
        spineIndex: Int,
        softwareBitmap: Bitmap,
    ) {
        diskWriteScope.launch {
            try {
                val outFile = diskPageFile(cacheDir, epubArchiveSource, renderWidthPx, spineIndex)
                outFile.parentFile?.mkdirs()
                val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
                val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                val quality = if (format == Bitmap.CompressFormat.WEBP_LOSSY) 88 else 90
                val ok = FileOutputStream(tmp).use { fos ->
                    softwareBitmap.compress(format, quality, fos)
                }
                if (ok && tmp.length() > 64L) {
                    if (!tmp.renameTo(outFile)) {
                        runCatching { outFile.delete() }
                        if (!tmp.renameTo(outFile)) {
                            runCatching { tmp.delete() }
                        }
                    }
                } else {
                    runCatching { tmp.delete() }
                }
            } catch (_: Throwable) {
            } finally {
                if (!softwareBitmap.isRecycled) {
                    runCatching { softwareBitmap.recycle() }
                }
            }
        }
    }

    private fun sha1Short(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(16)
        for (i in 0 until minOf(8, bytes.size)) {
            sb.append(String.format(java.util.Locale.US, "%02x", bytes[i]))
        }
        return sb.toString()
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

    fun cachedPageKb(): Int = cache.size()

    fun cachedSharedAssetKb(): Int = sharedAssetCache.size()

    fun trimMemory(level: Int) {
        if (level < 10) return
        when {
            level >= 40 -> clearAll()
            level >= 20 -> {
                cache.trimToSize((maxKb / 3).coerceAtLeast(16 * 1024))
                sharedAssetCache.trimToSize(16 * 1024)
            }
            level >= 15 -> {
                cache.trimToSize((maxKb / 4).coerceAtLeast(12 * 1024))
                sharedAssetCache.trimToSize(10 * 1024)
            }
            else -> {
                cache.trimToSize(maxKb / 2)
                sharedAssetCache.trimToSize(20 * 1024)
            }
        }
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
  var done=false;
  function mark(){
    if(done)return;
    done=true;
    fit();
    requestAnimationFrame(function(){
      window.__sqFxlPainted=true;
      try{if(window.__sqFxlBridge&&window.__sqFxlBridge.onPainted){window.__sqFxlBridge.onPainted(location.href||'');}}catch(e){}
    });
  }
  function onLoad(){
    fit();
    if(document.fonts&&document.fonts.ready){
      document.fonts.ready.then(mark,mark);
    }else{
      mark();
    }
  }
  window.addEventListener('DOMContentLoaded',fit);
  if(document.readyState==='complete'){onLoad();}else{window.addEventListener('load',onLoad);}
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
    val curlController: ReaderCurlController,
    private val scope: CoroutineScope,
    initialSpineIndex: Int,
) {
    var currentSpineIndex by mutableIntStateOf(initialSpineIndex.coerceIn(0, mapper.totalSpinePages - 1))
    var zoomScale by mutableFloatStateOf(1f)
    var isPagedMode by mutableStateOf(true)
    var isCurlMode by mutableStateOf(false)
    var programmaticMoveCount by mutableIntStateOf(0)
    private var activeTurnJob: Job? = null
    private var activeTurnTargetSpine: Int = -1

    val totalPages: Int get() = mapper.totalSpinePages
    val mappedChapterTuple: Triple<Int, Int, Int>
        get() = mapper.mapSpineToChapterAndPage(currentSpineIndex)
    val displayChapterIndex: Int get() = mappedChapterTuple.first
    val displayPageTitle: String get() = "第 ${currentSpineIndex + 1} / $totalPages 页"
    val overallProgress: Double
        get() = ((currentSpineIndex + 1).toDouble() / totalPages.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)

    fun jumpToSpinePage(targetIndex: Int, animated: Boolean = false, tapYRatio: Float = 0.78f) {
        val safe = targetIndex.coerceIn(0, totalPages - 1)
        if (isCurlMode) {
            if (animated && abs(curlController.currentSlot - safe) == 1) {
                curlController.animateTurn(forward = safe > curlController.currentSlot, tapYRatio = tapYRatio)
                return
            }
            activeTurnJob?.cancel()
            activeTurnJob = null
            activeTurnTargetSpine = -1
            currentSpineIndex = safe
            curlController.cancelImmediate()
            curlController.snapToSlot(safe)
            return
        }
        // Mark programmatic motion BEFORE updating currentSpineIndex so background WebView
        // prefetchers immediately see motion active on Frame 0 instead of firing mid-turn!
        programmaticMoveCount++
        activeTurnTargetSpine = safe
        currentSpineIndex = safe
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
                    activeTurnTargetSpine = -1
                }
            }
        }
    }

    fun jumpToChapter(chapterIndex: Int, pageInChapter: Int = 0) {
        val target = mapper.mapChapterToSpine(chapterIndex, pageInChapter)
        jumpToSpinePage(target, animated = false)
    }

    fun goToNextPage(tapYRatio: Float = 0.78f) {
        if (isCurlMode) {
            curlController.animateTurn(forward = true, tapYRatio = tapYRatio)
            return
        }
        val base = if (programmaticMoveCount > 0 && activeTurnTargetSpine >= 0) {
            activeTurnTargetSpine
        } else if (isPagedMode) {
            pagerState.currentPage
        } else {
            currentSpineIndex
        }
        if (base < totalPages - 1) {
            jumpToSpinePage(base + 1, animated = true, tapYRatio = tapYRatio)
        }
    }

    fun goToPreviousPage(tapYRatio: Float = 0.78f) {
        if (isCurlMode) {
            curlController.animateTurn(forward = false, tapYRatio = tapYRatio)
            return
        }
        val base = if (programmaticMoveCount > 0 && activeTurnTargetSpine >= 0) {
            activeTurnTargetSpine
        } else if (isPagedMode) {
            pagerState.currentPage
        } else {
            currentSpineIndex
        }
        if (base > 0) {
            jumpToSpinePage(base - 1, animated = true, tapYRatio = tapYRatio)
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
    val curlController = rememberReaderCurlController(bookId = book.id, pagerState = pagerState)
    val state = remember(book.id, epubArchiveSource, meta) {
        FixedLayoutReaderState(
            epubArchiveSource = epubArchiveSource,
            bookDir = book.bookDir,
            meta = meta,
            mapper = mapper,
            pagerState = pagerState,
            scrollListState = scrollListState,
            curlController = curlController,
            scope = scope,
            initialSpineIndex = initialSpine,
        )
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
            curlController.snapToSlot(state.currentSpineIndex)
        }
        if (prevPaged != isPaged || prevCurl != isCurl) {
            state.jumpToSpinePage(state.currentSpineIndex, animated = false)
        }
    }

    // Sync active spine index from CurlController, HorizontalPager, or LazyColumn
    LaunchedEffect(state, isPaged, isCurl) {
        if (isCurl) {
            snapshotFlow { curlController.currentSlot }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentSpineIndex != clamped) {
                    state.currentSpineIndex = clamped
                }
            }
        } else if (isPaged) {
            snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { idx ->
                val clamped = idx.coerceIn(0, state.totalPages - 1)
                if (state.currentSpineIndex != clamped) {
                    state.currentSpineIndex = clamped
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
                if (state.currentSpineIndex != clamped) {
                    state.currentSpineIndex = clamped
                }
            }
        }
    }

    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)
    var lastReportedFxlKey by remember(book.id) {
        mutableStateOf(
            if (initialSpine == mapper.resolveInitialSpineIndex(book)) {
                initialSpine to state.totalPages
            } else {
                null
            },
        )
    }
    LaunchedEffect(state.currentSpineIndex, state.totalPages, isPaged, isCurl) {
        val key = state.currentSpineIndex to state.totalPages
        if (lastReportedFxlKey == key) return@LaunchedEffect
        // Defer AppViewModel progress persistence until the page-turn spring / curl settles completely
        // so book-list StateFlow emission & disk I/O NEVER trigger recomposition mid-tail!
        if (isCurl) {
            if (curlController.isCurling) {
                snapshotFlow { !curlController.isCurling }.first { it }
            }
        } else if (isPaged) {
            if (state.programmaticMoveCount > 0 ||
                pagerState.isScrollInProgress ||
                abs(pagerState.currentPageOffsetFraction) > 0.002f
            ) {
                snapshotFlow {
                    state.programmaticMoveCount == 0 &&
                        !pagerState.isScrollInProgress &&
                        abs(pagerState.currentPageOffsetFraction) <= 0.002f
                }.first { it }
            }
        }
        delay(100L)
        if (lastReportedFxlKey == key) return@LaunchedEffect
        lastReportedFxlKey = key
        val (chIdx, pageInCh, pagesInCh) = state.mappedChapterTuple
        latestOnProgressChanged(chIdx, pageInCh, pagesInCh, state.overallProgress)
    }
    DisposableEffect(book.id, state) {
        onDispose {
            val key = state.currentSpineIndex to state.totalPages
            if (lastReportedFxlKey != key) {
                lastReportedFxlKey = key
                val (chIdx, pageInCh, pagesInCh) = state.mappedChapterTuple
                latestOnProgressChanged(chIdx, pageInCh, pagesInCh, state.overallProgress)
            }
        }
    }

    return state
}

internal class OffscreenRasterizerWebView(context: Context) : WebView(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
}

/**
 * 进程级离屏光栅化 WebView 复用池（容量 2）：
 * 避免每次关书销毁再开书重新冷初始化 Chromium（首次冷启 ~290ms UI 阻塞），
 * 仅持有应用级 `MutableContextWrapper`，绝不泄漏 Activity。
 */
internal object FixedLayoutWebViewPool {
    private val pool = ArrayDeque<OffscreenRasterizerWebView>(2)

    fun acquire(context: Context): OffscreenRasterizerWebView {
        val pooled = synchronized(pool) {
            if (pool.isNotEmpty()) pool.removeFirst() else null
        }
        if (pooled != null) {
            (pooled.context as? MutableContextWrapper)?.baseContext = context.applicationContext
            (pooled.parent as? android.view.ViewGroup)?.removeView(pooled)
            return pooled
        }
        return OffscreenRasterizerWebView(MutableContextWrapper(context.applicationContext))
    }

    fun release(wv: OffscreenRasterizerWebView) {
        wv.stopLoading()
        runCatching { wv.removeJavascriptInterface("__sqFxlBridge") }
        wv.webViewClient = WebViewClient()
        wv.loadUrl("about:blank")
        (wv.parent as? android.view.ViewGroup)?.removeView(wv)
        val keep = synchronized(pool) {
            if (pool.size < 2) {
                pool.addLast(wv)
                true
            } else {
                false
            }
        }
        if (!keep) {
            wv.destroy()
        }
    }
}

private val fxlScriptOrStyleRegex =
    Regex("""<(script|style)\b[^>]*>[\s\S]*?</\1>|<!--[\s\S]*?-->""", RegexOption.IGNORE_CASE)

private val fxlBodyExtractRegex =
    Regex("""<body\b[^>]*>([\s\S]*?)</body>""", RegexOption.IGNORE_CASE)

private val fxlUnsupportedFastPathTagRegex =
    Regex("""<(canvas|path|rect|circle|ellipse|polygon|polyline|line|text|foreignObject|video|iframe)\b|background-image\s*:|url\s*\(""", RegexOption.IGNORE_CASE)

private val fxlImageSrcExtractRegex =
    Regex("""<(?:img|image)\b[^>]*(?:\bsrc|\bxlink:href|\bhref)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

private val fxlHtmlTagStripRegex = Regex("""<[^>]+>""")

private val fxlWhitespaceEntityRegex = Regex("""(?:&nbsp;|&#160;|&#xA0;|\s)+""", RegexOption.IGNORE_CASE)

/**
 * 纯单图固定版式页直通解码快速路径（如全幅插画页/封面页/章节扉页）：
 * 仅在 `<body>` 确认零正文文字、零矢量图形/背景图、且仅含单张图片时生效，
 * 在 IO 线程 ~12ms 直接解码生成居中整页位图，彻底绕开 WebView 排版队列；
 * 任何含文字/复杂排版的页面均原样走双 WebView 并行光栅化池，零视觉风险。
 */
internal suspend fun tryFastDecodePureImageSpinePage(
    epubArchiveSource: String,
    bookDir: String,
    spineEntryHref: String,
    targetWidthPx: Int,
    targetHeightPx: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    val cleanSpine = EpubMediaAndResourceReader.normalizeEpubHref(spineEntryHref.substringBefore('#'))
    if (cleanSpine.isEmpty()) return@withContext null
    val rawBytes = EpubStreamEngine.readEpubEntryBytes(epubArchiveSource, cleanSpine, bookDir)
        ?: return@withContext null
    if (rawBytes.size > 256 * 1024) return@withContext null
    val html = rawBytes.toString(Charsets.UTF_8)
    val bodyContent = fxlBodyExtractRegex.find(html)?.groupValues?.getOrNull(1) ?: return@withContext null
    val cleanedBody = fxlScriptOrStyleRegex.replace(bodyContent, "")
    if (fxlUnsupportedFastPathTagRegex.containsMatchIn(cleanedBody)) return@withContext null
    val strippedText = fxlWhitespaceEntityRegex.replace(fxlHtmlTagStripRegex.replace(cleanedBody, ""), "")
    if (strippedText.isNotEmpty()) return@withContext null
    val imageMatches = fxlImageSrcExtractRegex.findAll(cleanedBody).toList()
    if (imageMatches.size != 1) return@withContext null
    val rawImgSrc = imageMatches[0].groupValues.getOrNull(1)?.trim().orEmpty()
    if (rawImgSrc.isEmpty() || rawImgSrc.startsWith("data:", ignoreCase = true) ||
        rawImgSrc.startsWith("http://", ignoreCase = true) || rawImgSrc.startsWith("https://", ignoreCase = true)
    ) {
        return@withContext null
    }
    val decodedImgSrc = EpubMediaAndResourceReader.decodeLooseUriComponent(rawImgSrc.substringBefore('#').substringBefore('?'))
    val resolvedImgHref = if (decodedImgSrc.startsWith("/")) {
        EpubMediaAndResourceReader.normalizeEpubHref(decodedImgSrc.trimStart('/'))
    } else {
        EpubMediaAndResourceReader.normalizeEpubHref(
            EpubMediaAndResourceReader.posixJoin(EpubMediaAndResourceReader.posixDirname(cleanSpine), decodedImgSrc),
        )
    }
    val imgMime = EpubStreamEngine.resolveEpubResourceMimeType(resolvedImgHref)
    if (!imgMime.startsWith("image/") || imgMime == "image/svg+xml") return@withContext null
    val imgBytes = FixedLayoutPageBitmapCache.getOrLoadSharedAsset(
        epubArchiveSource = epubArchiveSource,
        bookDir = bookDir,
        entryPath = resolvedImgHref,
        isCacheableStaticAsset = true,
    ) ?: return@withContext null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size, bounds)
    val srcW = bounds.outWidth
    val srcH = bounds.outHeight
    if (srcW <= 0 || srcH <= 0) return@withContext null

    var sample = 1
    while ((srcW / (sample * 2)) >= targetWidthPx && (srcH / (sample * 2)) >= targetHeightPx) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size, decodeOpts)
        ?: return@withContext null
    try {
        val safeW = targetWidthPx.coerceIn(240, 1440)
        val safeH = targetHeightPx.coerceIn(240, 2400)
        val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        out.eraseColor(AndroidColor.WHITE)
        val scale = minOf(safeW.toFloat() / decoded.width.toFloat(), safeH.toFloat() / decoded.height.toFloat())
        val drawW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
        val drawH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
        val left = (safeW - drawW) / 2
        val top = (safeH - drawH) / 2
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(decoded, null, AndroidRect(left, top, left + drawW, top + drawH), paint)
        out.prepareToDraw()
        out.asImageBitmap()
    } catch (_: Throwable) {
        null
    } finally {
        decoded.recycle()
    }
}

/**
 * 离屏 WebView 光栅化工作节点（由 2 路并行池协同调度）：
 * - 滑动/翻页期间不阻塞 `loadUrl`，让 Chromium 后台渲染进程全速解析排版与解图；
 * - 通过 `@JavascriptInterface` 毫秒级回调就绪，消除 25ms JS 轮询与多余延时；
 * - 渲染完成后生成高清 `ImageBitmap` 写入 LRU 缓存，前台 `HorizontalPager` / `LazyColumn` 全程纯 144Hz GPU 贴图。
 */
internal class FixedLayoutOffscreenRasterizer {
    var webView: WebView? = null
    @Volatile
    var targetUrl: String? = null
    @Volatile
    var pendingFinished: CompletableDeferred<Unit>? = null
    @Volatile
    var pendingPainted: CompletableDeferred<Unit>? = null

    inner class SqFxlPaintBridge {
        @JavascriptInterface
        fun onPainted(url: String?) {
            val expected = targetUrl
            if (expected == null || url.isNullOrEmpty() || url.substringBefore('#') == expected.substringBefore('#')) {
                pendingPainted?.complete(Unit)
            }
        }
    }

    val jsBridge = SqFxlPaintBridge()

    suspend fun renderPageToBitmap(
        url: String,
        targetWidthPx: Int,
        targetHeightPx: Int,
        drawMutex: Mutex? = null,
        awaitIdleBeforeDraw: (suspend () -> Unit)? = null,
        postDrawQuietMs: Long = 0L,
        diskCacheDir: File? = null,
        epubArchiveSource: String = "",
        spineIndex: Int = -1,
    ): ImageBitmap? {
        val wv = webView ?: return null
        val safeW = targetWidthPx.coerceIn(240, 1440)
        val safeH = targetHeightPx.coerceIn(240, 2400)
        val doneFinished = CompletableDeferred<Unit>()
        val donePainted = CompletableDeferred<Unit>()
        targetUrl = url
        pendingFinished = doneFinished
        pendingPainted = donePainted
        withContext(Dispatchers.Main) {
            if (wv.width != safeW || wv.height != safeH) {
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(safeW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(safeH, View.MeasureSpec.EXACTLY),
                )
                wv.layout(0, 0, safeW, safeH)
            }
            wv.stopLoading()
            wv.loadUrl(url)
        }
        // 不因用户滚动而阻塞 Chromium 后台加载解析；页面一就绪立刻通知
        withTimeoutOrNull(2200L) { doneFinished.await() }
        val paintedOk = withTimeoutOrNull(360L) { donePainted.await() } != null
        val visualFlushTimeoutMs = if (paintedOk) 35L else 110L
        withTimeoutOrNull(visualFlushTimeoutMs) {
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
        // 在后台线程分配并清白位图，避免内存分配占用主线程帧预算
        val swBmp = withContext(Dispatchers.Default) {
            runCatching {
                Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(AndroidColor.WHITE)
                }
            }.getOrNull()
        } ?: return null
        // 串行化主线程 wv.draw 并让出 1 帧间隔，严禁 2 路 Worker 在相邻 7ms VSync 叠加卡顿
        val drawn = if (drawMutex != null) {
            drawMutex.withLock {
                awaitIdleBeforeDraw?.invoke()
                val ok = withContext(Dispatchers.Main) {
                    runCatching {
                        if (webView !== wv) return@runCatching false
                        val canvas = Canvas(swBmp)
                        wv.draw(canvas)
                        true
                    }.getOrDefault(false)
                }
                if (ok) {
                    withFrameNanos { }
                    if (postDrawQuietMs > 0L) {
                        delay(postDrawQuietMs)
                    }
                }
                ok
            }
        } else {
            awaitIdleBeforeDraw?.invoke()
            withContext(Dispatchers.Main) {
                runCatching {
                    if (webView !== wv) return@runCatching false
                    val canvas = Canvas(swBmp)
                    wv.draw(canvas)
                    true
                }.getOrDefault(false)
            }
        }
        if (!drawn) {
            swBmp.recycle()
            return null
        }
        // 在 IO 线程提升为不可变 GPU 常驻 HARDWARE 位图，并异步将 swBmp 落盘至磁盘缓存（0ms 阻塞显示），
        // 彻底消除二次打开与回翻时的 WebView 重复渲染等待。
        val finalBmp = withContext(Dispatchers.IO) {
            val isRobo = "robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)
            val hwCopy = if (!isRobo) {
                runCatching { swBmp.copy(Bitmap.Config.HARDWARE, false) }.getOrNull()
            } else {
                null
            }
            if (hwCopy != null) {
                if (diskCacheDir != null && epubArchiveSource.isNotBlank() && spineIndex >= 0) {
                    FixedLayoutPageBitmapCache.persistDiskPageAsyncAndRecycle(
                        cacheDir = diskCacheDir,
                        epubArchiveSource = epubArchiveSource,
                        renderWidthPx = targetWidthPx,
                        spineIndex = spineIndex,
                        softwareBitmap = swBmp,
                    )
                } else {
                    swBmp.recycle()
                }
                hwCopy
            } else {
                swBmp.also { it.prepareToDraw() }
            }
        }
        return finalBmp.asImageBitmap()
    }
}
