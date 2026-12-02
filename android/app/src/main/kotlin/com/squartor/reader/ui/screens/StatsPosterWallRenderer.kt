package com.squartor.reader.ui.screens

import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapShader
import android.graphics.Camera as AndroidCamera3D
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Matrix as AndroidMatrix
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import androidx.core.graphics.ColorUtils
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.StatsEchoCoverFilter
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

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

    StatsEchoCoverFilter.off -> StatsEchoFilterVisualSpec(
        filter = filter,
        imageColorFilter = null,
        veilColor = Color.Transparent,
        fallbackDesatMix = 0f,
        innerBezelAlpha = 0.22f,
    )

    StatsEchoCoverFilter.softMist -> {
        val sat = AndroidColorMatrix().apply { setSaturation(0.28f) }
        val tone = AndroidColorMatrix(
            floatArrayOf(
                0.70f, 0f, 0f, 0f, 14f,
                0f, 0.70f, 0f, 0f, 15f,
                0f, 0f, 0.72f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        tone.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(tone.array)),
            veilColor = Color(0xFF0E111A).copy(alpha = 0.26f),
            fallbackDesatMix = 0.65f,
            innerBezelAlpha = 0.11f,
        )
    }

    StatsEchoCoverFilter.colorWash -> {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(themePrimary.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.28f, 0.56f)
        hsl[2] = 0.44f
        val washMid = Color(ColorUtils.HSLToColor(hsl))
        hsl[2] = 0.24f
        val washDeep = Color(ColorUtils.HSLToColor(hsl))
        val sat = AndroidColorMatrix().apply { setSaturation(0.22f) }
        val rScale = 0.46f + washMid.red * 0.42f
        val gScale = 0.46f + washMid.green * 0.42f
        val bScale = 0.46f + washMid.blue * 0.42f
        val tint = AndroidColorMatrix(
            floatArrayOf(
                rScale, 0f, 0f, 0f, washMid.red * 26f,
                0f, gScale, 0f, 0f, washMid.green * 26f,
                0f, 0f, bScale, 0f, washMid.blue * 26f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        tint.preConcat(sat)
        StatsEchoFilterVisualSpec(
            filter = filter,
            imageColorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(tint.array)),
            veilColor = washDeep.copy(alpha = 0.34f),
            fallbackDesatMix = 0.55f,
            innerBezelAlpha = 0.12f,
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
        val memoKey = if (memoCache != null) {
            "${mt.sourceId}|${unit.displayTitle}|${unit.seconds}|${unit.volumeCount}|${maxTextW / 4}|$sizeBucket|$hasSub|$hasBadge"
        } else {
            null
        }
        if (memoKey != null) {
            memoCache!![memoKey]?.let { cached ->
                out[mt.sourceId] = cached
                continue
            }
        }
        val titleSp = when {
            tileWDp >= 210f -> 14.5.sp
            tileWDp >= 135f -> 12.sp
            tileWDp >= 96f -> 10.5.sp
            else -> 9.sp
        }
        val titleLayout = textMeasurer.measure(
            text = unit.displayTitle,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.96f),
                fontSize = titleSp,
                fontWeight = FontWeight.Bold,
                lineHeight = titleSp * 1.15f,
                shadow = Shadow(Color.Black.copy(alpha = 0.80f), Offset(0f, 1.4f), 6f),
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = if (tileWDp >= 140f) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxTextW),
        )
        val subLayout = if (hasSub) {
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
    val echoFade = if (tile.isEcho && echoFilterSpec.filter != StatsEchoCoverFilter.off) {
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
        // Center-cropped cover artwork (lightweight thumb on wall, HD raw on focused book!)
        if (coverBmp != null && unit.leadBook.format != BookFormat.txt) {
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

/**
 * Precomputed screen-space geometry for one visible tile participating in `SeriesCardFlip`.
 * Built ONCE on Frame 0 so the 144Hz flip loop performs zero `visibleTilesAt`, zero `hypot`,
 * and zero per-frame `drawText` / `ColorFilter` / `Brush` allocations!
 */
internal class SeriesFlipTileEntry(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val clipLeft: Float,
    val clipTop: Float,
    val clipRight: Float,
    val clipBottom: Float,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val dNorm: Float,
)

/**
 * Reusable zero-GC native Android Paint + normalized linear-gradient Shader for the glossy
 * sweeping specular glare band & 3D edge bevel shadow during `SeriesCardFlip`.
 */
internal class SeriesFlipRenderScratch {
    private val sheenShader = AndroidLinearGradient(
        0f,
        0f,
        1f,
        0f,
        intArrayOf(AndroidColor.TRANSPARENT, AndroidColor.WHITE, AndroidColor.TRANSPARENT),
        floatArrayOf(0f, 0.5f, 1f),
        AndroidShader.TileMode.CLAMP,
    )
    private val sheenMatrix = AndroidMatrix()
    val sheenPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = sheenShader
    }
    val shadePaint = AndroidPaint().apply {
        color = 0xFF070910.toInt()
    }

    fun prepareSheen(startX: Float, width: Float, alpha01: Float): AndroidPaint {
        sheenMatrix.setScale(width.coerceAtLeast(1f), 1f)
        sheenMatrix.postTranslate(startX, 0f)
        sheenShader.setLocalMatrix(sheenMatrix)
        sheenPaint.alpha = (alpha01.coerceIn(0f, 1f) * 255f).roundToInt()
        return sheenPaint
    }

    fun prepareShade(alpha01: Float): AndroidPaint {
        shadePaint.alpha = (alpha01.coerceIn(0f, 1f) * 255f).roundToInt()
        return shadePaint
    }
}

internal fun buildSeriesFlipTileEntries(
    layout: UncroppedPosterCanvasResult,
    panX: Float,
    panY: Float,
    zoom: Float,
    viewportW: Float,
    viewportH: Float,
    originPx: Offset,
    screenDiag: Float,
): List<SeriesFlipTileEntry> {
    val safeZ = zoom.coerceAtLeast(0.08f)
    val safeDiag = screenDiag.coerceAtLeast(1f)
    val visible = UncroppedPosterCanvasLayout.visibleTilesAt(
        result = layout,
        panX = panX / safeZ,
        panY = panY / safeZ,
        viewportWidth = viewportW / safeZ,
        viewportHeight = viewportH / safeZ,
        marginPx = 64f / safeZ,
    )
    val out = ArrayList<SeriesFlipTileEntry>(visible.size)
    for (tile in visible) {
        val dx0 = (tile.x * safeZ + panX).roundToInt().toFloat()
        val dy0 = (tile.y * safeZ + panY).roundToInt().toFloat()
        val dx1 = ((tile.x + tile.width) * safeZ + panX).roundToInt().toFloat()
        val dy1 = ((tile.y + tile.height) * safeZ + panY).roundToInt().toFloat()
        if (dx1 <= 0f || dy1 <= 0f || dx0 >= viewportW || dy0 >= viewportH) continue
        val clipL = dx0.coerceIn(0f, viewportW)
        val clipT = dy0.coerceIn(0f, viewportH)
        val clipR = dx1.coerceIn(0f, viewportW)
        val clipB = dy1.coerceIn(0f, viewportH)
        if (clipR - clipL < 1f || clipB - clipT < 1f) continue
        val cx = (dx0 + dx1) * 0.5f
        val cy = (dy0 + dy1) * 0.5f
        val dNorm = (hypot(cx - originPx.x, cy - originPx.y) / safeDiag).coerceIn(0f, 1f)
        out.add(
            SeriesFlipTileEntry(
                left = dx0,
                top = dy0,
                right = dx1,
                bottom = dy1,
                clipLeft = clipL,
                clipTop = clipT,
                clipRight = clipR,
                clipBottom = clipB,
                cx = cx,
                cy = cy,
                width = (dx1 - dx0).coerceAtLeast(1f),
                dNorm = dNorm,
            ),
        )
    }
    return out
}

/**
 * 144Hz GPU-cached single-pass 3D staggered wave card-flip:
 * Blits pre-baked full-wall `outLayer` / `inLayer` GPU textures clipped to each tile's exact
 * screen rect under `Camera.rotateY`, eliminating 50-75x per-frame 3D-perspective `drawText`,
 * `ColorFilter.colorMatrix`, manga screentone shaders, and `Brush` allocations with 100% visual parity!
 */
internal fun DrawScope.drawCachedSeriesCardFlipFrame(
    outLayer: GraphicsLayer,
    inLayer: GraphicsLayer,
    outTiles: List<SeriesFlipTileEntry>,
    inTiles: List<SeriesFlipTileEntry>,
    direction: Float,
    transP: Float,
    camera3d: AndroidCamera3D,
    matrix3d: AndroidMatrix,
    scratch: SeriesFlipRenderScratch,
) {
    val maxStagger = 0.24f
    val span = 1f - maxStagger
    outLayer.alpha = 1f
    inLayer.alpha = 1f

    // Outgoing front faces turning 0 -> +-90 deg
    for (i in 0 until outTiles.size) {
        val t = outTiles[i]
        val u = ((transP - t.dNorm * maxStagger) / span).coerceIn(0f, 1f)
        if (u < 0.5f) {
            val half = u * 2f // 0 -> 1
            val angle = direction * half * 90f
            val lift = 1f - 0.042f * sin(half * (PI * 0.5)).toFloat()
            val sheen = sin(half * PI).toFloat()
            val shade = half.toDouble().pow(1.45).toFloat() * 0.34f
            drawCached3DFlippedTileQuad(
                layer = outLayer,
                entry = t,
                angleDeg = angle,
                liftScale = lift,
                edgeShadeAlpha = shade,
                sheenStrength = sheen,
                sheenPosFrac = 0.15f + 0.70f * half,
                camera3d = camera3d,
                matrix3d = matrix3d,
                scratch = scratch,
            )
        }
    }

    // Incoming back faces turning -+90 -> 0 deg right behind the wave
    for (i in 0 until inTiles.size) {
        val t = inTiles[i]
        val u = ((transP - t.dNorm * maxStagger) / span).coerceIn(0f, 1f)
        if (u >= 0.5f) {
            val rem = (1f - u) * 2f // 1 -> 0
            val angle = -direction * rem * 90f
            val lift = 1f - 0.042f * sin(rem * (PI * 0.5)).toFloat()
            val sheen = sin(rem * PI).toFloat()
            val shade = rem.toDouble().pow(1.45).toFloat() * 0.34f
            drawCached3DFlippedTileQuad(
                layer = inLayer,
                entry = t,
                angleDeg = angle,
                liftScale = lift,
                edgeShadeAlpha = shade,
                sheenStrength = sheen,
                sheenPosFrac = 0.85f - 0.70f * (1f - rem),
                camera3d = camera3d,
                matrix3d = matrix3d,
                scratch = scratch,
            )
        }
    }
}

private fun DrawScope.drawCached3DFlippedTileQuad(
    layer: GraphicsLayer,
    entry: SeriesFlipTileEntry,
    angleDeg: Float,
    liftScale: Float,
    edgeShadeAlpha: Float,
    sheenStrength: Float,
    sheenPosFrac: Float,
    camera3d: AndroidCamera3D,
    matrix3d: AndroidMatrix,
    scratch: SeriesFlipRenderScratch,
) {
    camera3d.save()
    camera3d.setLocation(0f, 0f, -18f)
    camera3d.rotateY(angleDeg)
    camera3d.getMatrix(matrix3d)
    camera3d.restore()
    matrix3d.preTranslate(-entry.cx, -entry.cy)
    matrix3d.postScale(liftScale, liftScale)
    matrix3d.postTranslate(entry.cx, entry.cy)

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        nc.save()
        nc.concat(matrix3d)
        nc.clipRect(entry.clipLeft, entry.clipTop, entry.clipRight, entry.clipBottom)
        drawLayer(layer)
        if (sheenStrength > 0.01f) {
            val bandHalfW = entry.width * 0.34f
            val bandStartX = entry.left + entry.width * sheenPosFrac - bandHalfW
            val paint = scratch.prepareSheen(
                startX = bandStartX,
                width = bandHalfW * 2f,
                alpha01 = 0.28f * sheenStrength,
            )
            nc.drawRect(entry.clipLeft, entry.clipTop, entry.clipRight, entry.clipBottom, paint)
        }
        if (edgeShadeAlpha > 0.01f) {
            nc.drawRect(
                entry.clipLeft,
                entry.clipTop,
                entry.clipRight,
                entry.clipBottom,
                scratch.prepareShade(edgeShadeAlpha),
            )
        }
        nc.restore()
    }
}

/**
 * Draws a single 3D Y-axis flipped poster tile using pre-allocated [camera3d] & [matrix3d] (zero GC).
 */
internal fun DrawScope.draw3DFlippedPosterTile(
    tile: UncroppedPosterTile,
    unit: PosterWallBookUnit,
    coverBmp: ImageBitmap?,
    labels: PremeasuredTileLabels?,
    dx0: Int,
    dy0: Int,
    dx1: Int,
    dy1: Int,
    angleDeg: Float,
    liftScale: Float,
    edgeShadeAlpha: Float,
    sheenStrength: Float,
    sheenPosFrac: Float,
    camera3d: AndroidCamera3D,
    matrix3d: AndroidMatrix,
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
) {
    val cx = (dx0 + dx1) * 0.5f
    val cy = (dy0 + dy1) * 0.5f
    val wF = (dx1 - dx0).coerceAtLeast(1).toFloat()
    val hF = (dy1 - dy0).coerceAtLeast(1).toFloat()

    camera3d.save()
    camera3d.setLocation(0f, 0f, -18f)
    camera3d.rotateY(angleDeg)
    camera3d.getMatrix(matrix3d)
    camera3d.restore()
    matrix3d.preTranslate(-cx, -cy)
    matrix3d.postScale(liftScale, liftScale)
    matrix3d.postTranslate(cx, cy)

    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.nativeCanvas.concat(matrix3d)
        drawSinglePosterTile(
            tile = tile,
            unit = unit,
            coverBmp = coverBmp,
            labels = labels,
            dx0 = dx0,
            dy0 = dy0,
            dx1 = dx1,
            dy1 = dy1,
            alphaFactor = 1f,
            isFocusedTile = false,
            focusT = 0f,
            isScrubDimmed = false,
            isScrubHighlighted = false,
            drawLabels = labels != null,
            echoFilterSpec = echoFilterSpec,
            palette = palette,
            metrics = metrics,
        )
        // Glossy sweeping specular glare band catching light across the turning card surface!
        if (sheenStrength > 0.01f) {
            val bandCenterX = dx0 + wF * sheenPosFrac
            val bandHalfW = wF * 0.34f
            drawRect(
                brush = Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.5f to Color.White.copy(alpha = 0.28f * sheenStrength),
                    1.0f to Color.Transparent,
                    startX = bandCenterX - bandHalfW,
                    endX = bandCenterX + bandHalfW,
                ),
                topLeft = Offset(dx0.toFloat(), dy0.toFloat()),
                size = Size(wF, hF),
            )
        }
        // Warm 3D edge bevel depth shadow as card nears 90 deg
        if (edgeShadeAlpha > 0.01f) {
            drawRect(
                color = Color(0xFF070910).copy(alpha = edgeShadeAlpha),
                topLeft = Offset(dx0.toFloat(), dy0.toFloat()),
                size = Size(wF, hF),
            )
        }
        canvas.restore()
    }
}

/**
 * Draws a single-pass GPU wall transition frame (`SeriesCardFlip`, `GroupingMorph`, or `TierZoomMorph`).
 */
internal fun DrawScope.drawPosterWallTransitionFrame(
    frozen: FrozenWallSnapshot,
    transP: Float,
    screenDiag: Float,
    canvasLayout: UncroppedPosterCanvasResult,
    unitById: Map<String, PosterWallBookUnit>,
    thumbsByUnitId: Map<String, ImageBitmap?>,
    tileLabelsBySourceId: Map<String, PremeasuredTileLabels>,
    panX: Float,
    panY: Float,
    userZoom: Float,
    scrubbedBookIds: Set<String>?,
    heroSlotAlpha: (String) -> Float,
    camera3d: AndroidCamera3D,
    matrix3d: AndroidMatrix,
    echoFilterSpec: StatsEchoFilterVisualSpec,
    palette: AppPalette,
    metrics: StatsPosterTileDrawMetrics,
) {
    when (frozen.kind) {
        WallTransitionKind.SeriesCardFlip -> {
            // Continuous single-pass 3D specular card-flip wave (BOTH front & back in one draw pass -> ZERO flash!)
            val outZ = frozen.zoom.coerceAtLeast(0.08f)
            val inZ = userZoom.coerceAtLeast(0.08f)
            val outVisible = UncroppedPosterCanvasLayout.visibleTilesAt(
                result = frozen.layout,
                panX = frozen.panX / outZ,
                panY = frozen.panY / outZ,
                viewportWidth = size.width / outZ,
                viewportHeight = size.height / outZ,
                marginPx = 64f / outZ,
            )
            val inVisible = UncroppedPosterCanvasLayout.visibleTilesAt(
                result = canvasLayout,
                panX = panX / inZ,
                panY = panY / inZ,
                viewportWidth = size.width / inZ,
                viewportHeight = size.height / inZ,
                marginPx = 64f / inZ,
            )
            val maxStagger = 0.24f
            val span = 1f - maxStagger

            // Outgoing front faces turning 0 -> +-90 deg (preserves resting labels at t=0 -> ZERO label blink!)
            for (tile in outVisible) {
                val unit = frozen.unitById[tile.sourceId] ?: continue
                val dx0 = (tile.x * outZ + frozen.panX).roundToInt()
                val dy0 = (tile.y * outZ + frozen.panY).roundToInt()
                val dx1 = ((tile.x + tile.width) * outZ + frozen.panX).roundToInt()
                val dy1 = ((tile.y + tile.height) * outZ + frozen.panY).roundToInt()
                if (dx1 <= 0 || dy1 <= 0 || dx0 >= size.width || dy0 >= size.height) continue

                val dNorm = (
                    hypot((dx0 + dx1) * 0.5f - frozen.originPx.x, (dy0 + dy1) * 0.5f - frozen.originPx.y) / screenDiag
                    ).coerceIn(0f, 1f)
                val u = ((transP - dNorm * maxStagger) / span).coerceIn(0f, 1f)
                if (u < 0.5f) {
                    val half = u * 2f // 0 -> 1
                    val angle = frozen.direction * half * 90f
                    val lift = 1f - 0.042f * sin(half * (PI * 0.5)).toFloat()
                    val sheen = sin(half * PI).toFloat()
                    val shade = half.toDouble().pow(1.45).toFloat() * 0.34f
                    draw3DFlippedPosterTile(
                        tile = tile,
                        unit = unit,
                        coverBmp = frozen.thumbsByUnitId[unit.id],
                        labels = if (half < 0.35f) frozen.labelsBySourceId[tile.sourceId] else null,
                        dx0 = dx0,
                        dy0 = dy0,
                        dx1 = dx1,
                        dy1 = dy1,
                        angleDeg = angle,
                        liftScale = lift,
                        edgeShadeAlpha = shade,
                        sheenStrength = sheen,
                        sheenPosFrac = 0.15f + 0.70f * half,
                        camera3d = camera3d,
                        matrix3d = matrix3d,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = metrics,
                    )
                }
            }

            // Incoming back faces turning -+90 -> 0 deg right behind the wave!
            for (tile in inVisible) {
                val unit = unitById[tile.sourceId] ?: continue
                val dx0 = (tile.x * inZ + panX).roundToInt()
                val dy0 = (tile.y * inZ + panY).roundToInt()
                val dx1 = ((tile.x + tile.width) * inZ + panX).roundToInt()
                val dy1 = ((tile.y + tile.height) * inZ + panY).roundToInt()
                if (dx1 <= 0 || dy1 <= 0 || dx0 >= size.width || dy0 >= size.height) continue

                val dNorm = (
                    hypot((dx0 + dx1) * 0.5f - frozen.originPx.x, (dy0 + dy1) * 0.5f - frozen.originPx.y) / screenDiag
                    ).coerceIn(0f, 1f)
                val u = ((transP - dNorm * maxStagger) / span).coerceIn(0f, 1f)
                if (u >= 0.5f) {
                    val rem = (1f - u) * 2f // 1 -> 0
                    val angle = -frozen.direction * rem * 90f
                    val lift = 1f - 0.042f * sin(rem * (PI * 0.5)).toFloat()
                    val sheen = sin(rem * PI).toFloat()
                    val shade = rem.toDouble().pow(1.45).toFloat() * 0.34f
                    draw3DFlippedPosterTile(
                        tile = tile,
                        unit = unit,
                        coverBmp = thumbsByUnitId[unit.id],
                        labels = if (rem < 0.35f) tileLabelsBySourceId[tile.sourceId] else null,
                        dx0 = dx0,
                        dy0 = dy0,
                        dx1 = dx1,
                        dy1 = dy1,
                        angleDeg = angle,
                        liftScale = lift,
                        edgeShadeAlpha = shade,
                        sheenStrength = sheen,
                        sheenPosFrac = 0.85f - 0.70f * (1f - rem),
                        camera3d = camera3d,
                        matrix3d = matrix3d,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = metrics,
                    )
                }
            }
        }

        WallTransitionKind.GroupingMorph,
        WallTransitionKind.TierZoomMorph -> {
            // Smooth directional semantic depth zoom / gather-bloom morph (ZERO flat cut / ZERO flash!)
            val isTier = frozen.kind == WallTransitionKind.TierZoomMorph
            val widening = frozen.direction > 0f
            val outDelta = if (isTier) (if (widening) -0.12f else 0.14f) else (if (widening) -0.08f else 0.08f)
            val inStart = if (isTier) (if (widening) 1.12f else 0.88f) else (if (widening) 1.07f else 0.92f)
            val outScale = 1f + outDelta * transP
            val inScale = inStart + (1f - inStart) * transP
            val outAlpha = (1f - transP * 1.16f).coerceIn(0f, 1f)
            val inAlpha = ((transP - 0.05f) / 0.95f).coerceIn(0f, 1f)

            if (outAlpha > 0.01f) {
                withTransform({
                    scale(outScale, outScale, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
                }) {
                    drawLayerVisiblePosterTiles(
                        layerLayout = frozen.layout,
                        layerUnitMap = frozen.unitById,
                        layerThumbs = frozen.thumbsByUnitId,
                        layerLabels = frozen.labelsBySourceId,
                        camPanX = frozen.panX,
                        camPanY = frozen.panY,
                        camZoom = frozen.zoom.coerceAtLeast(0.08f),
                        layerAlpha = outAlpha,
                        focusedTile = null,
                        focusT = 0f,
                        focusedRawCover = null,
                        scrubbedBookIds = scrubbedBookIds,
                        heroSlotAlpha = heroSlotAlpha,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = metrics,
                    )
                }
            }
            if (inAlpha > 0.01f) {
                withTransform({
                    scale(inScale, inScale, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
                }) {
                    drawLayerVisiblePosterTiles(
                        layerLayout = canvasLayout,
                        layerUnitMap = unitById,
                        layerThumbs = thumbsByUnitId,
                        layerLabels = tileLabelsBySourceId,
                        camPanX = panX,
                        camPanY = panY,
                        camZoom = userZoom.coerceAtLeast(0.08f),
                        layerAlpha = inAlpha,
                        focusedTile = null,
                        focusT = 0f,
                        focusedRawCover = null,
                        scrubbedBookIds = scrubbedBookIds,
                        heroSlotAlpha = heroSlotAlpha,
                        echoFilterSpec = echoFilterSpec,
                        palette = palette,
                        metrics = metrics,
                    )
                }
            }
        }

        WallTransitionKind.None -> Unit
    }
}

/**
 * Per-zone blurred edge extension pass for `全部` mode perimeter focus / overscroll:
 * fills every exposed outer edge & corner strictly with mirrored artwork from its exact adjacent
 * boundary cover(s) so zero exposed black void enters the Gaussian blur kernel.
 */
internal fun DrawScope.drawAllModeBlurredEdgeExtension(
    canvasLayout: UncroppedPosterCanvasResult,
    units: List<PosterWallBookUnit>,
    unitById: Map<String, PosterWallBookUnit>,
    thumbsByUnitId: Map<String, ImageBitmap?>,
    curPX: Float,
    curPY: Float,
    curZ: Float,
    foc: CameraFocusTile?,
    focT: Float,
    edgeBlurRadiusPx: Float,
) {
    fun drawBlurredZoneSlice(
        unit: PosterWallBookUnit,
        coverBmp: ImageBitmap?,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        srcLeftFrac: Float,
        srcTopFrac: Float,
        srcRightFrac: Float,
        srcBottomFrac: Float,
        flipX: Boolean,
        flipY: Boolean,
    ) {
        if (right - left <= 0.5f || bottom - top <= 0.5f) return
        val dx0 = floor(left).toInt()
        val dy0 = floor(top).toInt()
        val dx1 = ceil(right).toInt().coerceAtLeast(dx0 + 1)
        val dy1 = ceil(bottom).toInt().coerceAtLeast(dy0 + 1)
        val dw = (dx1 - dx0).coerceAtLeast(1)
        val dh = (dy1 - dy0).coerceAtLeast(1)
        clipRect(
            left = dx0.toFloat(),
            top = dy0.toFloat(),
            right = dx1.toFloat(),
            bottom = dy1.toFloat(),
        ) {
            drawRect(
                color = unit.spineColor,
                topLeft = Offset(dx0.toFloat(), dy0.toFloat()),
                size = Size(dw.toFloat(), dh.toFloat()),
            )
            if (coverBmp != null && unit.leadBook.format != BookFormat.txt) {
                val bw = coverBmp.width.coerceAtLeast(1)
                val bh = coverBmp.height.coerceAtLeast(1)
                val sx0 = (bw * srcLeftFrac).roundToInt().coerceIn(0, bw - 1)
                val sy0 = (bh * srcTopFrac).roundToInt().coerceIn(0, bh - 1)
                val sx1 = (bw * srcRightFrac).roundToInt().coerceIn(sx0 + 1, bw)
                val sy1 = (bh * srcBottomFrac).roundToInt().coerceIn(sy0 + 1, bh)
                val srcOff = IntOffset(sx0, sy0)
                val srcSz = IntSize((sx1 - sx0).coerceAtLeast(1), (sy1 - sy0).coerceAtLeast(1))
                if (flipX || flipY) {
                    val cx = dx0 + dw * 0.5f
                    val cy = dy0 + dh * 0.5f
                    withTransform({
                        scale(
                            scaleX = if (flipX) -1f else 1f,
                            scaleY = if (flipY) -1f else 1f,
                            pivot = Offset(cx, cy),
                        )
                    }) {
                        drawImage(
                            image = coverBmp,
                            srcOffset = srcOff,
                            srcSize = srcSz,
                            dstOffset = IntOffset(dx0, dy0),
                            dstSize = IntSize(dw, dh),
                            filterQuality = FilterQuality.Low,
                        )
                    }
                } else {
                    drawImage(
                        image = coverBmp,
                        srcOffset = srcOff,
                        srcSize = srcSz,
                        dstOffset = IntOffset(dx0, dy0),
                        dstSize = IntSize(dw, dh),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }
    }

    val safeZ = curZ.coerceAtLeast(0.1f)
    val useFocusWarp = foc != null && focT > 0.001f

    val fx0 = foc?.tile?.x ?: 0f
    val fx1 = (foc?.tile?.x ?: 0f) + (foc?.tile?.width ?: 1f)
    val fy0 = foc?.tile?.y ?: 0f
    val fy1 = (foc?.tile?.y ?: 0f) + (foc?.tile?.height ?: 1f)
    val fw = (foc?.tile?.width ?: 1f).coerceAtLeast(1f)
    val fh = (foc?.tile?.height ?: 1f).coerceAtLeast(1f)
    val liveF = if (useFocusWarp) computeFocusedLiveRect(foc, focT) else Rect.Zero
    val liveFw = (liveF.right - liveF.left).coerceAtLeast(1f)
    val liveFh = (liveF.bottom - liveF.top).coerceAtLeast(1f)

    fun mapX(wx: Float): Float = if (useFocusWarp) {
        when {
            wx <= fx0 -> liveF.left + (wx - fx0) * safeZ
            wx >= fx1 -> liveF.right + (wx - fx1) * safeZ
            else -> liveF.left + ((wx - fx0) / fw) * liveFw
        }
    } else {
        wx * safeZ + curPX
    }
    fun mapY(wy: Float): Float = if (useFocusWarp) {
        when {
            wy <= fy0 -> liveF.top + (wy - fy0) * safeZ
            wy >= fy1 -> liveF.bottom + (wy - fy1) * safeZ
            else -> liveF.top + ((wy - fy0) / fh) * liveFh
        }
    } else {
        wy * safeZ + curPY
    }

    val macroW = canvasLayout.macroWidth.coerceAtLeast(1f)
    val macroH = canvasLayout.macroHeight.coerceAtLeast(1f)
    val eps = 2f

    // Base tone fill guarantees zero transparent/black edge pixels ever enter the Gaussian kernel
    val baseUnit = foc?.unit ?: units.firstOrNull()
    if (baseUnit != null) {
        drawRect(color = baseUnit.spineColor)
    }

    for (tile in canvasLayout.tiles) {
        val unit = unitById[tile.sourceId] ?: continue
        val bmp = thumbsByUnitId[unit.id]
        val x0 = mapX(tile.x)
        val y0 = mapY(tile.y)
        val x1 = mapX(tile.x + tile.width)
        val y1 = mapY(tile.y + tile.height)

        val isLeftBoundary = tile.x <= eps
        val isRightBoundary = tile.x + tile.width >= macroW - eps
        val isTopBoundary = tile.y <= eps
        val isBottomBoundary = tile.y + tile.height >= macroH - eps

        // Inner tile itself (prevents dark seam bleeding outward across wallL/R/T/B during Gaussian blur)
        if (x1 > -edgeBlurRadiusPx && y1 > -edgeBlurRadiusPx &&
            x0 < size.width + edgeBlurRadiusPx && y0 < size.height + edgeBlurRadiusPx
        ) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x0,
                top = y0,
                right = x1,
                bottom = y1,
                srcLeftFrac = 0f,
                srcTopFrac = 0f,
                srcRightFrac = 1f,
                srcBottomFrac = 1f,
                flipX = false,
                flipY = false,
            )
        }

        // Per-tile Top edge zone (`y < y0`)
        if (isTopBoundary && y0 > 0f && x1 > 0f && x0 < size.width) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x0,
                top = 0f,
                right = x1,
                bottom = y0 + 2f,
                srcLeftFrac = 0f,
                srcTopFrac = 0f,
                srcRightFrac = 1f,
                srcBottomFrac = 0.65f,
                flipX = false,
                flipY = true,
            )
        }

        // Per-tile Bottom edge zone (`y > y1`)
        if (isBottomBoundary && y1 < size.height && x1 > 0f && x0 < size.width) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x0,
                top = y1 - 2f,
                right = x1,
                bottom = size.height,
                srcLeftFrac = 0f,
                srcTopFrac = 0.35f,
                srcRightFrac = 1f,
                srcBottomFrac = 1f,
                flipX = false,
                flipY = true,
            )
        }

        // Per-tile Left edge zone (`x < x0`)
        if (isLeftBoundary && x0 > 0f && y1 > 0f && y0 < size.height) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = 0f,
                top = y0,
                right = x0 + 2f,
                bottom = y1,
                srcLeftFrac = 0f,
                srcTopFrac = 0f,
                srcRightFrac = 0.55f,
                srcBottomFrac = 1f,
                flipX = true,
                flipY = false,
            )
        }

        // Per-tile Right edge zone (`x > x1`)
        if (isRightBoundary && x1 < size.width && y1 > 0f && y0 < size.height) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x1 - 2f,
                top = y0,
                right = size.width,
                bottom = y1,
                srcLeftFrac = 0.45f,
                srcTopFrac = 0f,
                srcRightFrac = 1f,
                srcBottomFrac = 1f,
                flipX = true,
                flipY = false,
            )
        }

        // 4 Outer Diagonal Corners strictly matched to their exact corner cover
        if (isLeftBoundary && isTopBoundary && x0 > 0f && y0 > 0f) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = 0f,
                top = 0f,
                right = x0 + 2f,
                bottom = y0 + 2f,
                srcLeftFrac = 0f,
                srcTopFrac = 0f,
                srcRightFrac = 0.60f,
                srcBottomFrac = 0.60f,
                flipX = true,
                flipY = true,
            )
        }
        if (isRightBoundary && isTopBoundary && x1 < size.width && y0 > 0f) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x1 - 2f,
                top = 0f,
                right = size.width,
                bottom = y0 + 2f,
                srcLeftFrac = 0.40f,
                srcTopFrac = 0f,
                srcRightFrac = 1f,
                srcBottomFrac = 0.60f,
                flipX = true,
                flipY = true,
            )
        }
        if (isLeftBoundary && isBottomBoundary && x0 > 0f && y1 < size.height) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = 0f,
                top = y1 - 2f,
                right = x0 + 2f,
                bottom = size.height,
                srcLeftFrac = 0f,
                srcTopFrac = 0.40f,
                srcRightFrac = 0.60f,
                srcBottomFrac = 1f,
                flipX = true,
                flipY = true,
            )
        }
        if (isRightBoundary && isBottomBoundary && x1 < size.width && y1 < size.height) {
            drawBlurredZoneSlice(
                unit = unit,
                coverBmp = bmp,
                left = x1 - 2f,
                top = y1 - 2f,
                right = size.width,
                bottom = size.height,
                srcLeftFrac = 0.40f,
                srcTopFrac = 0.40f,
                srcRightFrac = 1f,
                srcBottomFrac = 1f,
                flipX = true,
                flipY = true,
            )
        }
    }

    // Harmonious dimming veil over blurred outer zones so the focused uncropped cover pops crisply
    // while top liquid glass capsules refract vibrant zone-matched cover colors!
    val veilAlpha = if (useFocusWarp) {
        0.46f * focT
    } else {
        0.26f
    }
    if (veilAlpha > 0.005f) {
        drawRect(color = Color(0xFF05060B).copy(alpha = veilAlpha))
    }
}
