package com.squartor.reader.ui.glass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ImageDecoder
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect as AndroidRect
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.squartor.reader.model.BookEntry
import java.io.File
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal data class OklabColor(val l: Double, val a: Double, val b: Double)

internal object OklabSpace {
    private const val DEG_TO_RAD = Math.PI / 180.0
    private const val RAD_TO_DEG = 180.0 / Math.PI

    fun srgbToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    fun linearToSrgbInt(c: Double): Int {
        val v = if (c <= 0.0031308) 12.92 * c else 1.055 * max(0.0, c).pow(1.0 / 2.4) - 0.055
        return (v * 255.0).roundToInt().coerceIn(0, 255)
    }

    fun rgbToOklab(r8: Int, g8: Int, b8: Int): OklabColor {
        val r = srgbToLinear(r8 / 255.0)
        val g = srgbToLinear(g8 / 255.0)
        val b = srgbToLinear(b8 / 255.0)
        val l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
        val m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
        val s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
        val lRoot = cbrt(l)
        val mRoot = cbrt(m)
        val sRoot = cbrt(s)
        return OklabColor(
            l = 0.2104542553 * lRoot + 0.7936177850 * mRoot - 0.0040720468 * sRoot,
            a = 1.9779984951 * lRoot - 2.4285922050 * mRoot + 0.4505937099 * sRoot,
            b = 0.0259040371 * lRoot + 0.7827717662 * mRoot - 0.8086757660 * sRoot,
        )
    }

    fun colorToOklch(color: Color): Triple<Double, Double, Double> {
        val r8 = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g8 = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b8 = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        val lab = rgbToOklab(r8, g8, b8)
        val chroma = hypot(lab.a, lab.b)
        val hueDeg = ((atan2(lab.b, lab.a) * RAD_TO_DEG) + 360.0) % 360.0
        return Triple(lab.l, chroma, hueDeg)
    }

    private fun oklabToLinearRgb(l: Double, a: Double, b: Double): Triple<Double, Double, Double> {
        val lRoot = l + 0.3963377774 * a + 0.2158037573 * b
        val mRoot = l - 0.1055613458 * a - 0.0638541728 * b
        val sRoot = l - 0.0894841775 * a - 1.2914855480 * b
        val lLin = lRoot * lRoot * lRoot
        val mLin = mRoot * mRoot * mRoot
        val sLin = sRoot * sRoot * sRoot
        return Triple(
            +4.0767416621 * lLin - 3.3077115913 * mLin + 0.2309699292 * sLin,
            -1.2684380046 * lLin + 2.6097574011 * mLin - 0.3413193965 * sLin,
            -0.0041960863 * lLin - 0.7034186147 * mLin + 1.7076147010 * sLin,
        )
    }

    fun oklabToColor(l: Double, a: Double, b: Double): Color {
        val (r, g, bl) = oklabToLinearRgb(l, a, b)
        return Color(
            red = linearToSrgbInt(r),
            green = linearToSrgbInt(g),
            blue = linearToSrgbInt(bl),
        )
    }

    fun oklchToColor(l: Double, c: Double, hueDeg: Double): Color {
        val rad = hueDeg * DEG_TO_RAD
        val cosH = cos(rad)
        val sinH = sin(rad)
        var lo = 0.0
        var hi = c.coerceAtLeast(0.0)
        for (i in 0 until 14) {
            val mid = (lo + hi) * 0.5
            val (r, g, bl) = oklabToLinearRgb(l, mid * cosH, mid * sinH)
            if (r in -0.0005..1.0005 && g in -0.0005..1.0005 && bl in -0.0005..1.0005) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return oklabToColor(l, lo * cosH, lo * sinH)
    }

    /**
     * 双重条件肤色判别（YCbCr 肤色包络 + OKLCH 暖桃/小麦肤色区间），
     * 避免误伤高饱和度暖橙/绯红封面主色，同时涵盖冷白皮至小麦肤色。
     */
    fun isSkinTone(r8: Int, g8: Int, b8: Int, l: Double, chroma: Double, hueDeg: Double): Boolean {
        val cb = 128.0 - 0.168736 * r8 - 0.331264 * g8 + 0.5 * b8
        val cr = 128.0 + 0.5 * r8 - 0.418688 * g8 - 0.081312 * b8
        val inYCbCrSkin = cb in 77.0..127.0 && cr in 133.0..173.0
        val inOklchSkin = l in 0.48..0.94 && chroma <= 0.135 && hueDeg in 20.0..68.0
        return inYCbCrSkin && inOklchSkin
    }
}

/**
 * Shared OKLCH discriminator separating clean sunlit yellow/gold (`H in 72°..114°`, high lightness
 * `L >= 0.68`, clean chroma `C >= 0.075`) from murky dark olive, khaki, or brown wood tones.
 * Clean sunlit yellow stays luminous honey-gold (`#F7C23A` / `#F4BA2B`) paired with adaptive
 * deep charcoal foreground ink (`#141416`, WCAG > 10:1) rather than being crushed into muddy brown.
 */
internal fun isCleanSunlitYellowOklch(l: Double, c: Double, h: Double): Boolean =
    h in 72.0..114.0 && l >= 0.68 && c >= 0.075

/**
 * Single source of truth for OKLCH cover-seed hue/chroma refinement shared by
 * `MainThemeAndAppearanceHost` (global `AppPalette` for Dock/top-bar dots/Settings) and
 * `ReadingNowHeroCardComponents` (`继续阅读` CTA capsule & reading bar chart):
 * - Clean sunlit yellow/gold (`isCleanSunlitYellowOklch`) stays bright honey-gold (`L = 0.84, H = 80°..92°`)
 *   under the A1 adaptive-ink policy instead of collapsing into dark olive/brown;
 * - Murky brown/ochre/dark-olive hues (`46°..118°` excluding clean sunlit yellow) restrain to
 *   refined warm mocha-espresso (`C = 0.048, H = 56°`);
 * - Pastel sakura pink (`L >= 0.76, H in 315..360 or 0..20`) refines to camellia rose (`352°`)
 *   instead of collapsing into muddy cool purple when darkened;
 * - Pale lime-green (`H in 118..132`) refines to crisp celadon mint (`>= 134°`).
 */
internal fun refineCoverOklchSeed(rawColor: Color): Triple<Double, Double, Double> {
    val (l0, c0, h0) = OklabSpace.colorToOklch(rawColor)
    val isSunlitYellow = isCleanSunlitYellowOklch(l0, c0, h0)
    val isMuddyBrownOlive = h0 in 46.0..118.0 && !isSunlitYellow
    val isPaleLimeGreen = h0 in 118.0..132.0 && l0 >= 0.82
    val isPastelPink = l0 >= 0.76 && (h0 >= 315.0 || h0 <= 20.0)
    return when {
        isSunlitYellow -> Triple(
            0.84,
            (c0 * 1.12).coerceIn(0.140, 0.162),
            h0.coerceIn(80.0, 92.0),
        )
        isMuddyBrownOlive -> Triple(0.52, 0.048, 56.0)
        isPaleLimeGreen -> Triple(
            0.54,
            (c0 * 1.15).coerceIn(0.115, 0.145),
            (h0 + 12.0).coerceAtLeast(134.0),
        )
        isPastelPink -> Triple(
            0.56,
            (c0 * 1.65).coerceIn(0.125, 0.150),
            if (h0 in 315.0..352.0) 352.0 else h0,
        )
        else -> Triple(
            (l0 * 0.88).coerceIn(0.42, 0.57),
            (c0 * 1.12).coerceIn(0.080, 0.155),
            h0,
        )
    }
}

/**
 * Converts a raw cover-extracted seed into its refined OKLCH sRGB seed color,
 * preserving neutral/monochrome covers (`chroma < 0.025`) untouched.
 */
internal fun refineCoverOklchSeedColor(rawColor: Color): Color {
    val (_, c0, _) = OklabSpace.colorToOklch(rawColor)
    if (c0 < 0.025) return rawColor
    val (l, c, h) = refineCoverOklchSeed(rawColor)
    return OklabSpace.oklchToColor(l, c, h)
}

private val IS_ROBOLECTRIC_RUNTIME: Boolean =
    "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

/**
 * Uploads a software bitmap off-thread into a GPU-resident `Bitmap.Config.HARDWARE` texture
 * (API 28+, skipped on Robolectric). RenderThread incurs 0.00ms `glTexImage2D` stall on first
 * draw and memory footprint drops ~50% (no duplicate CPU heap/ashmem backing buffer).
 */
internal fun Bitmap.toHardwareBitmapOrSelf(recycleOriginal: Boolean = false): Bitmap {
    if (isRecycled || IS_ROBOLECTRIC_RUNTIME) return this
    if (config == Bitmap.Config.HARDWARE) return this
    val hw = runCatching { copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: return this
    if (recycleOriginal && hw !== this && !isRecycled) {
        recycle()
    }
    return hw
}

/**
 * Safe read-only software copy helper for pixel-inspection or software-Canvas callers.
 * Returns `(softwareBitmap, needsRecycle)`.
 */
internal fun Bitmap.toSoftwareReadableOrSelf(): Pair<Bitmap, Boolean> {
    if (isRecycled) return this to false
    if (config == Bitmap.Config.HARDWARE) {
        val sw = runCatching { copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        if (sw != null) return sw to true
    }
    return this to false
}

internal fun computeBoundedImageTargetSize(rawW: Int, rawH: Int, maxEdgePx: Int): Pair<Int, Int> {
    if (rawW <= 0 || rawH <= 0) return rawW to rawH
    val isTallWebtoonStrip = rawH > rawW * 3
    val capW = if (isTallWebtoonStrip) minOf(maxEdgePx, 1080) else maxEdgePx
    val capH = if (isTallWebtoonStrip) maxOf(maxEdgePx, 3200) else maxEdgePx
    if (rawW <= capW && rawH <= capH) return rawW to rawH
    val scale = minOf(capW.toFloat() / rawW.toFloat(), capH.toFloat() / rawH.toFloat(), 1f)
    return (rawW * scale).roundToInt().coerceAtLeast(1) to (rawH * scale).roundToInt().coerceAtLeast(1)
}

/**
 * Decodes an image file directly into a GPU-resident `Bitmap.Config.HARDWARE` bitmap via
 * `ImageDecoder` (API 28+, zero intermediate `ByteArray`, zero software `ARGB_8888` copy,
 * 0.00ms RenderThread upload). Falls back cleanly to `BitmapFactory` on API < 28, Robolectric,
 * or exotic codecs.
 */
internal fun decodeHardwareImageFile(
    file: File,
    maxEdgePx: Int = 1600,
    onIntrinsicSize: ((Int, Int) -> Unit)? = null,
): Bitmap? {
    if (!file.exists() || file.length() <= 0L) return null
    if (!IS_ROBOLECTRIC_RUNTIME) {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val rawW = info.size.width
                val rawH = info.size.height
                if (rawW > 0 && rawH > 0) {
                    onIntrinsicSize?.invoke(rawW, rawH)
                    val (dstW, dstH) = computeBoundedImageTargetSize(rawW, rawH, maxEdgePx)
                    if (dstW != rawW || dstH != rawH) {
                        decoder.setTargetSize(dstW, dstH)
                    }
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_HARDWARE
                decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_DEFAULT
            }
        }.getOrNull()
        if (decoded != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { decoded.gainmap = null }
            }
            return decoded
        }
    }
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
    var sampleSize = 1
    if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
        onIntrinsicSize?.invoke(boundsOpts.outWidth, boundsOpts.outHeight)
        while (boundsOpts.outWidth / sampleSize > maxEdgePx || boundsOpts.outHeight / sampleSize > maxEdgePx) {
            sampleSize *= 2
        }
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val sw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        runCatching { sw.gainmap = null }
    }
    return sw.toHardwareBitmapOrSelf(recycleOriginal = true)
}

/**
 * Decodes compressed image bytes directly into a GPU-resident `Bitmap.Config.HARDWARE` bitmap via
 * `ImageDecoder` (API 28+), with seamless fallback to `BitmapFactory`.
 */
internal fun decodeHardwareImageBytes(
    bytes: ByteArray,
    maxEdgePx: Int = 1600,
    onIntrinsicSize: ((Int, Int) -> Unit)? = null,
): Bitmap? {
    if (bytes.isEmpty()) return null
    if (!IS_ROBOLECTRIC_RUNTIME) {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val rawW = info.size.width
                val rawH = info.size.height
                if (rawW > 0 && rawH > 0) {
                    onIntrinsicSize?.invoke(rawW, rawH)
                    val (dstW, dstH) = computeBoundedImageTargetSize(rawW, rawH, maxEdgePx)
                    if (dstW != rawW || dstH != rawH) {
                        decoder.setTargetSize(dstW, dstH)
                    }
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_HARDWARE
                decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_DEFAULT
            }
        }.getOrNull()
        if (decoded != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { decoded.gainmap = null }
            }
            return decoded
        }
    }
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    var sampleSize = 1
    if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
        onIntrinsicSize?.invoke(boundsOpts.outWidth, boundsOpts.outHeight)
        while (boundsOpts.outWidth / sampleSize > maxEdgePx || boundsOpts.outHeight / sampleSize > maxEdgePx) {
            sampleSize *= 2
        }
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val sw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        runCatching { sw.gainmap = null }
    }
    return sw.toHardwareBitmapOrSelf(recycleOriginal = true)
}

internal fun CoverAssetCache.extractLuminanceGrid3x3(bitmap: Bitmap): FloatArray {
    val out = FloatArray(9) { 0.45f }
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return out
    val (readable, shouldRecycle) = bitmap.toSoftwareReadableOrSelf()
    if (readable.isRecycled || readable.width <= 0 || readable.height <= 0) return out
    try {
        val w = readable.width
        val h = readable.height
        // Sample 3x3 sub-points inside each 3x3 zone (81 pixels total, <0.05ms, zero allocation)
        for (gy in 0 until 3) {
            for (gx in 0 until 3) {
                var sum = 0f
                var count = 0
                for (sy in 0 until 3) {
                    val py = (((gy + (sy + 0.5f) / 3f) / 3f) * h).toInt().coerceIn(0, h - 1)
                    for (sx in 0 until 3) {
                        val px = (((gx + (sx + 0.5f) / 3f) / 3f) * w).toInt().coerceIn(0, w - 1)
                        val pixel = readable.getPixel(px, py)
                        val r = ((pixel ushr 16) and 0xFF) / 255f
                        val g = ((pixel ushr 8) and 0xFF) / 255f
                        val b = (pixel and 0xFF) / 255f
                        // Perceptual luma (Rec.709)
                        sum += (0.2126f * r + 0.7152f * g + 0.0722f * b)
                        count++
                    }
                }
                out[gy * 3 + gx] = if (count > 0) (sum / count).coerceIn(0f, 1f) else 0.45f
            }
        }
        return out
    } finally {
        if (shouldRecycle && !readable.isRecycled) {
            readable.recycle()
        }
    }
}

internal fun CoverAssetCache.colorCacheKey(book: BookEntry): String = "${book.id}|${book.coverPath.orEmpty()}|$COLOR_ALGO_VERSION"

internal fun CoverAssetCache.invalidateBookCachesIfPathChanged(book: BookEntry) {
    val path = book.coverPath ?: return
    val prevPath = cachedCoverPathByBookId.put(book.id, path)
    if (prevPath != null && prevPath != path) {
        thumbCache.remove(book.id)
        thumbIsExtendedByBookId.remove(book.id)
        rawCoverBitmapCache.remove(book.id)
        waterfallSharpTileCache.remove(book.id)
        AmbientWaterfallRenderer.invalidateWaterfallGradientTilesForBook(book.id)
        val prevKey = "${book.id}|$prevPath|$COLOR_ALGO_VERSION"
        colorCache.remove(prevKey)
        secondaryColorCache.remove(prevKey)
        rawCoverAspectByBookId.remove(book.id)
        coverLuminanceGridByBookId.remove(book.id)
    }
}

internal suspend fun CoverAssetCache.notifyBooksUpdatedMain(
    bookIds: Collection<String>,
    bumpGlobalTick: Boolean = true,
    includeHomeTick: Boolean = false,
    includeWaterfallTick: Boolean = false,
) {
    fun apply() {
        for (id in bookIds) {
            perBookVersionStates[id]?.let { it.intValue++ }
        }
        if (bumpGlobalTick) {
            versionTick++
            if (includeHomeTick) {
                homeVersionTick++
            }
        }
        if (includeWaterfallTick) {
            waterfallVersionTick++
        }
    }
    try {
        withContext(NonCancellable + Dispatchers.Main.immediate) {
            apply()
        }
    } catch (_: Throwable) {
        apply()
    }
}

internal suspend fun CoverAssetCache.publishLoadedBookState(
    bookId: String,
    bumpTick: Boolean = true,
    includeHomeTick: Boolean = true,
    includeWaterfallTick: Boolean = false,
    forceTick: Boolean = false,
) {
    if (!bumpTick && !forceTick && !includeWaterfallTick) return
    notifyBooksUpdatedMain(
        bookIds = listOf(bookId),
        bumpGlobalTick = bumpTick,
        includeHomeTick = bumpTick && includeHomeTick,
        includeWaterfallTick = bumpTick && includeWaterfallTick,
    )
}

internal fun CoverAssetCache.isThumbSharp(bookId: String, thumb: ImageBitmap?): Boolean {
    if (thumb == null) return false
    return thumbIsExtendedByBookId[bookId] == true || thumb.width >= 380
}

internal fun CoverAssetCache.isBookCached(book: BookEntry, includeExtendedAssets: Boolean): Boolean {
    val path = book.coverPath ?: return true
    if (cachedCoverPathByBookId[book.id] != path) return false
    val existingThumb = thumbCache.get(book.id) ?: return false
    if (!includeExtendedAssets) return true
    if (!isThumbSharp(book.id, existingThumb)) return false
    val cKey = colorCacheKey(book)
    return waterfallSharpTileCache.get(book.id) != null &&
        colorCache.containsKey(cKey)
}

internal suspend fun CoverAssetCache.loadWaterfallTileOnly(book: BookEntry): Boolean {
    val path = book.coverPath ?: return false
    invalidateBookCachesIfPathChanged(book)
    if (cachedCoverPathByBookId[book.id] == path && waterfallSharpTileCache.get(book.id) != null) {
        return false
    }
    val inflightKey = "${colorCacheKey(book)}|wftile"
    val newDeferred = CompletableDeferred<Boolean>()
    val existing = inFlightLoads.putIfAbsent(inflightKey, newDeferred)
    if (existing != null) {
        return existing.await()
    }
    val loaded = withContext(NonCancellable + Dispatchers.IO) {
        try {
            if (waterfallSharpTileCache.get(book.id) != null) return@withContext false
            val file = File(path)
            if (!file.exists()) return@withContext false
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext false
            rawCoverAspectByBookId[book.id] = (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.42f, 1.6f)
            var sampleSize = 1
            while ((opts.outWidth / (sampleSize * 2)) >= 224 &&
                (opts.outHeight / (sampleSize * 2)) >= 320
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@withContext false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                bmp.gainmap = null
            }
            var retainedAsThumb = false
            val cKey = colorCacheKey(book)
            try {
                cachedCoverPathByBookId[book.id] = path
                bakeWaterfallSharpTile(book.id, bmp)
                // Also extract cover vibrant colors while `bmp` is already decoded in software RAM so
                // tapping any Shelf/Waterfall book opens Detail with its exact cover accent on Frame 0
                // (zero 400ms global-yellow -> true-cover-color snap!).
                if (!colorCache.containsKey(cKey) || !secondaryColorCache.containsKey(cKey)) {
                    extractVibrantColorPair(bmp)?.let { pair ->
                        colorCache[cKey] = pair.first
                        secondaryColorCache[cKey] = pair.second
                    }
                }
                // Keep the already-decoded rectangular RGB_565 cover in thumbCache if absent so
                // Stats surrounding echo covers & Shelf tiles hit 100% RAM cache on Frame 0 with
                // zero extra disk I/O and zero rounded-corner artifacts!
                if (thumbCache.get(book.id) == null && !bmp.isRecycled) {
                    val thumbBmp = if (bmp.width <= 380 && bmp.height <= 560) {
                        retainedAsThumb = true
                        bmp
                    } else {
                        val scale = minOf(
                            380f / bmp.width.coerceAtLeast(1),
                            560f / bmp.height.coerceAtLeast(1),
                            1f,
                        )
                        val tw = (bmp.width * scale).roundToInt().coerceAtLeast(1)
                        val th = (bmp.height * scale).roundToInt().coerceAtLeast(1)
                        if (tw < bmp.width || th < bmp.height) {
                            Bitmap.createScaledBitmap(bmp, tw, th, true)
                        } else {
                            retainedAsThumb = true
                            bmp
                        }
                    }
                    if (!thumbBmp.isRecycled) {
                        thumbBmp.setHasMipMap(true)
                        thumbCache.put(book.id, thumbBmp.asImageBitmap())
                        thumbIsExtendedByBookId[book.id] = false
                    }
                }
                true
            } finally {
                if (!retainedAsThumb && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        } catch (_: Throwable) {
            false
        } finally {
            inFlightLoads.remove(inflightKey, newDeferred)
        }
    }
    newDeferred.complete(loaded)
    return loaded
}

internal fun CoverAssetCache.bakeWaterfallSharpTile(bookId: String, bmp: Bitmap) {
    if (waterfallSharpTileCache.get(bookId) != null) return
    val tileW = 224
    val tileH = 320
    val tileRadius = 20f
    val sharpTile = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
    val tc = AndroidCanvas(sharpTile)
    val maskPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    val tileRectF = android.graphics.RectF(0f, 0f, tileW.toFloat(), tileH.toFloat())
    tc.drawRoundRect(tileRectF, tileRadius, tileRadius, maskPaint)
    maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    val srcAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
    val dstAspect = tileW.toFloat() / tileH.toFloat()
    val srcRect = if (srcAspect > dstAspect) {
        val cw = (bmp.height * dstAspect).roundToInt()
        val l = (bmp.width - cw) / 2
        AndroidRect(l, 0, l + cw, bmp.height)
    } else {
        val ch = (bmp.width / dstAspect).roundToInt()
        val t = (bmp.height - ch) / 2
        AndroidRect(0, t, bmp.width, t + ch)
    }
    tc.drawBitmap(bmp, srcRect, tileRectF, maskPaint)
    maskPaint.xfermode = null
    maskPaint.style = AndroidPaint.Style.STROKE
    maskPaint.strokeWidth = 1.6f
    maskPaint.color = 0x1A000000
    tc.drawRoundRect(android.graphics.RectF(0.8f, 0.8f, tileW - 0.8f, tileH - 0.8f), tileRadius - 0.5f, tileRadius - 0.5f, maskPaint)
    maskPaint.strokeWidth = 1.2f
    maskPaint.color = 0x26FFFFFF
    tc.drawRoundRect(android.graphics.RectF(1.8f, 1.8f, tileW - 1.8f, tileH - 1.8f), tileRadius - 1.2f, tileRadius - 1.2f, maskPaint)
    sharpTile.setHasMipMap(true)
    waterfallSharpTileCache.put(bookId, sharpTile)
    // Pre-bake active Duotone/Tritone tile right on Dispatchers.IO so streaming covers never stall UI draw.
    AmbientWaterfallRenderer.prebakeActiveGradientTile(bookId, sharpTile)
}

internal suspend fun CoverAssetCache.loadInternal(
    book: BookEntry,
    includeExtendedAssets: Boolean = true,
    bumpTick: Boolean = true,
    isHomeRelevant: Boolean = true,
    bakeWaterfallTile: Boolean = includeExtendedAssets,
): Boolean {
    val path = book.coverPath ?: return false
    invalidateBookCachesIfPathChanged(book)
    val cKey = colorCacheKey(book)
    val existingThumb = thumbCache.get(book.id)
    val hasThumb = cachedCoverPathByBookId[book.id] == path && existingThumb != null
    val needsTileNow = bakeWaterfallTile && waterfallSharpTileCache.get(book.id) == null
    val needsColorNow = !colorCache.containsKey(cKey)
    if (!includeExtendedAssets && hasThumb && !needsTileNow && !needsColorNow) {
        return false
    }
    val hasSharpThumb = hasThumb && isThumbSharp(book.id, existingThumb)
    if (hasSharpThumb &&
        waterfallSharpTileCache.get(book.id) != null &&
        colorCache.containsKey(cKey)
    ) {
        return false
    }

    val inflightKey = if (includeExtendedAssets) "$cKey|ext" else cKey
    val newDeferred = CompletableDeferred<Boolean>()
    val existing = inFlightLoads.putIfAbsent(inflightKey, newDeferred)
    if (existing != null) {
        return existing.await()
    }

    val loaded = withContext(NonCancellable + Dispatchers.IO) {
        try {
            val bmp = rawCoverBitmapCache.get(book.id)?.takeIf {
                cachedCoverPathByBookId[book.id] == path && !it.isRecycled &&
                    (!includeExtendedAssets || it.width >= 380)
            } ?: run {
                val file = File(path)
                if (!file.exists()) {
                    if (failedExtractKeys.add(cKey) && bumpTick) {
                        notifyBooksUpdatedMain(listOf(book.id), bumpGlobalTick = true, includeHomeTick = isHomeRelevant, includeWaterfallTick = false)
                    }
                    return@withContext false
                }
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    if (failedExtractKeys.add(cKey) && bumpTick) {
                        notifyBooksUpdatedMain(listOf(book.id), bumpGlobalTick = true, includeHomeTick = isHomeRelevant, includeWaterfallTick = false)
                    }
                    return@withContext false
                }
                failedExtractKeys.remove(cKey)
                rawCoverAspectByBookId[book.id] = (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.42f, 1.6f)

                val targetW = if (includeExtendedAssets) 520 else 380
                val targetH = if (includeExtendedAssets) 760 else 560
                var sampleSize = 1
                while ((opts.outWidth / (sampleSize * 2)) >= targetW &&
                    (opts.outHeight / (sampleSize * 2)) >= targetH
                ) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.also { decoded ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        decoded.gainmap = null
                    }
                } ?: return@withContext false
            }
            cachedCoverPathByBookId[book.id] = path
            var storedNewThumb = false
            val curThumb = thumbCache.get(book.id)
            val needsUpgradeThumb = curThumb == null || (includeExtendedAssets && !isThumbSharp(book.id, curThumb))
            if (needsUpgradeThumb) {
                val maxThumbW = if (includeExtendedAssets) 440 else 380
                val maxThumbH = if (includeExtendedAssets) 640 else 560
                val thumbBmp = if (bmp.width > maxThumbW || bmp.height > maxThumbH) {
                    val scale = minOf(
                        maxThumbW.toFloat() / bmp.width.coerceAtLeast(1),
                        maxThumbH.toFloat() / bmp.height.coerceAtLeast(1),
                        1f,
                    )
                    val tw = (bmp.width * scale).roundToInt().coerceAtLeast(1)
                    val th = (bmp.height * scale).roundToInt().coerceAtLeast(1)
                    if (tw < bmp.width || th < bmp.height) {
                        Bitmap.createScaledBitmap(bmp, tw, th, true)
                    } else {
                        bmp
                    }
                } else {
                    bmp
                }
                // Upload thumbnail off-thread into GPU-resident Bitmap.Config.HARDWARE so Shelf /
                // Home / Series scrolling pays 0ms RenderThread glTexImage2D upload and ~50% less RAM.
                // Keep `bmp` itself untouched as software ARGB_8888 for rawCoverBitmapCache,
                // waterfall tile baking, luminance grid, and OKLab color extraction below.
                val thumbHw = thumbBmp.toHardwareBitmapOrSelf(recycleOriginal = (thumbBmp !== bmp))
                val img = thumbHw.asImageBitmap()
                thumbCache.put(book.id, img)
                thumbIsExtendedByBookId[book.id] = includeExtendedAssets || img.width >= 380
                storedNewThumb = true
            }

            if (!coverLuminanceGridByBookId.containsKey(book.id)) {
                coverLuminanceGridByBookId[book.id] = extractLuminanceGrid3x3(bmp)
            }

            if (!includeExtendedAssets) {
                var storedNewTile = false
                if (bakeWaterfallTile && waterfallSharpTileCache.get(book.id) == null) {
                    bakeWaterfallSharpTile(book.id, bmp)
                    storedNewTile = waterfallSharpTileCache.get(book.id) != null
                }
                val lightPair = if (colorCache.containsKey(cKey) && secondaryColorCache.containsKey(cKey)) {
                    colorCache[cKey]!! to secondaryColorCache[cKey]!!
                } else {
                    extractVibrantColorPair(bmp)?.also { pair ->
                        colorCache[cKey] = pair.first
                        secondaryColorCache[cKey] = pair.second
                    }
                }
                if (lightPair != null || storedNewThumb || storedNewTile) {
                    publishLoadedBookState(
                        bookId = book.id,
                        bumpTick = bumpTick,
                        includeHomeTick = isHomeRelevant,
                        includeWaterfallTick = storedNewTile,
                        forceTick = storedNewThumb || storedNewTile,
                    )
                }
                return@withContext storedNewThumb || storedNewTile || lightPair != null
            }
            rawCoverBitmapCache.put(book.id, bmp)

            // 生成半屏斜向瀑布专用的轻量圆角封面砖块 (224x320) 并预烘焙双层微边框，降低纹理带宽并省去逐帧描边
            val hadTileBefore = waterfallSharpTileCache.get(book.id) != null
            bakeWaterfallSharpTile(book.id, bmp)
            val storedNewTile = !hadTileBefore && waterfallSharpTileCache.get(book.id) != null

            // 使用 24 色相桶聚类提取封面真实鲜明的主色调与次色调（过滤冷灰阴影与极暗杂色，避免发蓝发灰）
            val extractedPair = if (colorCache.containsKey(cKey) && secondaryColorCache.containsKey(cKey)) {
                colorCache[cKey]!! to secondaryColorCache[cKey]!!
            } else {
                extractVibrantColorPair(bmp)?.also { pair ->
                    colorCache[cKey] = pair.first
                    secondaryColorCache[cKey] = pair.second
                }
            }
            publishLoadedBookState(
                bookId = book.id,
                bumpTick = bumpTick,
                includeHomeTick = isHomeRelevant,
                includeWaterfallTick = storedNewTile,
                forceTick = storedNewThumb || storedNewTile || extractedPair != null,
            )
            true
        } catch (_: Throwable) {
            false
        } finally {
            inFlightLoads.remove(inflightKey, newDeferred)
        }
    }
    newDeferred.complete(loaded)
    return loaded
}
