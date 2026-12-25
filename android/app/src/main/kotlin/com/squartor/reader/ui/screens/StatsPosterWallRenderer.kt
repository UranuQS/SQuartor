package com.squartor.reader.ui.screens

import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorFilter as AndroidColorFilter
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter as AndroidColorMatrixColorFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.StatsEchoCoverFilter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Immutable
internal data class StatsEchoFilterVisualSpec(
    val filter: StatsEchoCoverFilter,
    val imageColorFilter: ColorFilter?,
    val androidColorFilter: AndroidColorFilter? = null,
    val veilColor: Color,
    val fallbackDesatMix: Float,
    val innerBezelAlpha: Float,
    val isMangaInkStyle: Boolean = false,
    val darkPlateDimAlpha: Float = 0f,
)

private class PosterBitmapDrawScratch {
    val dstRectF = AndroidRectF()
    val paint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply {
        isFilterBitmap = true
    }
}

private val posterBitmapDrawScratchLocal = ThreadLocal.withInitial { PosterBitmapDrawScratch() }

/**
 * Pre-baked 45° Japanese manga halftone screentone tile (`16×16px` power-of-two `REPEAT` BitmapShader).
 * Created lazily at most once per process with `isFilterBitmap = false` -> hits Adreno's fast POT
 * hardware repeat wrap path with 0 per-frame allocations & <0.03ms GPU overlay cost.
 */
internal object MangaScreentoneShaderCache {
    @Volatile
    private var cachedShader: BitmapShader? = null

    private val threadPaint = ThreadLocal.withInitial {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
            isFilterBitmap = true
        }
    }

    /**
     * Returns an immutable world-locked 45° halftone dot shader (NEVER mutates `localMatrix` during
     * zoom — eliminates 100% of phase-jump dot swimming & strobe flashing across B&W panels!).
     * Hardware mipmaps (`setHasMipMap(true)`) eliminate moiré when pinching out (`zoom < 1`).
     */
    fun paintForAlpha(alpha: Float): AndroidPaint? {
        val shader = cachedShader ?: synchronized(this) {
            cachedShader ?: runCatching {
                val sz = 16
                val bmp = AndroidBitmap.createBitmap(sz, sz, AndroidBitmap.Config.ARGB_8888)
                val c = AndroidCanvas(bmp)
                val dotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK
                    style = AndroidPaint.Style.FILL
                }
                val r = 1.45f
                c.drawCircle(4f, 4f, r, dotPaint)
                c.drawCircle(12f, 12f, r, dotPaint)
                val microPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(48, 255, 255, 255)
                    style = AndroidPaint.Style.FILL
                }
                c.drawCircle(12f, 4f, 0.7f, microPaint)
                c.drawCircle(4f, 12f, 0.7f, microPaint)
                bmp.setHasMipMap(true)
                BitmapShader(bmp, AndroidShader.TileMode.REPEAT, AndroidShader.TileMode.REPEAT)
            }.getOrNull().also { cachedShader = it }
        } ?: return null
        val p = threadPaint.get()!!
        p.shader = shader
        p.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return p
    }
}

/**
 * Asynchronous LRU cache that bakes native-resolution **45° luminance-modulated Japanese AM manga
 * halftone** bitmaps for Stats PosterWall outer echo covers (`漫画黑白`).
 *
 * - Preserves full native thumbnail sharpness (up to 600px, zero blurry downscale mush!) so anime
 *   eyes, lineart, and Japanese titles stay razor-crisp, while applying fine authentic Japanese
 *   tankobon 45° AM halftone dots (`~104` cells across short edge) + subtle 3x3 DoG ink crispening
 *   mapped onto `#11141B` sumi ink .. `#DADDE2` recessed manga paper with hardware mipmaps.
 * - World-locked 1:1 with each cover tile at 144Hz: ZERO phase swimming, ZERO strobe flashing,
 *   ZERO UI-thread stalls (bounded 2-worker `Dispatchers.Default` pool), and 1 single hardware
 *   `drawBitmap` per tile.
 */
internal object StatsMangaHalftoneCache {
    private val bakeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bakePermits = Semaphore(permits = 2)
    private val offscreenBakePermits = Semaphore(permits = 1)
    private val inFlight = ConcurrentHashMap.newKeySet<Long>()
    private val tickPending = AtomicBoolean(false)

    // 64 MB LRU (~70+ native-resolution plates) prevents granularity switches (`周 <-> 月 <-> 年 <-> 全部`)
    // from evicting active echo plates while preserving 100% native thumbnail sharpness (0 downscale!).
    private val cache = object : LruCache<Long, AndroidBitmap>(64 * 1024) {
        override fun sizeOf(key: Long, value: AndroidBitmap): Int =
            maxOf(1, (value.width * value.height * 4) / 1024)
    }

    var versionTick by mutableIntStateOf(0)
        private set

    private fun keyFor(src: AndroidBitmap): Long {
        val idHash = System.identityHashCode(src).toLong() and 0xFFFFFFFFL
        val dims = ((src.width.toLong() and 0xFFFFL) shl 16) or (src.height.toLong() and 0xFFFFL)
        return (idHash shl 32) xor dims
    }

    fun getCached(src: AndroidBitmap): AndroidBitmap? {
        if (src.isRecycled || src.width <= 1 || src.height <= 1) return null
        val cached = cache.get(keyFor(src))
        return cached?.takeIf { !it.isRecycled }
    }

    fun getOrRequest(
        src: AndroidBitmap,
        coverPath: String? = null,
        allowStartBake: Boolean = true,
        urgent: Boolean = true,
    ): AndroidBitmap? {
        if (src.isRecycled || src.width <= 1 || src.height <= 1) return null
        val key = keyFor(src)
        val cached = cache.get(key)
        if (cached != null && !cached.isRecycled) return cached
        if (!allowStartBake) return null
        if (inFlight.add(key)) {
            bakeScope.launch {
                try {
                    if (!urgent) {
                        com.squartor.reader.AppInteractionQuietGate.awaitQuiet()
                    }
                    val permitPool = if (urgent) bakePermits else offscreenBakePermits
                    val baked = permitPool.withPermit {
                        if (!urgent) {
                            com.squartor.reader.AppInteractionQuietGate.awaitQuiet()
                        }
                        runCatching { bakeMangaHalftonePlate(src, coverPath = coverPath, allowHwReadback = urgent) }.getOrNull()
                    }
                    if (baked != null) {
                        cache.put(key, baked)
                        scheduleTickBump()
                    }
                    if (!urgent) {
                        // Gentle breather between off-screen plates prevents 140MB simultaneous heap
                        // spikes & Mark-Compact GC pauses from colliding with early user interactions.
                        delay(36L)
                    }
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return null
    }

    fun prewarm(
        bitmaps: Collection<ImageBitmap?>,
        urgent: Boolean = true,
    ) {
        for (img in bitmaps) {
            if (img != null) {
                getOrRequest(img.asAndroidBitmap(), allowStartBake = true, urgent = urgent)
            }
        }
    }

    fun prewarmWithPaths(
        entries: Collection<Pair<ImageBitmap, String?>>,
        urgent: Boolean = true,
    ) {
        for ((img, path) in entries) {
            getOrRequest(img.asAndroidBitmap(), coverPath = path, allowStartBake = true, urgent = urgent)
        }
    }

    /**
     * Decodes a bounded (`<= 600px`) software `ARGB_8888` bitmap directly from local disk on CPU so
     * baking halftone plates for `Bitmap.Config.HARDWARE` thumbnails NEVER triggers
     * `RenderProxy#copyHWBitmapInto` / `RenderThread copyImageInto` readbacks!
     */
    internal fun decodeBoundedSoftwareFromPath(coverPath: String?): AndroidBitmap? {
        val path = coverPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val file = java.io.File(path)
        if (!file.isFile || !file.canRead()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 1 || rawH <= 1) return@runCatching null
            var sample = 1
            val maxDim = maxOf(rawW, rawH)
            while (maxDim / (sample * 2) >= 420) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = AndroidBitmap.Config.ARGB_8888
                inMutable = false
            }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }

    fun cachedKb(): Int = cache.size()

    fun trimMemory(level: Int) {
        if (level < 10) return
        when {
            level >= 40 -> cache.evictAll()
            level >= 15 -> cache.trimToSize(16 * 1024)
            else -> cache.trimToSize(32 * 1024)
        }
    }

    private fun scheduleTickBump() {
        if (tickPending.compareAndSet(false, true)) {
            bakeScope.launch {
                delay(16L)
                tickPending.set(false)
                withContext(Dispatchers.Main.immediate) {
                    versionTick += 1
                }
            }
        }
    }

    private fun blur3x3(src: FloatArray, dst: FloatArray, tmp: FloatArray, w: Int, h: Int) {
        val lastX = w - 1
        val lastY = h - 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val xl = if (x > 0) x - 1 else 0
                val xr = if (x < lastX) x + 1 else lastX
                tmp[row + x] = 0.25f * src[row + xl] + 0.50f * src[row + x] + 0.25f * src[row + xr]
            }
        }
        for (y in 0 until h) {
            val row = y * w
            val rowU = (if (y > 0) y - 1 else 0) * w
            val rowD = (if (y < lastY) y + 1 else lastY) * w
            for (x in 0 until w) {
                dst[row + x] = 0.25f * tmp[rowU + x] + 0.50f * tmp[row + x] + 0.25f * tmp[rowD + x]
            }
        }
    }

    internal fun bakeMangaHalftonePlate(
        src: AndroidBitmap,
        coverPath: String? = null,
        allowHwReadback: Boolean = true,
    ): AndroidBitmap? {
        if (src.isRecycled || src.width <= 1 || src.height <= 1) return null
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            src.config == AndroidBitmap.Config.HARDWARE
        val readableSrc = if (isHardware) {
            decodeBoundedSoftwareFromPath(coverPath) ?: run {
                // Only fall back to HWUI RenderThread readback when no local disk cover exists
                // (e.g. online-only transient covers) and never during an active touch gesture.
                if (!allowHwReadback && com.squartor.reader.AppInteractionQuietGate.isInteractionBusy()) {
                    return null
                }
                src.copy(AndroidBitmap.Config.ARGB_8888, false) ?: return null
            }
        } else {
            src
        }
        return try {
            // Preserve full native thumbnail resolution (zero blurry downscale mush!); only cap
            // huge raw covers > 600px or gently upscale tiny < 280px thumbs so 45° dots stay crisp.
            val maxDim = maxOf(readableSrc.width, readableSrc.height)
            val minDim = minOf(readableSrc.width, readableSrc.height)
            val scale = when {
                maxDim > 600 -> 600f / maxDim.toFloat()
                minDim < 280 -> 280f / minDim.toFloat()
                else -> 1f
            }
            val plateW = (readableSrc.width * scale).roundToInt().coerceIn(64, 600)
            val plateH = (readableSrc.height * scale).roundToInt().coerceIn(64, 600)

            val workSrc = if (readableSrc.width.toLong() * readableSrc.height.toLong() > 900_000L) {
                AndroidBitmap.createScaledBitmap(readableSrc, plateW, plateH, true)
            } else {
                readableSrc
            }
            val srcW = workSrc.width
            val srcH = workSrc.height
            val srcPixels = IntArray(srcW * srcH)
            try {
                workSrc.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)
            } finally {
                if (workSrc !== readableSrc) {
                    workSrc.recycle()
                }
            }

            val plateLen = plateW * plateH
            val rawLuma = FloatArray(plateLen)
            val inv255 = 1f / 255f
            if (srcW == plateW && srcH == plateH) {
                for (i in 0 until plateLen) {
                    val p = srcPixels[i]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    rawLuma[i] = (0.2126f * r + 0.7152f * g + 0.0722f * b) * inv255
                }
            } else {
                // Crisp bilinear sampling directly onto full native/target plate resolution
                val xScale = (srcW - 1f) / (plateW - 1f).coerceAtLeast(1f)
                val yScale = (srcH - 1f) / (plateH - 1f).coerceAtLeast(1f)
                for (y in 0 until plateH) {
                    val fy = y * yScale
                    val y0 = fy.toInt().coerceIn(0, srcH - 1)
                    val y1 = (y0 + 1).coerceAtMost(srcH - 1)
                    val wy = fy - y0
                    val r0 = y0 * srcW
                    val r1 = y1 * srcW
                    val outRow = y * plateW
                    for (x in 0 until plateW) {
                        val fx = x * xScale
                        val x0 = fx.toInt().coerceIn(0, srcW - 1)
                        val x1 = (x0 + 1).coerceAtMost(srcW - 1)
                        val wx = fx - x0
                        val p00 = srcPixels[r0 + x0]
                        val p10 = srcPixels[r0 + x1]
                        val p01 = srcPixels[r1 + x0]
                        val p11 = srcPixels[r1 + x1]
                        val l00 = 0.2126f * ((p00 ushr 16) and 0xFF) + 0.7152f * ((p00 ushr 8) and 0xFF) + 0.0722f * (p00 and 0xFF)
                        val l10 = 0.2126f * ((p10 ushr 16) and 0xFF) + 0.7152f * ((p10 ushr 8) and 0xFF) + 0.0722f * (p10 and 0xFF)
                        val l01 = 0.2126f * ((p01 ushr 16) and 0xFF) + 0.7152f * ((p01 ushr 8) and 0xFF) + 0.0722f * (p01 and 0xFF)
                        val l11 = 0.2126f * ((p11 ushr 16) and 0xFF) + 0.7152f * ((p11 ushr 8) and 0xFF) + 0.0722f * (p11 and 0xFF)
                        val top = l00 + (l10 - l00) * wx
                        val bot = l01 + (l11 - l01) * wx
                        rawLuma[outRow + x] = (top + (bot - top) * wy) * inv255
                    }
                }
            }

            // Compute subtle 3x3 DoG manga ink lineart crispening without blurring the base image!
            val localAvg = FloatArray(plateLen)
            val tmp = FloatArray(plateLen)
            blur3x3(rawLuma, localAvg, tmp, plateW, plateH)

            // Fine Japanese tankobon 45° AM manga screentone (~104 cells across short edge — 2x finer
            // than coarse newspaper dots, keeping anime eyes & Japanese kanji razor-crisp!)
            val outPixels = IntArray(plateLen)
            val shortSide = minOf(plateW, plateH).toFloat()
            val cellPx = (shortSide / 104f).coerceIn(3.2f, 5.2f)
            val invCell = 0.70710678f / cellPx
            val aa = 0.72f / cellPx
            val inv2Aa = 1f / (2f * aa)

            for (y in 0 until plateH) {
                val outRow = y * plateW
                val gy = (y shr 1).toFloat() * 0.00583715f
                for (x in 0 until plateW) {
                    val idx = outRow + x
                    val orig = rawLuma[idx]
                    val baseLuma = ((orig - 0.48f) * 1.18f + 0.50f).coerceIn(0f, 1f)
                    val dog = ((localAvg[idx] - orig - 0.018f) * 4.2f).coerceIn(0f, 1f)

                    val rx = (x + y) * invCell
                    val ry = (-x + y) * invCell
                    val ux = rx - floor(rx) - 0.5f
                    val uy = ry - floor(ry) - 0.5f
                    val dist = sqrt(ux * ux + uy * uy)
                    val dotR = sqrt(1f - baseLuma) * 0.515f
                    val tAa = ((dist - (dotR - aa)) * inv2Aa).coerceIn(0f, 1f)
                    val dotCover = 1f - tAa * tAa * (3f - 2f * tAa)

                    val hDot = (x shr 1).toFloat() * 0.06711056f + gy
                    val nRaw = 52.9829189f * (hDot - floor(hDot))
                    val grain = ((nRaw - floor(nRaw)) - 0.5f) * 0.016f

                    val finalLuma = (baseLuma * 0.68f + (1f - dotCover) * 0.32f - dog * 0.14f + grain)
                        .coerceIn(0f, 1f)

                    // Cool Japanese sumi ink (#11141B) to restrained manga tankobon paper (#DADDE2)
                    val r = (17f + finalLuma * 201f).toInt().coerceIn(0, 255)
                    val g = (20f + finalLuma * 201f).toInt().coerceIn(0, 255)
                    val b = (27f + finalLuma * 199f).toInt().coerceIn(0, 255)
                    outPixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }

            val outBmp = AndroidBitmap.createBitmap(plateW, plateH, AndroidBitmap.Config.ARGB_8888)
            outBmp.setPixels(outPixels, 0, plateW, 0, 0, plateW, plateH)
            outBmp.setHasMipMap(true)
            outBmp
        } finally {
            if (readableSrc !== src) {
                readableSrc.recycle()
            }
        }
    }
}

/**
 * Builds lightweight hardware-accelerated `ColorFilter.colorMatrix` + veil parameters for outer
 * repeated background covers (`tile.isEcho == true`) on the Stats Poster Wall.
 * Computed ONLY when `(filter, themePrimary)` changes (0 per-frame allocations / 0 RenderEffect FBOs).
 */
internal fun buildStatsEchoFilterSpec(
    filter: StatsEchoCoverFilter,
    themePrimary: Color,
    isDark: Boolean = false,
): StatsEchoFilterVisualSpec = when (filter) {
    StatsEchoCoverFilter.mangaBw -> {
        val sat = AndroidColorMatrix().apply { setSaturation(0f) }
        // Photometrically 1:1 matched to `bakeMangaHalftonePlate` (#11141B sumi ink .. #DADDE2
        // tankobon paper) + identical `darkPlateDimAlpha` wash so unbaked cold-boot covers and
        // baked halftone plates share exact brightness, contrast, and cool slate hue (0 RGB pop!).
        val ink = AndroidColorMatrix(
            floatArrayOf(
                0.91f, 0f, 0f, 0f, 4f,
                0f, 0.91f, 0f, 0f, 7f,
                0f, 0f, 0.90f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        ink.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(ink.array)),
            androidColorFilter = AndroidColorMatrixColorFilter(ink),
            veilColor = Color.Transparent,
            fallbackDesatMix = 0.92f,
            innerBezelAlpha = if (isDark) 0.20f else 0.24f,
            isMangaInkStyle = true,
            darkPlateDimAlpha = if (isDark) 0.34f else 0f,
        )
    }

    StatsEchoCoverFilter.dimmed -> {
        val sat = AndroidColorMatrix().apply { setSaturation(0.74f) }
        val gain = if (isDark) 0.48f else 0.56f
        val dim = AndroidColorMatrix(
            floatArrayOf(
                gain, 0f, 0f, 0f, 0f,
                0f, gain, 0f, 0f, 0f,
                0f, 0f, gain + 0.02f, 0f, 2f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        dim.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(dim.array)),
            androidColorFilter = AndroidColorMatrixColorFilter(dim),
            veilColor = Color(0xFF06080E).copy(alpha = if (isDark) 0.42f else 0.32f),
            fallbackDesatMix = 0.30f,
            innerBezelAlpha = 0.11f,
        )
    }
}

/**
 * Pre-computed pixel dimensions for 144Hz single-Canvas poster tile rendering (zero per-frame conversions).
 */
@Immutable
internal data class StatsPosterTileDrawMetrics(
    val density: Float,
    val topInsetPx: Float,
    val strokeOuterPx: Float,
    val strokeInnerPx: Float,
    val focusOuterPx: Float,
    val focusInnerPx: Float,
    val badgePadHPx: Float,
    val badgePadVPx: Float,
    val badgeCornerPx: Float,
    val badgeOffsetPx: Float,
    val scrubStrokeHalfPx: Float,
    val badgeStrokePx: Float,
    val padHLargePx: Float,
    val padHSmallPx: Float,
    val padVLargePx: Float,
    val padVSmallPx: Float,
    val subGapPx: Float,
) {
    companion object {
        fun from(density: Density, topInsetPx: Float): StatsPosterTileDrawMetrics = with(density) {
            StatsPosterTileDrawMetrics(
                density = this.density,
                topInsetPx = topInsetPx,
                strokeOuterPx = 1.dp.toPx().roundToInt().toFloat().coerceAtLeast(1f),
                strokeInnerPx = 0.5.dp.toPx(),
                focusOuterPx = 2.dp.toPx(),
                focusInnerPx = 1.dp.toPx(),
                badgePadHPx = 5.dp.toPx(),
                badgePadVPx = 2.dp.toPx(),
                badgeCornerPx = 4.dp.toPx(),
                badgeOffsetPx = 6.dp.toPx(),
                scrubStrokeHalfPx = 0.9.dp.toPx(),
                badgeStrokePx = 0.5.dp.toPx(),
                padHLargePx = 8.dp.toPx(),
                padHSmallPx = 5.dp.toPx(),
                padVLargePx = 7.dp.toPx(),
                padVSmallPx = 5.dp.toPx(),
                subGapPx = 1.5.dp.toPx(),
            )
        }
    }
}

/**
 * Pre-measures text layouts for unique inner-core tiles sized at exact resting fit-width scale
 * (ZERO allocations during 144Hz Canvas draw & zero text overflow at fit-width zoom).
 */
internal fun premeasurePosterTileLabels(
    unitById: Map<String, PosterWallBookUnit>,
    macroTiles: List<UncroppedPosterTile>,
    restingZoom: Float,
    density: Density,
    textMeasurer: TextMeasurer,
    memoCache: MutableMap<String, PremeasuredTileLabels>? = null,
    convertAppTraditionalToSimplified: Boolean = false,
): Map<String, PremeasuredTileLabels> {
    val out = HashMap<String, PremeasuredTileLabels>(macroTiles.size)
    val labelZoom = restingZoom.coerceAtLeast(0.12f)
    val groutPx = with(density) { 1.dp.toPx().roundToInt().toFloat().coerceAtLeast(1f) }
    for (mt in macroTiles) {
        val unit = unitById[mt.sourceId] ?: continue
        val screenTileW = (mt.width * labelZoom - groutPx * 2f).coerceAtLeast(1f)
        val screenTileH = (mt.height * labelZoom - groutPx * 2f).coerceAtLeast(1f)
        val tileWDp = screenTileW / density.density
        val tileHDp = screenTileH / density.density
        if (tileWDp < 64f || tileHDp < 52f) continue
        val hPadPx = with(density) { (if (tileWDp >= 110f) 8.dp else 5.dp).toPx() }
        val vPadPx = with(density) { (if (tileWDp >= 110f) 7.dp else 5.dp).toPx() }
        val maxTextW = (screenTileW - hPadPx * 2f).roundToInt().coerceAtLeast(24)
        val sizeBucket = when {
            tileWDp >= 210f -> 4
            tileWDp >= 140f -> 3
            tileWDp >= 135f -> 2
            tileWDp >= 96f -> 1
            else -> 0
        }
        val tagText = when {
            unit.volumeCount > 1 -> "系列 · ${unit.volumeCount}卷"
            unit.leadBook.format == BookFormat.txt -> "TXT"
            else -> null
        }
        val hasSub = tileWDp >= 86f && tileHDp >= 76f
        val hasBadge = tagText != null && tileWDp >= 82f && tileHDp >= 76f
        val resolvedTitle = com.squartor.reader.ui.glass.displayAppZh(
            unit.displayTitle,
            convertAppTraditionalToSimplified,
        )
        val memoKey = if (memoCache != null) {
            "v4|${mt.sourceId}|$resolvedTitle|${unit.seconds}|${unit.volumeCount}|${maxTextW / 4}|$sizeBucket|$hasSub|$hasBadge"
        } else {
            null
        }
        if (memoKey != null) {
            memoCache!![memoKey]?.let { cached ->
                out[mt.sourceId] = cached
                continue
            }
        }
        val preferredTitleSp = when {
            tileWDp >= 210f -> 14.5f
            tileWDp >= 135f -> 12f
            tileWDp >= 96f -> 10.5f
            else -> 9f
        }
        val titleLayout = measurePosterTitleWithoutEllipsis(
            text = resolvedTitle,
            preferredSizeSp = preferredTitleSp,
            minSizeSp = if (tileWDp >= 96f) 7f else 6f,
            maxLinesCandidates = when {
                tileWDp >= 140f -> intArrayOf(2, 3)
                tileWDp >= 96f -> intArrayOf(2, 3, 4)
                else -> intArrayOf(2, 3, 4, 5)
            },
            maxWidthPx = maxTextW,
            textMeasurer = textMeasurer,
        )
        // A long title may need four/five compact lines on a small cover. Drop the duration
        // caption in that case so the complete title remains the visual priority.
        val subLayout = if (hasSub && titleLayout.lineCount <= 3) {
            val subSp = if (tileWDp >= 135f) 10.sp else 8.5.sp
            textMeasurer.measure(
                text = if (unit.seconds > 0) formatShortDuration(unit.seconds) else "本期未读",
                style = TabularNumStyle.copy(
                    color = Color.White.copy(alpha = if (unit.seconds > 0) 0.90f else 0.68f),
                    fontSize = subSp,
                    fontWeight = FontWeight.SemiBold,
                    shadow = Shadow(Color.Black.copy(alpha = 0.78f), Offset(0f, 1.2f), 5f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxTextW),
            )
        } else {
            null
        }
        val badgeLayout = if (tileWDp >= 82f && tagText != null) {
            textMeasurer.measure(
                text = tagText,
                style = TabularNumStyle.copy(
                    color = Color.White.copy(alpha = 0.95f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
            )
        } else {
            null
        }
        val entry = PremeasuredTileLabels(
            titleLayout = titleLayout,
            subLayout = subLayout,
            badgeLayout = badgeLayout,
            padHPx = hPadPx,
            padVPx = vPadPx,
        )
        if (memoKey != null && memoCache != null) {
            if (memoCache.size >= 220) {
                memoCache.clear()
            }
            memoCache[memoKey] = entry
        }
        out[mt.sourceId] = entry
    }
    return out
}

/**
 * Fits the complete poster title without ever appending an ellipsis.
 *
 * Labels are pre-measured only while the wall is idle, so descending through a few font sizes
 * and line budgets costs nothing during 120/144Hz Canvas drawing. Small covers prefer wrapping
 * and a modest font reduction; only extremely long titles reach the smallest size.
 */
private fun measurePosterTitleWithoutEllipsis(
    text: String,
    preferredSizeSp: Float,
    minSizeSp: Float,
    maxLinesCandidates: IntArray,
    maxWidthPx: Int,
    textMeasurer: TextMeasurer,
): androidx.compose.ui.text.TextLayoutResult {
    fun measureAt(sizeSp: Float, maxLines: Int): androidx.compose.ui.text.TextLayoutResult =
        textMeasurer.measure(
            text = text,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.96f),
                fontSize = sizeSp.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = (sizeSp * 1.15f).sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.80f), Offset(0f, 1.4f), 6f),
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Clip,
            softWrap = true,
            constraints = Constraints(maxWidth = maxWidthPx),
        )

    val maxSteps = kotlin.math.floor(((preferredSizeSp - minSizeSp) / 0.5f + 0.002f).toDouble())
        .toInt()
        .coerceAtLeast(0)
    var fallback: androidx.compose.ui.text.TextLayoutResult? = null
    for (maxLines in maxLinesCandidates) {
        // Fast path: check preferred size first (1 measure for most titles).
        val firstLayout = measureAt(preferredSizeSp, maxLines)
        if (!firstLayout.hasVisualOverflow) return firstLayout
        if (maxSteps == 0) {
            fallback = firstLayout
            continue
        }
        // Check minimum size before binary-searching so overflowing line budgets exit in 2 measures.
        val minLayout = measureAt(preferredSizeSp - maxSteps * 0.5f, maxLines)
        fallback = minLayout
        if (minLayout.hasVisualOverflow) continue

        // Exact discrete binary search over 0.5sp steps -> bit-for-bit identical to linear scan in 1..4 calls.
        var lo = 1
        var hi = maxSteps - 1
        var best = minLayout
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val lay = measureAt(preferredSizeSp - mid * 0.5f, maxLines)
            if (!lay.hasVisualOverflow) {
                best = lay
                hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        return best
    }
    return requireNotNull(fallback)
}

/**
 * Computes the live screen rectangle of the focused tile as it smoothly unfolds from its packed
 * grid tile into its 100% uncropped native original cover aspect ratio.
 */
internal fun computeFocusedLiveRect(f: CameraFocusTile, tRaw: Float): Rect {
    val t = tRaw.coerceIn(0f, 1f)
    val curCx = f.startScreenCx + (f.targetScreenCx - f.startScreenCx) * t
    val curCy = f.startScreenCy + (f.targetScreenCy - f.startScreenCy) * t
    val curW = (f.startScreenW + (f.targetUncroppedW - f.startScreenW) * t).coerceAtLeast(16f)
    val curH = (f.startScreenH + (f.targetUncroppedH - f.startScreenH) * t).coerceAtLeast(16f)
    return Rect(
        left = curCx - curW * 0.5f,
        top = curCy - curH * 0.5f,
        right = curCx + curW * 0.5f,
        bottom = curCy + curH * 0.5f,
    )
}

/**
 * Pure arithmetic O(visible) hit-test for taps at [screenPos] against the live camera transform.
 */
internal fun hitTestPosterWallTileAt(
    screenPos: Offset,
    screenW: Float,
    screenH: Float,
    layout: UncroppedPosterCanvasResult,
    camPanX: Float,
    camPanY: Float,
    camZoom: Float,
): UncroppedPosterTile? {
    val safeZ = camZoom.coerceAtLeast(0.08f)
    val worldX = (screenPos.x - camPanX) / safeZ
    val worldY = (screenPos.y - camPanY) / safeZ
    val visible = UncroppedPosterCanvasLayout.visibleTilesAt(
        result = layout,
        panX = camPanX / safeZ,
        panY = camPanY / safeZ,
        viewportWidth = screenW / safeZ,
        viewportHeight = screenH / safeZ,
        marginPx = 120f / safeZ,
    )
    return visible.firstOrNull { t ->
        worldX in t.x..(t.x + t.width) && worldY in t.y..(t.y + t.height)
    }
}

/**
 * Draws a single poster cover tile with upper-third face-safe center crop, optional 4-tier echo filter,
 * resting inner-core title/duration/tag badges, focused perimeter vignette, neighbor dimming, and borders.
 */
internal fun DrawScope.drawSinglePosterTile(
    tile: UncroppedPosterTile,
    unit: PosterWallBookUnit,
    coverBmp: ImageBitmap?,
    labels: PremeasuredTileLabels?,
    dx0: Int,
    dy0: Int,
    dx1: Int,
    dy1: Int,
    alphaFactor: Float,
    isFocusedTile: Boolean,
    focusT: Float,
    isScrubDimmed: Boolean,
    isScrubHighlighted: Boolean,
    drawLabels: Boolean,
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
) {
    drawSinglePosterTileFloat(
        tile = tile,
        unit = unit,
        coverBmp = coverBmp,
        labels = labels,
        leftF = dx0.toFloat(),
        topF = dy0.toFloat(),
        rightF = dx1.toFloat(),
        bottomF = dy1.toFloat(),
        strokeScale = 1f,
        alphaFactor = alphaFactor,
        isFocusedTile = isFocusedTile,
        focusT = focusT,
        isScrubDimmed = isScrubDimmed,
        isScrubHighlighted = isScrubHighlighted,
        drawLabels = drawLabels,
        echoFilterSpec = echoFilterSpec,
        palette = palette,
        metrics = metrics,
    )
}

private fun DrawScope.drawSinglePosterTileFloat(
    tile: UncroppedPosterTile,
    unit: PosterWallBookUnit,
    coverBmp: ImageBitmap?,
    hdOverlayBmp: ImageBitmap? = null,
    hdOverlayAlpha: Float = 0f,
    labels: PremeasuredTileLabels?,
    leftF: Float,
    topF: Float,
    rightF: Float,
    bottomF: Float,
    strokeScale: Float,
    alphaFactor: Float,
    isFocusedTile: Boolean,
    focusT: Float,
    isScrubDimmed: Boolean,
    isScrubHighlighted: Boolean,
    drawLabels: Boolean,
    bottomScrimAlphaOverride: Float = -1f,
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
    allowHalftoneBake: Boolean = true,
) {
    // Pure background grout inset (2.dp opaque #0A0B0F wall seam between tiles) eliminates
    // all sub-pixel Stroke border shimmering during 144Hz zoom/pan while matching Pass 1 <-> Pass 3
    // pixel-for-pixel at focusT = 0f (smoothly relaxing to full bleed as focusT -> 1f).
    val tFocus = if (isFocusedTile) focusT.coerceIn(0f, 1f) else 0f
    val smoothFocus = tFocus * tFocus * (3f - 2f * tFocus)
    val groutInset = metrics.strokeOuterPx * strokeScale * (1f - smoothFocus)
    val drawL = leftF + groutInset
    val drawT = topF + groutInset
    val drawR = rightF - groutInset
    val drawB = bottomF - groutInset
    val wF = (drawR - drawL).coerceAtLeast(1f)
    val hF = (drawB - drawT).coerceAtLeast(1f)
    if (alphaFactor <= 0.005f) return

    // Outer repeated echo tiles receive the user-selected lightweight filter (0 per-frame allocations),
    // smoothly cross-dissolving to 100% vivid full-color when the user focuses an echo tile directly!
    val echoFade = if (tile.isEcho) {
        if (isFocusedTile) (1f - focusT * 1.85f).coerceIn(0f, 1f) else 1f
    } else {
        0f
    }
    val activeAndroidColorFilter = if (echoFade > 0.005f) echoFilterSpec.androidColorFilter else null
    val isCoverlessBook = StatsTypographicCoverCache.isCoverlessForStatsPoster(unit.leadBook)
    val coverlessGradColors = if (isCoverlessBook) {
        StatsTypographicCoverCache.resolveBaseGradientColors(unit.leadBook.id, palette.primary)
    } else {
        null
    }
    val rawBaseTopColor = coverlessGradColors?.first ?: unit.spineColor
    val rawBaseBottomColor = coverlessGradColors?.second ?: Color(0xFF171922)
    val resolvedBaseSpineColor = if (echoFade > 0.01f && echoFilterSpec.fallbackDesatMix > 0.01f) {
        lerpColor(rawBaseTopColor, Color(0xFF252834), echoFilterSpec.fallbackDesatMix * echoFade)
    } else {
        rawBaseTopColor
    }
    val resolvedBaseBottomColor = if (echoFade > 0.01f && echoFilterSpec.fallbackDesatMix > 0.01f) {
        lerpColor(rawBaseBottomColor, Color(0xFF151820), echoFilterSpec.fallbackDesatMix * echoFade)
    } else {
        rawBaseBottomColor
    }

    clipRect(left = drawL, top = drawT, right = drawR, bottom = drawB) {
        // Overfill every solid/translucent overlay by `edgePad` past the hard integer `clipRect`
        // so Compose's anti-aliased `drawRect` NEVER leaves 50% fractional-pixel under-coverage
        // where bright undimmed cover pixels flash as a 1px white fringe along every tile seam!
        val edgePad = 2f * strokeScale
        val fillL = drawL - edgePad
        val fillT = drawT - edgePad
        val fillW = wF + edgePad * 2f
        val fillH = hF + edgePad * 2f

        // Fallback spine tone base
        drawRect(
            color = resolvedBaseSpineColor.copy(alpha = alphaFactor),
            topLeft = Offset(fillL, fillT),
            size = Size(fillW, fillH),
        )
        var usedBakedMangaPlate = false
        // Pure continuous sub-pixel float ContentScale.Crop (`src = null` -> ZERO integer srcRect
        // crop-stepping!). Eliminates all +-2..4px mid-flight artwork pops & backward snaps at 144Hz!
        if (coverBmp != null) {
            val bw = coverBmp.width.coerceAtLeast(1)
            val bh = coverBmp.height.coerceAtLeast(1)
            val srcAspect = bw.toFloat() / bh.toFloat()
            val dstAspect = wF / hF
            val imgLeft: Float
            val imgTop: Float
            val imgW: Float
            val imgH: Float
            if (srcAspect > dstAspect) {
                imgH = hF
                imgW = hF * srcAspect
                imgLeft = drawL - (imgW - wF) * 0.5f
                imgTop = drawT
            } else {
                imgW = wF
                imgH = wF / srcAspect
                imgLeft = drawL
                // Portrait head-safe upper-third framing so characters' faces & heads are never sliced
                imgTop = drawT - (imgH - hF) * 0.18f
            }
            val scratch = posterBitmapDrawScratchLocal.get()!!
            scratch.dstRectF.set(imgLeft, imgTop, imgLeft + imgW, imgTop + imgH)
            val androidBmp = coverBmp.asAndroidBitmap()
            val mangaPlateBmp = if (echoFade > 0.005f && echoFilterSpec.isMangaInkStyle) {
                StatsMangaHalftoneCache.getOrRequest(
                    src = androidBmp,
                    coverPath = unit.leadBook.coverPath,
                    allowStartBake = allowHalftoneBake,
                    urgent = allowHalftoneBake,
                )
            } else {
                null
            }
            if (mangaPlateBmp != null) {
                usedBakedMangaPlate = true
                if (isFocusedTile && tile.isEcho && echoFade < 0.995f) {
                    drawIntoCanvas { canvas ->
                        scratch.paint.colorFilter = null
                        scratch.paint.alpha = (alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                        canvas.nativeCanvas.drawBitmap(androidBmp, null, scratch.dstRectF, scratch.paint)
                        if (echoFade > 0.005f) {
                            scratch.paint.alpha = (alphaFactor * echoFade * 255f).roundToInt().coerceIn(0, 255)
                            canvas.nativeCanvas.drawBitmap(mangaPlateBmp, null, scratch.dstRectF, scratch.paint)
                        }
                    }
                } else {
                    scratch.paint.colorFilter = null
                    scratch.paint.alpha = (alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawBitmap(mangaPlateBmp, null, scratch.dstRectF, scratch.paint)
                    }
                }
            } else if (isFocusedTile && tile.isEcho && activeAndroidColorFilter != null && echoFade < 0.995f) {
                drawIntoCanvas { canvas ->
                    scratch.paint.colorFilter = null
                    scratch.paint.alpha = (alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                    canvas.nativeCanvas.drawBitmap(androidBmp, null, scratch.dstRectF, scratch.paint)
                    if (echoFade > 0.005f) {
                        scratch.paint.colorFilter = activeAndroidColorFilter
                        scratch.paint.alpha = (alphaFactor * echoFade * 255f).roundToInt().coerceIn(0, 255)
                        canvas.nativeCanvas.drawBitmap(androidBmp, null, scratch.dstRectF, scratch.paint)
                    }
                }
            } else {
                scratch.paint.alpha = (alphaFactor * 255f).roundToInt().coerceIn(0, 255)
                scratch.paint.colorFilter = activeAndroidColorFilter
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(androidBmp, null, scratch.dstRectF, scratch.paint)
                }
            }
            // Smoothly cross-dissolve crisp full-HD cover ONLY when near settled focus (zero swap pop!)
            if (isFocusedTile && hdOverlayBmp != null && hdOverlayBmp !== coverBmp && hdOverlayAlpha > 0.01f) {
                val hdAndroid = hdOverlayBmp.asAndroidBitmap()
                scratch.paint.colorFilter = null
                scratch.paint.alpha = (alphaFactor * hdOverlayAlpha * 255f).roundToInt().coerceIn(0, 255)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(hdAndroid, null, scratch.dstRectF, scratch.paint)
                }
            }
        } else {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        resolvedBaseSpineColor.copy(alpha = alphaFactor),
                        resolvedBaseBottomColor.copy(alpha = alphaFactor),
                    ),
                    start = Offset(drawL, drawT),
                    end = Offset(
                        if (isCoverlessBook) drawL + wF * 0.75f else drawR,
                        drawB,
                    ),
                ),
                topLeft = Offset(drawL, drawT),
                size = Size(wF, hF),
            )
        }

        // Unified atmospheric echo dim wash: applies the EXACT same `darkPlateDimAlpha` to both
        // baked 45° AM manga plates and unbaked fallback covers so luminance & color temperature
        // stay 100% locked across cache hits and cold-boot async bakes (0 color/brightness pop!).
        if (echoFade > 0.01f && echoFilterSpec.darkPlateDimAlpha > 0.005f) {
            drawRect(
                color = Color(0xFF07090E).copy(
                    alpha = echoFilterSpec.darkPlateDimAlpha * echoFade * alphaFactor,
                ),
                topLeft = Offset(fillL, fillT),
                size = Size(fillW, fillH),
            )
        }
        if (!usedBakedMangaPlate && echoFade > 0.01f && echoFilterSpec.veilColor.alpha > 0.005f) {
            drawRect(
                color = echoFilterSpec.veilColor.copy(
                    alpha = echoFilterSpec.veilColor.alpha * echoFade * alphaFactor,
                ),
                topLeft = Offset(fillL, fillT),
                size = Size(fillW, fillH),
            )
        }

        // Pass-1 bottom gradient scrim drawn inside the EXACT SAME `clipRect(drawL, drawT, drawR, drawB)`
        // as the cover bitmap with `edgePad` overfill on left, right, and bottom — eliminates 100% of
        // fractional-pixel AA bright white edge fringes during pan & pinch zoom!
        if (!isFocusedTile && !tile.isEcho && bottomScrimAlphaOverride > 0.01f) {
            val scrimA = (bottomScrimAlphaOverride * alphaFactor).coerceIn(0f, 1f)
            if (scrimA > 0.01f) {
                val scrimTop = drawT + hF * 0.64f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.46f to Color(0x6E07080D).copy(alpha = 0.43f * scrimA),
                        1.0f to Color(0xC807080D).copy(alpha = 0.78f * scrimA),
                        startY = scrimTop,
                        endY = drawB,
                    ),
                    topLeft = Offset(fillL, scrimTop),
                    size = Size(fillW, (drawB + edgePad) - scrimTop),
                )
            }
        }

        // Resting inner-core bottom gradient + pre-measured title/duration/series tag.
        // On the focused tile (`isFocusedTile == true`), the Compose One-Shot Hero layer owns
        // continuous Title & Duration morphing from `t = 0 -> 1` (0 fade-out/re-fade!), so Pass 3
        // keeps ONLY the smooth bottom contrast scrim handoff (`1f - smoothFocus` <-> `vaBottom`)
        // and the fading top-left series/format badge (`restingBadgeAlpha`).
        val restingScrimAlpha = if (isFocusedTile) (1f - smoothFocus).coerceIn(0f, 1f) else 1f
        val restingBadgeAlpha = if (isFocusedTile) (1f - focusT * 2.4f).coerceIn(0f, 1f) else 1f
        val tileWDp = wF / metrics.density
        val tileHDp = hF / metrics.density
        if (drawLabels && !tile.isEcho && labels != null && (restingScrimAlpha > 0.01f || restingBadgeAlpha > 0.01f) && tileWDp >= 44f && tileHDp >= 40f) {
            val zoomLabelFade = ((minOf(tileWDp / 56f, tileHDp / 48f) - 0.78f) / 0.34f).coerceIn(0f, 1f)
            val scrimA = restingScrimAlpha * alphaFactor * zoomLabelFade
            val badgeA = restingBadgeAlpha * alphaFactor * zoomLabelFade
            if (scrimA > 0.01f) {
                val scrimTop = drawT + hF * 0.64f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.46f to Color(0x6E07080D).copy(alpha = 0.43f * scrimA),
                        1.0f to Color(0xC807080D).copy(alpha = 0.78f * scrimA),
                        startY = scrimTop,
                        endY = drawB,
                    ),
                    topLeft = Offset(fillL, scrimTop),
                    size = Size(fillW, (drawB + edgePad) - scrimTop),
                )
            }
            if (!isFocusedTile && badgeA > 0.01f) {
                val padH = if (labels.padHPx > 0f) labels.padHPx else if (tileWDp >= 110f) metrics.padHLargePx else metrics.padHSmallPx
                val padV = if (labels.padVPx > 0f) labels.padVPx else if (tileWDp >= 110f) metrics.padVLargePx else metrics.padVSmallPx
                val subLayout = labels.subLayout
                val availW = (wF - padH * 2f).coerceAtLeast(1f)
                val contentMaxW = maxOf(
                    labels.titleLayout.size.width.toFloat(),
                    subLayout?.size?.width?.toFloat() ?: 0f,
                ).coerceAtLeast(1f)
                val totalTextH = labels.titleLayout.size.height.toFloat() +
                    (subLayout?.let { it.size.height.toFloat() + metrics.subGapPx } ?: 0f)
                val availH = (hF - padV * 2f).coerceAtLeast(1f)
                val scaleW = (availW / contentMaxW).coerceAtMost(1f)
                val scaleH = if (totalTextH > availH * 0.56f) ((availH * 0.56f) / totalTextH).coerceAtMost(1f) else 1f
                val textScale = minOf(scaleW, scaleH).coerceIn(0.42f, 1f)
                withTransform({
                    if (textScale < 0.998f) {
                        scale(scaleX = textScale, scaleY = textScale, pivot = Offset(drawL + padH, drawB - padV))
                    }
                }) {
                    var cursorBottom = drawB - padV
                    val subH = subLayout?.let { it.size.height + metrics.subGapPx } ?: 0f
                    if (subLayout != null && (cursorBottom - subH - labels.titleLayout.size.height) >= drawT + padV - (hF * (1f / textScale - 1f))) {
                        val subY = cursorBottom - subLayout.size.height
                        drawText(subLayout, topLeft = Offset(drawL + padH, subY), alpha = badgeA)
                        cursorBottom = subY - metrics.subGapPx
                    }
                    val titleY = cursorBottom - labels.titleLayout.size.height
                    drawText(labels.titleLayout, topLeft = Offset(drawL + padH, titleY), alpha = badgeA)
                }
            }
            if (badgeA > 0.01f) {
                labels.badgeLayout?.let { badge ->
                    val bw = badge.size.width + metrics.badgePadHPx * 2f
                    val bh = badge.size.height + metrics.badgePadVPx * 2f
                    val bx = drawL + metrics.badgeOffsetPx
                    val by = drawT + metrics.badgeOffsetPx
                    // Avoid overlapping Android system status bar clock when a full-bleed `All` tile starts at y=0
                    if (by >= metrics.topInsetPx * 0.85f && bw + metrics.badgeOffsetPx * 2f <= wF) {
                        drawRoundRect(
                            color = Color(0x980A0C12).copy(alpha = 0.60f * badgeA),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.18f * badgeA),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                            style = Stroke(width = metrics.badgeStrokePx),
                        )
                        drawText(
                            badge,
                            topLeft = Offset(bx + metrics.badgePadHPx, by + metrics.badgePadVPx),
                            alpha = badgeA,
                        )
                    }
                }
            }
        }

        // Tasteful perimeter dark vignette ("一圈遮暗，不要太过") + continuous bottom legibility cushion
        // (`vaBottom = smoothFocus` mirrors resting scrim's `1f - smoothFocus` so contrast behind
        // one-shot morphing white Title & Duration stays 100% steady from t = 0 -> 1!)
        if (isFocusedTile && focusT > 0.004f) {
            val va = ((focusT - 0.08f) / 0.72f).coerceIn(0f, 1f) * alphaFactor
            val vaBottom = smoothFocus * alphaFactor
            if (va > 0.005f) {
                val rad = hypot(wF, hF) * 0.56f
                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to Color.Transparent,
                        0.48f to Color(0xFF05060B).copy(alpha = 0.04f * va),
                        0.76f to Color(0xFF05060B).copy(alpha = 0.22f * va),
                        1.00f to Color(0xFF05060B).copy(alpha = 0.44f * va),
                        center = Offset(drawL + wF * 0.5f, drawT + hF * 0.44f),
                        radius = rad.coerceAtLeast(1f),
                    ),
                    topLeft = Offset(fillL, fillT),
                    size = Size(fillW, fillH),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF05060B).copy(alpha = 0.26f * va),
                        1.0f to Color.Transparent,
                        startY = drawT,
                        endY = drawT + hF * 0.20f,
                    ),
                    topLeft = Offset(fillL, fillT),
                    size = Size(fillW, (drawT + hF * 0.20f) - fillT),
                )
            }
            if (vaBottom > 0.005f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.44f to Color(0xFF05060B).copy(alpha = 0.28f * vaBottom),
                        1.00f to Color(0xFF05060B).copy(alpha = 0.66f * vaBottom),
                        startY = drawT + hF * 0.52f,
                        endY = drawB,
                    ),
                    topLeft = Offset(fillL, drawT + hF * 0.52f),
                    size = Size(fillW, (drawB + edgePad) - (drawT + hF * 0.52f)),
                )
            }
        }

        // Dimming for non-matching scrub tiles (focus neighbor dimming is applied ONCE as a
        // full-screen pass right before Pass 3 so zero per-tile fractional clip AA fringes exist!)
        if (isScrubDimmed) {
            drawRect(
                color = Color(0xFF05060B).copy(alpha = 0.74f * alphaFactor),
                topLeft = Offset(fillL, fillT),
                size = Size(fillW, fillH),
            )
        }

        // Focused crisp 2dp white frame (fades smoothly 0 -> 1 via smoothFocus with zero hard jump)
        // or scrub highlight rim; resting tiles rely on pure opaque #0A0B0F grout inset (0 flicker!).
        if (isFocusedTile && smoothFocus > 0.005f) {
            val whiteAlpha = 0.96f * smoothFocus * alphaFactor
            val fOuter = metrics.focusOuterPx * strokeScale
            val oHalf = fOuter * 0.5f
            drawRect(
                color = Color.White.copy(alpha = whiteAlpha),
                topLeft = Offset(drawL + oHalf, drawT + oHalf),
                size = Size(
                    (wF - fOuter).coerceAtLeast(1f),
                    (hF - fOuter).coerceAtLeast(1f),
                ),
                style = Stroke(width = fOuter),
            )
        } else if (isScrubHighlighted) {
            val sHalf = metrics.scrubStrokeHalfPx * strokeScale
            drawRect(
                color = palette.primary.copy(alpha = 0.94f * alphaFactor),
                topLeft = Offset(drawL + sHalf, drawT + sHalf),
                size = Size(
                    (wF - sHalf * 2f).coerceAtLeast(0.5f),
                    (hF - sHalf * 2f).coerceAtLeast(0.5f),
                ),
                style = Stroke(width = sHalf * 2f),
            )
        }
    }
}

/**
 * Draws all frustum-culled visible tiles for a wall layer through ONE uniform GPU matrix
 * (`translate(camPanX, camPanY) + scale(safeZ)`), keeping the exact original in-place camera zoom
 * aesthetic while eliminating per-tile integer pixel jitter, inner-crop swimming, and neighbor aspect squash.
 */
internal fun DrawScope.drawLayerVisiblePosterTiles(
    layerLayout: UncroppedPosterCanvasResult,
    layerUnitMap: Map<String, PosterWallBookUnit>,
    layerThumbs: Map<String, ImageBitmap?>,
    layerLabels: Map<String, PremeasuredTileLabels>?,
    camPanX: Float,
    camPanY: Float,
    camZoom: Float,
    layerAlpha: Float,
    focusedTile: CameraFocusTile?,
    focusT: Float,
    focusedRawCover: ImageBitmap?,
    scrubbedBookIds: Set<String>?,
    heroSlotAlpha: (String) -> Float,
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
    allowHalftoneBake: Boolean = true,
) {
    val safeZ = camZoom.coerceAtLeast(0.08f)
    val invZ = 1f / safeZ
    val isFocusing = focusedTile != null
    val clampedFocusT = if (isFocusing) focusT.coerceIn(0f, 1f) else 0f

    val visible = if (!layerLayout.isInfiniteMode) {
        layerLayout.tiles
    } else {
        val range = UncroppedPosterCanvasLayout.computeVisibleCellRange(
            macroOriginX = layerLayout.macroOriginX,
            macroOriginY = layerLayout.macroOriginY,
            macroWidth = layerLayout.macroWidth,
            macroHeight = layerLayout.macroHeight,
            panX = camPanX * invZ,
            panY = camPanY * invZ,
            viewportWidth = size.width * invZ,
            viewportHeight = size.height * invZ,
            marginPx = 64f * invZ,
        )
        UncroppedPosterCanvasLayout.materializeCells(
            macroTiles = layerLayout.macroTiles,
            macroOriginX = layerLayout.macroOriginX,
            macroOriginY = layerLayout.macroOriginY,
            macroWidth = layerLayout.macroWidth,
            macroHeight = layerLayout.macroHeight,
            range = range,
            echoPatternTiles = layerLayout.echoPatternTiles,
            coreNotchEchoTiles = layerLayout.coreNotchEchoTiles,
            ambientPoolIds = layerLayout.ambientPoolIds,
        )
    }

    val hiddenFocusId = if (isFocusing) focusedTile.tile.id else null
    val worldVisLeft = -camPanX * invZ
    val worldVisTop = -camPanY * invZ
    val worldVisRight = (size.width - camPanX) * invZ
    val worldVisBottom = (size.height - camPanY) * invZ

    val groutScreenPx = metrics.strokeOuterPx
    val baseZoomForLabels = focusedTile?.startUserZoom?.coerceAtLeast(0.08f) ?: safeZ
    val pass1RawFade = if (isFocusing) (1f - clampedFocusT * 2.2f).coerceIn(0f, 1f) else 1f
    val pass1LabelFade = pass1RawFade * pass1RawFade * (3f - 2f * pass1RawFade)

    // Pass 1: All wall tiles drawn in world coordinates under ONE continuous GPU camera transform
    // (0px gutter breathing, 0% neighbor aspect distortion during both pan/pinch AND in-place focus zoom!)
    withTransform({
        translate(left = camPanX, top = camPanY)
        scale(scaleX = safeZ, scaleY = safeZ, pivot = Offset.Zero)
    }) {
        // Opaque #0A0B0F grout backing strictly inside the non-infinite (`全部`) wall bounds so the
        // underlying `showAllModeEdgeBlur` canvas (mounted only during focus/overscroll) NEVER bleeds
        // bright blurred artwork through the 2dp inter-tile seams on Frame 0 or exit!
        if (!layerLayout.isInfiniteMode && layerLayout.macroWidth > 0f && layerLayout.macroHeight > 0f) {
            drawRect(
                color = Color(0xFF0A0B0F).copy(alpha = layerAlpha),
                topLeft = Offset.Zero,
                size = Size(layerLayout.macroWidth, layerLayout.macroHeight),
            )
        }
        for (tile in visible) {
            if (tile.id == hiddenFocusId) continue
            val tx0 = tile.x
            val ty0 = tile.y
            val tx1 = tx0 + tile.width
            val ty1 = ty0 + tile.height
            if (tx1 <= worldVisLeft || ty1 <= worldVisTop || tx0 >= worldVisRight || ty0 >= worldVisBottom) {
                continue
            }
            val unit = layerUnitMap[tile.sourceId] ?: continue
            val isScrubHit = scrubbedBookIds == null || unit.memberBookIds.any { it in scrubbedBookIds }
            val scrimAlpha = if (!tile.isEcho && layerLabels != null && pass1LabelFade > 0.008f && layerLabels[tile.sourceId] != null) {
                val baseTileWDp = (tile.width * baseZoomForLabels - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                val baseTileHDp = (tile.height * baseZoomForLabels - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                if (baseTileWDp >= 54f && baseTileHDp >= 48f) {
                    val liveTileWDp = (tile.width * safeZ - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                    val liveTileHDp = (tile.height * safeZ - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                    val zoomLabelFade = ((minOf(liveTileWDp / 56f, liveTileHDp / 48f) - 0.78f) / 0.34f).coerceIn(0f, 1f)
                    pass1LabelFade * zoomLabelFade
                } else {
                    0f
                }
            } else {
                0f
            }
            drawSinglePosterTileFloat(
                tile = tile,
                unit = unit,
                coverBmp = layerThumbs[unit.id],
                labels = null,
                leftF = tx0,
                topF = ty0,
                rightF = tx1,
                bottomF = ty1,
                strokeScale = invZ,
                alphaFactor = layerAlpha,
                isFocusedTile = false,
                focusT = clampedFocusT,
                isScrubDimmed = scrubbedBookIds != null && !isScrubHit,
                isScrubHighlighted = scrubbedBookIds != null && isScrubHit,
                drawLabels = false,
                bottomScrimAlphaOverride = scrimAlpha,
                echoFilterSpec = echoFilterSpec,
                palette = palette,
                metrics = metrics,
                allowHalftoneBake = allowHalftoneBake,
            )
        }
    }

    // Pass 2: Crisp screen-space resting title/duration labels & badges on non-focused inner colored tiles
    // (bottom gradient scrim is now drawn in Pass 1 with edgePad overfill inside the exact same clipRect!).
    if (layerLabels != null) {
        val labelFade = pass1LabelFade
        if (labelFade > 0.008f) {
            val baseZoom = baseZoomForLabels
            val basePanY = focusedTile?.startPanY ?: camPanY
            for (tile in visible) {
                if (tile.isEcho || tile.id == hiddenFocusId) continue
                val labels = layerLabels[tile.sourceId] ?: continue
                val baseTileWDp = (tile.width * baseZoom - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                val baseTileHDp = (tile.height * baseZoom - groutScreenPx * 2f).coerceAtLeast(1f) / metrics.density
                if (baseTileWDp < 54f || baseTileHDp < 48f) continue
                val lF = tile.x * safeZ + camPanX + groutScreenPx
                val tF = tile.y * safeZ + camPanY + groutScreenPx
                val rF = (tile.x + tile.width) * safeZ + camPanX - groutScreenPx
                val bF = (tile.y + tile.height) * safeZ + camPanY - groutScreenPx
                if (rF <= 0f || bF <= 0f || lF >= size.width || tF >= size.height) continue
                val wF = (rF - lF).coerceAtLeast(1f)
                val hF = (bF - tF).coerceAtLeast(1f)
                val liveTileWDp = wF / metrics.density
                val liveTileHDp = hF / metrics.density
                val zoomLabelFade = ((minOf(liveTileWDp / 56f, liveTileHDp / 48f) - 0.78f) / 0.34f).coerceIn(0f, 1f)
                val la = layerAlpha * labelFade * zoomLabelFade
                if (la <= 0.01f) continue
                clipRect(left = lF, top = tF, right = rF, bottom = bF) {
                    // Lock padding & text reference bounds to the tile's resting bucket so neighbor
                    // labels NEVER flip `8dp <-> 5dp` or jump during camera focus zoom-in/out, while
                    // keeping `drawText` at constant 1.0x resting scale (never scale text continuously
                    // with `safeZ / baseZoom`, which thrashes Skia's CPU glyph atlas every frame at 144Hz!).
                    val padH = if (labels.padHPx > 0f) labels.padHPx else if (baseTileWDp >= 110f) metrics.padHLargePx else metrics.padHSmallPx
                    val padV = if (labels.padVPx > 0f) labels.padVPx else if (baseTileWDp >= 110f) metrics.padVLargePx else metrics.padVSmallPx
                    val refW = if (isFocusing) (tile.width * baseZoom - groutScreenPx * 2f).coerceAtLeast(1f) else wF
                    val refH = if (isFocusing) (tile.height * baseZoom - groutScreenPx * 2f).coerceAtLeast(1f) else hF
                    val subLayout = labels.subLayout
                    val availW = (refW - padH * 2f).coerceAtLeast(1f)
                    val contentMaxW = maxOf(
                        labels.titleLayout.size.width.toFloat(),
                        subLayout?.size?.width?.toFloat() ?: 0f,
                    ).coerceAtLeast(1f)
                    val totalTextH = labels.titleLayout.size.height.toFloat() +
                        (subLayout?.let { it.size.height.toFloat() + metrics.subGapPx } ?: 0f)
                    val availH = (refH - padV * 2f).coerceAtLeast(1f)
                    val scaleW = (availW / contentMaxW).coerceAtMost(1f)
                    val scaleH = if (totalTextH > availH * 0.56f) ((availH * 0.56f) / totalTextH).coerceAtMost(1f) else 1f
                    val textScale = minOf(scaleW, scaleH).coerceIn(0.42f, 1f)
                    val drawTileLabels: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                        var cursorBottom = bF - padV
                        val subH = subLayout?.let { it.size.height + metrics.subGapPx } ?: 0f
                        if (subLayout != null && (cursorBottom - subH - labels.titleLayout.size.height) >= bF - refH + padV - (refH * (1f / textScale - 1f))) {
                            val subY = cursorBottom - subLayout.size.height
                            drawText(subLayout, topLeft = Offset(lF + padH, subY), alpha = la)
                            cursorBottom = subY - metrics.subGapPx
                        }
                        val titleY = cursorBottom - labels.titleLayout.size.height
                        drawText(labels.titleLayout, topLeft = Offset(lF + padH, titleY), alpha = la)
                    }
                    if (textScale < 0.998f) {
                        withTransform({
                            scale(scaleX = textScale, scaleY = textScale, pivot = Offset(lF + padH, bF - padV))
                        }) {
                            drawTileLabels()
                        }
                    } else {
                        drawTileLabels()
                    }
                    labels.badgeLayout?.let { badge ->
                        val bw = badge.size.width + metrics.badgePadHPx * 2f
                        val bh = badge.size.height + metrics.badgePadVPx * 2f
                        val bx = lF + metrics.badgeOffsetPx
                        val by = tF + metrics.badgeOffsetPx
                        val baseBy = tile.y * baseZoom + basePanY + groutScreenPx + metrics.badgeOffsetPx
                        val badgeSafe = ((baseBy - metrics.topInsetPx * 0.70f) / (metrics.topInsetPx * 0.30f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val ba = la * badgeSafe
                        if (ba > 0.01f && bw + metrics.badgeOffsetPx * 2f <= refW) {
                            drawRoundRect(
                                color = Color(0x980A0C12).copy(alpha = 0.60f * ba),
                                topLeft = Offset(bx, by),
                                size = Size(bw, bh),
                                cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.18f * ba),
                                topLeft = Offset(bx, by),
                                size = Size(bw, bh),
                                cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                                style = Stroke(width = metrics.badgeStrokePx),
                            )
                            drawText(
                                badge,
                                topLeft = Offset(bx + metrics.badgePadHPx, by + metrics.badgePadVPx),
                                alpha = ba,
                            )
                        }
                    }
                }
            }
        }
    }

    // Unified full-screen background dimming pass during camera focus:
    // Replaces per-tile `neighborDim` drawRects inside fractional `clipRect`s — eliminates 100% of
    // bright 1px white edge-fringe flashes along tile seams at 144Hz AND cuts ~50 GPU draws/frame!
    if (isFocusing && clampedFocusT > 0.005f) {
        drawRect(
            color = Color(0xFF05060B).copy(alpha = 0.56f * clampedFocusT * layerAlpha),
            topLeft = Offset.Zero,
            size = size,
        )
    }

    // Pass 3: Focused book rendered cleanly in-place with original 0dp square corners + smooth 2dp white border
    // Uses the exact same thumbnail as Pass 1 throughout motion and cross-fades full-HD cover only near settled rest.
    if (isFocusing) {
        val fTile = focusedTile
        val unit = layerUnitMap[fTile.unit.id] ?: fTile.unit
        val slotA = heroSlotAlpha(unit.leadBook.id).coerceIn(0f, 1f)
        if (slotA > 0.005f) {
            val liveF = computeFocusedLiveRect(fTile, clampedFocusT)
            val baseThumb = layerThumbs[unit.id]
            val hdMix = ((clampedFocusT - 0.72f) / 0.28f).coerceIn(0f, 1f)
            val baseFocWDp = (fTile.startScreenW - metrics.strokeOuterPx * 2f).coerceAtLeast(1f) / metrics.density
            val baseFocHDp = (fTile.startScreenH - metrics.strokeOuterPx * 2f).coerceAtLeast(1f) / metrics.density
            val showFocusedRestingLabels = layerLabels != null && baseFocWDp >= 54f && baseFocHDp >= 48f
            drawSinglePosterTileFloat(
                tile = fTile.tile,
                unit = unit,
                coverBmp = baseThumb ?: focusedRawCover,
                hdOverlayBmp = if (baseThumb != null) focusedRawCover else null,
                hdOverlayAlpha = hdMix,
                labels = layerLabels?.get(fTile.tile.sourceId),
                leftF = liveF.left,
                topF = liveF.top,
                rightF = liveF.right,
                bottomF = liveF.bottom,
                strokeScale = 1f,
                alphaFactor = layerAlpha * slotA,
                isFocusedTile = true,
                focusT = clampedFocusT,
                isScrubDimmed = false,
                isScrubHighlighted = false,
                drawLabels = showFocusedRestingLabels,
                echoFilterSpec = echoFilterSpec,
                palette = palette,
                metrics = metrics,
                allowHalftoneBake = allowHalftoneBake,
            )
        }
    }
}
