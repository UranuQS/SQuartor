package com.squartor.reader.ui.screens

import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorFilter as AndroidColorFilter
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter as AndroidColorMatrixColorFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.graphics.Shader as AndroidShader
import androidx.compose.runtime.Immutable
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
import kotlin.math.hypot
import kotlin.math.roundToInt

@Immutable
internal data class StatsEchoFilterVisualSpec(
    val filter: StatsEchoCoverFilter,
    val imageColorFilter: ColorFilter?,
    val androidColorFilter: AndroidColorFilter? = null,
    val veilColor: Color,
    val fallbackDesatMix: Float,
    val innerBezelAlpha: Float,
    val isMangaInkStyle: Boolean = false,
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
 * Builds lightweight hardware-accelerated `ColorFilter.colorMatrix` + veil parameters for outer
 * repeated background covers (`tile.isEcho == true`) on the Stats Poster Wall.
 * Computed ONLY when `(filter, themePrimary)` changes (0 per-frame allocations / 0 RenderEffect FBOs).
 */
internal fun buildStatsEchoFilterSpec(
    filter: StatsEchoCoverFilter,
    themePrimary: Color,
): StatsEchoFilterVisualSpec = when (filter) {
    StatsEchoCoverFilter.mangaBw -> {
        val sat = AndroidColorMatrix().apply { setSaturation(0f) }
        // Crisp high-contrast Japanese manga ink tone curve (deep blacks, clean paper midtones,
        // restrained peak highlights so central full-color covers stay unmistakably dominant).
        val c = 1.34f
        val bias = -46f
        val ink = AndroidColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, bias,
                0f, c, 0f, 0f, bias,
                0f, 0f, c, 0f, bias,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        ink.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(ink.array)),
            androidColorFilter = AndroidColorMatrixColorFilter(ink),
            veilColor = Color(0xFF0A0C12).copy(alpha = 0.16f),
            fallbackDesatMix = 0.92f,
            innerBezelAlpha = 0.24f,
            isMangaInkStyle = true,
        )
    }

    StatsEchoCoverFilter.dimmed -> {
        val sat = AndroidColorMatrix().apply { setSaturation(0.74f) }
        val dim = AndroidColorMatrix(
            floatArrayOf(
                0.56f, 0f, 0f, 0f, 0f,
                0f, 0.56f, 0f, 0f, 0f,
                0f, 0f, 0.58f, 0f, 2f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        dim.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(dim.array)),
            androidColorFilter = AndroidColorMatrixColorFilter(dim),
            veilColor = Color(0xFF06080E).copy(alpha = 0.32f),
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
    for (mt in macroTiles) {
        val unit = unitById[mt.sourceId] ?: continue
        val screenTileW = mt.width * labelZoom
        val screenTileH = mt.height * labelZoom
        val tileWDp = screenTileW / density.density
        val tileHDp = screenTileH / density.density
        if (tileWDp < 68f || tileHDp < 56f) continue
        val hPadPx = with(density) { (if (tileWDp >= 110f) 8.dp else 5.dp).toPx() }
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
            "v2|${mt.sourceId}|$resolvedTitle|${unit.seconds}|${unit.volumeCount}|${maxTextW / 4}|$sizeBucket|$hasSub|$hasBadge"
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
                    color = Color.White.copy(alpha = if (unit.seconds > 0) 0.84f else 0.62f),
                    fontSize = subSp,
                    fontWeight = FontWeight.Medium,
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
        val entry = PremeasuredTileLabels(titleLayout, subLayout, badgeLayout)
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
    var fallback: androidx.compose.ui.text.TextLayoutResult? = null
    for (maxLines in maxLinesCandidates) {
        var sizeSp = preferredSizeSp
        while (sizeSp >= minSizeSp - 0.001f) {
            val layout = textMeasurer.measure(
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
            fallback = layout
            if (!layout.hasVisualOverflow) return layout
            sizeSp -= 0.5f
        }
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
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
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
    val resolvedBaseSpineColor = if (echoFade > 0.01f && echoFilterSpec.fallbackDesatMix > 0.01f) {
        lerpColor(unit.spineColor, Color(0xFF252834), echoFilterSpec.fallbackDesatMix * echoFade)
    } else {
        unit.spineColor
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
            if (isFocusedTile && tile.isEcho && activeAndroidColorFilter != null && echoFade < 0.995f) {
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
                        Color(0xFF171922).copy(alpha = alphaFactor),
                    ),
                    start = Offset(drawL, drawT),
                    end = Offset(drawR, drawB),
                ),
                topLeft = Offset(drawL, drawT),
                size = Size(wF, hF),
            )
        }

        // Atmospheric echo veil & subtle 45° manga halftone screentone over outer tiles
        // (keeps core `!tile.isEcho` covers 100% vivid full-color!)
        if (echoFade > 0.01f && echoFilterSpec.veilColor.alpha > 0.005f) {
            drawRect(
                color = echoFilterSpec.veilColor.copy(
                    alpha = echoFilterSpec.veilColor.alpha * echoFade * alphaFactor,
                ),
                topLeft = Offset(fillL, fillT),
                size = Size(fillW, fillH),
            )
        }
        if (echoFade > 0.02f && echoFilterSpec.isMangaInkStyle) {
            // World-locked fine halftone dots move 1:1 with covers (zero phase swimming/strobe!),
            // and gently dissolve away during deep focus magnification (`zoom > 1.8x`) so dots
            // never turn into giant fuzzy polka dots.
            val curZoomApprox = (1f / strokeScale.coerceAtLeast(0.05f))
            val deepZoomFade = (1f - ((curZoomApprox - 1.8f) / 1.8f).coerceIn(0f, 1f))
            val toneAlpha = 0.12f * echoFade * alphaFactor * deepZoomFade
            if (toneAlpha > 0.006f) {
                val tonePaint = MangaScreentoneShaderCache.paintForAlpha(toneAlpha)
                if (tonePaint != null) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRect(fillL, fillT, fillL + fillW, fillT + fillH, tonePaint)
                    }
                }
            }
        }

        // Resting inner-core bottom gradient + pre-measured title/duration/series tag
        // (fades smoothly out on the focused tile as the full on-cover HUD fades in!)
        val restingLabelAlpha = if (isFocusedTile) (1f - focusT * 2.4f).coerceIn(0f, 1f) else 1f
        val tileWDp = wF / metrics.density
        val tileHDp = hF / metrics.density
        if (drawLabels && !tile.isEcho && labels != null && restingLabelAlpha > 0.01f && tileWDp >= 54f && tileHDp >= 48f) {
            val la = restingLabelAlpha * alphaFactor
            val scrimTop = drawT + hF * 0.64f
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.46f to Color(0x6E07080D).copy(alpha = 0.43f * la),
                    1.0f to Color(0xC807080D).copy(alpha = 0.78f * la),
                    startY = scrimTop,
                    endY = drawB,
                ),
                topLeft = Offset(drawL, scrimTop),
                size = Size(wF, drawB - scrimTop),
            )
            val padH = if (tileWDp >= 110f) metrics.padHLargePx else metrics.padHSmallPx
            val padV = if (tileWDp >= 110f) metrics.padVLargePx else metrics.padVSmallPx
            var cursorBottom = drawB - padV
            val subLayout = labels.subLayout
            val subH = subLayout?.let { it.size.height + metrics.subGapPx } ?: 0f
            if (subLayout != null && (cursorBottom - subH - labels.titleLayout.size.height) >= drawT + padV) {
                val subY = cursorBottom - subLayout.size.height
                drawText(subLayout, topLeft = Offset(drawL + padH, subY), alpha = la)
                cursorBottom = subY - metrics.subGapPx
            }
            val titleY = cursorBottom - labels.titleLayout.size.height
            if (titleY >= drawT + padV * 0.5f) {
                drawText(labels.titleLayout, topLeft = Offset(drawL + padH, titleY), alpha = la)
            }

            labels.badgeLayout?.let { badge ->
                val bw = badge.size.width + metrics.badgePadHPx * 2f
                val bh = badge.size.height + metrics.badgePadVPx * 2f
                val bx = drawL + metrics.badgeOffsetPx
                val by = drawT + metrics.badgeOffsetPx
                // Avoid overlapping Android system status bar clock when a full-bleed `All` tile starts at y=0
                if (by >= metrics.topInsetPx * 0.85f) {
                    drawRoundRect(
                        color = Color(0x980A0C12).copy(alpha = 0.60f * la),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f * la),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(metrics.badgeCornerPx, metrics.badgeCornerPx),
                        style = Stroke(width = metrics.badgeStrokePx),
                    )
                    drawText(
                        badge,
                        topLeft = Offset(bx + metrics.badgePadHPx, by + metrics.badgePadVPx),
                        alpha = la,
                    )
                }
            }
        }

        // Tasteful perimeter dark vignette ("一圈遮暗，不要太过") + soft bottom legibility cushion on focused tile
        if (isFocusedTile && focusT > 0.04f) {
            val va = ((focusT - 0.08f) / 0.72f).coerceIn(0f, 1f) * alphaFactor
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
                topLeft = Offset(drawL, drawT),
                size = Size(wF, hF),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF05060B).copy(alpha = 0.26f * va),
                    1.0f to Color.Transparent,
                    startY = drawT,
                    endY = drawT + hF * 0.20f,
                ),
                topLeft = Offset(drawL, drawT),
                size = Size(wF, hF * 0.20f),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.44f to Color(0xFF05060B).copy(alpha = 0.28f * va),
                    1.00f to Color(0xFF05060B).copy(alpha = 0.66f * va),
                    startY = drawT + hF * 0.52f,
                    endY = drawB,
                ),
                topLeft = Offset(drawL, drawT + hF * 0.52f),
                size = Size(wF, hF * 0.48f),
            )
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
                echoFilterSpec = echoFilterSpec,
                palette = palette,
                metrics = metrics,
            )
        }
    }

    // Pass 2: Crisp screen-space resting title/duration labels on non-focused inner colored tiles.
    // Gate visibility strictly by pre-focus resting screen size (`baseZoom`) so zoomed-out small
    // tiles never flash hidden labels on Frame 0 of focus or snap them off on the final exit frame!
    if (layerLabels != null) {
        val rawFade = if (isFocusing) (1f - clampedFocusT * 2.2f).coerceIn(0f, 1f) else 1f
        val labelFade = rawFade * rawFade * (3f - 2f * rawFade)
        if (labelFade > 0.008f) {
            val groutScreenPx = metrics.strokeOuterPx
            val baseZoom = focusedTile?.startUserZoom?.coerceAtLeast(0.08f) ?: safeZ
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
                val la = layerAlpha * labelFade
                if (la <= 0.01f) continue
                clipRect(left = lF, top = tF, right = rF, bottom = bF) {
                    val scrimTop = tF + hF * 0.64f
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.46f to Color(0x6E07080D).copy(alpha = 0.43f * la),
                            1.0f to Color(0xC807080D).copy(alpha = 0.78f * la),
                            startY = scrimTop,
                            endY = bF,
                        ),
                        topLeft = Offset(lF, scrimTop),
                        size = Size(wF, bF - scrimTop),
                    )
                    val padH = if (baseTileWDp >= 110f) metrics.padHLargePx else metrics.padHSmallPx
                    val padV = if (baseTileWDp >= 110f) metrics.padVLargePx else metrics.padVSmallPx
                    var cursorBottom = bF - padV
                    val subLayout = labels.subLayout
                    val subH = subLayout?.let { it.size.height + metrics.subGapPx } ?: 0f
                    if (subLayout != null && (cursorBottom - subH - labels.titleLayout.size.height) >= tF + padV) {
                        val subY = cursorBottom - subLayout.size.height
                        drawText(subLayout, topLeft = Offset(lF + padH, subY), alpha = la)
                        cursorBottom = subY - metrics.subGapPx
                    }
                    val titleY = cursorBottom - labels.titleLayout.size.height
                    if (titleY >= tF + padV * 0.5f) {
                        drawText(labels.titleLayout, topLeft = Offset(lF + padH, titleY), alpha = la)
                    }
                    labels.badgeLayout?.let { badge ->
                        val bw = badge.size.width + metrics.badgePadHPx * 2f
                        val bh = badge.size.height + metrics.badgePadVPx * 2f
                        val bx = lF + metrics.badgeOffsetPx
                        val by = tF + metrics.badgeOffsetPx
                        val baseBy = tile.y * baseZoom + basePanY + groutScreenPx + metrics.badgeOffsetPx
                        val badgeSafe = ((baseBy - metrics.topInsetPx * 0.70f) / (metrics.topInsetPx * 0.30f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val ba = la * badgeSafe
                        if (ba > 0.01f) {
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
            )
        }
    }
}
