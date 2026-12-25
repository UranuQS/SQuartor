package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.util.LruCache
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * 内存级封面位图、柔焦位图与真实主色调缓存中枢：
 * - 在 IO 线程解码缩略图，提取高饱和主色调；
 * - 零逐帧 CPU 像素模糊，通过 GPU 原生 Canvas 与多级双线性硬件降采样实现 120Hz/144Hz 零掉帧封面瀑布流渲染。
 */
object CoverAssetCache {

    internal val thumbCache = object : LruCache<String, ImageBitmap>(112 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            maxOf(1, (value.width * value.height * 4) / 1024)
    }

    internal val thumbIsExtendedByBookId = ConcurrentHashMap<String, Boolean>()

    internal val rawCoverBitmapCache = LruCache<String, Bitmap>(60)

    // Pin enough 224x320 RGB_565 tiles (~140 KB each) for Tab 0 (48) + Tab 1 (36) + Tab 2 (32)
    // simultaneously so switching across Shelf/Stats never silently evicts ReadingNow's waterfall tiles!
    internal val waterfallSharpTileCache = LruCache<String, Bitmap>(160)

    internal val colorCache = ConcurrentHashMap<String, Color>()

    internal val secondaryColorCache = ConcurrentHashMap<String, Color>()

    // O(1) per-book Compose reactivity: each bookId owns an isolated MutableIntState so loading or
    // extracting colors for Book B NEVER invalidates composables observing Book A (replaces 3 global
    // SnapshotStateMaps whose writes invalidated every reader in O(N^2) cascades!).

    internal val perBookVersionStates = ConcurrentHashMap<String, MutableIntState>()

    internal val cachedCoverPathByBookId = ConcurrentHashMap<String, String>()

    internal val rawCoverAspectByBookId = ConcurrentHashMap<String, Float>()

    internal val coverLuminanceGridByBookId = ConcurrentHashMap<String, FloatArray>()

    internal val inFlightLoads = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val DEFAULT_AMBIENT_COLOR = Color(0xFFD4A359)

    var versionTick by mutableIntStateOf(0)

        internal set

    var homeVersionTick by mutableIntStateOf(0)

        internal set

    /**
     * Dedicated Compose tick bumped ONLY when waterfall tiles change (batch preload completion or
     * cover invalidation). Isolates the diagonal waterfall & its slide/preblur caches from
     * off-screen shelf thumbnail or color extraction updates!
     */

    var waterfallVersionTick by mutableIntStateOf(0)

        internal set

    /**
     * True O(1) per-book Compose state subscription: only recomposes observers of THIS `bookId`
     * when its cover thumbnail, raw bitmap, or extracted cover colors update.
     */

    fun observeBookVersion(bookId: String): Int =
        perBookVersionStates.getOrPut(bookId) { mutableIntStateOf(0) }.intValue

    fun getThumb(bookId: String): ImageBitmap? = thumbCache.get(bookId)

    fun hasStartupAssetsReady(book: BookEntry): Boolean {
        if (book.coverPath.isNullOrBlank()) return true
        return thumbCache.get(book.id) != null && waterfallSharpTileCache.get(book.id) != null
    }

    fun putThumbIfAbsent(bookId: String, coverPath: String?, imageBitmap: ImageBitmap) {
        if (!coverPath.isNullOrBlank()) {
            cachedCoverPathByBookId.putIfAbsent(bookId, coverPath)
        }
        if (imageBitmap.width > 0 && imageBitmap.height > 0) {
            rawCoverAspectByBookId.putIfAbsent(
                bookId,
                (imageBitmap.width.toFloat() / imageBitmap.height.toFloat()).coerceIn(0.42f, 1.6f),
            )
        }
        val existing = thumbCache.get(bookId)
        if (existing == null || imageBitmap.width > existing.width) {
            thumbCache.put(bookId, imageBitmap)
            thumbIsExtendedByBookId[bookId] = imageBitmap.width >= 380
        }
    }

    /**
     * Zero-disk-I/O aspect ratio lookup safe for UI-thread Compose composition.
     * Uses already-cached original bounds (`rawCoverAspectByBookId`) or the in-memory `fallbackThumb`
     * without ever calling `BitmapFactory.decodeFile` on the main thread.
     */

    fun resolveCoverAspectCachedOnly(book: BookEntry, fallbackThumb: ImageBitmap?): Float {
        rawCoverAspectByBookId[book.id]?.let { return it }
        if (fallbackThumb != null && fallbackThumb.width > 0 && fallbackThumb.height > 0) {
            return (fallbackThumb.width.toFloat() / fallbackThumb.height.toFloat()).coerceIn(0.42f, 1.6f)
        }
        return 0.706f
    }

    fun resolveCoverAspect(book: BookEntry, fallbackThumb: ImageBitmap?): Float {
        rawCoverAspectByBookId[book.id]?.let { return it }
        val path = book.coverPath?.trim()?.takeIf { it.isNotEmpty() }
        if (path != null) {
            try {
                val file = File(path)
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        val aspect = (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.42f, 1.6f)
                        rawCoverAspectByBookId[book.id] = aspect
                        return aspect
                    }
                }
            } catch (_: Throwable) {
            }
        }
        if (fallbackThumb != null && fallbackThumb.width > 0 && fallbackThumb.height > 0) {
            return (fallbackThumb.width.toFloat() / fallbackThumb.height.toFloat()).coerceIn(0.42f, 1.6f)
        }
        return 0.706f
    }

    /**
     * Returns the pre-cached 3x3 perceptual luminance grid (values in 0..1, row-major) for a cover.
     * Computes lazily from `rawCoverBitmapCache` if present; returns null when not yet decoded.
     */

    fun getCoverLuminanceGrid(bookId: String): FloatArray? {
        coverLuminanceGridByBookId[bookId]?.let { return it }
        val raw = rawCoverBitmapCache.get(bookId)
        if (raw != null && !raw.isRecycled && raw.width > 0 && raw.height > 0) {
            val grid = extractLuminanceGrid3x3(raw)
            coverLuminanceGridByBookId[bookId] = grid
            return grid
        }
        return null
    }

    /**
     * Samples the area-weighted perceptual luminance (0..1) inside normalized sub-rect
     * `[u0..u1] x [v0..v1]` of a book cover, with zero GPU readback.
     */

    fun getCoverZoneLuminance(
        book: BookEntry,
        u0: Float,
        v0: Float,
        u1: Float,
        v1: Float,
        fallbackColor: Color,
    ): Float {
        val grid = getCoverLuminanceGrid(book.id)
        if (grid != null && grid.size == 9) {
            return sampleGrid3x3Luminance(grid, u0, v0, u1, v1)
        }
        val c = getExtractedCoverColor(book) ?: fallbackColor
        return (0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue).coerceIn(0f, 1f)
    }

    internal fun sampleGrid3x3Luminance(
        grid: FloatArray,
        u0: Float,
        v0: Float,
        u1: Float,
        v1: Float,
    ): Float {
        val cu0 = u0.coerceIn(0f, 1f)
        val cv0 = v0.coerceIn(0f, 1f)
        val cu1 = u1.coerceIn(cu0, 1f)
        val cv1 = v1.coerceIn(cv0, 1f)
        if (cu1 - cu0 <= 1e-4f || cv1 - cv0 <= 1e-4f) {
            val gx = (cu0 * 3f).toInt().coerceIn(0, 2)
            val gy = (cv0 * 3f).toInt().coerceIn(0, 2)
            return grid[gy * 3 + gx]
        }
        var weightSum = 0f
        var lumSum = 0f
        for (gy in 0 until 3) {
            val cellV0 = gy / 3f
            val cellV1 = (gy + 1) / 3f
            val oy = (minOf(cv1, cellV1) - maxOf(cv0, cellV0)).coerceAtLeast(0f)
            if (oy <= 0f) continue
            for (gx in 0 until 3) {
                val cellU0 = gx / 3f
                val cellU1 = (gx + 1) / 3f
                val ox = (minOf(cu1, cellU1) - maxOf(cu0, cellU0)).coerceAtLeast(0f)
                if (ox <= 0f) continue
                val area = ox * oy
                weightSum += area
                lumSum += area * grid[gy * 3 + gx]
            }
        }
        return if (weightSum > 1e-6f) (lumSum / weightSum).coerceIn(0f, 1f) else grid[4]
    }

    fun getRawCoverBitmap(bookId: String): Bitmap? = rawCoverBitmapCache.get(bookId)

    fun getWaterfallSharpTile(bookId: String): Bitmap? = waterfallSharpTileCache.get(bookId)

    internal fun getRawSharpOrCoverBitmap(bookId: String): Bitmap? =
        rawCoverBitmapCache.get(bookId)

    internal fun buildWaterfallGradientMapLut(
        cShadow: Color,
        cMid: Color,
        cHigh: Color,
        midPos: Float,
    ): IntArray = AmbientWaterfallRenderer.buildWaterfallGradientMapLut(
        cShadow = cShadow,
        cMid = cMid,
        cHigh = cHigh,
        midPos = midPos,
    )

    internal fun applyWaterfallGradientMapLutToBitmap(
        src: Bitmap,
        lutRgb: IntArray,
    ): Bitmap = AmbientWaterfallRenderer.applyWaterfallGradientMapLutToBitmap(
        src = src,
        lutRgb = lutRgb,
    )

    fun setActiveWaterfallGradientTarget(
        washSeedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ) = AmbientWaterfallRenderer.setActiveWaterfallGradientTarget(
        washSeedColor = washSeedColor,
        filterMode = filterMode,
        isLight = isLight,
    )

    suspend fun prewarmWaterfallGradientTiles(
        bookIds: List<String>,
        washSeedColor: Color,
        filterMode: com.squartor.reader.model.LightWaterfallFilter,
        isLight: Boolean,
    ) = AmbientWaterfallRenderer.prewarmWaterfallGradientTiles(
        bookIds = bookIds,
        washSeedColor = washSeedColor,
        filterMode = filterMode,
        isLight = isLight,
    )

    fun drawDiagonalCoverWaterfallToCanvas(
        canvas: AndroidCanvas,
        w: Float,
        h: Float,
        bookIds: List<String>,
        flowTimeSeconds: Float,
        isLight: Boolean,
        bgColor: Color,
        useCompactTiles: Boolean = false,
        skipFullClear: Boolean = false,
        washSeedColor: Color = Color.Unspecified,
        filterMode: com.squartor.reader.model.LightWaterfallFilter = com.squartor.reader.model.LightWaterfallFilter.duotone,
        useAgslGradientMap: Boolean = false,
        skipScrimOverlay: Boolean = false,
        useAgslObsidianSkylight: Boolean = false,
        useAgslHalftone: Boolean = false,
    ) = AmbientWaterfallRenderer.drawDiagonalCoverWaterfallToCanvas(
        canvas = canvas,
        w = w,
        h = h,
        bookIds = bookIds,
        flowTimeSeconds = flowTimeSeconds,
        isLight = isLight,
        bgColor = bgColor,
        useCompactTiles = useCompactTiles,
        skipFullClear = skipFullClear,
        washSeedColor = washSeedColor,
        filterMode = filterMode,
        useAgslGradientMap = useAgslGradientMap,
        skipScrimOverlay = skipScrimOverlay,
        useAgslObsidianSkylight = useAgslObsidianSkylight,
        useAgslHalftone = useAgslHalftone,
    )

    internal const val COLOR_ALGO_VERSION = "v4_oklab_saliency"

    fun cachedThumbKb(): Int = thumbCache.size()

    fun trimMemory(level: Int) {
        if (level < 20) return
        AmbientWaterfallRenderer.evictWaterfallGradientCaches()
        when {
            level >= 60 -> {
                thumbCache.evictAll()
                thumbIsExtendedByBookId.clear()
                rawCoverBitmapCache.evictAll()
                waterfallSharpTileCache.evictAll()
            }
            level >= 40 -> {
                // Reclaim up to ~88 MB of thumbCache under TRIM_MEMORY_BACKGROUND while keeping
                // the ~24 MB most-recently-seen shelf/home covers warm for instant resume.
                thumbCache.trimToSize(24 * 1024)
                thumbIsExtendedByBookId.keys.retainAll(thumbCache.snapshot().keys)
                rawCoverBitmapCache.trimToSize(20)
                waterfallSharpTileCache.trimToSize(64)
            }
            else -> {
                // TRIM_MEMORY_UI_HIDDEN (20): keep thumbCache intact for 0ms return to Shelf/Home.
                rawCoverBitmapCache.trimToSize(40)
            }
        }
    }

    suspend fun invalidateBook(bookId: String, oldCoverPath: String? = null) {
        val prevPath = oldCoverPath ?: cachedCoverPathByBookId.remove(bookId)
        cachedCoverPathByBookId.remove(bookId)
        thumbCache.remove(bookId)
        thumbIsExtendedByBookId.remove(bookId)
        rawCoverBitmapCache.remove(bookId)
        waterfallSharpTileCache.remove(bookId)
        AmbientWaterfallRenderer.invalidateWaterfallGradientTilesForBook(bookId)
        if (!prevPath.isNullOrBlank()) {
            val prevKey = "$bookId|$prevPath|$COLOR_ALGO_VERSION"
            colorCache.remove(prevKey)
            secondaryColorCache.remove(prevKey)
        }
        rawCoverAspectByBookId.remove(bookId)
        coverLuminanceGridByBookId.remove(bookId)
        notifyBooksUpdatedMain(
            bookIds = listOf(bookId),
            bumpGlobalTick = true,
            includeHomeTick = true,
            includeWaterfallTick = true,
        )
    }

    fun getAmbientColor(book: BookEntry, index: Int, palette: AppPalette): Color {
        if (!book.coverPath.isNullOrBlank()) {
            observeBookVersion(book.id)
            val cached = colorCache[colorCacheKey(book)]
            if (cached != null) return cached
        }
        return if (index % 2 == 0) palette.primary else palette.primarySoft
    }

    fun getAmbientColor(book: BookEntry?, fallback: Color = DEFAULT_AMBIENT_COLOR): Color {
        if (book == null || book.coverPath.isNullOrBlank()) return fallback
        observeBookVersion(book.id)
        return colorCache[colorCacheKey(book)] ?: fallback
    }

    internal val failedExtractKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun isCoverMissingOrFailed(book: BookEntry?): Boolean {
        if (book == null) return true
        val path = book.coverPath?.takeIf { it.isNotBlank() } ?: return true
        observeBookVersion(book.id)
        val cKey = colorCacheKey(book)
        if (colorCache.containsKey(cKey)) return false
        if (cKey in failedExtractKeys) return true
        return false
    }

    fun getExtractedCoverColor(book: BookEntry?): Color? {
        if (book == null || book.coverPath.isNullOrBlank()) return null
        observeBookVersion(book.id)
        return colorCache[colorCacheKey(book)]
    }

    fun getSecondaryAmbientColor(book: BookEntry, index: Int, palette: AppPalette): Color {
        if (!book.coverPath.isNullOrBlank()) {
            observeBookVersion(book.id)
            val cKey = colorCacheKey(book)
            val cached = secondaryColorCache[cKey] ?: colorCache[cKey]
            if (cached != null) return cached
        }
        return palette.primarySoft
    }

    fun getSecondaryAmbientColor(book: BookEntry?, fallback: Color = DEFAULT_AMBIENT_COLOR): Color {
        if (book == null || book.coverPath.isNullOrBlank()) return fallback
        observeBookVersion(book.id)
        val cKey = colorCacheKey(book)
        return secondaryColorCache[cKey] ?: colorCache[cKey] ?: fallback
    }

    suspend fun ensureLoaded(book: BookEntry) {
        loadInternal(book, includeExtendedAssets = true, bumpTick = true)
    }

    /**
     * 轻量确保书籍封面主色调已提取（供书架列表自适应书名着色使用）：
     * 优先直接复用内存中的缩略图零磁盘 I/O 提取，缺失时再回退读取封面文件。
     */

    suspend fun ensureColorLoaded(book: BookEntry) {
        val coverPath = book.coverPath?.takeIf { it.isNotBlank() } ?: return
        val cKey = colorCacheKey(book)
        if (colorCache.containsKey(cKey)) return
        val pair = withContext(Dispatchers.IO) {
            val cachedRaw = rawCoverBitmapCache.get(book.id)?.takeIf { !it.isRecycled }
                ?: runCatching { thumbCache.get(book.id)?.asAndroidBitmap()?.takeIf { !it.isRecycled } }.getOrNull()
            if (cachedRaw != null) {
                extractVibrantColorPair(cachedRaw)
            } else {
                val file = File(coverPath)
                if (!file.exists()) {
                    null
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    var sample = 1
                    while ((bounds.outWidth / sample) > 192 && (bounds.outHeight / sample) > 288) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                    if (decoded != null) {
                        try {
                            extractVibrantColorPair(decoded)
                        } finally {
                            if (!decoded.isRecycled) decoded.recycle()
                        }
                    } else {
                        null
                    }
                }
            }
        }
        if (pair != null) {
            colorCache[cKey] = pair.first
            secondaryColorCache[cKey] = pair.second
            notifyBooksUpdatedMain(
                bookIds = listOf(book.id),
                bumpGlobalTick = true,
                includeHomeTick = false,
                includeWaterfallTick = false,
            )
        }
    }

    suspend fun preloadBooks(
        books: List<BookEntry>,
        includeExtendedAssets: Boolean = true,
        coalesceBatchUpdates: Boolean = false,
        isHomeRelevant: Boolean = true,
    ) {
        if (books.isEmpty()) return
        val uncached = books.filter { !isBookCached(it, includeExtendedAssets) }
        if (uncached.isEmpty()) return
        val gate = Semaphore(3)
        val completedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val pendingIds = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val pendingWaterfallChange = java.util.concurrent.atomic.AtomicBoolean(false)
        coroutineScope {
            uncached.map { book ->
                async(Dispatchers.IO) {
                    currentCoroutineContext().ensureActive()
                    gate.withPermit {
                        currentCoroutineContext().ensureActive()
                        val hadTileBefore = waterfallSharpTileCache.get(book.id) != null
                        val changed = loadInternal(
                            book = book,
                            includeExtendedAssets = includeExtendedAssets,
                            bumpTick = !coalesceBatchUpdates,
                            isHomeRelevant = isHomeRelevant,
                        )
                        if (coalesceBatchUpdates && changed) {
                            pendingIds.add(book.id)
                            if (!hadTileBefore && waterfallSharpTileCache.get(book.id) != null) {
                                pendingWaterfallChange.set(true)
                            }
                            if (completedCount.incrementAndGet() % 6 == 0) {
                                val batch = ArrayList<String>(8)
                                while (true) {
                                    val id = pendingIds.poll() ?: break
                                    batch.add(id)
                                }
                                if (batch.isNotEmpty()) {
                                    notifyBooksUpdatedMain(
                                        bookIds = batch,
                                        bumpGlobalTick = true,
                                        includeHomeTick = isHomeRelevant,
                                        includeWaterfallTick = false,
                                    )
                                }
                            }
                        }
                        yield()
                    }
                }
            }.awaitAll()
        }
        if (coalesceBatchUpdates) {
            val remaining = ArrayList<String>()
            while (true) {
                val id = pendingIds.poll() ?: break
                remaining.add(id)
            }
            val anyWf = pendingWaterfallChange.getAndSet(false)
            if (remaining.isNotEmpty() || anyWf) {
                notifyBooksUpdatedMain(
                    bookIds = remaining,
                    bumpGlobalTick = remaining.isNotEmpty(),
                    includeHomeTick = remaining.isNotEmpty() && isHomeRelevant,
                    includeWaterfallTick = anyWf,
                )
            }
        }
    }

    /**
     * Batch-decodes missing 224x320 waterfall tiles in parallel and bumps [waterfallVersionTick]
     * ONCE atomically at completion so live filter toggles or imports never flash tiles one by one.
     */

    suspend fun preloadWaterfallTiles(books: List<BookEntry>) {
        val missing = books.filter { !it.coverPath.isNullOrBlank() && waterfallSharpTileCache.get(it.id) == null }
        if (missing.isEmpty()) return
        val gate = Semaphore(6)
        val loadedIds = java.util.concurrent.ConcurrentLinkedQueue<String>()
        coroutineScope {
            missing.map { book ->
                async(Dispatchers.IO) {
                    currentCoroutineContext().ensureActive()
                    gate.withPermit {
                        currentCoroutineContext().ensureActive()
                        if (loadWaterfallTileOnly(book)) {
                            loadedIds.add(book.id)
                        }
                    }
                }
            }.awaitAll()
        }
        val flushed = ArrayList<String>(loadedIds.size)
        while (true) {
            val id = loadedIds.poll() ?: break
            flushed.add(id)
        }
        if (flushed.isNotEmpty()) {
            notifyBooksUpdatedMain(
                bookIds = flushed,
                bumpGlobalTick = false,
                includeHomeTick = false,
                includeWaterfallTick = true,
            )
        }
    }

    /**
     * Cold-start Stage 1 fast prewarm:
     * 1) Hero book decodes FIRST so [onHeroLoaded] can arm the active Duotone/Tritone LUT immediately;
     * 2) Visible Recent cards + ALL waterfall tiles decode in parallel (`Semaphore(6)`), baking
     *    active gradient LUT tiles concurrently across worker threads;
     * 3) Publishes ONE atomic update so Frame 0 displays 100% of waterfall covers with zero pop-in.
     */

    suspend fun preloadStartupStage1(
        heroBook: BookEntry?,
        visibleRecentBooks: List<BookEntry>,
        waterfallBooks: List<BookEntry>,
        onHeroLoaded: (() -> Unit)? = null,
    ) {
        val loadedIds = java.util.concurrent.ConcurrentLinkedQueue<String>()
        var anyWaterfallLoaded = false
        if (heroBook != null && !heroBook.coverPath.isNullOrBlank()) {
            val heroChanged = loadInternal(
                book = heroBook,
                includeExtendedAssets = true,
                bumpTick = false,
                isHomeRelevant = true,
            )
            if (heroChanged) {
                loadedIds.add(heroBook.id)
                if (waterfallSharpTileCache.get(heroBook.id) != null) {
                    anyWaterfallLoaded = true
                }
            }
        }
        // Arm active Duotone/Tritone LUT BEFORE decoding the 48 waterfall tiles so every tile
        // bakes its gradient LUT in parallel across all worker threads inside bakeWaterfallSharpTile!
        onHeroLoaded?.invoke()

        val gate = Semaphore(6)
        val recentSet = visibleRecentBooks.asSequence().map { it.id }.toSet()
        val waterfallIdSet = waterfallBooks.asSequence().map { it.id }.toHashSet()
        val waterfallOnly = waterfallBooks.filter {
            !it.coverPath.isNullOrBlank() &&
                it.id != heroBook?.id &&
                it.id !in recentSet &&
                waterfallSharpTileCache.get(it.id) == null
        }
        val waterfallLoadedFlag = java.util.concurrent.atomic.AtomicBoolean(anyWaterfallLoaded)
        coroutineScope {
            val tasks = buildList {
                visibleRecentBooks.forEachIndexed { index, book ->
                    if (!book.coverPath.isNullOrBlank() && book.id != heroBook?.id) {
                        val loadExtended = index < 6
                        val needsWaterfallTile = book.id in waterfallIdSet
                        add(
                            async(Dispatchers.IO) {
                                gate.withPermit {
                                    val hadTileBefore = waterfallSharpTileCache.get(book.id) != null
                                    val thumbChanged = loadInternal(
                                        book = book,
                                        includeExtendedAssets = loadExtended,
                                        bumpTick = false,
                                        isHomeRelevant = true,
                                        bakeWaterfallTile = loadExtended || needsWaterfallTile,
                                    )
                                    val tileChangedFromDecode = !hadTileBefore && waterfallSharpTileCache.get(book.id) != null
                                    val tileChanged = if (tileChangedFromDecode) {
                                        true
                                    } else if (needsWaterfallTile && waterfallSharpTileCache.get(book.id) == null) {
                                        loadWaterfallTileOnly(book)
                                    } else {
                                        false
                                    }
                                    if (tileChanged) waterfallLoadedFlag.set(true)
                                    if (thumbChanged || tileChanged) loadedIds.add(book.id)
                                    thumbChanged || tileChanged
                                }
                            },
                        )
                    }
                }
                waterfallOnly.forEach { book ->
                    add(
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val tileChanged = loadWaterfallTileOnly(book)
                                if (tileChanged) {
                                    waterfallLoadedFlag.set(true)
                                    loadedIds.add(book.id)
                                }
                                tileChanged
                            }
                        },
                    )
                }
            }
            if (tasks.isNotEmpty()) {
                tasks.awaitAll()
            }
        }
        val flushed = ArrayList<String>(loadedIds.size)
        while (true) {
            val id = loadedIds.poll() ?: break
            flushed.add(id)
        }
        val wfChanged = waterfallLoadedFlag.get()
        if (flushed.isNotEmpty() || wfChanged) {
            notifyBooksUpdatedMain(
                bookIds = flushed,
                bumpGlobalTick = true,
                includeHomeTick = true,
                includeWaterfallTick = wfChanged,
            )
        }
    }

    internal fun extractVibrantColorPair(bitmap: Bitmap): Pair<Color, Color>? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val (readable, recycleReadable) = bitmap.toSoftwareReadableOrSelf()
        if (readable.isRecycled || readable.width <= 0 || readable.height <= 0) return null
        val sampleW = min(readable.width, 48).coerceAtLeast(1)
        val sampleH = min(readable.height, 68).coerceAtLeast(1)
        val pixels = IntArray(sampleW * sampleH)
        var sampledBmp: Bitmap? = null
        try {
            sampledBmp = if (readable.width != sampleW || readable.height != sampleH) {
                Bitmap.createScaledBitmap(readable, sampleW, sampleH, true)
            } else {
                readable
            }
            sampledBmp.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        } finally {
            if (sampledBmp != null && sampledBmp !== readable && !sampledBmp.isRecycled) {
                sampledBmp.recycle()
            }
            if (recycleReadable && !readable.isRecycled) {
                readable.recycle()
            }
        }

        val totalPixels = pixels.size
        val vL = DoubleArray(totalPixels)
        val vA = DoubleArray(totalPixels)
        val vB = DoubleArray(totalPixels)
        val vW = DoubleArray(totalPixels)
        var vCount = 0

        val mL = DoubleArray(totalPixels)
        val mA = DoubleArray(totalPixels)
        val mB = DoubleArray(totalPixels)
        val mW = DoubleArray(totalPixels)
        var mCount = 0

        // Pre-detect dark-stage or border-only yellow title spines (e.g. dark-stage covers with
        // bright yellow outer lettering) so we surgically suppress border neon lettering WITHOUT
        // penalizing genuine sunlit yellow covers whose yellow backdrop/subject enters the core.
        var darkBackdropPixels = 0
        var corePixels = 0
        var coreCleanYellowPixels = 0
        var validPixels = 0
        for (idx in pixels.indices) {
            val pixel = pixels[idx]
            if (((pixel ushr 24) and 0xFF) < 128) continue
            validPixels++
            val rInt = (pixel ushr 16) and 0xFF
            val gInt = (pixel ushr 8) and 0xFF
            val bInt = pixel and 0xFF
            val maxC = maxOf(rInt, gInt, bInt)
            val minC = minOf(rInt, gInt, bInt)
            if (maxC <= 58 && (maxC - minC) <= 24) {
                darkBackdropPixels++
            }
            val normX = (idx % sampleW).toDouble() / (sampleW - 1).coerceAtLeast(1)
            val normY = (idx / sampleW).toDouble() / (sampleH - 1).coerceAtLeast(1)
            if (normX in 0.20..0.80 && normY in 0.12..0.78) {
                corePixels++
                if (rInt >= 180 && gInt >= 145 && bInt <= 135 && (rInt - bInt) >= 75 && (gInt - bInt) >= 45) {
                    coreCleanYellowPixels++
                }
            }
        }
        val darkBackdropRatio = if (validPixels > 0) darkBackdropPixels.toDouble() / validPixels else 0.0
        val coreYellowRatio = if (corePixels > 0) coreCleanYellowPixels.toDouble() / corePixels else 0.0
        val suppressBorderYellowSpine = coreYellowRatio < 0.015 || (darkBackdropRatio >= 0.32 && coreYellowRatio < 0.05)

        for (idx in pixels.indices) {
            val pixel = pixels[idx]
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            val rInt = (pixel ushr 16) and 0xFF
            val gInt = (pixel ushr 8) and 0xFF
            val bInt = pixel and 0xFF

            val lab = OklabSpace.rgbToOklab(rInt, gInt, bInt)
            val chroma = hypot(lab.a, lab.b)
            val hueDeg = ((atan2(lab.b, lab.a) * (180.0 / Math.PI)) + 360.0) % 360.0
            val isSkin = OklabSpace.isSkinTone(rInt, gInt, bInt, lab.l, chroma, hueDeg)
            val skinWeight = if (isSkin) 0.18 else 1.0
            val darkShadow = when {
                lab.l < 0.46 && chroma < 0.055 -> 0.32
                lab.l < 0.36 && chroma < 0.08 -> 0.35
                else -> 1.0
            }
            val palePaperPenalty = if (lab.l > 0.90 && chroma < 0.065) 0.55 else 1.0

            // Spatial subject focus + surgical suppression of border neon-yellow title spines
            // (dark-stage/border-only covers) & murky dark-olive/khaki tones, while preserving
            // genuine bright sunlit yellow covers (`H in 70..114, L >= 0.70, C >= 0.085`).
            val normX = (idx % sampleW).toDouble() / (sampleW - 1).coerceAtLeast(1)
            val normY = (idx / sampleW).toDouble() / (sampleH - 1).coerceAtLeast(1)
            val inEdge = normX < 0.18 || normX > 0.86 || normY < 0.10 || normY > 0.88
            val inCore = normX in 0.20..0.80 && normY in 0.12..0.78
            var spatialWeight = if (inCore) 1.18 else 0.92
            if (suppressBorderYellowSpine && inEdge && hueDeg in 74.0..122.0 && lab.l >= 0.68) {
                spatialWeight *= 0.22
            } else if (
                hueDeg in 46.0..122.0 &&
                (lab.l < 0.66 || (hueDeg >= 72.0 && (lab.l < 0.70 || chroma < 0.085 || hueDeg >= 114.0)))
            ) {
                spatialWeight *= 0.28
            }

            if (chroma >= 0.028 && lab.l in 0.18..0.965) {
                vL[vCount] = lab.l
                vA[vCount] = lab.a
                vB[vCount] = lab.b
                // Balance area vs chroma (0.55 instead of 0.85) so 2-3% neon title strokes never drown out the real cover mood
                vW[vCount] = chroma.pow(0.55) * skinWeight * darkShadow * palePaperPenalty * spatialWeight
                vCount++
            } else if (chroma >= 0.012 && lab.l in 0.12..0.97) {
                mL[mCount] = lab.l
                mA[mCount] = lab.a
                mB[mCount] = lab.b
                mW[mCount] = (0.04 + chroma * 1.4) * skinWeight * darkShadow * spatialWeight
                mCount++
            }
        }

        // Require at least 10% vibrant cover area before falling back to muted tones; if even muted
        // chromatic pixels cover < 8% of the frame (pure B&W manga covers with tiny JPEG compression
        // dust), return true achromatic graphite immediately so 1-pixel noise never turns pink!
        val useVibrant = vCount >= max(16, (totalPixels * 0.10).toInt())
        val count = if (useVibrant) vCount else mCount
        val minMutedTotal = max(24, (totalPixels * 0.08).toInt())
        if (count <= 0 || (!useVibrant && mCount < minMutedTotal)) {
            return Color(0xFF6E7176) to Color(0xFF8E9299)
        }
        val pL = if (useVibrant) vL else mL
        val pA = if (useVibrant) vA else mA
        val pB = if (useVibrant) vB else mB
        val pW = if (useVibrant) vW else mW

        // OKLab 6-Means 确定性显著性聚类：加重色度距离权重，防止同一色系亮暗部被硬切分桶拆散
        val clusterCount = 6
        val cL = DoubleArray(clusterCount)
        val cA = DoubleArray(clusterCount)
        val cB = DoubleArray(clusterCount)
        var firstIdx = 0
        for (i in 1 until count) {
            if (pW[i] > pW[firstIdx]) firstIdx = i
        }
        cL[0] = pL[firstIdx]
        cA[0] = pA[firstIdx]
        cB[0] = pB[firstIdx]

        var activeK = 1
        val minDist = DoubleArray(count) { Double.MAX_VALUE }
        for (k in 1 until clusterCount) {
            val prevL = cL[k - 1]
            val prevA = cA[k - 1]
            val prevB = cB[k - 1]
            var bestIdx = -1
            var bestScore = 0.0
            for (i in 0 until count) {
                val dl = pL[i] - prevL
                val da = pA[i] - prevA
                val db = pB[i] - prevB
                val dist = dl * dl * 0.22 + da * da + db * db
                if (dist < minDist[i]) minDist[i] = dist
                val score = minDist[i] * pW[i]
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }
            if (bestIdx < 0 || bestScore <= 1e-12) break
            cL[k] = pL[bestIdx]
            cA[k] = pA[bestIdx]
            cB[k] = pB[bestIdx]
            activeK++
        }

        val assign = IntArray(count)
        val sumL = DoubleArray(activeK)
        val sumA = DoubleArray(activeK)
        val sumB = DoubleArray(activeK)
        val sumW = DoubleArray(activeK)
        for (iter in 0 until 10) {
            sumL.fill(0.0)
            sumA.fill(0.0)
            sumB.fill(0.0)
            sumW.fill(0.0)
            for (i in 0 until count) {
                var bestK = 0
                var bestD = Double.MAX_VALUE
                for (k in 0 until activeK) {
                    val dl = pL[i] - cL[k]
                    val da = pA[i] - cA[k]
                    val db = pB[i] - cB[k]
                    val d = dl * dl * 0.22 + da * da + db * db
                    if (d < bestD) {
                        bestD = d
                        bestK = k
                    }
                }
                assign[i] = bestK
                val w = pW[i]
                sumL[bestK] += pL[i] * w
                sumA[bestK] += pA[i] * w
                sumB[bestK] += pB[i] * w
                sumW[bestK] += w
            }
            for (k in 0 until activeK) {
                if (sumW[k] > 1e-6) {
                    cL[k] = sumL[k] / sumW[k]
                    cA[k] = sumA[k] / sumW[k]
                    cB[k] = sumB[k] / sumW[k]
                }
            }
        }

        val clW = DoubleArray(activeK)
        val clRawCnt = IntArray(activeK)
        for (i in 0 until count) {
            val k = assign[i]
            clW[k] += pW[i]
            clRawCnt[k]++
        }

        // Require >= 4.2% area for a cluster to win primary seed so small logos/ribbons/title ink never hijack a book
        val minPixels = max(10, (totalPixels * 0.042).toInt()).coerceAtMost(count)
        val clScore = DoubleArray(activeK)
        val clPrimaryScore = DoubleArray(activeK)
        for (k in 0 until activeK) {
            if (clRawCnt[k] < minPixels) continue
            val c = hypot(cA[k], cB[k])
            val clusterHue = ((atan2(cB[k], cA[k]) * (180.0 / Math.PI)) + 360.0) % 360.0
            val lightFocus = 1.0 - min(0.45, abs(cL[k] - 0.65) * 0.85)
            val base = clW[k].pow(0.82) * (0.55 + 1.15 * c) * lightFocus
            clScore[k] = base
            // Prefer clean chromatic subject hues (including clean sunlit yellow/gold and vivid
            // sunset orange) while penalizing murky dark brown/wood/olive clusters (`42°..122°`
            // with low lightness or dull/greenish chroma) when clean subject hues also exist.
            val isCleanSunlitYellowCluster = clusterHue in 70.0..112.0 && cL[k] >= 0.68 && c >= 0.080
            val isCleanOrangeCluster = clusterHue in 42.0..70.0 && cL[k] >= 0.66 && c >= 0.115
            clPrimaryScore[k] = when {
                isCleanSunlitYellowCluster -> base * 0.94
                isCleanOrangeCluster -> base * 0.94
                clusterHue in 42.0..122.0 -> base * 0.38
                else -> base
            }
        }

        val primaryIdx = (0 until activeK).maxByOrNull { clPrimaryScore[it] } ?: 0
        if (clPrimaryScore[primaryIdx] <= 0.0 || hypot(cA[primaryIdx], cB[primaryIdx]) < 0.024) {
            return Color(0xFF6E7176) to Color(0xFF8E9299)
        }
        val primaryScore = clScore[primaryIdx]
        val secondaryIdx = (0 until activeK)
            .filter { k ->
                if (k == primaryIdx || clScore[k] <= primaryScore * 0.28) return@filter false
                val dist = hypot(cA[k] - cA[primaryIdx], cB[k] - cB[primaryIdx])
                dist >= 0.075
            }
            .maxByOrNull { clScore[it] }

        fun clusterToCleanColor(idx: Int): Color {
            val raw = OklabSpace.oklabToColor(cL[idx], cA[idx], cB[idx])
            val outHsv = FloatArray(3)
            android.graphics.Color.colorToHSV(raw.toArgb(), outHsv)
            // Keep red/magenta/rose covers soft & airy rather than garish neon or dark wine,
            // while allowing clean sunlit yellow covers to retain crisp golden saturation.
            val isRedMagenta = outHsv[0] >= 312f || outHsv[0] <= 24f
            val isCleanYellow = useVibrant && outHsv[0] in 36f..66f && outHsv[2] >= 0.72f && outHsv[1] >= 0.36f
            val maxSat = when {
                !useVibrant -> 0.34f
                isRedMagenta -> 0.42f
                isCleanYellow -> 0.78f
                else -> 0.48f
            }
            if (outHsv[1] > maxSat) outHsv[1] = maxSat
            outHsv[2] = outHsv[2].coerceIn(0.50f, if (isCleanYellow) 0.96f else 0.92f)
            return Color(android.graphics.Color.HSVToColor(outHsv))
        }

        val primaryColor = clusterToCleanColor(primaryIdx)
        val secondaryColor = if (secondaryIdx != null) {
            clusterToCleanColor(secondaryIdx)
        } else {
            val (l0, c0, h0) = OklabSpace.colorToOklch(primaryColor)
            OklabSpace.oklchToColor(
                l = (l0 * 0.96).coerceIn(0.45, 0.88),
                c = (c0 * 0.85).coerceIn(0.03, 0.12),
                hueDeg = (h0 + 24.0) % 360.0,
            )
        }
        return primaryColor to secondaryColor
    }

    internal fun extractDominantTriColor(bitmap: Bitmap): Triple<Color, Color, Color>? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val (readable, recycleReadable) = bitmap.toSoftwareReadableOrSelf()
        if (readable.isRecycled || readable.width <= 0 || readable.height <= 0) return null
        val sampleW = min(readable.width, 40).coerceAtLeast(1)
        val sampleH = min(readable.height, 56).coerceAtLeast(1)
        val pixels = IntArray(sampleW * sampleH)
        var sampledBmp: Bitmap? = null
        try {
            sampledBmp = if (readable.width != sampleW || readable.height != sampleH) {
                Bitmap.createScaledBitmap(readable, sampleW, sampleH, true)
            } else {
                readable
            }
            sampledBmp.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        } finally {
            if (sampledBmp != null && sampledBmp !== readable && !sampledBmp.isRecycled) {
                sampledBmp.recycle()
            }
            if (recycleReadable && !readable.isRecycled) {
                readable.recycle()
            }
        }

        val bucketCount = 24
        val cWeights = DoubleArray(bucketCount)
        val cR = DoubleArray(bucketCount)
        val cG = DoubleArray(bucketCount)
        val cB = DoubleArray(bucketCount)
        val nWeights = DoubleArray(bucketCount)
        val nR = DoubleArray(bucketCount)
        val nG = DoubleArray(bucketCount)
        val nB = DoubleArray(bucketCount)
        val hsv = FloatArray(3)

        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            val rInt = (pixel ushr 16) and 0xFF
            val gInt = (pixel ushr 8) and 0xFF
            val bInt = pixel and 0xFF
            val r = rInt / 255.0
            val g = gInt / 255.0
            val b = bInt / 255.0
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            val luma = 0.299 * r + 0.587 * g + 0.114 * b

            if ((luma > 0.94 && chroma < 0.08) || (luma < 0.075 && chroma < 0.085)) {
                continue
            }

            android.graphics.Color.RGBToHSV(rInt, gInt, bInt, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            val bucket = ((hsv[0] / 15f).toInt()).coerceIn(0, bucketCount - 1)
            val midToneFactor = (1.0 - abs(luma - 0.54) * 0.65).coerceIn(0.45, 1.0)

            val lab = OklabSpace.rgbToOklab(rInt, gInt, bInt)
            val okChroma = hypot(lab.a, lab.b)
            val okHueDeg = ((atan2(lab.b, lab.a) * (180.0 / Math.PI)) + 360.0) % 360.0
            val semanticSkinPenalty = if (OklabSpace.isSkinTone(rInt, gInt, bInt, lab.l, okChroma, okHueDeg)) {
                0.18
            } else {
                1.0
            }

            if (sat >= 0.09f && chroma >= 0.055 && value >= 0.11f) {
                val weight = (0.42 + 0.58 * sat.toDouble().coerceIn(0.0, 1.0)) * midToneFactor * semanticSkinPenalty
                cWeights[bucket] += weight
                cR[bucket] += r * weight
                cG[bucket] += g * weight
                cB[bucket] += b * weight
            } else {
                val weight = (0.35 + 0.65 * chroma.coerceIn(0.0, 1.0)) * midToneFactor * semanticSkinPenalty
                nWeights[bucket] += weight
                nR[bucket] += r * weight
                nG[bucket] += g * weight
                nB[bucket] += b * weight
            }
        }

        val hasColor = cWeights.any { it > 0.0 }
        val weights = if (hasColor) cWeights else nWeights
        val bR = if (hasColor) cR else nR
        val bG = if (hasColor) cG else nG
        val bB = if (hasColor) cB else nB

        if (!weights.any { it > 0.0 }) {
            return Triple(Color(0xFF5D769C), Color(0xFF6B8BAE), Color(0xFF7A6D9B))
        }

        val smoothed = DoubleArray(bucketCount) { b ->
            val prev = (b - 1 + bucketCount) % bucketCount
            val next = (b + 1) % bucketCount
            weights[b] + 0.36 * (weights[prev] + weights[next])
        }

        fun bucketDist(a: Int, b: Int): Int {
            val d = abs(a - b)
            return min(d, bucketCount - d)
        }

        val firstBucket = (0 until bucketCount)
            .filter { weights[it] > 0.0 }
            .maxByOrNull { smoothed[it] }
            ?: return Triple(Color(0xFF5D769C), Color(0xFF6B8BAE), Color(0xFF7A6D9B))
        val firstWeight = weights[firstBucket]

        val secondBucket = (0 until bucketCount)
            .filter { bucketDist(it, firstBucket) >= 2 && weights[it] > firstWeight * 0.12 }
            .maxByOrNull { smoothed[it] }
            ?: (0 until bucketCount)
                .filter { it != firstBucket && weights[it] > firstWeight * 0.15 }
                .maxByOrNull { smoothed[it] }

        val thirdBucket = (0 until bucketCount)
            .filter { b ->
                b != firstBucket &&
                    b != secondBucket &&
                    bucketDist(b, firstBucket) >= 2 &&
                    (secondBucket == null || bucketDist(b, secondBucket) >= 2) &&
                    weights[b] > firstWeight * 0.07
            }
            .maxByOrNull { smoothed[it] }
            ?: (0 until bucketCount)
                .filter { b -> b != firstBucket && b != secondBucket && weights[b] > firstWeight * 0.08 }
                .maxByOrNull { smoothed[it] }

        fun refineBucketColor(bIdx: Int): Color {
            val wSum = weights[bIdx].coerceAtLeast(1e-6)
            val avgR = ((bR[bIdx] / wSum) * 255.0).roundToInt().coerceIn(0, 255)
            val avgG = ((bG[bIdx] / wSum) * 255.0).roundToInt().coerceIn(0, 255)
            val avgB = ((bB[bIdx] / wSum) * 255.0).roundToInt().coerceIn(0, 255)
            val outHsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(avgR, avgG, avgB, outHsv)
            if (hasColor) {
                outHsv[1] = (outHsv[1] * 0.72f).coerceIn(0.18f, 0.48f)
                outHsv[2] = outHsv[2].coerceIn(0.52f, 0.84f)
            } else {
                outHsv[1] = outHsv[1].coerceIn(0.08f, 0.30f)
                outHsv[2] = outHsv[2].coerceIn(0.46f, 0.82f)
            }
            return Color(android.graphics.Color.HSVToColor(outHsv))
        }

        fun shiftColor(base: Color, hueDelta: Float, satFactor: Float, valFactor: Float): Color {
            val tmpHsv = FloatArray(3)
            android.graphics.Color.RGBToHSV(
                (base.red * 255f).roundToInt().coerceIn(0, 255),
                (base.green * 255f).roundToInt().coerceIn(0, 255),
                (base.blue * 255f).roundToInt().coerceIn(0, 255),
                tmpHsv,
            )
            tmpHsv[0] = ((tmpHsv[0] + hueDelta) % 360f + 360f) % 360f
            tmpHsv[1] = (tmpHsv[1] * satFactor).coerceIn(0.15f, 0.45f)
            tmpHsv[2] = (tmpHsv[2] * valFactor).coerceIn(0.48f, 0.88f)
            return Color(android.graphics.Color.HSVToColor(tmpHsv))
        }

        val c1 = refineBucketColor(firstBucket)
        val c2 = if (secondBucket != null) refineBucketColor(secondBucket) else shiftColor(c1, 26f, 0.88f, 0.96f)
        val c3 = if (thirdBucket != null) refineBucketColor(thirdBucket) else shiftColor(c1, -28f, 0.82f, 0.90f)
        return Triple(c1, c2, c3)
    }
}
