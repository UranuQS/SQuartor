package com.squartor.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF as AndroidRectF
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.LightWaterfallTransitionStyle
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LabWaterfallMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.rememberAmbientFlowSeconds
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import org.intellij.lang.annotations.Language

/**
 * Automatic visual degradation modes for the Bookshelf adaptive top header,
 * strictly keyed by the active shelf's books and cover availability.
 */
internal enum class ShelfHeaderVisualMode {
    /** 0 books in current shelf: keep identical header height with faint manga halftone dot texture. */
    Empty,

    /** 1–3 books in current shelf: ambient blurred cover backdrop + centered crisp cover (or subtle 2–3 fan). */
    FewBooksShowcase,

    /** >= 4 books, 0 illustrated covers (all local TXT / coverless): 3-tone bunko typographic waterfall. */
    TypographicWaterfall,

    /** >= 4 books with illustrated covers: tilted diagonal cover waterfall (synced with ReadingNow filter & flow). */
    CoverWaterfall,
}

internal fun resolveShelfHeaderVisualMode(
    shelfScopedBooks: List<BookEntry>,
    hideR18: Boolean = false,
): ShelfHeaderVisualMode {
    if (shelfScopedBooks.isEmpty()) return ShelfHeaderVisualMode.Empty
    if (shelfScopedBooks.size <= 3) return ShelfHeaderVisualMode.FewBooksShowcase
    val covered = shelfScopedBooks.filter {
        !it.coverPath.isNullOrBlank() && (!hideR18 || !isLikelyR18Book(it))
    }
    return if (covered.isEmpty()) {
        ShelfHeaderVisualMode.TypographicWaterfall
    } else {
        ShelfHeaderVisualMode.CoverWaterfall
    }
}

internal const val SHELF_WATERFALL_MIN_USABLE_COVERS = 4

/**
 * Counts how many books in the active shelf provide a usable illustrated cover for the flowing
 * tilted waterfall (non-blank `coverPath`, and respecting `hideR18InWaterfall`).
 */
internal fun countShelfUsableWaterfallCovers(
    shelfScopedBooks: List<BookEntry>,
    hideR18: Boolean = false,
): Int {
    if (shelfScopedBooks.isEmpty()) return 0
    return shelfScopedBooks.count {
        !it.coverPath.isNullOrBlank() && (!hideR18 || !isLikelyR18Book(it))
    }
}

/**
 * Plan A auto-collapse gate: display the tall flowing tilted cover waterfall header ONLY when the
 * active shelf has at least [SHELF_WATERFALL_MIN_USABLE_COVERS] (4) usable illustrated covers.
 * Empty shelves (0 books), few-book shelves (1–3 books), coverless all-TXT shelves, and hidden-R18
 * shelves with fewer than 4 visible covers cleanly collapse the header.
 */
internal fun shouldShowShelfWaterfallHeader(
    shelfScopedBooks: List<BookEntry>,
    hideR18: Boolean = false,
): Boolean = countShelfUsableWaterfallCovers(shelfScopedBooks, hideR18) >= SHELF_WATERFALL_MIN_USABLE_COVERS

/**
 * Picks the cover-color seed book strictly within the active shelf:
 * 1. Most recently read active ("在读", `!isFinished`) book with a cover in [shelfScopedBooks];
 * 2. Fallback to most recently read (including finished) covered book in [shelfScopedBooks];
 * 3. Fallback to newest imported covered book in [shelfScopedBooks];
 * 4. `null` when empty or all coverless (caller falls back to global palette primary).
 */
internal fun pickShelfHeaderAccentSeedBook(
    shelfScopedBooks: List<BookEntry>,
    hideR18: Boolean = false,
): BookEntry? {
    if (shelfScopedBooks.isEmpty()) return null
    val covered = shelfScopedBooks.filter {
        !it.coverPath.isNullOrBlank() && (!hideR18 || !isLikelyR18Book(it))
    }
    if (covered.isEmpty()) return null
    val activeReading = covered.filter { !it.isFinished && (it.lastReadAtMillis != null || it.progress > 0.0) }
    val latestActiveReading = activeReading.filter { it.lastReadAtMillis != null }.maxByOrNull { it.lastReadAtMillis!! }
        ?: activeReading.maxByOrNull { it.importedAtMillis }
    if (latestActiveReading != null) return latestActiveReading
    return covered.filter { it.lastReadAtMillis != null }.maxByOrNull { it.lastReadAtMillis!! }
        ?: covered.maxByOrNull { it.importedAtMillis }
}

/**
 * Picks the active shelf's waterfall cover-color seed book directly from the first usable covered
 * book in [sortedBlocks] (following the user's active sort mode: 最近阅读 / 书名排序 / 导入时间 / 阅读进度),
 * falling back to [pickShelfHeaderAccentSeedBook] when the active filter tab has no covered books.
 */
internal fun pickShelfWaterfallSeedBookFromSortedBlocks(
    sortedBlocks: List<ShelfBookBlock>,
    fallbackShelfBooks: List<BookEntry>,
    hideR18: Boolean = false,
): BookEntry? {
    val firstCovered = sortedBlocks
        .asSequence()
        .flatMap { it.books.asSequence() }
        .firstOrNull { !it.coverPath.isNullOrBlank() && (!hideR18 || !isLikelyR18Book(it)) }
    return firstCovered ?: pickShelfHeaderAccentSeedBook(fallbackShelfBooks, hideR18)
}

/**
 * Zero-recomposition scroll coordinator linking the active Bookshelf list/grid scroll position
 * to the 0.5x parallax header and the straddling-to-compact Liquid Glass filter capsule.
 */
@Stable
internal class ShelfHeaderScrollState {
    /** Live draw/layout-phase scroll offset provider (0-frame lag during 120Hz/144Hz scroll). */
    var activeScrollPxProvider: (() -> Float)? by mutableStateOf(null)

    /** Smooth handoff residual when switching tabs/shelves while previously scrolled down. */
    val handoffOffsetAnim = Animatable(0f)

    /** True when direction-aware scrolling requests tucking the compact filter pill behind the top-right bar. */
    val stickyTuckRequestedState = mutableStateOf(false)

    /** True in ContinuousScroll mode (expanded tall waterfall -> compact top-right pill); false in PagedFlip mode. */
    val collapsibleHeaderEnabledState = mutableStateOf(true)

    /** Monotonic scroll tick observed by pre-blur backdrop baking during active scroll. */
    val scrollBakeTickPx = mutableFloatStateOf(0f)

    fun readScrollYPx(collapseDistancePx: Float): Float {
        if (!collapsibleHeaderEnabledState.value) {
            return collapseDistancePx.coerceAtLeast(0f)
        }
        val live = (activeScrollPxProvider?.invoke() ?: 0f).coerceAtLeast(0f)
        val handoff = handoffOffsetAnim.value.coerceAtLeast(0f)
        return maxOf(live, handoff)
    }

    fun resetImmediate() {
        stickyTuckRequestedState.value = false
    }
}

/**
 * Bounded LRU offscreen cache for Bookshelf editorial Bunko typographic covers (3 alternating tones:
 * Charcoal Ink, Warm Bunko Cream, Soft Silver Grey — with thin format eyebrow, serif title,
 * giant low-opacity first-character watermark, and pre-baked rounded corners for 144Hz tilted waterfalls).
 */
internal object ShelfTypographicCoverCache {
    private const val TILE_W = 224
    private const val TILE_H = 320
    private const val CORNER_RADIUS_PX = 18f
    private const val MAX_ENTRIES = 64

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, Bitmap>(MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    fun clear() {
        synchronized(lock) { cache.clear() }
    }

    fun getOrCreateTile(
        book: BookEntry,
        toneSlot: Int,
        isLight: Boolean,
        convertToSimplified: Boolean = false,
    ): Bitmap {
        val normTone = ((toneSlot % 3) + 3) % 3
        val rawTitle = cleanBookTitle(book.title).ifBlank { "未命名文档" }
        val displayTitle = if (convertToSimplified) {
            TraditionalSimplifiedConverter.toSimplified(rawTitle)
        } else {
            rawTitle
        }
        val formatTag = resolveFormatTag(book)
        val key = "${book.id}|$displayTitle|$formatTag|$normTone|$isLight"
        synchronized(lock) {
            cache[key]?.takeIf { !it.isRecycled }?.let { return it }
        }
        val rendered = renderBunkoTile(
            title = displayTitle,
            formatTag = formatTag,
            toneSlot = normTone,
            isLight = isLight,
        )
        synchronized(lock) {
            cache[key] = rendered
        }
        return rendered
    }

    private fun resolveFormatTag(book: BookEntry): String = when (book.format) {
        BookFormat.txt -> "TXT"
        BookFormat.epub -> "EPUB"
        BookFormat.pdf -> "PDF"
        BookFormat.mobi -> "MOBI"
        BookFormat.cbz -> "CBZ"
        BookFormat.webNovel -> "NOVEL"
        BookFormat.webComic -> "COMIC"
    }

    private fun renderBunkoTile(
        title: String,
        formatTag: String,
        toneSlot: Int,
        isLight: Boolean,
    ): Bitmap {
        val w = TILE_W
        val h = TILE_H
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)

        // 3 alternating editorial Bunko paper/ink tones:
        // 0 = Charcoal Ink (炭墨灰), 1 = Warm Cream Paper (暖米白), 2 = Soft Silver Grey (浅银灰)
        val bgTop: Int
        val bgBot: Int
        val titleInk: Int
        val tagInk: Int
        val watermarkInk: Int
        val rimInk: Int

        if (isLight) {
            when (toneSlot) {
                0 -> {
                    bgTop = 0xFF313540.toInt()
                    bgBot = 0xFF23262F.toInt()
                    titleInk = 0xFFF3F5FA.toInt()
                    tagInk = 0xB8C5CCD9.toInt()
                    watermarkInk = 0x16FFFFFF
                    rimInk = 0x1EFFFFFF
                }
                1 -> {
                    bgTop = 0xFFF5F1E8.toInt()
                    bgBot = 0xFFEBE4D6.toInt()
                    titleInk = 0xFF23211C.toInt()
                    tagInk = 0xFF726B5D.toInt()
                    watermarkInk = 0x1423211C
                    rimInk = 0x16000000
                }
                else -> {
                    bgTop = 0xFFE9ECF2.toInt()
                    bgBot = 0xFFDCE1EA.toInt()
                    titleInk = 0xFF1F232C.toInt()
                    tagInk = 0xFF636B7A.toInt()
                    watermarkInk = 0x141F232C
                    rimInk = 0x16000000
                }
            }
        } else {
            when (toneSlot) {
                0 -> {
                    bgTop = 0xFF23262F.toInt()
                    bgBot = 0xFF181A22.toInt()
                    titleInk = 0xFFEDF0F7.toInt()
                    tagInk = 0xA8B5BDCC.toInt()
                    watermarkInk = 0x12FFFFFF
                    rimInk = 0x1EFFFFFF
                }
                1 -> {
                    bgTop = 0xFF39352D.toInt()
                    bgBot = 0xFF2B2822.toInt()
                    titleInk = 0xFFF2ECE1.toInt()
                    tagInk = 0xB0C7BEB0.toInt()
                    watermarkInk = 0x13F5EFE5
                    rimInk = 0x1EFFFFFF
                }
                else -> {
                    bgTop = 0xFF2F3440.toInt()
                    bgBot = 0xFF232732.toInt()
                    titleInk = 0xFFE8ECF4.toInt()
                    tagInk = 0xB0B7C0D1.toInt()
                    watermarkInk = 0x13E8ECF4
                    rimInk = 0x1EFFFFFF
                }
            }
        }

        val clipPath = AndroidPath().apply {
            addRoundRect(
                AndroidRectF(0f, 0f, w.toFloat(), h.toFloat()),
                CORNER_RADIUS_PX,
                CORNER_RADIUS_PX,
                AndroidPath.Direction.CW,
            )
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = AndroidLinearGradient(
                0f, 0f, w * 0.7f, h.toFloat(),
                bgTop, bgBot,
                AndroidShader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val spinePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = rimInk
            strokeWidth = 1.4f
        }
        canvas.drawLine(w * 0.085f, 0f, w * 0.085f, h.toFloat(), spinePaint)

        val watermarkChar = title.firstOrNull { !it.isWhitespace() && it != '（' && it != '(' && it != '《' }
            ?.toString()
            ?: title.firstOrNull { !it.isWhitespace() }?.toString().orEmpty()
        if (watermarkChar.isNotEmpty()) {
            val wmPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = watermarkInk
                textSize = w * 0.86f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = AndroidPaint.Align.RIGHT
            }
            canvas.drawText(watermarkChar, w * 1.02f, h * 0.89f, wmPaint)
        }

        val padX = 24f
        val topY = 30f
        val tagPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = tagInk
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.10f
        }
        canvas.drawText(formatTag, padX, topY + 12f, tagPaint)

        val rulePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = tagInk
            alpha = 90
            strokeWidth = 1.2f
        }
        canvas.drawLine(padX, topY + 22f, padX + 24f, topY + 22f, rulePaint)

        val titleWidth = (w - padX * 2f).toInt().coerceAtLeast(80)
        val titleSizePx = when {
            title.length <= 6 -> 26f
            title.length <= 14 -> 22.5f
            else -> 19.5f
        }
        val titlePaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = titleInk
            textSize = titleSizePx
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, titleWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(4)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(4f, 1.12f)
            .build()
        val titleTop = (h * 0.34f).coerceAtLeast(topY + 42f)
        canvas.save()
        canvas.translate(padX, titleTop)
        titleLayout.draw(canvas)
        canvas.restore()

        val rimPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = 1.5f
            color = rimInk
        }
        canvas.drawRoundRect(
            AndroidRectF(0.75f, 0.75f, w - 0.75f, h - 0.75f),
            CORNER_RADIUS_PX,
            CORNER_RADIUS_PX,
            rimPaint,
        )
        canvas.restore()

        bitmap.setHasMipMap(true)
        return bitmap
    }
}

/**
 * Single-pass AGSL Progressive Gaussian Blur + C2 quintic feathering dissolve across the
 * bottom 78dp of the Bookshelf header, leaving the upper region crystal-sharp (1 fetch)
 * and eliminating any hard horizontal cut line where the header meets the paper canvas.
 */
@Language("AGSL")
private const val AGSL_SHELF_HEADER_PROGRESSIVE_BLUR = """
uniform shader uContent;
uniform float uHeight;
uniform float uFadeStartY;
uniform float uFadeEndY;
uniform float uMaxBlurPx;
uniform float uApplyAlphaFade;
uniform float3 uCanvasRgb;

half4 sampleClamped(float2 pt) {
    float maxY = max(uHeight - 1.0, 0.0);
    return uContent.eval(float2(pt.x, clamp(pt.y, 0.0, maxY)));
}

half4 sampleProgressiveBlur(float2 fragCoord, float r) {
    if (r <= 0.35) {
        return sampleClamped(fragCoord);
    }
    half4 acc = sampleClamped(fragCoord) * half(0.16);
    float r1 = 0.333333 * r;
    float r2 = 0.666667 * r;
    acc += (
        sampleClamped(fragCoord + float2(1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(-0.5, -0.8660254) * r1) +
        sampleClamped(fragCoord + float2(0.5, -0.8660254) * r1)
    ) * half(0.065);
    acc += (
        sampleClamped(fragCoord + float2(0.8660254, 0.5) * r2) +
        sampleClamped(fragCoord + float2(0.0, 1.0) * r2) +
        sampleClamped(fragCoord + float2(-0.8660254, 0.5) * r2) +
        sampleClamped(fragCoord + float2(-0.8660254, -0.5) * r2) +
        sampleClamped(fragCoord + float2(0.0, -1.0) * r2) +
        sampleClamped(fragCoord + float2(0.8660254, -0.5) * r2)
    ) * half(0.045);
    acc += (
        sampleClamped(fragCoord + float2(1.0, 0.0) * r) +
        sampleClamped(fragCoord + float2(0.5, 0.8660254) * r) +
        sampleClamped(fragCoord + float2(-0.5, 0.8660254) * r) +
        sampleClamped(fragCoord + float2(-1.0, 0.0) * r) +
        sampleClamped(fragCoord + float2(-0.5, -0.8660254) * r) +
        sampleClamped(fragCoord + float2(0.5, -0.8660254) * r)
    ) * half(0.030);
    return acc;
}

half4 main(float2 fragCoord) {
    float y = fragCoord.y;
    if (y <= uFadeStartY) {
        return uContent.eval(fragCoord);
    }
    if (uApplyAlphaFade > 0.5 && y >= uFadeEndY) {
        return half4(0.0);
    }
    float t = clamp((y - uFadeStartY) / max(uFadeEndY - uFadeStartY, 1.0), 0.0, 1.0);
    float blurRadius = pow(t, 1.25) * uMaxBlurPx;
    half4 blurred = sampleProgressiveBlur(fragCoord, blurRadius);
    if (uApplyAlphaFade <= 0.5) {
        return blurred;
    }
    float s = t * t * t * (10.0 + t * (-15.0 + 6.0 * t));
    float mistAlpha = 1.0 - s;
    float3 unpremul = blurred.a > 0.001 ? float3(blurred.rgb) / float(blurred.a) : uCanvasRgb;
    float3 mistedRgb = mix(unpremul, uCanvasRgb, s * 0.52);
    float outAlpha = float(blurred.a) * mistAlpha;
    float dither = (fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    mistedRgb = clamp(mistedRgb + float3(dither * step(0.005, outAlpha)), 0.0, 1.0);
    return half4(half3(mistedRgb * outAlpha), half(outAlpha));
}
"""

private class ShelfHeaderFeatherEffectCache {
    var shader: RuntimeShader? = null
    var effect: RenderEffect? = null
    var hPx: Float = -1f
    var fadeStartPx: Float = -1f
    var fadeEndPx: Float = -1f
    var maxBlurPx: Float = -1f
    var applyAlphaFade: Boolean = true
    var canvasArgb: Int = 0
}

/**
 * 1:1 ReadingNow (`WATERFALL_AURORA_WAVE_DISSOLVE_AGSL`) ocean-silk aurora wave dissolve curtain:
 * uses the exact same lazy ~1.05-cycle wave, OKLAB perceptual lightness compensation, C2 quintic
 * curve, and sunlit `dissolveBridge` + `auroraOrb2` pastel veil, anchored below the straddling
 * Mini-Dock centerline so sharp covers stop cleanly at the Mini-Dock while airy watercolor mist
 * sweeps into pure `#FFFFFF` / `#000000` above Row 1 book covers.
 */
@Language("AGSL")
private const val AGSL_SHELF_AURORA_WAVE_DISSOLVE = """
uniform float2 iRes;
uniform float uTime;
uniform float uBaseEndY;
uniform float uWaveAmp;
uniform float uDissolveSpan;
uniform half3 cBridge;
uniform half3 cWarm;
uniform half3 cFloor;
uniform float uIsDark;

half4 main(float2 coord) {
    float u = coord.x / max(iRes.x, 1.0);
    float y = coord.y;
    // Exact ReadingNow broad, lazy ocean-silk rolling wave (~1.05 cycles across width)
    float w1 = sin(u * 6.60 - uTime * 0.34);
    float w2 = sin(u * 10.40 - uTime * 0.19 + 1.8);
    float wave = (0.718 * w1 + 0.282 * w2) * uWaveAmp;
    float yEnd = uBaseEndY + wave;
    float yStart = yEnd - uDissolveSpan;
    if (y <= yStart) return half4(0.0);
    if (y >= yEnd) return half4(cFloor, 1.0);
    float t = clamp((y - yStart) / max(yEnd - yStart, 1.0), 0.0, 1.0);
    float uPow = pow(t, 1.12);
    float q = uPow * uPow * uPow * (10.0 + uPow * (-15.0 + 6.0 * uPow));
    float a;
    if (uIsDark < 0.5) {
        // Light mode: OKLAB perceptual lightness compensation so mist glides cleanly into pure #FFFFFF
        float lBg = 0.704;
        float lT = lBg + (1.0 - lBg) * q;
        float cOut = pow(lT, 1.3636);
        a = clamp((cOut - 0.62) / 0.38, 0.0, 1.0);
    } else {
        // Dark mode: smooth C2 quintic veil carrying deep-jewel aurora sheen into pure OLED #000000
        a = q;
    }
    float sheen = 0.5 + 0.5 * sin(u * 6.28318 - uTime * 0.28 + 0.9);
    half3 veil = mix(cBridge, cWarm, half(sheen * (uIsDark < 0.5 ? 0.36 : 0.48)));
    float wm = clamp((t - (uIsDark < 0.5 ? 0.26 : 0.36)) / (uIsDark < 0.5 ? 0.58 : 0.50), 0.0, 1.0);
    float swm = wm * wm * (3.0 - 2.0 * wm);
    half3 col = mix(veil, cFloor, half(swm));
    float dither = (fract(52.9829189 * fract(dot(coord, float2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    float3 premul = clamp(float3(col) * a + float3(dither * step(0.004, a) * step(a, 0.996)), 0.0, 1.0);
    return half4(half3(premul), half(a));
}
"""

private class ShelfObsidianSkylightEffectCache {
    var shader: RuntimeShader? = null
    var effect: RenderEffect? = null
    var w: Int = -1
    var logicalH: Int = -1
    var seedArgb: Int = 0
    var floorArgb: Int = 0
}

private data class ShelfHeaderRenderSnapshot(
    val selectedShelf: String,
    val visualMode: ShelfHeaderVisualMode,
    val books: List<BookEntry>,
    val coverBookIds: List<String>,
    val seedColor: Color,
)

/**
 * Bookshelf adaptive flowing waterfall header synchronized 1:1 with ReadingNow's active waterfall
 * filter (`duotone` / `tritone` / `tinted` / `split` / `cinema` / Dark `obsidianSkylight`) and
 * continuous bidirectional diagonal flow, featuring automatic 4-state degradation (empty, 1–3 books,
 * all-TXT typographic, and regular multi-book) plus 78dp AGSL progressive blur feathering and 0.5x parallax.
 */
@Composable
internal fun ShelfAdaptiveHeaderBackdrop(
    selectedShelf: String,
    shelfScopedBooks: List<BookEntry>,
    palette: AppPalette,
    shelfSeedColor: Color = palette.primary,
    topInset: Dp,
    headerHeightDp: Dp,
    straddleBottomClearanceDp: Dp,
    collapseDistancePx: Float,
    headerScrollState: ShelfHeaderScrollState,
    canvasBackgroundColor: Color,
    flowActiveState: State<Boolean>,
    auroraWaveStartDp: Dp = (headerHeightDp - 44.dp).coerceAtLeast(0.dp),
    onFlowBucketChanged: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val readingStyle = LocalReadingStyle.current
    val isLight = palette.isLight
    val hideR18 = readingStyle.hideR18InWaterfall
    val convertT2S = readingStyle.convertAppTraditionalToSimplified
    val filterMode = readingStyle.activeWaterfallFilter(isLight)
    val transitionStyle = readingStyle.activeWaterfallTransitionStyle(isLight)
    val isRobolectric = remember { "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) }

    val visualMode = remember(shelfScopedBooks, hideR18) {
        resolveShelfHeaderVisualMode(shelfScopedBooks, hideR18)
    }

    val safeCollapsePx = collapseDistancePx.coerceAtLeast(1f)
    val effectiveFlowActiveState = remember(flowActiveState, visualMode, safeCollapsePx, headerScrollState) {
        derivedStateOf {
            RenderPerfLabState.waterfallMode == LabWaterfallMode.Dynamic &&
                visualMode != ShelfHeaderVisualMode.Empty &&
                flowActiveState.value &&
                headerScrollState.readScrollYPx(safeCollapsePx) < safeCollapsePx * 0.98f
        }
    }
    val shelfFlowSecondsState: FloatState = rememberAmbientFlowSeconds(
        isActiveState = effectiveFlowActiveState,
        minFrameIntervalNanos = 27_000_000L,
        ignoreShared = true,
    )
    LaunchedEffect(shelfFlowSecondsState, effectiveFlowActiveState, onFlowBucketChanged) {
        if (onFlowBucketChanged == null) return@LaunchedEffect
        snapshotFlow {
            if (effectiveFlowActiveState.value) {
                (shelfFlowSecondsState.floatValue * 12f).toInt()
            } else {
                -1
            }
        }.distinctUntilChanged().collect { bucket ->
            if (bucket >= 0) {
                onFlowBucketChanged(bucket)
            }
        }
    }

    val shelfCoverIds = remember(shelfScopedBooks, hideR18, visualMode) {
        if (visualMode == ShelfHeaderVisualMode.CoverWaterfall) {
            selectWaterfallBookIds(shelfScopedBooks, maxCount = 36, hideR18 = hideR18)
        } else {
            emptyList()
        }
    }
    val shelfCoverBooksToPreload = remember(shelfScopedBooks, shelfCoverIds, visualMode) {
        when (visualMode) {
            ShelfHeaderVisualMode.CoverWaterfall -> {
                val idSet = shelfCoverIds.toHashSet()
                shelfScopedBooks.filter { it.id in idSet }
            }
            ShelfHeaderVisualMode.FewBooksShowcase -> shelfScopedBooks.take(3)
            else -> emptyList()
        }
    }
    val isGradientMapMode = isLight && (
        filterMode == LightWaterfallFilter.duotone ||
            filterMode == LightWaterfallFilter.tritone
        )

    LaunchedEffect(shelfCoverBooksToPreload, visualMode, shelfCoverIds, filterMode, shelfSeedColor, isLight) {
        if (shelfCoverBooksToPreload.isEmpty()) return@LaunchedEffect
        when (visualMode) {
            ShelfHeaderVisualMode.CoverWaterfall -> {
                CoverAssetCache.preloadWaterfallTiles(shelfCoverBooksToPreload)
                if (isGradientMapMode && shelfCoverIds.isNotEmpty()) {
                    CoverAssetCache.prewarmWaterfallGradientTiles(
                        bookIds = shelfCoverIds,
                        washSeedColor = shelfSeedColor,
                        filterMode = filterMode,
                        isLight = isLight,
                    )
                }
            }
            ShelfHeaderVisualMode.FewBooksShowcase -> {
                CoverAssetCache.preloadWaterfallTiles(shelfCoverBooksToPreload)
                val fewIds = shelfCoverBooksToPreload.filter { !it.coverPath.isNullOrBlank() }.map { it.id }
                if (isGradientMapMode && fewIds.isNotEmpty()) {
                    CoverAssetCache.prewarmWaterfallGradientTiles(
                        bookIds = fewIds,
                        washSeedColor = shelfSeedColor,
                        filterMode = filterMode,
                        isLight = isLight,
                    )
                }
            }
            else -> Unit
        }
    }

    val shelfWash = remember(shelfSeedColor, isLight) {
        com.squartor.reader.ui.glass.computeWaterfallColorWashPalette(shelfSeedColor, isLight)
    }
    val auroraWaveDissolveState = remember(isRobolectric, visualMode, transitionStyle) {
        if (isRobolectric ||
            visualMode == ShelfHeaderVisualMode.Empty ||
            transitionStyle != LightWaterfallTransitionStyle.auroraWave
        ) {
            null
        } else {
            runCatching {
                val rs = RuntimeShader(AGSL_SHELF_AURORA_WAVE_DISSOLVE)
                rs to androidx.compose.ui.graphics.ShaderBrush(rs)
            }.getOrNull()
        }
    }
    val shelfPrismCloudBrushes = remember(isLight, shelfWash, transitionStyle, visualMode) {
        if (visualMode == ShelfHeaderVisualMode.Empty ||
            transitionStyle != LightWaterfallTransitionStyle.prismCloud
        ) {
            null
        } else if (isLight) {
            val c1 = androidx.compose.ui.graphics.lerp(shelfWash.dissolveBridge, shelfWash.backdropMid, 0.34f)
            val c2 = androidx.compose.ui.graphics.lerp(Color.White, shelfWash.auroraOrb2, 0.42f)
            val c3 = androidx.compose.ui.graphics.lerp(Color.White, shelfWash.auroraOrb3, 0.40f)
            listOf(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.54f), c1.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.48f), c2.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.44f), c3.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        } else {
            val c1 = shelfWash.backdropMid
            val c2 = shelfWash.auroraOrb2
            val c3 = shelfWash.auroraOrb3
            listOf(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.36f), c1.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c2.copy(alpha = 0.30f), c2.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                Brush.radialGradient(
                    colors = listOf(c3.copy(alpha = 0.28f), c3.copy(alpha = 0.09f), Color.Transparent),
                    center = Offset.Zero,
                    radius = 1f,
                ),
            )
        }
    }
    // Anchor waterfall optical defocus right at the Mini-Dock centerline (`straddleCenterDp`):
    // - In `auroraWave` mode: Layer 1 softly bokeh-defocuses covers across `[-26dp .. +10dp]` (0 sharp
    //   cover lines poking below the Mini-Dock, 0 straight-line cut), while Layer 2 applies ReadingNow's
    //   exact `WATERFALL_AURORA_WAVE_DISSOLVE_AGSL` pastel curtain monotonically into `#FFFFFF` / `#000000`.
    // - In `prismCloud` / `Empty` mode: Layer 1 retains its smooth C2 quintic dissolve across `[-22dp .. +12dp]`.
    val straddleCenterDp = (auroraWaveStartDp - 22.dp).coerceAtLeast(0.dp)
    val featherSpanDp = 34.dp
    val maxFeatherBlurDp = 14.dp
    val featherEffectCache = remember { ShelfHeaderFeatherEffectCache() }
    val useAgslProgressiveFeather = !isRobolectric
    val applyLayer1AlphaFade = auroraWaveDissolveState == null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeightDp + 16.dp)
            .graphicsLayer {
                val scrollPx = headerScrollState.readScrollYPx(safeCollapsePx)
                val progress = (scrollPx / safeCollapsePx).coerceIn(0f, 1f)
                val easedOut = progress * progress * (3f - 2f * progress)
                alpha = (1f - easedOut).coerceIn(0f, 1f)
                translationY = -(scrollPx.coerceAtMost(safeCollapsePx * 1.4f)) * 0.5f
            }
            .clipToBounds(),
    ) {
        // Layer 1: Cover waterfall with cached single-pass progressive optical blur (and C2 fade when not auroraWave)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!useAgslProgressiveFeather ||
                        size.height <= 4f
                    ) {
                        renderEffect = null
                        compositingStrategy = CompositingStrategy.Auto
                        return@graphicsLayer
                    }
                    val hPx = size.height
                    val centerPx = straddleCenterDp.toPx()
                    val fadeEndPx = if (applyLayer1AlphaFade) {
                        (centerPx + 12.dp.toPx()).coerceIn(1f, hPx)
                    } else {
                        (centerPx + 10.dp.toPx()).coerceIn(1f, hPx)
                    }
                    val fadeStartPx = if (applyLayer1AlphaFade) {
                        (centerPx - 22.dp.toPx()).coerceIn(0f, fadeEndPx - 1f)
                    } else {
                        (centerPx - 26.dp.toPx()).coerceIn(0f, fadeEndPx - 1f)
                    }
                    val maxBlurPx = maxFeatherBlurDp.toPx()
                    val canvasArgb = canvasBackgroundColor.toArgb()
                    val hit = featherEffectCache.effect != null &&
                        abs(featherEffectCache.hPx - hPx) <= 0.5f &&
                        abs(featherEffectCache.fadeStartPx - fadeStartPx) <= 0.5f &&
                        abs(featherEffectCache.fadeEndPx - fadeEndPx) <= 0.5f &&
                        abs(featherEffectCache.maxBlurPx - maxBlurPx) <= 0.5f &&
                        featherEffectCache.applyAlphaFade == applyLayer1AlphaFade &&
                        featherEffectCache.canvasArgb == canvasArgb
                    if (!hit) {
                        val rt = featherEffectCache.shader
                            ?: RuntimeShader(AGSL_SHELF_HEADER_PROGRESSIVE_BLUR).also {
                                featherEffectCache.shader = it
                            }
                        rt.setFloatUniform("uHeight", hPx)
                        rt.setFloatUniform("uFadeStartY", fadeStartPx)
                        rt.setFloatUniform("uFadeEndY", fadeEndPx)
                        rt.setFloatUniform("uMaxBlurPx", maxBlurPx)
                        rt.setFloatUniform("uApplyAlphaFade", if (applyLayer1AlphaFade) 1f else 0f)
                        rt.setFloatUniform(
                            "uCanvasRgb",
                            canvasBackgroundColor.red,
                            canvasBackgroundColor.green,
                            canvasBackgroundColor.blue,
                        )
                        featherEffectCache.effect = AndroidRenderEffect
                            .createRuntimeShaderEffect(rt, "uContent")
                            .asComposeRenderEffect()
                        featherEffectCache.hPx = hPx
                        featherEffectCache.fadeStartPx = fadeStartPx
                        featherEffectCache.fadeEndPx = fadeEndPx
                        featherEffectCache.maxBlurPx = maxBlurPx
                        featherEffectCache.applyAlphaFade = applyLayer1AlphaFade
                        featherEffectCache.canvasArgb = canvasArgb
                    }
                    renderEffect = featherEffectCache.effect
                    compositingStrategy = CompositingStrategy.Auto
                },
        ) {
            val renderSnapshot = remember(selectedShelf, visualMode, shelfScopedBooks, shelfCoverIds, shelfSeedColor) {
                ShelfHeaderRenderSnapshot(
                    selectedShelf = selectedShelf,
                    visualMode = visualMode,
                    books = shelfScopedBooks,
                    coverBookIds = shelfCoverIds,
                    seedColor = shelfSeedColor,
                )
            }
            AnimatedContent(
                targetState = renderSnapshot,
                contentKey = { "${it.selectedShelf}|${it.visualMode}" },
                transitionSpec = {
                    fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(180, easing = FastOutSlowInEasing))
                },
                label = "shelfAdaptiveHeaderModeSwitch",
                modifier = Modifier.fillMaxSize(),
            ) { snap ->
                val isActiveSnap = snap.selectedShelf == selectedShelf && snap.visualMode == visualMode
                val activeBooks = if (isActiveSnap) shelfScopedBooks else snap.books
                val activeCoverIds = if (isActiveSnap) shelfCoverIds else snap.coverBookIds
                val activeSeedColor = if (isActiveSnap) shelfSeedColor else snap.seedColor
                when (snap.visualMode) {
                    ShelfHeaderVisualMode.CoverWaterfall -> {
                        ShelfTiltedCoverWaterfallWithDiagonalWipe(
                            shelfKey = snap.selectedShelf,
                            shelfScopedBooks = activeBooks,
                            coverBookIds = activeCoverIds,
                            palette = palette,
                            washSeedColor = activeSeedColor,
                            filterMode = filterMode,
                            isGradientMapMode = isGradientMapMode,
                            canvasBackgroundColor = canvasBackgroundColor,
                            convertToSimplified = convertT2S,
                            isRobolectric = isRobolectric,
                            flowTimeProvider = { shelfFlowSecondsState.floatValue },
                            onWipeFrameBucket = onFlowBucketChanged,
                        )
                    }

                    ShelfHeaderVisualMode.TypographicWaterfall -> {
                        ShelfTiltedTypographicWaterfallCanvas(
                            books = activeBooks,
                            isLight = isLight,
                            convertToSimplified = convertT2S,
                            flowTimeProvider = { shelfFlowSecondsState.floatValue },
                        )
                    }

                    ShelfHeaderVisualMode.FewBooksShowcase -> {
                        ShelfFewBooksBreathingWaterfallCanvas(
                            books = activeBooks.take(3),
                            palette = palette,
                            washSeedColor = activeSeedColor,
                            filterMode = filterMode,
                            isGradientMapMode = isGradientMapMode,
                            canvasBackgroundColor = canvasBackgroundColor,
                            convertToSimplified = convertT2S,
                            isRobolectric = isRobolectric,
                            flowTimeProvider = { shelfFlowSecondsState.floatValue },
                        )
                    }

                    ShelfHeaderVisualMode.Empty -> {
                        ShelfEmptyHalftonePaperHeader(
                            isLight = isLight,
                        )
                    }
                }
            }

            if (!useAgslProgressiveFeather) {
                ShelfHeaderFallbackBottomFeather(
                    canvasBackgroundColor = canvasBackgroundColor,
                    featherHeight = featherSpanDp,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // Layer 2: 1:1 ReadingNow aurora wave dissolve curtain (`auroraWave` or `prismCloud`),
        // dissolving the softly-defocused waterfall monotonically through airy sunlit `dissolveBridge`
        // pastel mist into pure `#FFFFFF` / `#000000` canvas well above Row 1 book covers.
        if (auroraWaveDissolveState != null) {
            val (waveShader, waveBrush) = auroraWaveDissolveState
            val cBridge = shelfWash.dissolveBridge
            val cFloor = canvasBackgroundColor
            val cWarm = remember(shelfWash.auroraOrb2, isLight, cFloor) {
                if (isLight) {
                    androidx.compose.ui.graphics.lerp(Color.White, shelfWash.auroraOrb2, 0.36f)
                } else {
                    androidx.compose.ui.graphics.lerp(cFloor, shelfWash.auroraOrb2, 0.72f)
                }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height
                val w = size.width
                if (w > 1f && h > 1f) {
                    val centerPx = straddleCenterDp.toPx()
                    val baseEndY = (centerPx + 42.dp.toPx()).coerceIn(centerPx + 24.dp.toPx(), (h - 18.dp.toPx()).coerceAtLeast(centerPx + 24.dp.toPx()))
                    val waveAmp = 17.dp.toPx().coerceAtMost((h - baseEndY - 1.dp.toPx()).coerceAtLeast(8.dp.toPx()))
                    val dissolveSpan = 88.dp.toPx()
                    val waveTop = (baseEndY - waveAmp - dissolveSpan - 2.dp.toPx()).coerceIn(0f, h)
                    val waveBottom = (baseEndY + waveAmp + 2.dp.toPx()).coerceIn(waveTop, h)
                    if (waveBottom > waveTop) {
                        waveShader.setFloatUniform("iRes", w, h)
                        waveShader.setFloatUniform("uTime", shelfFlowSecondsState.floatValue)
                        waveShader.setFloatUniform("uBaseEndY", baseEndY)
                        waveShader.setFloatUniform("uWaveAmp", waveAmp)
                        waveShader.setFloatUniform("uDissolveSpan", dissolveSpan)
                        waveShader.setFloatUniform("cBridge", cBridge.red, cBridge.green, cBridge.blue)
                        waveShader.setFloatUniform("cWarm", cWarm.red, cWarm.green, cWarm.blue)
                        waveShader.setFloatUniform("cFloor", cFloor.red, cFloor.green, cFloor.blue)
                        waveShader.setFloatUniform("uIsDark", if (isLight) 0f else 1f)
                        drawRect(
                            brush = waveBrush,
                            topLeft = Offset(0f, waveTop),
                            size = Size(w, waveBottom - waveTop),
                        )
                    }
                    if (h > waveBottom) {
                        drawRect(
                            color = cFloor,
                            topLeft = Offset(0f, waveBottom),
                            size = Size(w, h - waveBottom),
                        )
                    }
                }
            }
        } else if (shelfPrismCloudBrushes != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height
                val w = size.width
                if (w > 1f && h > 1f) {
                    val tSec = shelfFlowSecondsState.floatValue
                    val span = 1.70f
                    val x1Frac = (((0.22f + tSec * 0.042f) % span) + span) % span - 0.35f
                    val x2Frac = (((0.74f - tSec * 0.031f) % span) + span) % span - 0.35f
                    val x3Frac = (((0.48f + tSec * 0.024f) % span) + span) % span - 0.35f
                    val seamY = (straddleCenterDp.toPx() + 18.dp.toPx()).coerceIn(24.dp.toPx(), h - 18.dp.toPx())
                    val ry = (h - seamY).coerceIn(16.dp.toPx(), 26.dp.toPx())
                    val seamY2 = (seamY + 4.dp.toPx()).coerceAtMost(h - ry * 0.6f)
                    val seamY3 = (seamY - 3.dp.toPx()).coerceAtLeast(16.dp.toPx())
                    withTransform({
                        translate(left = w * x1Frac, top = seamY)
                        scale(scaleX = w * 0.46f, scaleY = ry, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = shelfPrismCloudBrushes[0], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x2Frac, top = seamY2)
                        scale(scaleX = w * 0.42f, scaleY = ry * 0.92f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = shelfPrismCloudBrushes[1], radius = 1f, center = Offset.Zero)
                    }
                    withTransform({
                        translate(left = w * x3Frac, top = seamY3)
                        scale(scaleX = w * 0.38f, scaleY = ry * 0.85f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = shelfPrismCloudBrushes[2], radius = 1f, center = Offset.Zero)
                    }
                }
            }
        }

        // Top status-bar scrim copied 1:1 from Tab 0 (`MainChromeAndDockHost`):
        // Light mode uses a whisper-thin wash-shadow gradient strictly behind status bar icons
        // (`topInset + 14.dp`, alpha 0.24f — zero white veil over the top capsules);
        // Dark mode uses the subtle top edge (`topInset + 22.dp`, alpha 0.72f).
        if (!(isLight && visualMode == ShelfHeaderVisualMode.Empty)) {
            val statusScrimColor = remember(isLight, palette.background, shelfSeedColor) {
                if (isLight) {
                    com.squartor.reader.ui.glass.computeLightColorWashPalette(shelfSeedColor).shadow
                } else {
                    androidx.compose.ui.graphics.lerp(palette.background, Color.White, 0.055f)
                }
            }
            val statusScrimPeak = if (isLight) 0.24f else 0.72f
            val statusScrimBrush = remember(statusScrimColor, statusScrimPeak) {
                Brush.verticalGradient(
                    0.00f to statusScrimColor.copy(alpha = statusScrimPeak),
                    0.45f to statusScrimColor.copy(alpha = statusScrimPeak * 0.36f),
                    1.00f to Color.Transparent,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + if (isLight) 14.dp else 22.dp)
                    .background(statusScrimBrush),
            )
        }
    }
}

internal const val SHELF_WATERFALL_DIAGONAL_WIPE_MS = 420
private const val SHELF_WATERFALL_TILT_TAN = 0.36397023f // tan(20°), aligned parallel to the -20° tilted cover columns
private val ShelfWaterfallDiagonalWipeEasing = CubicBezierEasing(0.28f, 0.84f, 0.32f, 1.0f)

/**
 * Pure geometry for the Reader-style diagonal color-uncover wipe parallel to the `-20°` cover columns:
 * returns `(seamTopX, seamBottomX)` sweeping from top-left to bottom-right across `[0..widthPx, 0..heightPx]`.
 * - At `progress = 0f`, the entire header lies to the right of the diagonal seam (100% OLD hue).
 * - At `progress = 1f`, the entire header lies to the left of the diagonal seam (100% NEW hue).
 */
internal fun computeShelfDiagonalWipeTopAndBottomX(
    progress: Float,
    widthPx: Float,
    heightPx: Float,
): Pair<Float, Float> {
    val safeW = widthPx.coerceAtLeast(0f)
    val safeH = heightPx.coerceAtLeast(0f)
    val p = progress.coerceIn(0f, 1f)
    val tiltDx = safeH * SHELF_WATERFALL_TILT_TAN
    val seamTopX = p * (safeW + tiltDx)
    val seamBottomX = seamTopX - tiltDx
    return seamTopX to seamBottomX
}

/**
 * Wraps [ShelfTiltedCoverWaterfallCanvas] with a Reader-style `-20°` diagonal color-uncover sweep
 * whenever the active shelf's waterfall accent hue changes (e.g. changing sort mode or filter tab):
 * both OLD and NEW colored waterfalls keep flowing live on the exact same `flowTimeProvider` so the
 * covers never freeze while the new hue glides diagonally across from top-left to bottom-right.
 */
@Composable
private fun ShelfTiltedCoverWaterfallWithDiagonalWipe(
    shelfKey: String,
    shelfScopedBooks: List<BookEntry>,
    coverBookIds: List<String>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
    onWipeFrameBucket: ((Int) -> Unit)? = null,
) {
    var displayedSeedColor by remember(shelfKey) { mutableStateOf(washSeedColor) }
    var previousSeedColor by remember(shelfKey) { mutableStateOf<Color?>(null) }
    val wipeProgress = remember(shelfKey) { Animatable(1f) }
    val oldClipPath = remember { Path() }

    LaunchedEffect(shelfKey, washSeedColor, isGradientMapMode, filterMode, palette.isLight) {
        if (washSeedColor == displayedSeedColor) return@LaunchedEffect
        if (isGradientMapMode && coverBookIds.isNotEmpty()) {
            CoverAssetCache.prewarmWaterfallGradientTiles(
                bookIds = coverBookIds,
                washSeedColor = washSeedColor,
                filterMode = filterMode,
                isLight = palette.isLight,
            )
        }
        if (isRobolectric) {
            previousSeedColor = null
            displayedSeedColor = washSeedColor
            wipeProgress.snapTo(1f)
            return@LaunchedEffect
        }
        previousSeedColor = displayedSeedColor
        displayedSeedColor = washSeedColor
        wipeProgress.snapTo(0f)
        try {
            wipeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SHELF_WATERFALL_DIAGONAL_WIPE_MS,
                    easing = ShelfWaterfallDiagonalWipeEasing,
                ),
            )
        } finally {
            if (wipeProgress.value >= 0.995f) {
                previousSeedColor = null
            }
        }
    }

    LaunchedEffect(wipeProgress, previousSeedColor, onWipeFrameBucket) {
        if (previousSeedColor == null || onWipeFrameBucket == null) return@LaunchedEffect
        snapshotFlow { (wipeProgress.value * 24f).toInt() }
            .distinctUntilChanged()
            .collect { step ->
                onWipeFrameBucket(10_000 + step)
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live NEW colored waterfall revealed cleanly on the left/top-left side of the diagonal seam
        ShelfTiltedCoverWaterfallCanvas(
            shelfScopedBooks = shelfScopedBooks,
            coverBookIds = coverBookIds,
            palette = palette,
            washSeedColor = displayedSeedColor,
            filterMode = filterMode,
            isGradientMapMode = isGradientMapMode,
            canvasBackgroundColor = canvasBackgroundColor,
            convertToSimplified = convertToSimplified,
            isRobolectric = isRobolectric,
            flowTimeProvider = flowTimeProvider,
        )

        // Live OLD colored waterfall clipped to the remaining right/bottom-right polygon during the 420ms sweep
        val oldSeed = previousSeedColor
        if (oldSeed != null && wipeProgress.value < 0.999f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val p = wipeProgress.value.coerceIn(0f, 1f)
                        if (p >= 0.999f) return@drawWithContent
                        if (p <= 0.001f) {
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val (seamTopX, seamBottomX) = computeShelfDiagonalWipeTopAndBottomX(
                            progress = p,
                            widthPx = size.width,
                            heightPx = size.height,
                        )
                        val rightEdge = size.width + 2f
                        oldClipPath.rewind()
                        oldClipPath.moveTo(seamTopX, -2f)
                        oldClipPath.lineTo(rightEdge, -2f)
                        oldClipPath.lineTo(rightEdge, size.height + 2f)
                        oldClipPath.lineTo(seamBottomX, size.height + 2f)
                        oldClipPath.close()
                        clipPath(oldClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                ShelfTiltedCoverWaterfallCanvas(
                    shelfScopedBooks = shelfScopedBooks,
                    coverBookIds = coverBookIds,
                    palette = palette,
                    washSeedColor = oldSeed,
                    filterMode = filterMode,
                    isGradientMapMode = isGradientMapMode,
                    canvasBackgroundColor = canvasBackgroundColor,
                    convertToSimplified = convertToSimplified,
                    isRobolectric = isRobolectric,
                    flowTimeProvider = flowTimeProvider,
                )
            }
        }
    }
}

/**
 * Flowing -20° tilted cover waterfall synchronized 1:1 with ReadingNow's active waterfall filter
 * (`duotone`, `tritone`, `tinted`, `split`, `cinema`, and Dark `obsidianSkylight` AGSL shader).
 */
@Composable
private fun ShelfTiltedCoverWaterfallCanvas(
    shelfScopedBooks: List<BookEntry>,
    coverBookIds: List<String>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
) {
    val isLight = palette.isLight
    val waterfallTick = CoverAssetCache.waterfallVersionTick
    val useAgslObsidianSkylight = !isRobolectric &&
        !isLight &&
        filterMode == LightWaterfallFilter.obsidianSkylight
    val obsidianEffectCache = remember { ShelfObsidianSkylightEffectCache() }
    val obsidianFloorColor = palette.unifiedDarkCanvas

    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val coverlessFallbackBooks = remember(shelfScopedBooks, coverBookIds) {
        if (coverBookIds.size >= 4) {
            emptyList()
        } else {
            val coveredSet = coverBookIds.toHashSet()
            shelfScopedBooks.filter { it.id !in coveredSet }.take(24)
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (!useAgslObsidianSkylight) {
                    renderEffect = null
                    return@graphicsLayer
                }
                val curW = size.width.roundToInt().coerceAtLeast(1)
                val curH = size.height.roundToInt().coerceAtLeast(1)
                val curLogicalH = (size.height * 2.0f).roundToInt().coerceAtLeast(curH)
                val curSeed = washSeedColor.toArgb()
                val curFloor = obsidianFloorColor.toArgb()
                val hit = obsidianEffectCache.effect != null &&
                    obsidianEffectCache.w == curW &&
                    obsidianEffectCache.logicalH == curLogicalH &&
                    obsidianEffectCache.seedArgb == curSeed &&
                    obsidianEffectCache.floorArgb == curFloor
                if (!hit) {
                    val (l0, c0, h0) = OklabSpace.colorToOklch(washSeedColor)
                    val isAchromatic = c0 < 0.025
                    val refinedHue = when {
                        isAchromatic -> 250.0
                        h0 in 82.0..118.0 && l0 >= 0.70 -> 72.0
                        h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
                        l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
                        else -> h0
                    }
                    val cScale = if (isAchromatic) 0.0 else 1.0
                    val rt = obsidianEffectCache.shader
                        ?: RuntimeShader(WATERFALL_OBSIDIAN_SKYLIGHT_AGSL).also {
                            obsidianEffectCache.shader = it
                        }
                    val cSkyLight = OklabSpace.oklchToColor(
                        0.80,
                        (c0 * 0.72).coerceIn(0.042, 0.098) * cScale,
                        refinedHue,
                    )
                    val cSkyVeil = OklabSpace.oklchToColor(
                        0.68,
                        (c0 * 0.66).coerceIn(0.036, 0.086) * cScale,
                        refinedHue,
                    )
                    rt.setFloatUniform("iRes", curW.toFloat(), curLogicalH.toFloat())
                    rt.setFloatUniform("uSkyLight", cSkyLight.red, cSkyLight.green, cSkyLight.blue)
                    rt.setFloatUniform("uSkyVeil", cSkyVeil.red, cSkyVeil.green, cSkyVeil.blue)
                    rt.setFloatUniform(
                        "uFloor",
                        obsidianFloorColor.red,
                        obsidianFloorColor.green,
                        obsidianFloorColor.blue,
                    )
                    obsidianEffectCache.effect = AndroidRenderEffect
                        .createRuntimeShaderEffect(rt, "img")
                        .asComposeRenderEffect()
                    obsidianEffectCache.w = curW
                    obsidianEffectCache.logicalH = curLogicalH
                    obsidianEffectCache.seedArgb = curSeed
                    obsidianEffectCache.floorArgb = curFloor
                }
                renderEffect = obsidianEffectCache.effect
            },
    ) {
        if (waterfallTick < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val flowSeconds = flowTimeProvider()

        if (coverBookIds.size >= 4) {
            // 1:1 ReadingNow flowing diagonal waterfall & active filter pipeline.
            // Pass logicalH = h * 2.0f so covers stay vivid down across the straddling capsule's
            // upper half while our 78dp AGSL progressive blur owns the seamless bottom dissolve.
            drawIntoCanvas { canvas ->
                CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                    canvas = canvas.nativeCanvas,
                    w = w,
                    h = h * 2.0f,
                    bookIds = coverBookIds,
                    flowTimeSeconds = flowSeconds,
                    isLight = isLight,
                    bgColor = canvasBackgroundColor,
                    skipFullClear = true,
                    washSeedColor = washSeedColor,
                    filterMode = filterMode,
                    useAgslGradientMap = isGradientMapMode,
                    skipScrimOverlay = true,
                    useAgslObsidianSkylight = useAgslObsidianSkylight,
                )
            }
            return@Canvas
        }

        // Mixed shelf (>= 4 books total, 1–3 with real covers + rest TXT): flow covers + Bunko tiles together
        drawRect(color = if (isLight) Color(0xFFFAF9F7) else Color(0xFF0A0A0E))
        val readyTiles = ArrayList<Bitmap>(coverBookIds.size + coverlessFallbackBooks.size)
        for (id in coverBookIds) {
            val tile = CoverAssetCache.getWaterfallSharpTile(id)
            if (tile != null && !tile.isRecycled) {
                readyTiles.add(tile)
            }
        }
        coverlessFallbackBooks.forEachIndexed { idx, book ->
            readyTiles.add(
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = idx % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                ),
            )
        }
        if (readyTiles.isEmpty()) {
            drawEmptyHalftoneDots(isLight = isLight)
            return@Canvas
        }
        drawIntoCanvas { canvas ->
            paint.colorFilter = null
            paint.alpha = if (isLight) 246 else 235
            drawTiltedWaterfallGrid(
                canvas = canvas.nativeCanvas,
                w = w,
                h = h,
                tiles = readyTiles,
                flowTimeSeconds = flowSeconds,
                paint = paint,
                dstRect = dstRect,
            )
        }
    }
}

/**
 * All-local-TXT / coverless shelf flowing tilted waterfall: populates the exact -20° tilted grid
 * with 3-tone Bunko typographic covers flowing continuously in alternating column directions.
 */
@Composable
private fun ShelfTiltedTypographicWaterfallCanvas(
    books: List<BookEntry>,
    isLight: Boolean,
    convertToSimplified: Boolean,
    flowTimeProvider: () -> Float,
) {
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val sampleBooks = remember(books) { books.take(36) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val flowSeconds = flowTimeProvider()

        drawRect(color = if (isLight) Color(0xFFF6F5F2) else Color(0xFF0A0A0E))
        if (sampleBooks.isEmpty()) return@Canvas

        val tiles = ArrayList<Bitmap>(sampleBooks.size)
        for (i in sampleBooks.indices) {
            tiles.add(
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = sampleBooks[i],
                    toneSlot = i % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                ),
            )
        }
        drawIntoCanvas { canvas ->
            paint.colorFilter = null
            paint.alpha = if (isLight) 248 else 240
            drawTiltedWaterfallGrid(
                canvas = canvas.nativeCanvas,
                w = w,
                h = h,
                tiles = tiles,
                flowTimeSeconds = flowSeconds,
                paint = paint,
                dstRect = dstRect,
                enforceAlternatingBunkoRhythm = true,
                booksForRhythm = sampleBooks,
                isLightForRhythm = isLight,
                convertToSimplified = convertToSimplified,
            )
        }
    }
}

/**
 * Shared flowing -20° tilted 4-column staggered cover waterfall renderer matching ReadingNow's
 * exact angle, velocity (`pitchY * 0.14f`), and bidirectional alternating columns (`+1.0x / -0.85x`).
 */
private fun drawTiltedWaterfallGrid(
    canvas: AndroidCanvas,
    w: Float,
    h: Float,
    tiles: List<Bitmap>,
    flowTimeSeconds: Float,
    paint: AndroidPaint,
    dstRect: AndroidRectF,
    enforceAlternatingBunkoRhythm: Boolean = false,
    booksForRhythm: List<BookEntry> = emptyList(),
    isLightForRhythm: Boolean = true,
    convertToSimplified: Boolean = false,
) {
    if (tiles.isEmpty()) return
    val saveCount = canvas.save()
    canvas.clipRect(0f, 0f, w, h)

    val pivotX = w * 0.50f
    val pivotY = h * 0.50f
    canvas.rotate(-20f, pivotX, pivotY)

    val cols = 4
    val gap = w * 0.032f
    val tileW = (w * 1.24f - gap * (cols - 1)) / cols
    val tileH = tileW * 1.42f
    val startX = pivotX - (cols * tileW + (cols - 1) * gap) * 0.5f
    val pitchY = (tileH + gap).coerceAtLeast(10f)
    val baseSpeedPxPerSec = pitchY * 0.14f
    val minVisibleDy = -h * 1.15f
    val maxVisibleDy = h * 1.15f
    val halfBound = 0.5f * (tileW + tileH)

    val useParityPools = tiles.size >= 4
    val evenPool = if (useParityPools) IntArray((tiles.size + 1) / 2) { it * 2 } else IntArray(0)
    val oddPool = if (useParityPools) IntArray(tiles.size / 2) { it * 2 + 1 } else IntArray(0)

    val colStart = -1
    val colEnd = cols
    var totalEvenCols = 0
    var totalOddCols = 0
    for (c in colStart..colEnd) {
        if ((c and 1) == 0) totalEvenCols++ else totalOddCols++
    }
    var seenEvenCols = 0
    var seenOddCols = 0

    for (col in colStart..colEnd) {
        val colX = startX + col * (tileW + gap)
        val tileCenterOffsetX = (colX + tileW * 0.5f) - pivotX
        val evenCol = (col and 1) == 0
        val dir = if (evenCol) 1f else -1f
        val speedMult = if (evenCol) 1.0f else 0.85f
        val colOffsetPx = col * pitchY * 0.37f
        val scrollPx = flowTimeSeconds * baseSpeedPxPerSec * speedMult * dir + colOffsetPx
        val parityOrder = if (evenCol) seenEvenCols++ else seenOddCols++
        val parityTotal = (if (evenCol) totalEvenCols else totalOddCols).coerceAtLeast(1)

        val minRow = floor((minVisibleDy - scrollPx) / pitchY).toInt() - 1
        val maxRow = ceil((maxVisibleDy - scrollPx) / pitchY).toInt() + 1

        for (row in minRow..maxRow) {
            val y = pivotY + row * pitchY + scrollPx
            if (y + tileH < pivotY + minVisibleDy || y > pivotY + maxVisibleDy) continue

            val tileCenterOffsetY = (y + tileH * 0.5f) - pivotY
            val screenCenterX = pivotX + tileCenterOffsetX * 0.9396926f + tileCenterOffsetY * 0.34202015f
            if (screenCenterX + halfBound < -tileW * 0.25f || screenCenterX - halfBound > w + tileW * 0.25f) continue
            val screenCenterY = pivotY + tileCenterOffsetX * (-0.34202015f) + tileCenterOffsetY * 0.9396926f
            if (screenCenterY + halfBound < -tileH * 0.25f || screenCenterY - halfBound > h + tileH * 0.25f) continue

            val idx = if (useParityPools) {
                val pool = if (evenCol) evenPool else oddPool
                val stagger = (pool.size * parityOrder) / parityTotal
                pool[Math.floorMod(row + stagger, pool.size)]
            } else {
                Math.floorMod(col * 2 + row, tiles.size)
            }
            val bmp = if (enforceAlternatingBunkoRhythm && booksForRhythm.isNotEmpty()) {
                val book = booksForRhythm[idx % booksForRhythm.size]
                val toneSlot = Math.floorMod(col + row * 2, 3)
                ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = toneSlot,
                    isLight = isLightForRhythm,
                    convertToSimplified = convertToSimplified,
                )
            } else {
                tiles[idx]
            }
            dstRect.set(colX, y, colX + tileW, y + tileH)
            canvas.drawBitmap(bmp, null, dstRect, paint)
        }
    }
    canvas.restoreToCount(saveCount)
}

/**
 * 1–3 books unified waterfall-style breathing header:
 * - Shares the exact same color-wash filter (`duotone` / `tritone` / `tinted` / `split` / `cinema` /
 *   Dark `obsidianSkylight` AGSL), `-20°` editorial tilt, and 76dp bottom progressive feathering as the
 *   regular waterfall — 100% visually unified with zero jarring mode switch.
 * - Enlarges the 1–3 book cover(s) cleanly and lets them breathe/sway organically in place without
 *   repeating the same cover into a tiled grid.
 */
@Composable
private fun ShelfFewBooksBreathingWaterfallCanvas(
    books: List<BookEntry>,
    palette: AppPalette,
    washSeedColor: Color,
    filterMode: LightWaterfallFilter,
    isGradientMapMode: Boolean,
    canvasBackgroundColor: Color,
    convertToSimplified: Boolean,
    isRobolectric: Boolean,
    flowTimeProvider: () -> Float,
) {
    val isLight = palette.isLight
    val waterfallTick = CoverAssetCache.waterfallVersionTick
    val useAgslObsidianSkylight = !isRobolectric &&
        !isLight &&
        filterMode == LightWaterfallFilter.obsidianSkylight
    val obsidianEffectCache = remember { ShelfObsidianSkylightEffectCache() }
    val obsidianFloorColor = palette.unifiedDarkCanvas
    val paint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    }
    val dstRect = remember { AndroidRectF() }
    val washPalette = remember(washSeedColor, isLight) {
        com.squartor.reader.ui.glass.computeWaterfallColorWashPalette(washSeedColor, isLight)
    }
    val lutEntry = remember(washSeedColor, filterMode, isLight, isGradientMapMode) {
        if (isGradientMapMode) {
            com.squartor.reader.ui.glass.AmbientWaterfallRenderer.resolveWaterfallGradientLutEntry(washSeedColor, filterMode, isLight)
        } else {
            null
        }
    }
    val stageColorFilter = remember(washSeedColor, filterMode, isLight, isGradientMapMode, useAgslObsidianSkylight) {
        if (!isGradientMapMode && !useAgslObsidianSkylight) {
            com.squartor.reader.ui.glass.AmbientWaterfallRenderer.resolveWaterfallColorFilter(washSeedColor, filterMode, isLight)
        } else {
            null
        }
    }
    val backdropColor = remember(lutEntry, washPalette, isLight, isGradientMapMode, canvasBackgroundColor) {
        when {
            lutEntry != null && isLight -> Color(lutEntry.neutralBgArgb)
            isGradientMapMode -> washPalette.backdropMid
            isLight -> Color.White
            else -> canvasBackgroundColor
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (!useAgslObsidianSkylight) {
                    renderEffect = null
                    return@graphicsLayer
                }
                val curW = size.width.roundToInt().coerceAtLeast(1)
                val curH = size.height.roundToInt().coerceAtLeast(1)
                val curLogicalH = (size.height * 2.0f).roundToInt().coerceAtLeast(curH)
                val curSeed = washSeedColor.toArgb()
                val curFloor = obsidianFloorColor.toArgb()
                val hit = obsidianEffectCache.effect != null &&
                    obsidianEffectCache.w == curW &&
                    obsidianEffectCache.logicalH == curLogicalH &&
                    obsidianEffectCache.seedArgb == curSeed &&
                    obsidianEffectCache.floorArgb == curFloor
                if (!hit) {
                    val (l0, c0, h0) = OklabSpace.colorToOklch(washSeedColor)
                    val isAchromatic = c0 < 0.025
                    val refinedHue = when {
                        isAchromatic -> 250.0
                        h0 in 82.0..118.0 && l0 >= 0.70 -> 72.0
                        h0 in 118.0..132.0 && l0 >= 0.80 -> (h0 + 12.0).coerceAtLeast(134.0)
                        l0 >= 0.76 && h0 in 315.0..352.0 -> 352.0
                        else -> h0
                    }
                    val cScale = if (isAchromatic) 0.0 else 1.0
                    val rt = obsidianEffectCache.shader
                        ?: RuntimeShader(WATERFALL_OBSIDIAN_SKYLIGHT_AGSL).also {
                            obsidianEffectCache.shader = it
                        }
                    val cSkyLight = OklabSpace.oklchToColor(0.80, (c0 * 0.72).coerceIn(0.042, 0.098) * cScale, refinedHue)
                    val cSkyVeil = OklabSpace.oklchToColor(0.68, (c0 * 0.66).coerceIn(0.036, 0.086) * cScale, refinedHue)
                    rt.setFloatUniform("iRes", curW.toFloat(), curLogicalH.toFloat())
                    rt.setFloatUniform("uSkyLight", cSkyLight.red, cSkyLight.green, cSkyLight.blue)
                    rt.setFloatUniform("uSkyVeil", cSkyVeil.red, cSkyVeil.green, cSkyVeil.blue)
                    rt.setFloatUniform("uFloor", obsidianFloorColor.red, obsidianFloorColor.green, obsidianFloorColor.blue)
                    obsidianEffectCache.effect = AndroidRenderEffect
                        .createRuntimeShaderEffect(rt, "img")
                        .asComposeRenderEffect()
                    obsidianEffectCache.w = curW
                    obsidianEffectCache.logicalH = curLogicalH
                    obsidianEffectCache.seedArgb = curSeed
                    obsidianEffectCache.floorArgb = curFloor
                }
                renderEffect = obsidianEffectCache.effect
            },
    ) {
        if (waterfallTick < 0) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        drawRect(color = backdropColor)
        if (books.isEmpty()) return@Canvas

        val t = flowTimeProvider()
        val tiles = ArrayList<Bitmap>(books.size)
        books.forEachIndexed { idx, book ->
            val rawSharp = if (!book.coverPath.isNullOrBlank()) {
                CoverAssetCache.getWaterfallSharpTile(book.id)?.takeIf { !it.isRecycled }
            } else {
                null
            }
            val tile = when {
                rawSharp != null && lutEntry != null -> {
                    com.squartor.reader.ui.glass.AmbientWaterfallRenderer.getOrBakeWaterfallGradientTile(book.id, rawSharp, lutEntry)
                }
                rawSharp != null -> rawSharp
                else -> ShelfTypographicCoverCache.getOrCreateTile(
                    book = book,
                    toneSlot = idx % 3,
                    isLight = isLight,
                    convertToSimplified = convertToSimplified,
                )
            }
            tiles.add(tile)
        }

        val count = tiles.size
        // Enlarged waterfall-style cover slots (widthFrac, cxFrac, cyFrac, phaseRad)
        val specs: Array<FloatArray> = when (count) {
            1 -> arrayOf(
                floatArrayOf(0.58f, 0.50f, 0.46f, 0.0f),
            )
            2 -> arrayOf(
                floatArrayOf(0.46f, 0.29f, 0.43f, 0.0f),
                floatArrayOf(0.46f, 0.72f, 0.50f, 2.15f),
            )
            else -> arrayOf(
                floatArrayOf(0.41f, 0.16f, 0.49f, 1.05f),
                floatArrayOf(0.41f, 0.84f, 0.49f, 3.15f),
                floatArrayOf(0.44f, 0.50f, 0.43f, 0.0f),
            )
        }
        val driftXPx = 6.dp.toPx()
        val driftYPx = 9.dp.toPx()
        paint.colorFilter = stageColorFilter
        paint.alpha = if (isLight) 244 else 236

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (i in 0 until minOf(count, specs.size)) {
                val bmp = tiles[i]
                if (bmp.isRecycled) continue
                val spec = specs[i]
                val phase = spec[3]
                val breathScale = 1.0f + 0.036f * kotlin.math.sin((t * 0.85f + phase).toDouble()).toFloat()
                val dx = driftXPx * kotlin.math.sin((t * 0.52f + phase).toDouble()).toFloat()
                val dy = driftYPx * kotlin.math.cos((t * 0.68f + phase * 0.7f).toDouble()).toFloat()
                val swayDeg = -20f + 1.55f * kotlin.math.sin((t * 0.46f + phase).toDouble()).toFloat()

                val tileW = w * spec[0] * breathScale
                val tileH = tileW * 1.42f
                val cx = w * spec[1] + dx
                val cy = h * spec[2] + dy

                val sc = native.save()
                native.rotate(swayDeg, cx, cy)
                dstRect.set(cx - tileW * 0.5f, cy - tileH * 0.5f, cx + tileW * 0.5f, cy + tileH * 0.5f)
                native.drawBitmap(bmp, null, dstRect, paint)
                native.restoreToCount(sc)
            }
        }
    }
}

/**
 * Empty shelf header (0 books): preserves identical header height to prevent any top-bar jump
 * across shelf switches, rendered with an ultra-subtle monochrome manga halftone dot paper grain.
 */
@Composable
private fun ShelfEmptyHalftonePaperHeader(
    isLight: Boolean,
) {
    val baseFill = if (isLight) Color(0xFFF8F7F4) else Color(0xFF0C0C11)
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(color = baseFill)
        drawEmptyHalftoneDots(isLight = isLight)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEmptyHalftoneDots(
    isLight: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 4f || h <= 4f) return
    val pitch = 10.dp.toPx().coerceAtLeast(12f)
    val radius = 1.05.dp.toPx().coerceAtLeast(1.4f)
    val dotBaseColor = if (isLight) Color.Black else Color.White
    val maxAlpha = if (isLight) 0.055f else 0.060f

    var row = 0
    var y = pitch * 0.5f
    while (y < h) {
        val vFrac = (y / h).coerceIn(0f, 1f)
        val rowAlpha = maxAlpha * (1f - vFrac * 0.72f).coerceIn(0f, 1f)
        if (rowAlpha > 0.004f) {
            val color = dotBaseColor.copy(alpha = rowAlpha)
            val xOffset = if ((row and 1) == 1) pitch * 0.5f else 0f
            var x = xOffset + pitch * 0.25f
            while (x < w) {
                drawCircle(color = color, radius = radius, center = Offset(x, y))
                x += pitch
            }
        }
        y += pitch
        row++
    }
}

/**
 * Dithered 8-stop S-curve fallback feathering for API < 33, power-save mode, or Robolectric.
 */
@Composable
private fun ShelfHeaderFallbackBottomFeather(
    canvasBackgroundColor: Color,
    featherHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val paintCache = remember {
        object {
            var color: Color = Color.Unspecified
            var hPx: Float = -1f
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.DITHER_FLAG).apply {
                isDither = true
                style = AndroidPaint.Style.FILL
            }
            val positions = floatArrayOf(0.00f, 0.16f, 0.32f, 0.48f, 0.64f, 0.78f, 0.90f, 1.00f)
            val weights = floatArrayOf(0.00f, 0.05f, 0.18f, 0.40f, 0.66f, 0.86f, 0.97f, 1.00f)
            val colors = IntArray(8)
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(featherHeight)
            .drawBehind {
                if (size.height <= 1f) return@drawBehind
                if (paintCache.paint.shader == null ||
                    paintCache.color != canvasBackgroundColor ||
                    abs(paintCache.hPx - size.height) >= 0.5f
                ) {
                    for (i in paintCache.colors.indices) {
                        paintCache.colors[i] = canvasBackgroundColor.copy(alpha = paintCache.weights[i]).toArgb()
                    }
                    paintCache.paint.shader = AndroidLinearGradient(
                        0f, 0f, 0f, size.height,
                        paintCache.colors,
                        paintCache.positions,
                        AndroidShader.TileMode.CLAMP,
                    )
                    paintCache.color = canvasBackgroundColor
                    paintCache.hPx = size.height
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paintCache.paint)
                }
            },
    )
}
