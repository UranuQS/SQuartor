package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.BitmapFactory
import com.squartor.reader.comic.WebComicStreamEngine
import com.squartor.reader.ui.glass.decodeHardwareImageBytes
import com.squartor.reader.ui.glass.decodeHardwareImageFile
import android.util.Base64
import android.util.LruCache
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.ReadingStyle
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal object ReaderImageCache {
    // Byte-budgeted LRU (up to 96 MB or 20% of JVM heap, min 32 MB) so full-page manga
    // flips keep ~12–16 decoded pages hot in RAM without OOM risk on constrained devices.
    private val bitmapCacheMaxKb: Int = minOf(
        96 * 1024,
        (Runtime.getRuntime().maxMemory() / 1024L / 5L).toInt().coerceAtLeast(32 * 1024),
    )
    private val bitmapCache = object : LruCache<String, ImageBitmap>(bitmapCacheMaxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
        }
    }
    // 24 MB compressed JPEG/PNG byte cache (~35–45 manga pages) for instant back-and-forth flips.
    private val bytesCache = object : LruCache<String, ByteArray>(24 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int {
            return (value.size / 1024).coerceAtLeast(1)
        }
    }
    private val inFlightDecodes = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    fun getBitmap(src: String): ImageBitmap? = bitmapCache.get(src)
    fun putBitmap(src: String, bmp: ImageBitmap) {
        bitmapCache.put(src, bmp)
    }

    fun getBytes(src: String): ByteArray? = bytesCache.get(src)
    fun putBytes(src: String, bytes: ByteArray) {
        bytesCache.put(src, bytes)
    }

    fun evict(src: String) {
        bitmapCache.remove(src)
        bytesCache.remove(src)
    }

    fun cachedBitmapKb(): Int = bitmapCache.size()

    fun cachedBytesKb(): Int = bytesCache.size()

    fun trimMemory(level: Int) {
        if (level < 10) return
        when {
            level >= 40 -> {
                bitmapCache.evictAll()
                bytesCache.evictAll()
            }
            level >= 20 -> {
                bitmapCache.trimToSize((bitmapCacheMaxKb / 3).coerceAtLeast(16 * 1024))
                bytesCache.trimToSize(8 * 1024)
            }
            level >= 15 -> {
                bitmapCache.trimToSize((bitmapCacheMaxKb / 4).coerceAtLeast(12 * 1024))
                bytesCache.trimToSize(6 * 1024)
            }
            else -> {
                bitmapCache.trimToSize(bitmapCacheMaxKb / 2)
                bytesCache.trimToSize(12 * 1024)
            }
        }
    }

    fun getOrRegisterInFlight(
        src: String,
        candidate: CompletableDeferred<ImageBitmap?>,
    ): CompletableDeferred<ImageBitmap?>? = inFlightDecodes.putIfAbsent(src, candidate)

    fun finishInFlight(
        src: String,
        candidate: CompletableDeferred<ImageBitmap?>,
        result: ImageBitmap?,
    ) {
        inFlightDecodes.remove(src, candidate)
        if (!candidate.isCompleted) {
            candidate.complete(result)
        }
    }
}

internal const val MANGA_WIDE_SPREAD_ASPECT_THRESHOLD = 1.15f

/**
 * Landscape dual-page spread slot built from per-page image aspect ratios.
 * Cover page 0 and native wide double-page spreads (`aspect > 1.15f`) render solo without being split
 * or mis-paired; consecutive portrait pages pair side-by-side in reading order (right-to-left when [rtl]).
 */
internal data class MangaSpreadSlot(
    val pageIndices: List<Int>,
    val leftPageIndex: Int?,
    val rightPageIndex: Int?,
    val isWideSpread: Boolean = false,
    val isSingleCover: Boolean = false,
) {
    val primaryPageIndex: Int get() = pageIndices.first()
    val isPaired: Boolean get() = pageIndices.size == 2 && leftPageIndex != null && rightPageIndex != null
}

internal fun buildMangaSpreadSlots(
    pageAspectRatios: List<Float>,
    rtl: Boolean,
    singleCoverPage0: Boolean = true,
): List<MangaSpreadSlot> {
    val count = pageAspectRatios.size
    if (count == 0) return emptyList()
    val out = ArrayList<MangaSpreadSlot>(count)
    var i = 0
    while (i < count) {
        val aspect = pageAspectRatios[i].takeIf { it.isFinite() && it > 0.05f } ?: 0.72f
        val isWide = aspect > MANGA_WIDE_SPREAD_ASPECT_THRESHOLD
        if (i == 0 && singleCoverPage0) {
            out.add(
                MangaSpreadSlot(
                    pageIndices = listOf(0),
                    leftPageIndex = null,
                    rightPageIndex = null,
                    isWideSpread = isWide,
                    isSingleCover = true,
                ),
            )
            i += 1
            continue
        }
        if (isWide) {
            out.add(
                MangaSpreadSlot(
                    pageIndices = listOf(i),
                    leftPageIndex = null,
                    rightPageIndex = null,
                    isWideSpread = true,
                    isSingleCover = false,
                ),
            )
            i += 1
            continue
        }
        val nextIdx = i + 1
        val canPairNext = if (nextIdx < count) {
            val nextAspect = pageAspectRatios[nextIdx].takeIf { it.isFinite() && it > 0.05f } ?: 0.72f
            nextAspect <= MANGA_WIDE_SPREAD_ASPECT_THRESHOLD
        } else {
            false
        }
        if (canPairNext) {
            val leftIdx = if (rtl) nextIdx else i
            val rightIdx = if (rtl) i else nextIdx
            out.add(
                MangaSpreadSlot(
                    pageIndices = listOf(i, nextIdx),
                    leftPageIndex = leftIdx,
                    rightPageIndex = rightIdx,
                    isWideSpread = false,
                    isSingleCover = false,
                ),
            )
            i += 2
        } else {
            out.add(
                MangaSpreadSlot(
                    pageIndices = listOf(i),
                    leftPageIndex = null,
                    rightPageIndex = null,
                    isWideSpread = false,
                    isSingleCover = false,
                ),
            )
            i += 1
        }
    }
    return out
}

internal fun findSpreadSlotIndexForPage(
    slots: List<MangaSpreadSlot>,
    pageIndex: Int,
): Int {
    if (slots.isEmpty()) return 0
    val exact = slots.indexOfFirst { pageIndex in it.pageIndices }
    if (exact >= 0) return exact
    return slots.indexOfLast { it.primaryPageIndex <= pageIndex }.coerceAtLeast(0)
}

internal suspend fun decodeReaderImageBitmap(
    source: String,
    loadImageBytes: suspend (String) -> ByteArray?,
): ImageBitmap? = decodeReaderImageBitmap(
    source = source,
    forceRefresh = false,
    loadImageBytes = loadImageBytes,
)

internal suspend fun decodeReaderImageBitmap(
    source: String,
    forceRefresh: Boolean,
    loadImageBytes: suspend (String) -> ByteArray?,
): ImageBitmap? {
    if (forceRefresh) {
        ReaderImageCache.evict(source)
        MangaHardwareEnhancer.evictForSource(source)
    } else {
        ReaderImageCache.getBitmap(source)?.let { return it }
    }
    val ownedDeferred = CompletableDeferred<ImageBitmap?>()
    val existingDeferred = ReaderImageCache.getOrRegisterInFlight(source, ownedDeferred)
    if (existingDeferred != null) {
        val awaited = existingDeferred.await()
        if (awaited != null) return awaited
        if (!forceRefresh) {
            ReaderImageCache.getBitmap(source)?.let { return it }
        }
    }
    var decodedResult: ImageBitmap? = null
    return try {
        decodedResult = withContext(Dispatchers.IO) {
            // Fast zero-copy path for web comics (immediate GPU-resident unscrambled bitmap handoff
            // when `modifyImage` ran, skipping ~135ms JPEG encode+re-decode; otherwise direct File
            // -> ImageDecoder(ALLOCATOR_HARDWARE) with zero intermediate ByteArray heap copies).
            if (source.startsWith("sq-webcomic://", ignoreCase = true)) {
                suspend fun resolveAndDecodeComic(refresh: Boolean): ImageBitmap? {
                    val comicDisplay = WebComicStreamEngine.resolveComicPageForDisplay(source, forceRefresh = refresh)
                    val handoffBmp = comicDisplay?.hardwareBitmap?.takeIf { !it.isRecycled }
                    if (handoffBmp != null) {
                        val rawW = comicDisplay.rawWidth.takeIf { it > 0 } ?: handoffBmp.width
                        val rawH = comicDisplay.rawHeight.takeIf { it > 0 } ?: handoffBmp.height
                        NativeStaticLayoutPager.recordImageDimensions(source, rawW, rawH)
                        return handoffBmp.asImageBitmap().also { ReaderImageCache.putBitmap(source, it) }
                    }
                    val comicFile = comicDisplay?.file?.takeIf { it.exists() && it.length() > 0L }
                    if (comicFile != null) {
                        var recordedIntrinsic = false
                        val hwBmp = decodeHardwareImageFile(
                            file = comicFile,
                            maxEdgePx = 1600,
                            onIntrinsicSize = { rawW, rawH ->
                                recordedIntrinsic = true
                                NativeStaticLayoutPager.recordImageDimensions(source, rawW, rawH)
                            },
                        )
                        if (hwBmp != null) {
                            if (!recordedIntrinsic) {
                                NativeStaticLayoutPager.recordImageDimensions(source, hwBmp.width, hwBmp.height)
                            }
                            return hwBmp.asImageBitmap().also { ReaderImageCache.putBitmap(source, it) }
                        }
                    }
                    return null
                }
                val firstPass = resolveAndDecodeComic(forceRefresh)
                if (firstPass != null) return@withContext firstPass
                // If cached disk file existed but failed hardware decode, force-refresh once cleanly.
                if (!forceRefresh) {
                    val recovered = resolveAndDecodeComic(refresh = true)
                    if (recovered != null) return@withContext recovered
                }
                return@withContext null
            }
            val directFile: File? = when {
                source.startsWith("sq-webnovel-img://", ignoreCase = true) ->
                    com.squartor.reader.novel.WebNovelStreamEngine.resolveCachedIllustrationFile(source)
                source.startsWith("file://", ignoreCase = true) ->
                    File(source.removePrefix("file://")).takeIf { it.exists() && it.length() > 0L }
                !source.startsWith("sq-") && !source.startsWith("data:", ignoreCase = true) ->
                    File(source).takeIf { it.exists() && it.length() > 0L }
                else -> null
            }
            if (directFile != null) {
                var recordedIntrinsic = false
                val hwBmp = decodeHardwareImageFile(
                    file = directFile,
                    maxEdgePx = 1600,
                    onIntrinsicSize = { rawW, rawH ->
                        recordedIntrinsic = true
                        NativeStaticLayoutPager.recordImageDimensions(source, rawW, rawH)
                    },
                )
                if (hwBmp != null) {
                    if (!recordedIntrinsic) {
                        NativeStaticLayoutPager.recordImageDimensions(source, hwBmp.width, hwBmp.height)
                    }
                    return@withContext hwBmp.asImageBitmap().also { ReaderImageCache.putBitmap(source, it) }
                }
            }

            val bytes = ReaderImageCache.getBytes(source) ?: when {
                source.startsWith("sq-epub://") || source.startsWith("sq-cbz://") || source.startsWith("sq-webcomic://") || source.startsWith("sq-mobi://") || source.startsWith("sq-pdf-thumb://") -> loadImageBytes(source)
                source.startsWith("data:image", ignoreCase = true) -> {
                    val comma = source.indexOf(',')
                    if (comma > 0) Base64.decode(source.substring(comma + 1), Base64.DEFAULT) else null
                }
                source.startsWith("file://") -> File(source.removePrefix("file://")).takeIf { it.exists() }?.readBytes()
                else -> File(source).takeIf { it.exists() }?.readBytes() ?: loadImageBytes(source)
            }
            if (bytes != null && bytes.isNotEmpty()) {
                ReaderImageCache.putBytes(source, bytes)
                var recordedIntrinsic = false
                val bmp = decodeHardwareImageBytes(
                    bytes = bytes,
                    maxEdgePx = 1600,
                    onIntrinsicSize = { rawW, rawH ->
                        recordedIntrinsic = true
                        NativeStaticLayoutPager.recordImageDimensions(source, rawW, rawH)
                    },
                )
                if (bmp != null) {
                    if (!recordedIntrinsic) {
                        NativeStaticLayoutPager.recordImageDimensions(source, bmp.width, bmp.height)
                    }
                    bmp.asImageBitmap().also { ReaderImageCache.putBitmap(source, it) }
                } else null
            } else null
        }
        decodedResult
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    } finally {
        ReaderImageCache.finishInFlight(source, ownedDeferred, decodedResult)
    }
}

/**
 * 轻量预读图片原始宽高（仅解析文件头，不分配像素内存），
 * 让漫画滚动流中即将出现的页面提前拿到精确长宽比，避免占位高度偏差导致漏出背景色或跳动。
 */
internal suspend fun peekReaderImageDimensions(
    source: String,
    loadImageBytes: suspend (String) -> ByteArray?,
): Boolean {
    if (NativeStaticLayoutPager.getCachedAspectRatio(source) != null) return false
    return withContext(Dispatchers.IO) {
        runCatching {
            // Fast header-only File peek for cached webcomics & local files (0 ByteArray allocation!)
            if (source.startsWith("sq-webcomic://", ignoreCase = true)) {
                val cachedFile = WebComicStreamEngine.peekCachedComicPageFile(source)
                    ?: WebComicStreamEngine.resolveCachedComicPageFile(source)
                if (cachedFile != null) {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(cachedFile.absolutePath, boundsOpts)
                    if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                        NativeStaticLayoutPager.recordImageDimensions(
                            source,
                            boundsOpts.outWidth,
                            boundsOpts.outHeight,
                        )
                        return@runCatching true
                    }
                }
            } else if (source.startsWith("file://", ignoreCase = true)) {
                val f = File(source.removePrefix("file://"))
                if (f.exists() && f.length() > 0L) {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, boundsOpts)
                    if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                        NativeStaticLayoutPager.recordImageDimensions(
                            source,
                            boundsOpts.outWidth,
                            boundsOpts.outHeight,
                        )
                        return@runCatching true
                    }
                }
            }
            val bytes = ReaderImageCache.getBytes(source) ?: when {
                source.startsWith("sq-epub://") || source.startsWith("sq-cbz://") || source.startsWith("sq-webcomic://") || source.startsWith("sq-mobi://") || source.startsWith("sq-pdf-thumb://") -> loadImageBytes(source)
                source.startsWith("data:image", ignoreCase = true) -> {
                    val comma = source.indexOf(',')
                    if (comma > 0) Base64.decode(source.substring(comma + 1), Base64.DEFAULT) else null
                }
                source.startsWith("file://") -> File(source.removePrefix("file://")).takeIf { it.exists() }?.readBytes()
                else -> File(source).takeIf { it.exists() }?.readBytes() ?: loadImageBytes(source)
            }
            if (bytes == null || bytes.isEmpty()) return@runCatching false
            ReaderImageCache.putBytes(source, bytes)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                NativeStaticLayoutPager.recordImageDimensions(
                    source,
                    boundsOpts.outWidth,
                    boundsOpts.outHeight,
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }
}

@Composable
internal fun MangaImagePageSlicesLayer(
    page: ComposedPage,
    style: ReadingStyle,
    mutedColor: Color,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    imagePulse: ReaderImagePulseState?,
    highlightAccentColor: Color,
    isMangaMode: Boolean,
    isScrollPage: Boolean,
    hasTextSlices: Boolean,
    mangaLoupeState: MangaLoupeState?,
    readerRootCoordsHolder: Array<LayoutCoordinates?>?,
    isLoupeAllowed: Boolean,
    interactionsEnabledProvider: (() -> Boolean)?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
) {
    val hasImageSlices = remember(page) {
        page.elements.any { it is PageElement.ImageSlice }
    }
    if (!hasImageSlices) return

    val view = LocalView.current
    val density = LocalDensity.current
    val activeMangaEnhancePreset = remember(isMangaMode, style.mangaEnhancePreset) {
        if (isMangaMode) MangaEnhancePreset.fromStorageKey(style.mangaEnhancePreset) else MangaEnhancePreset.Off
    }
    val latestIsLoupeAllowed by rememberUpdatedState(isLoupeAllowed)
    val latestOnTapRootX by rememberUpdatedState(onImageTapRootX)
    val latestOnLongPress by rememberUpdatedState(onImageLongPress)
    val latestInteractionsEnabled by rememberUpdatedState(interactionsEnabledProvider)

    for (el in page.elements) {
        if (el is PageElement.ImageSlice) {
            // Key strictly by `el.imageSrc` (NOT `el.yOffset`) so scroll-mode aspect-ratio reflow of earlier
            // pages NEVER destroys & recreates already-decoded downstream images (eliminating reload flashes!).
            key(el.imageSrc) {
                val isSingleImagePage = page.elements.count { it is PageElement.ImageSlice } == 1
                val isFullWidthCenteredMangaPage = isMangaMode && !isScrollPage && isSingleImagePage && !hasTextSlices
                val topDp = with(density) { (el.yOffset + topMarginPx).toDp() }
                val heightDp = with(density) { el.height.toDp() }
                val marginDp = with(density) { horizontalMarginPx.toDp() }
                val coordsHolder = remember(el.imageSrc) { arrayOfNulls<LayoutCoordinates>(1) }
                val imageContentCoordsHolder = remember(el.imageSrc) { arrayOfNulls<LayoutCoordinates>(1) }

                var retryNonce by remember(el.imageSrc) { mutableIntStateOf(0) }
                val wasInitiallyCached = remember(el.imageSrc) {
                    ReaderImageCache.getBitmap(el.imageSrc) != null
                }
                var decodeDone by remember(el.imageSrc) {
                    mutableStateOf(wasInitiallyCached)
                }
                val imageFadeAlpha = remember(el.imageSrc) {
                    Animatable(if (wasInitiallyCached) 1f else 0f)
                }
                val bmp by produceState<ImageBitmap?>(
                    initialValue = ReaderImageCache.getBitmap(el.imageSrc),
                    el.imageSrc,
                    retryNonce,
                ) {
                    val isManualRetry = retryNonce > 0
                    if (!isManualRetry) {
                        val cached = ReaderImageCache.getBitmap(el.imageSrc)
                        if (cached != null) {
                            value = cached
                            decodeDone = true
                            // Even when prefetched into ReaderImageCache in the background, ensure
                            // scroll-mode Box height matches this image's real aspect ratio so
                            // shorter strips never leave empty voids and tall strips are never cropped.
                            if (!isFullWidthCenteredMangaPage && isMangaMode && isScrollPage && contentWidthPx > 0) {
                                val realAspect = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                                    ?.takeIf { it.first > 0 && it.second > 0 }
                                    ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
                                    ?: cached.takeIf { it.width > 0 && it.height > 0 }?.let {
                                        (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
                                    }
                                if (realAspect != null) {
                                    val expectedHeightPx = contentWidthPx.toFloat() / realAspect
                                    if (kotlin.math.abs(el.height - expectedHeightPx) > 4f) {
                                        onImageDecoded(el.imageSrc)
                                    }
                                }
                            }
                            return@produceState
                        }
                    } else {
                        value = null
                        decodeDone = false
                    }
                    val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                    val prevDims = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                    val decoded = withTimeoutOrNull(38_000L) {
                        withContext(Dispatchers.IO) {
                            decodeReaderImageBitmap(
                                source = el.imageSrc,
                                loadImageBytes = loadImageBytes,
                                forceRefresh = isManualRetry,
                            )
                        }
                    }
                    value = decoded
                    decodeDone = true
                    // Full-screen single-image paged manga fits the viewport natively regardless of aspect ratio:
                    // skip chapter-wide re-pagination so decoding each streamed page NEVER flashes neighboring pages!
                    if (!isFullWidthCenteredMangaPage) {
                        val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                        val newDims = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                        val ratioChanged = prevRatio == null || (newRatio != null && kotlin.math.abs(newRatio - prevRatio) > 0.015f)
                        val smallIntrinsicDiscovered = prevDims == null && newDims != null &&
                            (kotlin.math.min(newDims.first, newDims.second) < 120 || kotlin.math.max(newDims.first, newDims.second) < 360)
                        val scrollHeightMismatch = if (decoded != null && isMangaMode && isScrollPage && contentWidthPx > 0) {
                            val realAspect = newDims?.takeIf { it.first > 0 && it.second > 0 }
                                ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.06f, 6.0f) }
                                ?: decoded.takeIf { it.width > 0 && it.height > 0 }?.let {
                                    (it.width.toFloat() / it.height.toFloat()).coerceIn(0.06f, 6.0f)
                                }
                            realAspect != null && kotlin.math.abs(el.height - (contentWidthPx.toFloat() / realAspect)) > 4f
                        } else {
                            false
                        }
                        if (decoded != null && (ratioChanged || smallIntrinsicDiscovered || scrollHeightMismatch)) {
                            onImageDecoded(el.imageSrc)
                        }
                    }
                }

                val imageCornerRadiusDp = if (el.isSmallOrnament) {
                    0.dp
                } else {
                    resolveReaderImageCornerRadiusDp(isMangaMode)
                }
                val imageCornerShape = RoundedCornerShape(imageCornerRadiusDp)
                val isHidden = hiddenImageSrc == el.imageSrc ||
                    (hiddenImageSrc == PREDICTED_COVER_TARGET_SENTINEL && isSingleImagePage)
                val displayBmp = bmp ?: ReaderImageCache.getBitmap(el.imageSrc)
                val renderBmp = rememberEnhancedMangaBitmap(
                    sourceKey = el.imageSrc,
                    sourceBitmap = displayBmp,
                    preset = activeMangaEnhancePreset,
                )
                val latestDisplayBmp by rememberUpdatedState(renderBmp)
                LaunchedEffect(el.imageSrc, displayBmp != null, wasInitiallyCached) {
                    if (displayBmp != null) {
                        if (wasInitiallyCached) {
                            imageFadeAlpha.snapTo(1f)
                        } else if (imageFadeAlpha.value < 0.99f) {
                            imageFadeAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            )
                        }
                    } else {
                        imageFadeAlpha.snapTo(0f)
                    }
                }
                val exactIntrinsicAspect = NativeStaticLayoutPager.getCachedImageDimensions(el.imageSrc)
                    ?.takeIf { it.first > 0 && it.second > 0 }
                    ?.let { (iw, ih) -> (iw.toFloat() / ih.toFloat()).coerceIn(0.05f, 40f) }
                    ?: displayBmp?.takeIf { it.width > 0 && it.height > 0 }?.let {
                        (it.width.toFloat() / it.height.toFloat()).coerceIn(0.05f, 40f)
                    }
                val resolvedSliceAspect = if (el.isSmallOrnament) {
                    exactIntrinsicAspect ?: NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                } else {
                    NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
                        ?: displayBmp?.takeIf { it.width > 0 && it.height > 0 }?.let {
                            (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
                        }
                }
                val sliceBoxWidthPx = if (el.maxWidthPx > 0f) {
                    el.maxWidthPx.coerceAtMost(contentWidthPx.toFloat())
                } else {
                    contentWidthPx.toFloat()
                }
                val fittedCornerBoxSize = if (isMangaMode && isScrollPage) {
                    null
                } else {
                    resolvedSliceAspect?.let { sliceAspect ->
                        val fittedRect = com.squartor.reader.computeFittedCoverRectInBox(
                            boxLeft = 0f,
                            boxTop = 0f,
                            boxWidth = sliceBoxWidthPx,
                            boxHeight = el.height,
                            imageAspect = sliceAspect,
                        )
                        with(density) { fittedRect.width.toDp() to fittedRect.height.toDp() }
                    }
                }
                var showDelayedLoadingText by remember(el.imageSrc) { mutableStateOf(false) }
                LaunchedEffect(el.imageSrc, displayBmp == null, decodeDone) {
                    if (displayBmp == null && !decodeDone) {
                        delay(450L)
                        showDelayedLoadingText = true
                    } else {
                        showDelayedLoadingText = false
                    }
                }
                val isPulseTarget = imagePulse != null &&
                    imagePulse.triggerSeq > 0 &&
                    imagePulse.imageSrc == el.imageSrc
                val imagePulseScale = remember(el.imageSrc) { Animatable(1f) }
                val imagePulseGlow = remember(el.imageSrc) { Animatable(0f) }
                LaunchedEffect(isPulseTarget, imagePulse?.triggerSeq) {
                    if (isPulseTarget) {
                        imagePulseScale.snapTo(0.98f)
                        imagePulseGlow.snapTo(0f)
                        launch {
                            imagePulseScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.60f, stiffness = 360f),
                            )
                        }
                        imagePulseGlow.animateTo(1f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
                        imagePulseGlow.animateTo(0f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
                    }
                }
                val containerModifier = if (isFullWidthCenteredMangaPage) {
                    val verticalInsetDp = with(density) { topMarginPx.toDp() }
                    Modifier
                        .fillMaxSize()
                        .padding(vertical = verticalInsetDp)
                } else {
                    Modifier
                        .padding(start = marginDp, end = marginDp, top = topDp)
                        .fillMaxWidth()
                        .height(heightDp)
                }
                val useMangaLoupe = isMangaMode && style.mangaLoupeEnabled && mangaLoupeState != null
                val sliceBoxAlignment = when {
                    isFullWidthCenteredMangaPage -> Alignment.Center
                    el.maxWidthPx > 0f && el.align == "left" -> Alignment.CenterStart
                    el.maxWidthPx > 0f && el.align == "right" -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
                Box(
                    contentAlignment = sliceBoxAlignment,
                    modifier = containerModifier
                        .onGloballyPositioned { coordsHolder[0] = it }
                        .graphicsLayer {
                            alpha = if (isHidden) 0f else 1f
                            val s = imagePulseScale.value
                            scaleX = s
                            scaleY = s
                        }
                        .mangaLoupeOrViewerPointer(
                            imageSrc = el.imageSrc,
                            useLoupe = useMangaLoupe,
                            view = view,
                            outerCoordsHolder = coordsHolder,
                            imageContentCoordsHolder = imageContentCoordsHolder,
                            readerRootCoordsHolder = readerRootCoordsHolder,
                            mangaLoupeState = mangaLoupeState,
                            bitmapProvider = { latestDisplayBmp },
                            loupeAllowedProvider = { latestIsLoupeAllowed && latestInteractionsEnabled?.invoke() != false },
                            onTapRootXProvider = { latestOnTapRootX },
                            onLongPressViewerProvider = { latestOnLongPress },
                        ),
                ) {
                    if (displayBmp != null) {
                        if (isFullWidthCenteredMangaPage) {
                            BoxWithConstraints(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                val availWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                                val availHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                                val centeredMangaSize = resolvedSliceAspect?.let { sliceAspect ->
                                    val fitted = com.squartor.reader.computeFittedCoverRectInBox(
                                        boxLeft = 0f,
                                        boxTop = 0f,
                                        boxWidth = availWPx,
                                        boxHeight = availHPx,
                                        imageAspect = sliceAspect,
                                    )
                                    with(density) { fitted.width.toDp() to fitted.height.toDp() }
                                }
                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (centeredMangaSize != null) {
                                                Modifier.size(width = centeredMangaSize.first, height = centeredMangaSize.second)
                                            } else {
                                                Modifier.fillMaxSize()
                                            },
                                        )
                                        .onGloballyPositioned { imageContentCoordsHolder[0] = it }
                                        .drawWithContent {
                                            drawContent()
                                            val glowA = imagePulseGlow.value
                                            if (glowA > 0.004f) {
                                                val strokePx = 2.5.dp.toPx()
                                                drawRect(color = highlightAccentColor.copy(alpha = 0.14f * glowA))
                                                drawRect(
                                                    color = highlightAccentColor.copy(alpha = 0.62f * glowA),
                                                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                                                    size = Size(
                                                        (size.width - strokePx).coerceAtLeast(1f),
                                                        (size.height - strokePx).coerceAtLeast(1f),
                                                    ),
                                                    style = Stroke(width = strokePx),
                                                )
                                            }
                                        },
                                ) {
                                    Image(
                                        bitmap = renderBmp ?: displayBmp,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = imageFadeAlpha.value },
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (fittedCornerBoxSize != null) {
                                            Modifier.size(width = fittedCornerBoxSize.first, height = fittedCornerBoxSize.second)
                                        } else {
                                            Modifier.fillMaxSize()
                                        },
                                    )
                                    .onGloballyPositioned { imageContentCoordsHolder[0] = it }
                                    .drawWithContent {
                                        drawContent()
                                        val glowA = imagePulseGlow.value
                                        if (glowA > 0.004f) {
                                            val strokePx = 2.5.dp.toPx()
                                            val cornerPx = imageCornerRadiusDp.toPx()
                                            drawRoundRect(
                                                color = highlightAccentColor.copy(alpha = 0.14f * glowA),
                                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                            )
                                            drawRoundRect(
                                                color = highlightAccentColor.copy(alpha = 0.62f * glowA),
                                                topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                                                size = Size(
                                                    (size.width - strokePx).coerceAtLeast(1f),
                                                    (size.height - strokePx).coerceAtLeast(1f),
                                                ),
                                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                                                style = Stroke(width = strokePx),
                                            )
                                        }
                                    }
                                    .then(
                                        if (imageCornerRadiusDp > 0.dp) {
                                            Modifier.clip(imageCornerShape)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Image(
                                    bitmap = renderBmp ?: displayBmp,
                                    contentDescription = null,
                                    contentScale = if (isMangaMode && isScrollPage) ContentScale.FillWidth else ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = imageFadeAlpha.value },
                                )
                            }
                        }
                    } else if (!decodeDone) {
                        // Subtle frosted breathing placeholder while online/streamed manga page downloads (ZERO harsh pop!).
                        // Read animated phase strictly inside `drawBehind` (never in composition!) so off-screen
                        // prefetched HorizontalPager pages never trigger 144Hz Recomposer + Semantics storms!
                        val breathTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "mangaPageBreath")
                        val breathPhaseState = breathTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = androidx.compose.animation.core.infiniteRepeatable<Float>(
                                animation = tween<Float>(durationMillis = 1100, easing = FastOutSlowInEasing),
                                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
                            ),
                            label = "mangaPageBreathAlpha",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (imageCornerRadiusDp > 0.dp) Modifier.clip(imageCornerShape) else Modifier,
                                )
                                .drawBehind {
                                    drawRect(mutedColor.copy(alpha = 0.08f + breathPhaseState.value * 0.09f))
                                },
                        ) {
                            if (showDelayedLoadingText) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LiquidGlassActivityIndicator(
                                        modifier = Modifier.size(14.dp),
                                        color = mutedColor.copy(alpha = 0.65f),
                                    )
                                    Text(
                                        text = if (retryNonce > 0) "正在重试加载…" else "正在加载图片…",
                                        color = mutedColor.copy(alpha = 0.72f),
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (imageCornerRadiusDp > 0.dp) Modifier.clip(imageCornerShape) else Modifier,
                                )
                                .background(mutedColor.copy(alpha = 0.07f)),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = "图片加载失败",
                                    color = mutedColor.copy(alpha = 0.78f),
                                    fontSize = 12.5.sp,
                                )
                                val isDarkSurface = mutedColor.luminance() > 0.5f
                                val retryBg = if (isDarkSurface) Color.White else Color(0xFF1C1C1E)
                                val retryInk = if (isDarkSurface) Color(0xFF000000) else Color.White
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(retryBg)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                retryNonce += 1
                                            },
                                        )
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.Refresh,
                                        contentDescription = "重试加载",
                                        tint = retryInk,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "点击重试",
                                        color = retryInk,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun Modifier.mangaLoupeOrViewerPointer(
    imageSrc: String,
    useLoupe: Boolean,
    view: android.view.View,
    outerCoordsHolder: Array<LayoutCoordinates?>,
    imageContentCoordsHolder: Array<LayoutCoordinates?>,
    readerRootCoordsHolder: Array<LayoutCoordinates?>?,
    mangaLoupeState: MangaLoupeState?,
    bitmapProvider: () -> ImageBitmap?,
    loupeAllowedProvider: () -> Boolean,
    onTapRootXProvider: () -> (Float) -> Unit,
    onLongPressViewerProvider: () -> (String, Rect?) -> Unit,
): Modifier {
    return if (useLoupe && mangaLoupeState != null) {
        this.pointerInput(imageSrc, mangaLoupeState) {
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
                            change.consume()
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
                    val coords = outerCoordsHolder[0]?.takeIf { it.isAttached }
                    val rootX = coords?.localToRoot(upPos)?.x ?: upPos.x
                    onTapRootXProvider()(rootX)
                    return@awaitEachGesture
                }

                val bmp = bitmapProvider()
                val outerCoords = outerCoordsHolder[0]?.takeIf { it.isAttached }
                val imgCoords = imageContentCoordsHolder[0]?.takeIf { it.isAttached } ?: outerCoords
                if (finishedBeforeTimeout == null &&
                    loupeAllowedProvider() &&
                    bmp != null &&
                    outerCoords != null &&
                    imgCoords != null
                ) {
                    val rootOrigin = readerRootCoordsHolder?.get(0)?.takeIf { it.isAttached }?.positionInRoot()
                        ?: Offset.Zero
                    // Use unclipped positionInRoot + size (NOT boundsInRoot) so tall scroll-mode
                    // comic strips whose top/bottom scrolled off-screen keep exact loupe alignment.
                    val imgTopLeft = imgCoords.positionInRoot()
                    val imgSize = imgCoords.size
                    val imgBoundsOverlay = Rect(
                        left = imgTopLeft.x - rootOrigin.x,
                        top = imgTopLeft.y - rootOrigin.y,
                        right = imgTopLeft.x + imgSize.width - rootOrigin.x,
                        bottom = imgTopLeft.y + imgSize.height - rootOrigin.y,
                    )
                    val initialTouchOverlay = outerCoords.localToRoot(startPos) - rootOrigin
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
                            val liveOuter = outerCoordsHolder[0]?.takeIf { it.isAttached }
                            if (liveOuter != null) {
                                val liveOrigin = readerRootCoordsHolder?.get(0)?.takeIf { it.isAttached }?.positionInRoot()
                                    ?: rootOrigin
                                mangaLoupeState.move(liveOuter.localToRoot(change.position) - liveOrigin)
                            }
                        }
                    } finally {
                        mangaLoupeState.dismiss()
                    }
                }
            }
        }
    } else {
        this.pointerInput(imageSrc) {
            detectTapGestures(
                onTap = { localOffset ->
                    val coords = outerCoordsHolder[0]?.takeIf { it.isAttached }
                    val rootX = coords?.localToRoot(localOffset)?.x ?: localOffset.x
                    onTapRootXProvider()(rootX)
                },
                onLongPress = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val rect = outerCoordsHolder[0]?.takeIf { it.isAttached }?.boundsInRoot()
                    onLongPressViewerProvider()(imageSrc, rect)
                },
            )
        }
    }
}

@Composable
internal fun MangaDualPageSpreadView(
    leftPage: ComposedPage?,
    rightPage: ComposedPage?,
    style: ReadingStyle,
    mutedColor: Color,
    topMarginPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    mangaLoupeState: MangaLoupeState?,
    readerRootCoordsHolder: Array<LayoutCoordinates?>?,
    isLoupeAllowed: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val verticalInsetDp = with(density) { topMarginPx.toDp() }
    val leftSrc = remember(leftPage) {
        leftPage?.elements?.filterIsInstance<PageElement.ImageSlice>()?.firstOrNull()?.imageSrc
    }
    val rightSrc = remember(rightPage) {
        rightPage?.elements?.filterIsInstance<PageElement.ImageSlice>()?.firstOrNull()?.imageSrc
    }
    val activeEnhancePreset = remember(style.mangaEnhancePreset) {
        MangaEnhancePreset.fromStorageKey(style.mangaEnhancePreset)
    }

    val leftBmp by produceState<ImageBitmap?>(
        initialValue = leftSrc?.let { ReaderImageCache.getBitmap(it) },
        leftSrc,
    ) {
        val src = leftSrc ?: return@produceState
        val cached = ReaderImageCache.getBitmap(src)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
        val decoded = withContext(Dispatchers.IO) { decodeReaderImageBitmap(src, loadImageBytes) }
        value = decoded
        val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
        if (decoded != null && (prevRatio == null || (newRatio != null && abs(newRatio - prevRatio) > 0.015f))) {
            onImageDecoded(src)
        }
    }
    val rightBmp by produceState<ImageBitmap?>(
        initialValue = rightSrc?.let { ReaderImageCache.getBitmap(it) },
        rightSrc,
    ) {
        val src = rightSrc ?: return@produceState
        val cached = ReaderImageCache.getBitmap(src)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val prevRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
        val decoded = withContext(Dispatchers.IO) { decodeReaderImageBitmap(src, loadImageBytes) }
        value = decoded
        val newRatio = NativeStaticLayoutPager.getCachedAspectRatio(src)
        if (decoded != null && (prevRatio == null || (newRatio != null && abs(newRatio - prevRatio) > 0.015f))) {
            onImageDecoded(src)
        }
    }

    val resolvedLeftBmp = leftBmp ?: leftSrc?.let { ReaderImageCache.getBitmap(it) }
    val resolvedRightBmp = rightBmp ?: rightSrc?.let { ReaderImageCache.getBitmap(it) }
    val leftAspect = (
        leftSrc?.let { NativeStaticLayoutPager.getCachedAspectRatio(it) }
            ?: resolvedLeftBmp?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height.toFloat() }
            ?: 0.72f
        ).coerceIn(0.35f, 1.15f)
    val rightAspect = (
        rightSrc?.let { NativeStaticLayoutPager.getCachedAspectRatio(it) }
            ?: resolvedRightBmp?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height.toFloat() }
            ?: 0.72f
        ).coerceIn(0.35f, 1.15f)

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = verticalInsetDp),
    ) {
        val availWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(2f)
        val availHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(2f)
        val combinedAspect = (leftAspect + rightAspect).coerceAtLeast(0.7f)
        val sharedHPx = min(availHPx, availWPx / combinedAspect).coerceAtLeast(1f)
        val leftWDp = with(density) { (sharedHPx * leftAspect).toDp() }
        val rightWDp = with(density) { (sharedHPx * rightAspect).toDp() }
        val sharedHDp = with(density) { sharedHPx.toDp() }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            MangaSpreadHalfCell(
                imageSrc = leftSrc,
                bitmap = resolvedLeftBmp,
                widthDp = leftWDp,
                heightDp = sharedHDp,
                style = style,
                enhancePreset = activeEnhancePreset,
                mutedColor = mutedColor,
                hiddenImageSrc = hiddenImageSrc,
                onImageTapRootX = onImageTapRootX,
                onImageLongPress = onImageLongPress,
                mangaLoupeState = mangaLoupeState,
                readerRootCoordsHolder = readerRootCoordsHolder,
                isLoupeAllowed = isLoupeAllowed,
            )
            MangaSpreadHalfCell(
                imageSrc = rightSrc,
                bitmap = resolvedRightBmp,
                widthDp = rightWDp,
                heightDp = sharedHDp,
                style = style,
                enhancePreset = activeEnhancePreset,
                mutedColor = mutedColor,
                hiddenImageSrc = hiddenImageSrc,
                onImageTapRootX = onImageTapRootX,
                onImageLongPress = onImageLongPress,
                mangaLoupeState = mangaLoupeState,
                readerRootCoordsHolder = readerRootCoordsHolder,
                isLoupeAllowed = isLoupeAllowed,
            )
        }
    }
}
