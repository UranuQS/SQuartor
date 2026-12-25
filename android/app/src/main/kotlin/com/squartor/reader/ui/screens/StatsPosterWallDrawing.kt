package com.squartor.reader.ui.screens

import android.graphics.Camera as AndroidCamera3D
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader as AndroidShader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.squartor.reader.model.AppPalette
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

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
    palettePrimary: Color = Color.Unspecified,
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
            val fallbackBaseColor = if (palettePrimary != Color.Unspecified &&
                StatsTypographicCoverCache.isCoverlessForStatsPoster(unit.leadBook)
            ) {
                StatsTypographicCoverCache.resolveBaseGradientColors(unit.leadBook.id, palettePrimary).first
            } else {
                unit.spineColor
            }
            drawRect(
                color = fallbackBaseColor,
                topLeft = Offset(dx0.toFloat(), dy0.toFloat()),
                size = Size(dw.toFloat(), dh.toFloat()),
            )
            if (coverBmp != null) {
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
