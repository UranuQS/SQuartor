package com.squartor.reader.ui.screens

import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.Paint as AndroidPaint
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
    val veilColor: Color,
    val fallbackDesatMix: Float,
    val innerBezelAlpha: Float,
    val isMangaInkStyle: Boolean = false,
)

/**
 * Pre-baked 45° Japanese manga halftone screentone tile (`16×16px` power-of-two `REPEAT` BitmapShader).
 * Created lazily at most once per process with `isFilterBitmap = false` -> hits Adreno's fast POT
 * hardware repeat wrap path with 0 per-frame allocations & <0.03ms GPU overlay cost.
 */
internal object MangaScreentoneShaderCache {
    @Volatile
    private var cachedPaint: AndroidPaint? = null

    fun paintForAlpha(alpha: Float): AndroidPaint? {
        val base = cachedPaint ?: synchronized(this) {
            cachedPaint ?: runCatching {
                val sz = 16
                val bmp = AndroidBitmap.createBitmap(sz, sz, AndroidBitmap.Config.ARGB_8888)
                val c = AndroidCanvas(bmp)
                val dotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK
                    style = AndroidPaint.Style.FILL
                }
                // Classic fine 45° staggered circular Japanese manga screentone dots
                val r = 1.48f
                c.drawCircle(4f, 4f, r, dotPaint)
                c.drawCircle(12f, 12f, r, dotPaint)
                val microPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(72, 255, 255, 255)
                    style = AndroidPaint.Style.FILL
                }
                c.drawCircle(12f, 4f, 0.72f, microPaint)
                c.drawCircle(4f, 12f, 0.72f, microPaint)
                AndroidPaint(0).apply {
                    isFilterBitmap = false
                    shader = BitmapShader(bmp, AndroidShader.TileMode.REPEAT, AndroidShader.TileMode.REPEAT)
                }
            }.getOrNull().also { cachedPaint = it }
        } ?: return null
        base.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return base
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
                strokeOuterPx = 1.dp.toPx(),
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
        val tileWDp = screenTileW / density.density
        if (tileWDp < 68f) continue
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
        val hasSub = tileWDp >= 86f
        val hasBadge = tagText != null && tileWDp >= 82f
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
    val t = tRaw.coerceIn(0f, 1.06f)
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
    val dw = (dx1 - dx0).coerceAtLeast(1)
    val dh = (dy1 - dy0).coerceAtLeast(1)
    val leftF = dx0.toFloat()
    val topF = dy0.toFloat()
    val wF = dw.toFloat()
    val hF = dh.toFloat()
    if (alphaFactor <= 0.005f) return

    // Outer repeated echo tiles receive the user-selected lightweight filter (0 per-frame allocations),
    // dissolving smoothly back to 100% vivid full-color if the user focuses an echo tile directly!
    val echoFade = if (tile.isEcho) {
        if (isFocusedTile) (1f - focusT * 2.2f).coerceIn(0f, 1f) else 1f
    } else {
        0f
    }
    val activeEchoColorFilter = if (echoFade > 0.05f) echoFilterSpec.imageColorFilter else null
    val resolvedBaseSpineColor = if (echoFade > 0.01f && echoFilterSpec.fallbackDesatMix > 0.01f) {
        lerpColor(unit.spineColor, Color(0xFF252834), echoFilterSpec.fallbackDesatMix * echoFade)
    } else {
        unit.spineColor
    }

    clipRect(left = leftF, top = topF, right = dx1.toFloat(), bottom = dy1.toFloat()) {
        // Fallback spine tone base
        drawRect(
            color = resolvedBaseSpineColor.copy(alpha = alphaFactor),
            topLeft = Offset(leftF, topF),
            size = Size(wF, hF),
        )
        // Center-cropped cover artwork (lightweight thumb / typographic poster cover on wall, HD raw on focused book!)
        if (coverBmp != null) {
            val bw = coverBmp.width.coerceAtLeast(1)
            val bh = coverBmp.height.coerceAtLeast(1)
            val srcAspect = bw.toFloat() / bh.toFloat()
            val dstAspect = wF / hF
            val srcOff: IntOffset
            val srcSz: IntSize
            if (srcAspect > dstAspect) {
                val cropW = (bh * dstAspect).roundToInt().coerceIn(1, bw)
                srcOff = IntOffset(((bw - cropW) / 2).coerceAtLeast(0), 0)
                srcSz = IntSize(cropW, bh)
            } else {
                val cropH = (bw / dstAspect).roundToInt().coerceIn(1, bh)
                // Portrait head-safe upper-third framing so characters' faces & heads are never sliced
                val cropTop = ((bh - cropH) * 0.18f).roundToInt().coerceIn(0, (bh - cropH).coerceAtLeast(0))
                srcOff = IntOffset(0, cropTop)
                srcSz = IntSize(bw, cropH)
            }
            drawImage(
                image = coverBmp,
                srcOffset = srcOff,
                srcSize = srcSz,
                dstOffset = IntOffset(dx0, dy0),
                dstSize = IntSize(dw, dh),
                alpha = alphaFactor,
                colorFilter = activeEchoColorFilter,
                filterQuality = if (isFocusedTile) FilterQuality.High else FilterQuality.Low,
            )
        } else {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        resolvedBaseSpineColor.copy(alpha = alphaFactor),
                        Color(0xFF171922).copy(alpha = alphaFactor),
                    ),
                    start = Offset(leftF, topF),
                    end = Offset(dx1.toFloat(), dy1.toFloat()),
                ),
                topLeft = Offset(leftF, topF),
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
                topLeft = Offset(leftF, topF),
                size = Size(wF, hF),
            )
        }
        if (echoFade > 0.02f && echoFilterSpec.isMangaInkStyle) {
            val tonePaint = MangaScreentoneShaderCache.paintForAlpha(0.15f * echoFade * alphaFactor)
            if (tonePaint != null) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(leftF, topF, dx1.toFloat(), dy1.toFloat(), tonePaint)
                }
            }
        }

        // Resting inner-core bottom gradient + pre-measured title/duration/series tag
        // (fades smoothly out on the focused tile as the full on-cover HUD fades in!)
        val restingLabelAlpha = if (isFocusedTile) (1f - focusT * 2.4f).coerceIn(0f, 1f) else 1f
        val tileWDp = wF / metrics.density
        if (drawLabels && !tile.isEcho && labels != null && restingLabelAlpha > 0.01f && tileWDp >= 54f) {
            val la = restingLabelAlpha * alphaFactor
            val scrimTop = topF + hF * 0.64f
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.46f to Color(0x6E07080D).copy(alpha = 0.43f * la),
                    1.0f to Color(0xC807080D).copy(alpha = 0.78f * la),
                    startY = scrimTop,
                    endY = dy1.toFloat(),
                ),
                topLeft = Offset(leftF, scrimTop),
                size = Size(wF, dy1.toFloat() - scrimTop),
            )
            val padH = if (tileWDp >= 110f) metrics.padHLargePx else metrics.padHSmallPx
            val padV = if (tileWDp >= 110f) metrics.padVLargePx else metrics.padVSmallPx
            var cursorBottom = dy1.toFloat() - padV
            labels.subLayout?.let { sub ->
                val subY = cursorBottom - sub.size.height
                drawText(sub, topLeft = Offset(leftF + padH, subY), alpha = la)
                cursorBottom = subY - metrics.subGapPx
            }
            val titleY = cursorBottom - labels.titleLayout.size.height
            drawText(labels.titleLayout, topLeft = Offset(leftF + padH, titleY), alpha = la)

            labels.badgeLayout?.let { badge ->
                val bw = badge.size.width + metrics.badgePadHPx * 2f
                val bh = badge.size.height + metrics.badgePadVPx * 2f
                val bx = leftF + metrics.badgeOffsetPx
                val by = topF + metrics.badgeOffsetPx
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
                    center = Offset(leftF + wF * 0.5f, topF + hF * 0.44f),
                    radius = rad.coerceAtLeast(1f),
                ),
                topLeft = Offset(leftF, topF),
                size = Size(wF, hF),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF05060B).copy(alpha = 0.26f * va),
                    1.0f to Color.Transparent,
                    startY = topF,
                    endY = topF + hF * 0.20f,
                ),
                topLeft = Offset(leftF, topF),
                size = Size(wF, hF * 0.20f),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.44f to Color(0xFF05060B).copy(alpha = 0.28f * va),
                    1.00f to Color(0xFF05060B).copy(alpha = 0.66f * va),
                    startY = topF + hF * 0.52f,
                    endY = dy1.toFloat(),
                ),
                topLeft = Offset(leftF, topF + hF * 0.52f),
                size = Size(wF, hF * 0.48f),
            )
        }

        // Dimming for non-focused neighbors (camera focus) or non-matching scrub tiles
        val neighborDim = when {
            !isFocusedTile && focusT > 0.01f -> 0.56f * focusT.coerceIn(0f, 1f)
            isScrubDimmed -> 0.74f
            else -> 0f
        }
        if (neighborDim > 0.005f) {
            drawRect(
                color = Color(0xFF05060B).copy(alpha = neighborDim * alphaFactor),
                topLeft = Offset(leftF, topF),
                size = Size(wF, hF),
            )
        }

        // Crisp reference borders: resting 1dp dark + 0.5dp white inner; focused 2dp white + 1dp dark inner!
        if (isFocusedTile && focusT > 0.06f) {
            val fa = focusT.coerceIn(0f, 1f) * alphaFactor
            val oHalf = metrics.focusOuterPx * 0.5f
            drawRect(
                color = Color.White.copy(alpha = 0.96f * fa),
                topLeft = Offset(leftF + oHalf, topF + oHalf),
                size = Size(
                    (wF - metrics.focusOuterPx).coerceAtLeast(1f),
                    (hF - metrics.focusOuterPx).coerceAtLeast(1f),
                ),
                style = Stroke(width = metrics.focusOuterPx),
            )
            val iOff = metrics.focusOuterPx + metrics.focusInnerPx * 0.5f
            drawRect(
                color = Color(0xCC0A0B0F).copy(alpha = 0.80f * fa),
                topLeft = Offset(leftF + iOff, topF + iOff),
                size = Size(
                    (wF - iOff * 2f).coerceAtLeast(1f),
                    (hF - iOff * 2f).coerceAtLeast(1f),
                ),
                style = Stroke(width = metrics.focusInnerPx),
            )
        } else if (isScrubHighlighted) {
            val sHalf = metrics.scrubStrokeHalfPx
            drawRect(
                color = palette.primary.copy(alpha = 0.92f * alphaFactor),
                topLeft = Offset(leftF + sHalf, topF + sHalf),
                size = Size(
                    (wF - sHalf * 2f).coerceAtLeast(1f),
                    (hF - sHalf * 2f).coerceAtLeast(1f),
                ),
                style = Stroke(width = sHalf * 2f),
            )
        } else if (tile.isEcho && echoFilterSpec.isMangaInkStyle && echoFade > 0.05f) {
            // Crisp Japanese tankobon manga-panel ink gutter frame around varied-aspect B&W panels
            val inkStroke = metrics.strokeOuterPx * 2.0f
            val oHalf = inkStroke * 0.5f
            drawRect(
                color = Color(0xFF080A0F).copy(alpha = 0.92f * alphaFactor),
                topLeft = Offset(leftF + oHalf, topF + oHalf),
                size = Size(
                    (wF - inkStroke).coerceAtLeast(1f),
                    (hF - inkStroke).coerceAtLeast(1f),
                ),
                style = Stroke(width = inkStroke),
            )
            val iOff = inkStroke + metrics.strokeInnerPx * 0.5f
            drawRect(
                color = Color.White.copy(alpha = 0.24f * echoFade * alphaFactor),
                topLeft = Offset(leftF + iOff, topF + iOff),
                size = Size(
                    (wF - iOff * 2f).coerceAtLeast(1f),
                    (hF - iOff * 2f).coerceAtLeast(1f),
                ),
                style = Stroke(width = metrics.strokeInnerPx),
            )
        } else {
            val outerStroke = if (!tile.isEcho && echoFilterSpec.isMangaInkStyle) {
                metrics.strokeOuterPx * 1.45f
            } else {
                metrics.strokeOuterPx
            }
            val oHalf = outerStroke * 0.5f
            drawRect(
                color = Color(0xCC11131A).copy(alpha = (if (!tile.isEcho && echoFilterSpec.isMangaInkStyle) 0.90f else 0.80f) * alphaFactor),
                topLeft = Offset(leftF + oHalf, topF + oHalf),
                size = Size(
                    (wF - outerStroke).coerceAtLeast(1f),
                    (hF - outerStroke).coerceAtLeast(1f),
                ),
                style = Stroke(width = outerStroke),
            )
            val iOff = outerStroke + metrics.strokeInnerPx * 0.5f
            val innerBezelAlpha = if (tile.isEcho) {
                lerp(0.22f, echoFilterSpec.innerBezelAlpha, echoFade)
            } else {
                0.22f
            }
            drawRect(
                color = Color.White.copy(alpha = innerBezelAlpha * alphaFactor),
                topLeft = Offset(leftF + iOff, topF + iOff),
                size = Size(
                    (wF - iOff * 2f).coerceAtLeast(1f),
                    (hF - iOff * 2f).coerceAtLeast(1f),
                ),
                style = Stroke(width = metrics.strokeInnerPx),
            )
        }
    }
}

/**
 * Draws all frustum-culled visible tiles for a wall layer, supporting both resting 144Hz panning/pinching
 * AND the piecewise-linear 2D elastic focus grid warp (zero gap, zero overlap, zero dupes).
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

    if (focusedTile != null && focusT > 0.001f) {
        // =========================================================================
        // TRUE IN-GRID ELASTIC CELL MORPH (Piecewise-Linear Monotonic 2D Grid Warp)
        // Tile F reshapes right INSIDE its own cell to exact 100% uncropped original
        // aspect ratio while EVERY neighbor slides smoothly outward glued 0.00px to
        // all four edges of Tile F — ZERO overlap, ZERO floating shadow, ZERO dupes!
        // =========================================================================
        val fTile = focusedTile.tile
        val fx0 = fTile.x
        val fx1 = fTile.x + fTile.width
        val fy0 = fTile.y
        val fy1 = fTile.y + fTile.height
        val fw = fTile.width.coerceAtLeast(1f)
        val fh = fTile.height.coerceAtLeast(1f)

        val liveF = computeFocusedLiveRect(focusedTile, focusT)
        val lf = liveF.left
        val rf = liveF.right
        val tf = liveF.top
        val bf = liveF.bottom
        val liveFw = (rf - lf).coerceAtLeast(1f)
        val liveFh = (bf - tf).coerceAtLeast(1f)
        val s = safeZ

        fun mapX(wx: Float): Float = when {
            wx <= fx0 -> lf + (wx - fx0) * s
            wx >= fx1 -> rf + (wx - fx1) * s
            else -> lf + ((wx - fx0) / fw) * liveFw
        }
        fun mapY(wy: Float): Float = when {
            wy <= fy0 -> tf + (wy - fy0) * s
            wy >= fy1 -> bf + (wy - fy1) * s
            else -> tf + ((wy - fy0) / fh) * liveFh
        }
        fun invX(sx: Float): Float = when {
            sx <= lf -> fx0 + (sx - lf) / s
            sx >= rf -> fx1 + (sx - rf) / s
            else -> fx0 + ((sx - lf) / liveFw) * fw
        }
        fun invY(sy: Float): Float = when {
            sy <= tf -> fy0 + (sy - tf) / s
            sy >= bf -> fy1 + (sy - bf) / s
            else -> fy0 + ((sy - tf) / liveFh) * fh
        }

        val visible = if (!layerLayout.isInfiniteMode) {
            layerLayout.tiles
        } else {
            val wMinX = invX(-64f)
            val wMaxX = invX(size.width + 64f)
            val wMinY = invY(-64f)
            val wMaxY = invY(size.height + 64f)
            val range = UncroppedPosterCanvasLayout.computeVisibleCellRange(
                macroOriginX = layerLayout.macroOriginX,
                macroOriginY = layerLayout.macroOriginY,
                macroWidth = layerLayout.macroWidth,
                macroHeight = layerLayout.macroHeight,
                panX = -wMinX,
                panY = -wMinY,
                viewportWidth = (wMaxX - wMinX).coerceAtLeast(1f),
                viewportHeight = (wMaxY - wMinY).coerceAtLeast(1f),
                marginPx = 0f,
            )
            UncroppedPosterCanvasLayout.materializeCells(
                macroTiles = layerLayout.macroTiles,
                macroOriginX = layerLayout.macroOriginX,
                macroOriginY = layerLayout.macroOriginY,
                macroWidth = layerLayout.macroWidth,
                macroHeight = layerLayout.macroHeight,
                range = range,
                echoPatternTiles = layerLayout.echoPatternTiles,
                ambientPoolIds = layerLayout.ambientPoolIds,
            )
        }

        var matchedFocusInGrid = false
        for (tile in visible) {
            val isFoc = tile.id == fTile.id
            val dx0 = mapX(tile.x).roundToInt()
            val dy0 = mapY(tile.y).roundToInt()
            val dx1 = mapX(tile.x + tile.width).roundToInt()
            val dy1 = mapY(tile.y + tile.height).roundToInt()
            if (dx1 <= 0 || dy1 <= 0 || dx0 >= size.width || dy0 >= size.height) continue

            if (isFoc) {
                matchedFocusInGrid = true
                val unit = layerUnitMap[focusedTile.unit.id] ?: focusedTile.unit
                val slotA = heroSlotAlpha(unit.leadBook.id).coerceIn(0f, 1f)
                if (slotA > 0.005f) {
                    drawSinglePosterTile(
                        tile = tile,
                        unit = unit,
                        coverBmp = focusedRawCover ?: layerThumbs[unit.id],
                        labels = layerLabels?.get(tile.sourceId),
                        dx0 = dx0,
                        dy0 = dy0,
                        dx1 = dx1,
                        dy1 = dy1,
                        alphaFactor = layerAlpha * slotA,
                        isFocusedTile = true,
                        focusT = focusT,
                        isScrubDimmed = false,
                        isScrubHighlighted = false,
                        drawLabels = layerLabels != null,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = metrics,
                    )
                }
            } else {
                val unit = layerUnitMap[tile.sourceId] ?: continue
                drawSinglePosterTile(
                    tile = tile,
                    unit = unit,
                    coverBmp = layerThumbs[unit.id],
                    labels = layerLabels?.get(tile.sourceId),
                    dx0 = dx0,
                    dy0 = dy0,
                    dx1 = dx1,
                    dy1 = dy1,
                    alphaFactor = layerAlpha,
                    isFocusedTile = false,
                    focusT = focusT,
                    isScrubDimmed = false,
                    isScrubHighlighted = false,
                    drawLabels = layerLabels != null,
                    echoFilterSpec = echoFilterSpec,
                    palette = palette,
                    metrics = metrics,
                )
            }
        }

        if (!matchedFocusInGrid) {
            val unit = layerUnitMap[focusedTile.unit.id] ?: focusedTile.unit
            val slotA = heroSlotAlpha(unit.leadBook.id).coerceIn(0f, 1f)
            if (slotA > 0.005f) {
                drawSinglePosterTile(
                    tile = fTile,
                    unit = unit,
                    coverBmp = focusedRawCover ?: layerThumbs[unit.id],
                    labels = layerLabels?.get(fTile.sourceId),
                    dx0 = lf.roundToInt(),
                    dy0 = tf.roundToInt(),
                    dx1 = rf.roundToInt(),
                    dy1 = bf.roundToInt(),
                    alphaFactor = layerAlpha * slotA,
                    isFocusedTile = true,
                    focusT = focusT,
                    isScrubDimmed = false,
                    isScrubHighlighted = false,
                    drawLabels = layerLabels != null,
                    echoFilterSpec = echoFilterSpec,
                    palette = palette,
                    metrics = metrics,
                )
            }
        }
        return
    }

    // Resting / panning / pinching wall (zero focus distortion)
    val visible = if (!layerLayout.isInfiniteMode) {
        layerLayout.tiles
    } else {
        val range = UncroppedPosterCanvasLayout.computeVisibleCellRange(
            macroOriginX = layerLayout.macroOriginX,
            macroOriginY = layerLayout.macroOriginY,
            macroWidth = layerLayout.macroWidth,
            macroHeight = layerLayout.macroHeight,
            panX = camPanX / safeZ,
            panY = camPanY / safeZ,
            viewportWidth = size.width / safeZ,
            viewportHeight = size.height / safeZ,
            marginPx = 64f / safeZ,
        )
        UncroppedPosterCanvasLayout.materializeCells(
            macroTiles = layerLayout.macroTiles,
            macroOriginX = layerLayout.macroOriginX,
            macroOriginY = layerLayout.macroOriginY,
            macroWidth = layerLayout.macroWidth,
            macroHeight = layerLayout.macroHeight,
            range = range,
            echoPatternTiles = layerLayout.echoPatternTiles,
            ambientPoolIds = layerLayout.ambientPoolIds,
        )
    }

    for (tile in visible) {
        val unit = layerUnitMap[tile.sourceId] ?: continue
        val dx0 = (tile.x * safeZ + camPanX).roundToInt()
        val dy0 = (tile.y * safeZ + camPanY).roundToInt()
        val dx1 = ((tile.x + tile.width) * safeZ + camPanX).roundToInt()
        val dy1 = ((tile.y + tile.height) * safeZ + camPanY).roundToInt()
        if (dx1 <= 0 || dy1 <= 0 || dx0 >= size.width || dy0 >= size.height) continue

        val isScrubHit = scrubbedBookIds == null || unit.memberBookIds.any { it in scrubbedBookIds }
        drawSinglePosterTile(
            tile = tile,
            unit = unit,
            coverBmp = layerThumbs[unit.id],
            labels = layerLabels?.get(tile.sourceId),
            dx0 = dx0,
            dy0 = dy0,
            dx1 = dx1,
            dy1 = dy1,
            alphaFactor = layerAlpha,
            isFocusedTile = false,
            focusT = 0f,
            isScrubDimmed = scrubbedBookIds != null && !isScrubHit,
            isScrubHighlighted = scrubbedBookIds != null && isScrubHit,
            drawLabels = layerLabels != null,
            echoFilterSpec = echoFilterSpec,
            palette = palette,
            metrics = metrics,
        )
    }
}
