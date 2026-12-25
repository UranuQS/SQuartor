package com.squartor.reader

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import kotlin.math.roundToInt

internal object HeroMotionSpec {
    const val DAMPING_CRITICAL = 0.96f

    const val OPEN_X_STIFFNESS = 230f
    const val OPEN_X_INITIAL_VELOCITY = 0.6f

    const val OPEN_Y_STIFFNESS = 230f
    const val OPEN_Y_INITIAL_VELOCITY = 0.6f

    const val OPEN_BACKDROP_STIFFNESS = 230f
    const val OPEN_BACKDROP_INITIAL_VELOCITY = 0.6f

    const val CLOSE_X_STIFFNESS = 280f
    const val CLOSE_X_INITIAL_VELOCITY = -0.8f

    const val CLOSE_Y_STIFFNESS = 280f
    const val CLOSE_Y_INITIAL_VELOCITY = -0.8f

    const val CLOSE_BACKDROP_STIFFNESS = 280f
    const val CLOSE_BACKDROP_INITIAL_VELOCITY = -0.8f

    const val SERIES_ACCEL_CLOSE_STIFFNESS = 680f

    const val AXIS_VISIBILITY_THRESHOLD = 0.002f
    const val CLOSE_COVER_AXIS_VISIBILITY_THRESHOLD = 0.0005f
    const val BACKDROP_VISIBILITY_THRESHOLD = 0.002f
    const val FULLY_EXPANDED_THRESHOLD = 0.998f
    const val LOGICAL_UNFREEZE_THRESHOLD = 0.008f

    const val MISCLICK_DWELL_THRESHOLD_MS = 3_000L
    const val DEFERRED_REORDER_IDLE_MS = 400L
    const val MAX_RETIRING_HERO_FLIGHTS = 2

    const val BACKDROP_MAX_BLUR_DP = 22f

    const val OPEN_MOUNT_READER_DELAY_MS = 24L
    const val REVEAL_BURST_HOLD_MS = 28L
    const val REVEAL_READY_TIMEOUT_MS = 5000L
    const val REVEAL_FADE_DURATION_MS = 180
    const val CLOSE_REVEAL_DELAY_MS = 0L
    const val CLOSE_REVEAL_FADE_DURATION_MS = 115

    fun shouldCommitLastReadTimestamp(dwellMs: Long, pageTurns: Int): Boolean =
        pageTurns >= 1 || dwellMs >= MISCLICK_DWELL_THRESHOLD_MS

    fun computeRetiringTabSlideOffsetPx(
        originTabIndex: Int,
        isTransitioning: Boolean,
        fromTab: Int,
        toTab: Int,
        progress: Float,
        screenWidthPx: Float,
    ): Float {
        if (!isTransitioning || fromTab == toTab || screenWidthPx <= 0f) return 0f
        val p = progress.coerceIn(0f, 1f)
        val dir = if (toTab > fromTab) 1f else -1f
        return when (originTabIndex) {
            fromTab -> -dir * screenWidthPx * p
            toTab -> dir * screenWidthPx * (1f - p)
            else -> if (originTabIndex < fromTab) -screenWidthPx else screenWidthPx
        }
    }

    fun <T> addWithMaxCap(
        list: MutableList<T>,
        item: T,
        maxCap: Int = MAX_RETIRING_HERO_FLIGHTS,
    ): List<T> {
        val safeCap = maxCap.coerceAtLeast(1)
        val evicted = mutableListOf<T>()
        while (list.size >= safeCap) {
            evicted.add(list.removeAt(0))
        }
        list.add(item)
        return evicted
    }

    fun resolveHeroStartCornerPx(
        slotKind: HeroLandingSlotKind,
        srcRect: Rect,
        density: Density,
    ): Float = with(density) {
        val dp = when (slotKind) {
            HeroLandingSlotKind.ShelfGrid3,
            HeroLandingSlotKind.RecentReadingGrid,
            HeroLandingSlotKind.ReadingNowRecent -> 10.dp
            HeroLandingSlotKind.RecentReadingList,
            HeroLandingSlotKind.UpdatesList -> 8.dp
            HeroLandingSlotKind.ShelfList,
            HeroLandingSlotKind.SeriesList -> 12.dp
            HeroLandingSlotKind.SeriesGrid -> if (srcRect.width.toDp().value >= 145f) 12.dp else 10.dp
            HeroLandingSlotKind.ReadingNowHero -> 13.dp
            HeroLandingSlotKind.ComicDetailCover -> 16.dp
            HeroLandingSlotKind.StatsPosterTile -> 0.dp
            HeroLandingSlotKind.AnnotationCard -> 18.dp
            HeroLandingSlotKind.Other -> {
                val wDp = srcRect.width.toDp().value
                (wDp * 0.112f).coerceIn(7f, 13f).dp
            }
        }
        dp.toPx()
    }
}

internal data class HeroCardBoundsSize(val width: Float, val height: Float)

internal data class HeroCoverTarget(
    val imageSrc: String,
    val rect: Rect,
    val cornerRadiusDp: Float = 10f,
)

internal fun computeFittedCoverRectInBox(
    boxLeft: Float,
    boxTop: Float,
    boxWidth: Float,
    boxHeight: Float,
    imageAspect: Float,
): Rect {
    val safeW = boxWidth.coerceAtLeast(1f)
    val safeH = boxHeight.coerceAtLeast(1f)
    val safeAspect = imageAspect.coerceIn(0.25f, 4.0f)
    val fittedW: Float
    val fittedH: Float
    if (safeW / safeH > safeAspect) {
        fittedH = safeH
        fittedW = safeH * safeAspect
    } else {
        fittedW = safeW
        fittedH = safeW / safeAspect
    }
    val left = boxLeft + (safeW - fittedW) * 0.5f
    val top = boxTop + (safeH - fittedH) * 0.5f
    return Rect(left, top, left + fittedW, top + fittedH)
}

internal fun lerpHeroRect(start: Rect, end: Rect, t: Float): Rect {
    val c = t.coerceIn(0f, 1f)
    return Rect(
        left = start.left + (end.left - start.left) * c,
        top = start.top + (end.top - start.top) * c,
        right = start.right + (end.right - start.right) * c,
        bottom = start.bottom + (end.bottom - start.bottom) * c,
    )
}

internal fun computeNonSeamlessCoverScale(
    fitScale: Float,
    cropScale: Float,
    @Suppress("UNUSED_PARAMETER") tAvg: Float,
    @Suppress("UNUSED_PARAMETER") closing: Boolean = false,
): Float {
    val safeFit = fitScale.coerceAtLeast(0.05f)
    // 非 seamless（正文页）开书与关书全程使用 Crop（铺满整张卡片），彻底杜绝封面上下/左右露出深色纸底黑边；
    // seamless 封面/单图扉页在 resolveCoverBoxState 中直接走 1:1 targetRect 轨，不受此影响。
    return maxOf(cropScale, safeFit)
}

/**
 * Visibility of the reader-paper backing inside the hero card.
 * - Opening: ramps to 1.0 over `0.0 -> 0.12` so solid reader paper is already in place before the
 *   non-seamless cover dissolves out (`0.22 -> 0.68`).
 * - Closing (seamless cover page): dissolves with `revealT` so the floating cover flies home without a
 *   lingering paper sheet around it.
 * - Closing (non-seamless text body): stays 1.0 across both text dissolve (`0.88 -> 0.48`) and cover
 *   return (`0.72 -> 0.36`), then fades cleanly out (`0.36 -> 0.12`) once the cover is 100% opaque.
 */
internal fun resolveHeroPaperVisibility(
    closing: Boolean,
    tAvg: Float,
    revealT: Float,
    isSeamless: Boolean = false,
): Float {
    val raw = when {
        !closing -> tAvg / 0.12f
        isSeamless -> revealT
        else -> (tAvg - NON_SEAMLESS_CLOSE_PAPER_FADE_END) /
            (NON_SEAMLESS_CLOSE_PAPER_FADE_START - NON_SEAMLESS_CLOSE_PAPER_FADE_END)
    }
    return heroSmoothstep01(raw)
}

internal const val NON_SEAMLESS_OPEN_COVER_FADE_START = 0.22f
internal const val NON_SEAMLESS_OPEN_COVER_FADE_END = 0.68f
internal const val NON_SEAMLESS_CLOSE_TEXT_FADE_START = 0.88f
internal const val NON_SEAMLESS_CLOSE_TEXT_FADE_END = 0.48f
internal const val NON_SEAMLESS_CLOSE_COVER_FADE_START = 0.72f
internal const val NON_SEAMLESS_CLOSE_COVER_FADE_END = 0.36f
internal const val NON_SEAMLESS_CLOSE_PAPER_FADE_START = 0.36f
internal const val NON_SEAMLESS_CLOSE_PAPER_FADE_END = 0.12f

internal const val HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER = 1.65f

private fun heroSmoothstep01(value: Float): Float {
    val c = value.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Non-seamless (text body) Hero cover alpha:
 * - Open (`tAvg: 0 -> 1`): stays 1.0 on launch, then ALWAYS dissolves smoothly out into clean reader
 *   paper over `0.22 -> 0.68` regardless of whether cold EPUB text layout has finished yet.
 * - Close (`tAvg: 1 -> 0`): stays 0.0 while the card is near full-screen, then fades back in over
 *   `0.72 -> 0.36` so it overlaps cleanly with text dissolve (`0.88 -> 0.48`) with zero empty-paper
 *   dip and zero giant full-screen cropped cover flash.
 */
internal fun computeNonSeamlessHeroCoverAlpha(
    closing: Boolean,
    tAvg: Float,
): Float {
    val t = tAvg.coerceIn(0f, 1f)
    return if (!closing) {
        1f - heroSmoothstep01(
            (t - NON_SEAMLESS_OPEN_COVER_FADE_START) /
                (NON_SEAMLESS_OPEN_COVER_FADE_END - NON_SEAMLESS_OPEN_COVER_FADE_START),
        )
    } else {
        1f - heroSmoothstep01(
            (t - NON_SEAMLESS_CLOSE_COVER_FADE_END) /
                (NON_SEAMLESS_CLOSE_COVER_FADE_START - NON_SEAMLESS_CLOSE_COVER_FADE_END),
        )
    }
}

/**
 * Loading-aware non-seamless open cover alpha:
 * - While heavy book pagination/decoding is still pending (`revealT == 0f`), keeps the enlarged centered
 *   showcase cover calmly visible (`1f`) over reader paper instead of vanishing into a blank void.
 * - The moment content is ready and `revealT` ramps `0 -> 1`, smoothly crossfades the cover out (`1 -> 0`)
 *   in exact lockstep with the emerging reading page.
 */
internal fun computeNonSeamlessLoadingAwareCoverAlpha(
    closing: Boolean,
    tAvg: Float,
    revealT: Float,
): Float {
    if (closing) return computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = tAvg)
    return (1f - heroSmoothstep01(revealT.coerceIn(0f, 1f))).coerceIn(0f, 1f)
}

/**
 * Non-seamless (text body) Reader content alpha:
 * - Open: fades smoothly onto clean reader paper via `revealT` once pagination/layout is ready.
 * - Close (`tAvg: 1 -> 0`): dissolves cleanly out over `0.88 -> 0.48` (scaled by `revealT` captured at
 *   close entry so interrupting a cold open never flashes unready content).
 */
internal fun computeNonSeamlessReaderContentAlpha(
    closing: Boolean,
    tAvg: Float,
    revealT: Float,
): Float {
    val r = heroSmoothstep01(revealT)
    if (!closing) return r
    val t = tAvg.coerceIn(0f, 1f)
    val closeT = heroSmoothstep01(
        (t - NON_SEAMLESS_CLOSE_TEXT_FADE_END) /
            (NON_SEAMLESS_CLOSE_TEXT_FADE_START - NON_SEAMLESS_CLOSE_TEXT_FADE_END),
    )
    return closeT * r
}

/** Continuous replacement for the old `elevation >= 0.3px` hard on/off alpha threshold of the hero shadow layer. */
internal fun resolveHeroShadowVisibility(elevationPx: Float): Float =
    (elevationPx / 3f).coerceIn(0f, 1f)

internal fun computeUniformCoverScaleForRect(
    rectW: Float,
    rectH: Float,
    baseW: Float,
    baseH: Float,
): Float {
    val sx = rectW.coerceAtLeast(1f) / baseW.coerceAtLeast(1f)
    val sy = rectH.coerceAtLeast(1f) / baseH.coerceAtLeast(1f)
    return maxOf(sx, sy).coerceAtLeast(0.05f)
}

internal fun computeHeroCardSize(
    startW: Float,
    startH: Float,
    screenW: Float,
    screenH: Float,
    tx: Float,
    ty: Float,
): HeroCardBoundsSize {
    val clampedTx = tx.coerceIn(0f, 1f)
    val clampedTy = ty.coerceIn(0f, 1f)
    val safeStartW = startW.coerceAtLeast(1f)
    val safeStartH = startH.coerceAtLeast(1f)
    val safeScreenW = screenW.coerceAtLeast(1f)
    val safeScreenH = screenH.coerceAtLeast(1f)
    val curW = (safeStartW + (safeScreenW - safeStartW) * clampedTx).coerceAtLeast(1f)
    val curH = (safeStartH + (safeScreenH - safeStartH) * clampedTy).coerceAtLeast(1f)
    return HeroCardBoundsSize(width = curW, height = curH)
}

internal data class HeroSlotShadowConfig(
    val elevationDp: Float,
    val tint: Color,
)

internal fun resolveHeroSlotShadowConfig(
    slotKind: HeroLandingSlotKind,
    isLight: Boolean,
    @Suppress("UNUSED_PARAMETER") readingNowAmbientColor: Color,
): HeroSlotShadowConfig {
    return when (slotKind) {
        // Pure neutral physical cover shadow (zero colored ambient halo) shared 1:1 between
        // resting covers and MainHeroTransitions [0.8].
        HeroLandingSlotKind.ReadingNowHero -> HeroSlotShadowConfig(
            elevationDp = if (isLight) 11f else 15f,
            tint = if (isLight) {
                Color.Black.copy(alpha = 0.28f)
            } else {
                Color.Black.copy(alpha = 0.62f)
            },
        )
        HeroLandingSlotKind.ComicDetailCover -> HeroSlotShadowConfig(
            elevationDp = if (isLight) 11f else 14f,
            tint = if (isLight) {
                Color.Black.copy(alpha = 0.22f)
            } else {
                Color.Black.copy(alpha = 0.54f)
            },
        )
        HeroLandingSlotKind.ShelfList,
        HeroLandingSlotKind.UpdatesList -> HeroSlotShadowConfig(
            elevationDp = if (isLight) 7f else 10f,
            tint = if (isLight) Color.Black.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.54f),
        )
        HeroLandingSlotKind.ShelfGrid3 -> HeroSlotShadowConfig(
            elevationDp = if (isLight) 6f else 9f,
            tint = if (isLight) Color.Black.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.50f),
        )
        HeroLandingSlotKind.SeriesGrid,
        HeroLandingSlotKind.SeriesList -> HeroSlotShadowConfig(
            elevationDp = 5f / HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER,
            tint = Color(0xFF0A0D18).copy(alpha = if (isLight) 0.075f else 0.24f),
        )
        HeroLandingSlotKind.StatsPosterTile,
        HeroLandingSlotKind.AnnotationCard,
        HeroLandingSlotKind.ReadingNowRecent,
        HeroLandingSlotKind.RecentReadingGrid,
        HeroLandingSlotKind.RecentReadingList,
        HeroLandingSlotKind.Other -> HeroSlotShadowConfig(
            elevationDp = 0f,
            tint = Color.Transparent,
        )
    }
}

/**
 * Single canonical prebaked outer shadow renderer shared by resting Hero covers (`ReadingNowScreen`)
 * and flying Hero transitions (`MainHeroTransitions` [0.8]).
 * Note: `PrebakedOuterShadow.draw` already multiplies `tint.alpha * alpha`, so pass `alpha = 1f`
 * at rest without double-attenuating `tint.alpha`.
 */
internal fun drawHeroSlotPrebakedShadow(
    scope: DrawScope,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    elevationPx: Float,
    tint: Color,
    alpha: Float,
    cornerRadiusPx: Float,
) {
    if (elevationPx <= 0.1f || alpha <= 0.003f) return
    PrebakedOuterShadow.draw(
        scope = scope,
        left = left,
        top = top,
        width = width,
        height = height,
        spreadPx = elevationPx * HERO_PREBAKED_SHADOW_SPREAD_MULTIPLIER,
        tint = tint,
        alpha = alpha,
        cornerRadiusPx = cornerRadiusPx,
    )
}

internal object HeroSeriesModalEdgeFadeHolder {
    @Volatile
    var topEnabled: Boolean = false

    @Volatile
    var topStartPx: Float = 0f

    @Volatile
    var topEndPx: Float = 0f

    @Volatile
    var bottomEnabled: Boolean = false

    @Volatile
    var bottomSpanPx: Float = 0f

    @Volatile
    var bottomInsetPx: Float = 0f

    @Volatile
    var maxBlurPx: Float = 0f
}

/**
 * 预烘焙纯外缘柔和投影九宫格（128×128 单张 ARGB_8888 纹理，内部圆角区域经 PorterDuff.Mode.CLEAR 100% 挖空）。
 *
 * - 零 RenderThread 3D 阴影网格剖分（彻底取代动态 Outline + shadowElevation）；
 * - 内部完全透明，绝不暗化半透明卡片或漏出黑底；
 * - 逐帧仅绘制 8 块外缘/四角贴图（跳过中心空区），单帧零堆分配；
 * - 供 Hero [0.8] 与 Phase 2 系列 `hull(T)` 共用。
 */
internal object PrebakedOuterShadow {
    internal const val OUTER_PAD = 36
    internal const val INNER_R = 16
    private const val PILL_NORM_INNER_R = 48
    private const val MID_SPAN = 16
    private const val BLUR_RADIUS = 16f
    private const val DROP_BIAS_Y = 3.5f

    private class BakedPatch(
        val outerPad: Int,
        val innerR: Int,
        val bitmap: ImageBitmap,
    ) {
        val slice: Int = outerPad + innerR
        val bmpSize: Int = slice * 2 + MID_SPAN
        val farSlice: Int = bmpSize - slice
        val innerEnd: Int = bmpSize - outerPad

        val srcTlOff = IntOffset(0, 0)
        val srcTrOff = IntOffset(farSlice, 0)
        val srcBlOff = IntOffset(0, farSlice)
        val srcBrOff = IntOffset(farSlice, farSlice)
        val srcCornerSize = IntSize(slice, slice)

        val srcTopOff = IntOffset(slice, 0)
        val srcBotOff = IntOffset(slice, innerEnd)
        val srcHorizSize = IntSize(MID_SPAN, outerPad)

        val srcLeftOff = IntOffset(0, slice)
        val srcRightOff = IntOffset(innerEnd, slice)
        val srcVertSize = IntSize(outerPad, MID_SPAN)
    }

    private val BLACK_TINT = ColorFilter.tint(Color.Black)

    // Quantized (outerPad, innerR) buckets: handles sharp cards, 12dp book covers, 28dp sheets,
    // AND high-ratio pills/circles (e.g. 25dp pill with 6dp spread = 4.17:1) with exact circular geometry.
    private val patchCache = java.util.concurrent.ConcurrentHashMap<Int, BakedPatch>()

    // Reusable per-thread clip path for exact ClipOp.Difference inner cutout (zero per-frame heap allocation).
    private val clipPathLocal = ThreadLocal.withInitial { Path() }

    @Volatile
    private var lastTintRgb: Color = Color.Black

    @Volatile
    private var lastTintFilter: ColorFilter = BLACK_TINT

    internal fun resolveQuantizedPatchGeometry(
        spreadPx: Float,
        cornerRadiusPx: Float,
    ): Pair<Int, Int> {
        if (cornerRadiusPx < 0f || spreadPx <= 0.5f) {
            return OUTER_PAD to INNER_R
        }
        return if (cornerRadiusPx <= spreadPx) {
            val rawInnerR = (cornerRadiusPx / spreadPx) * OUTER_PAD.toFloat()
            val qInnerR = (((rawInnerR / 4f).roundToInt()) * 4).coerceIn(4, OUTER_PAD)
            OUTER_PAD to qInnerR
        } else {
            // Pill / circle regime (cornerRadiusPx > spreadPx): normalize innerR=48 and scale outerPad down
            // so corner-to-spread ratios up to 8:1 bake exact circular contours instead of clamping to square corners.
            val rawOuterPad = (spreadPx / cornerRadiusPx) * PILL_NORM_INNER_R.toFloat()
            val qOuterPad = (((rawOuterPad / 2f).roundToInt()) * 2).coerceIn(6, PILL_NORM_INNER_R)
            qOuterPad to PILL_NORM_INNER_R
        }
    }

    private fun getOrBakePatch(outerPad: Int, innerR: Int): BakedPatch {
        val key = (outerPad shl 8) or innerR
        patchCache[key]?.let { return it }
        synchronized(this) {
            patchCache[key]?.let { return it }
            val slice = outerPad + innerR
            val bmpSize = slice * 2 + MID_SPAN
            val innerEnd = bmpSize - outerPad
            val bmp = Bitmap.createBitmap(bmpSize, bmpSize, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bmp)
            val scaleFactor = outerPad.toFloat() / OUTER_PAD.toFloat()
            val blurRadius = (BLUR_RADIUS * scaleFactor).coerceAtLeast(2.0f)
            val dropBiasY = DROP_BIAS_Y * scaleFactor
            val blurPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = AndroidPaint.Style.FILL
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }
            val innerRect = RectF(
                outerPad.toFloat(),
                outerPad.toFloat(),
                innerEnd.toFloat(),
                innerEnd.toFloat(),
            )
            // 略微向下偏置绘制柔影（真实顶部光源），再按未偏置的精确内部圆角挖空，保证内框 100% 透明且底缘阴影更沉稳。
            val shiftedRect = RectF(
                innerRect.left,
                innerRect.top + dropBiasY,
                innerRect.right,
                innerRect.bottom + dropBiasY,
            )
            val rF = innerR.toFloat()
            canvas.drawRoundRect(shiftedRect, rF, rF, blurPaint)
            val clearPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }
            canvas.drawRoundRect(innerRect, rF, rF, clearPaint)
            return BakedPatch(outerPad = outerPad, innerR = innerR, bitmap = bmp.asImageBitmap()).also {
                patchCache[key] = it
            }
        }
    }

    fun getBitmap(): ImageBitmap = getOrBakePatch(OUTER_PAD, INNER_R).bitmap

    private fun resolveColorFilter(tintColor: Color): ColorFilter {
        val rgb = tintColor.copy(alpha = 1f)
        if (rgb == Color.Black) return BLACK_TINT
        if (rgb == lastTintRgb) return lastTintFilter
        return ColorFilter.tint(rgb).also {
            lastTintRgb = rgb
            lastTintFilter = it
        }
    }

    /**
     * 在 [DrawScope] 内沿目标圆角矩形外缘绘制 8 块预烘焙柔影贴图（跳过中心空区）。
     * 传入 [cornerRadiusPx] (>= 0) 时自动匹配最接近的圆角比例桶（含高圆角/全圆胶囊）并用 ClipOp.Difference 精确挖空目标圆角，
     * 彻底杜绝大圆角面板与胶囊按钮四角出现方形半透明外影残留。
     */
    fun draw(
        scope: DrawScope,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        spreadPx: Float,
        tint: Color,
        alpha: Float,
        cornerRadiusPx: Float = -1f,
        skipInnerClip: Boolean = false,
    ) {
        val drawAlpha = (tint.alpha * alpha).coerceIn(0f, 1f)
        if (drawAlpha <= 0.003f || spreadPx <= 0.5f || width <= 1f || height <= 1f) return
        val l = left.roundToInt()
        val t = top.roundToInt()
        val r = (left + width).roundToInt().coerceAtLeast(l + 1)
        val b = (top + height).roundToInt().coerceAtLeast(t + 1)
        val pad = spreadPx.roundToInt().coerceAtLeast(1)
        val wInt = r - l
        val hInt = b - t
        val maxCornerPx = minOf(width, height) * 0.5f
        val clampedCornerPx = if (cornerRadiusPx >= 0f) cornerRadiusPx.coerceIn(0f, maxCornerPx) else -1f

        val (qOuterPad, qInnerR) = resolveQuantizedPatchGeometry(spreadPx, clampedCornerPx)
        val patch = getOrBakePatch(qOuterPad, qInnerR)
        val inR = (pad * patch.innerR / patch.outerPad.toFloat()).roundToInt()
            .coerceIn(0, minOf(wInt / 2, hInt / 2))

        val lOut = l - pad
        val tOut = t - pad
        val rOut = r + pad
        val bOut = b + pad
        val lIn = l + inR
        val tIn = t + inR
        val rIn = r - inR
        val bIn = b - inR

        val bmp = patch.bitmap
        val cf = resolveColorFilter(tint)

        val cornerW = lIn - lOut
        val cornerH = tIn - tOut
        val midW = rIn - lIn
        val midH = bIn - tIn

        fun drawPatches() {
            if (cornerW > 0 && cornerH > 0) {
                val tlSize = IntSize(cornerW, cornerH)
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcTlOff,
                    srcSize = patch.srcCornerSize,
                    dstOffset = IntOffset(lOut, tOut),
                    dstSize = tlSize,
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcTrOff,
                    srcSize = patch.srcCornerSize,
                    dstOffset = IntOffset(rIn, tOut),
                    dstSize = IntSize(rOut - rIn, cornerH),
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcBlOff,
                    srcSize = patch.srcCornerSize,
                    dstOffset = IntOffset(lOut, bIn),
                    dstSize = IntSize(cornerW, bOut - bIn),
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcBrOff,
                    srcSize = patch.srcCornerSize,
                    dstOffset = IntOffset(rIn, bIn),
                    dstSize = IntSize(rOut - rIn, bOut - bIn),
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
            }
            if (midW > 0) {
                val hEdgeSize = IntSize(midW, pad)
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcTopOff,
                    srcSize = patch.srcHorizSize,
                    dstOffset = IntOffset(lIn, tOut),
                    dstSize = hEdgeSize,
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcBotOff,
                    srcSize = patch.srcHorizSize,
                    dstOffset = IntOffset(lIn, b),
                    dstSize = hEdgeSize,
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
            }
            if (midH > 0) {
                val vEdgeSize = IntSize(pad, midH)
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcLeftOff,
                    srcSize = patch.srcVertSize,
                    dstOffset = IntOffset(lOut, tIn),
                    dstSize = vEdgeSize,
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
                scope.drawImage(
                    image = bmp,
                    srcOffset = patch.srcRightOff,
                    srcSize = patch.srcVertSize,
                    dstOffset = IntOffset(r, tIn),
                    dstSize = vEdgeSize,
                    alpha = drawAlpha,
                    colorFilter = cf,
                )
            }
        }

        if (clampedCornerPx >= 0f && !skipInnerClip) {
            val clip = clipPathLocal.get() ?: Path().also { clipPathLocal.set(it) }
            clip.rewind()
            clip.addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = left + width,
                    bottom = top + height,
                    cornerRadius = CornerRadius(clampedCornerPx, clampedCornerPx),
                ),
            )
            scope.clipPath(path = clip, clipOp = ClipOp.Difference) {
                drawPatches()
            }
        } else {
            drawPatches()
        }
    }
}
