package com.squartor.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.BookCoverView
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import com.squartor.reader.ui.screens.BookCover
import com.squartor.reader.ui.screens.CoverBitmapCache
import com.squartor.reader.ui.screens.SpineCreaseBitmapCache
import com.squartor.reader.ui.screens.StageContourShadowCache
import com.squartor.reader.ui.screens.StageContourStrokeBrushCache
import com.squartor.reader.ui.screens.UpperArchGeometryCache
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class MorphCoverAnchor(
    val book: BookEntry,
    val boundsInRoot: Rect,
    val cornerRadiusDp: Float,
    val isHero: Boolean,
    val coords: LayoutCoordinates? = null,
)

internal data class ShelfMorphCoverAnchor(
    val blockKey: String,
    val leadBook: BookEntry,
    val bookIds: Set<String>,
    val boundsInRoot: Rect,
    val cornerRadiusDp: Float = 16f,
    val coords: LayoutCoordinates? = null,
)

@Immutable
internal data class MorphCoverFlight(
    val key: String,
    val fromBook: BookEntry,
    val toBook: BookEntry,
    val fromBoundsInRoot: Rect,
    val toBoundsInRoot: Rect,
    val fromCornerDp: Float,
    val toCornerDp: Float,
    val fromIsHero: Boolean,
)

/**
 * 「在读」(Tab 0) ↔「书架」(Tab 1) 一镜到底转场协调状态：
 * - 实时收集「在读」与「书架」两页的拱形分界线高度、顶部足迹卡片高度以及当前可见书封坐标与实时 LayoutCoordinates；
 * - 切页启动瞬间实时读取最新坐标并冻结一对一匹配好的书封飞行轨迹（优先精确 bookId 匹配，其次同系列匹配）；
 * - 驱动单一连续升降的 36.dp 拱形舞台、顶部足迹卡片↔分类胶囊高度形变、中间继续阅读卡片渐隐以及纯 GPU 封面飞移。
 */
@Stable
internal class HomeShelfMorphState(
    val isActiveState: State<Boolean>,
    val morphTState: State<Float>,
) {
    // 实时几何注册（随屏幕布局更新）
    var tab0ArchPlateauYPx by mutableFloatStateOf(0f)
    var tab1ArchPlateauYPx by mutableFloatStateOf(0f)
    var tab0FootprintHeightPx by mutableFloatStateOf(0f)

    // 可见书封锚点（纯 HashMap 非响应式存储，彻底避免书架每帧滚动触发 15 次 Compose Snapshot 写入）
    var tab0HeroCover: MorphCoverAnchor? = null
    val tab0RecentCovers = HashMap<String, MorphCoverAnchor>()
    val tab1VisibleCovers = HashMap<String, ShelfMorphCoverAnchor>()

    // 切页启动时冻结的飞行快照（整个 0↔1 过程稳定不变，支持中途无缝反向打断）
    var morphEpoch: Int = 0
        private set
    var activeFlights by mutableStateOf<List<MorphCoverFlight>>(emptyList())
        private set
    var flyingTab0BookIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var flyingTab1BlockKeys by mutableStateOf<Set<String>>(emptySet())
        private set
    var capturedTab0PlateauYPx by mutableFloatStateOf(0f)
        private set
    var capturedTab1PlateauYPx by mutableFloatStateOf(0f)
        private set
    var capturedTab0FootprintHeightPx by mutableFloatStateOf(0f)
        private set

    private fun isReasonableOnScreenRect(r: Rect, maxScreenW: Float): Boolean {
        if (r.isEmpty || r.width <= 12f || r.height <= 12f) return false
        if (maxScreenW > 100f && (r.left < -16f || r.right > maxScreenW + 16f)) return false
        return r.top >= -16f
    }

    private fun resolveLiveRect(coords: LayoutCoordinates?, fallback: Rect): Rect {
        val live = coords?.takeIf { it.isAttached }?.let { runCatching { it.unclippedBoundsInRoot() }.getOrNull() }
        return if (live != null && !live.isEmpty && live.width > 12f && live.height > 12f) {
            live
        } else {
            fallback
        }
    }

    fun captureSnapshotForMorph(maxScreenW: Float = 0f) {
        morphEpoch++
        capturedTab0PlateauYPx = tab0ArchPlateauYPx
        capturedTab1PlateauYPx = tab1ArchPlateauYPx
        capturedTab0FootprintHeightPx = tab0FootprintHeightPx
        // 书籍封面不再做跨页斜飞一镜到底：在读页卡片与封面作为整体退场，书架页四宫格（封面+书名一体）随拱门升起整体进场。
        if (activeFlights.isNotEmpty()) activeFlights = emptyList()
        if (flyingTab0BookIds.isNotEmpty()) flyingTab0BookIds = emptySet()
        if (flyingTab1BlockKeys.isNotEmpty()) flyingTab1BlockKeys = emptySet()
    }

    fun clearSnapshot() {
        if (activeFlights.isNotEmpty() || flyingTab0BookIds.isNotEmpty() || flyingTab1BlockKeys.isNotEmpty()) {
            activeFlights = emptyList()
            flyingTab0BookIds = emptySet()
            flyingTab1BlockKeys = emptySet()
        }
    }

    fun currentPlateauYPx(fallbackTab0YPx: Float, fallbackTab1YPx: Float): Float {
        val y0 = capturedTab0PlateauYPx.takeIf { it > 1f }
            ?: tab0ArchPlateauYPx.takeIf { it > 1f }
            ?: fallbackTab0YPx
        val y1 = capturedTab1PlateauYPx.takeIf { it > 1f }
            ?: tab1ArchPlateauYPx.takeIf { it > 1f }
            ?: fallbackTab1YPx
        val t = morphTState.value.coerceIn(0f, 1f)
        return lerp(y0, y1, t).coerceAtLeast(1f)
    }
}

internal val LocalHomeShelfMorphState = staticCompositionLocalOf<HomeShelfMorphState?> { null }

/**
 * 一镜到底转场期间统一的 36.dp 拱形分界线 3D 浮雕柔影与双层高光轮廓线（位于两页内容之上、飞行封面之下）。
 */
@Composable
internal fun HomeShelfMorphArchContour(
    morphState: HomeShelfMorphState,
    palette: AppPalette,
    fallbackTab0PlateauYPx: Float,
    fallbackTab1PlateauYPx: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val isLightTheme = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val stageCornerRadiusPx = with(density) { 36.dp.toPx() }
    val geomCache = remember { UpperArchGeometryCache() }
    val clipPathObj = remember { Path() }

    val veilShadowColor = if (isLightTheme) Color(0xFF475569) else Color.Black
    val veilPeakAlpha = if (isLightTheme) 0.052f else 0.24f
    val shadowDepthPx = with(density) { if (isLightTheme) 7.dp.toPx() else 12.dp.toPx() }
    val edgeFadePx = with(density) { 28.dp.toPx() }
    val edgeZeroPx = with(density) { 2.dp.toPx() }
    val contourStrokeColor = if (isLightTheme) {
        Color(0xFF334155).copy(alpha = 0.085f)
    } else {
        Color.Black.copy(alpha = 0.38f)
    }
    val contourHighlightColor = Color.White.copy(alpha = if (isLightTheme) 0.96f else 0.22f)
    val shadowCache = remember(veilShadowColor, veilPeakAlpha, shadowDepthPx, edgeFadePx, edgeZeroPx) {
        StageContourShadowCache(
            color = veilShadowColor.copy(alpha = veilPeakAlpha),
            depthPx = shadowDepthPx,
            edgeFadePx = edgeFadePx,
            edgeZeroPx = edgeZeroPx,
        )
    }
    val contourStrokeBrushCache = remember(contourStrokeColor, contourHighlightColor, edgeFadePx, edgeZeroPx) {
        StageContourStrokeBrushCache(
            darkColor = contourStrokeColor,
            lightColor = contourHighlightColor,
            edgeFadePx = edgeFadePx,
            edgeZeroPx = edgeZeroPx,
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (!morphState.isActiveState.value || size.width <= 1f || size.height <= 1f) return@Canvas
        val plateauY = morphState.currentPlateauYPx(fallbackTab0PlateauYPx, fallbackTab1PlateauYPx)
        geomCache.ensureUpdated(width = size.width, plateauY = plateauY, cornerR = stageCornerRadiusPx)
        if (!powerSave) {
            val safeW = size.width.coerceAtLeast(2f)
            val safeY = geomCache.plateauPx
            val safeH = size.height.coerceAtLeast(safeY + 2f)
            val safeR = geomCache.cornerRPx
            clipPathObj.reset()
            clipPathObj.addRoundRect(
                RoundRect(
                    left = 0f,
                    top = safeY,
                    right = safeW,
                    bottom = safeH,
                    topLeftCornerRadius = CornerRadius(safeR, safeR),
                    topRightCornerRadius = CornerRadius(safeR, safeR),
                    bottomLeftCornerRadius = CornerRadius.Zero,
                    bottomRightCornerRadius = CornerRadius.Zero,
                ),
            )
            clipPath(clipPathObj) {
                shadowCache.drawTo(scope = this, width = size.width, contourPath = geomCache.contourPath)
            }
        }
        contourStrokeBrushCache.ensureForWidth(size.width)
        val darkStrokeBrush = contourStrokeBrushCache.darkBrush
        val lightStrokeBrush = contourStrokeBrushCache.lightBrush
        if (darkStrokeBrush != null && lightStrokeBrush != null) {
            drawPath(
                path = geomCache.contourPath,
                brush = darkStrokeBrush,
                style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Butt),
            )
            translate(top = -0.9.dp.toPx()) {
                drawPath(
                    path = geomCache.contourPath,
                    brush = lightStrokeBrush,
                    style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Butt),
                )
            }
        }
    }
}

private fun DrawScope.drawCenterCroppedCover(
    bitmap: ImageBitmap,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    alpha: Float = 1f,
) {
    val bmpW = bitmap.width.toFloat()
    val bmpH = bitmap.height.toFloat()
    if (bmpW <= 0f || bmpH <= 0f || width <= 0.5f || height <= 0.5f || alpha <= 0.001f) return
    val cropScale = maxOf(width / bmpW, height / bmpH)
    val drawnW = bmpW * cropScale
    val drawnH = bmpH * cropScale
    val dx = left + (width - drawnW) * 0.5f
    val dy = top + (height - drawnH) * 0.5f
    withTransform({
        translate(left = dx, top = dy)
        scale(scaleX = cropScale, scaleY = cropScale, pivot = Offset.Zero)
    }) {
        drawImage(
            image = bitmap,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(bitmap.width, bitmap.height),
            alpha = alpha,
            filterQuality = FilterQuality.High,
        )
    }
}

/**
 * 一镜到底共享封面飞行层（0 拉伸、0 重组、0 归位突变）：
 * - 有图封面全部在单张全屏 Canvas Draw 阶段按当前帧实时尺寸做亚像素级等比 ContentScale.Crop 绘制，
 *   并同步渐显左侧 6.dp 书脊压痕与内描边，确保 t=0 与在读页、t=1 与书架页逐像素完全一致；
 * - 无图/TXT 封面使用在读页 BookCoverView 与书架页 BookCover 双层平滑交叉溶变，杜绝起止瞬间排版跳变。
 */
@Composable
internal fun HomeShelfMorphCoversOverlay(
    morphState: HomeShelfMorphState,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    if (!morphState.isActiveState.value) return
    val flights = morphState.activeFlights
    if (flights.isEmpty()) return

    val density = LocalDensity.current
    val isLight = palette.isLight
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val fallbackBg = if (isLight) Color(0xFFE8E6E1) else Color(0xFF232528)
    val recentRimColor = if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
    val shelfRimBaseColor = if (isLight) Color.Black else Color.White
    val shelfRimMaxAlpha = if (isLight) 0.085f else 0.13f
    val recentRimWidthPx = with(density) { 0.5.dp.toPx() }
    val shelfRimWidthPx = with(density) { 0.6.dp.toPx() }
    val spineCreaseWidthPx = with(density) { 6.dp.toPx() }
    val spineCreaseBmp = remember(isLight) { SpineCreaseBitmapCache.get(isLight) }

    val resolvedFlights = remember(flights) {
        flights.map { flight ->
            val fromPath = flight.fromBook.coverPath?.takeIf { it.isNotBlank() }
            val toPath = flight.toBook.coverPath?.takeIf { it.isNotBlank() }
            val fromBmp = CoverAssetCache.getThumb(flight.fromBook.id) ?: fromPath?.let { CoverBitmapCache.get(it) }
            val toBmp = CoverAssetCache.getThumb(flight.toBook.id) ?: toPath?.let { CoverBitmapCache.get(it) }
            Triple(flight, fromBmp, toBmp)
        }
    }
    val bitmapFlights = remember(resolvedFlights) {
        resolvedFlights.filter { (flight, fromBmp, toBmp) ->
            if (flight.fromBook.id == flight.toBook.id) toBmp != null else (fromBmp != null && toBmp != null)
        }
    }
    val placeholderFlights = remember(resolvedFlights) {
        resolvedFlights.filter { (flight, fromBmp, toBmp) ->
            if (flight.fromBook.id == flight.toBook.id) toBmp == null else (fromBmp == null || toBmp == null)
        }
    }

    val sharedClipPath = remember { Path() }
    val sharedRimPath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { coords ->
                val pos = coords.positionInRoot()
                if (abs(pos.x - overlayOriginInRoot.x) > 0.5f || abs(pos.y - overlayOriginInRoot.y) > 0.5f) {
                    overlayOriginInRoot = pos
                }
            },
    ) {
        // 1. 纯 GPU 单 Canvas 亚像素等比裁剪绘制所有有图封面（0 重组、0 非均匀拉伸、0 归位跳变）
        if (bitmapFlights.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = morphState.morphTState.value.coerceIn(0f, 1f)
                val originX = overlayOriginInRoot.x
                val originY = overlayOriginInRoot.y
                for ((flight, fromBmp, toBmp) in bitmapFlights) {
                    val curLeft = lerp(flight.fromBoundsInRoot.left, flight.toBoundsInRoot.left, t) - originX
                    val curTop = lerp(flight.fromBoundsInRoot.top, flight.toBoundsInRoot.top, t) - originY
                    val curW = lerp(flight.fromBoundsInRoot.width, flight.toBoundsInRoot.width, t).coerceAtLeast(1f)
                    val curH = lerp(flight.fromBoundsInRoot.height, flight.toBoundsInRoot.height, t).coerceAtLeast(1f)
                    val curCornerPx = lerp(flight.fromCornerDp.dp.toPx(), flight.toCornerDp.dp.toPx(), t)
                        .coerceAtMost(minOf(curW, curH) * 0.5f)

                    sharedClipPath.reset()
                    sharedClipPath.addRoundRect(
                        RoundRect(
                            left = curLeft,
                            top = curTop,
                            right = curLeft + curW,
                            bottom = curTop + curH,
                            cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                        ),
                    )
                    clipPath(sharedClipPath) {
                        drawRect(
                            color = fallbackBg,
                            topLeft = Offset(curLeft, curTop),
                            size = Size(curW, curH),
                        )
                        if (flight.fromBook.id == flight.toBook.id) {
                            if (toBmp != null) {
                                drawCenterCroppedCover(
                                    bitmap = toBmp,
                                    left = curLeft,
                                    top = curTop,
                                    width = curW,
                                    height = curH,
                                    alpha = 1f,
                                )
                            }
                        } else {
                            if (fromBmp != null) {
                                drawCenterCroppedCover(
                                    bitmap = fromBmp,
                                    left = curLeft,
                                    top = curTop,
                                    width = curW,
                                    height = curH,
                                    alpha = 1f,
                                )
                            }
                            if (toBmp != null && t > 0.002f) {
                                drawCenterCroppedCover(
                                    bitmap = toBmp,
                                    left = curLeft,
                                    top = curTop,
                                    width = curW,
                                    height = curH,
                                    alpha = t,
                                )
                            }
                        }

                        // 书架侧左侧 6.dp 3D 书脊压痕随 t 平滑显现（t=0 时完全隐去匹配在读页，t=1 时 100% 匹配书架页）
                        if (t > 0.005f) {
                            val creaseW = spineCreaseWidthPx.coerceAtMost(curW)
                            if (creaseW > 0.5f) {
                                drawImage(
                                    image = spineCreaseBmp,
                                    dstOffset = IntOffset(curLeft.roundToInt(), curTop.roundToInt()),
                                    dstSize = IntSize(
                                        width = creaseW.roundToInt().coerceAtLeast(1),
                                        height = curH.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = t,
                                )
                            }
                        }

                        // 内描边精确对齐：在读页最近阅读 0.5.dp / 英雄无边框 → 书架页 0.6.dp 垂直渐变边框
                        if (!flight.fromIsHero && (1f - t) > 0.01f) {
                            val inset0 = recentRimWidthPx * 0.5f
                            val r0 = (curCornerPx - inset0).coerceAtLeast(0f)
                            sharedRimPath.reset()
                            sharedRimPath.addRoundRect(
                                RoundRect(
                                    left = curLeft + inset0,
                                    top = curTop + inset0,
                                    right = curLeft + curW - inset0,
                                    bottom = curTop + curH - inset0,
                                    cornerRadius = CornerRadius(r0, r0),
                                ),
                            )
                            drawPath(
                                path = sharedRimPath,
                                color = recentRimColor.copy(alpha = recentRimColor.alpha * (1f - t)),
                                style = Stroke(width = recentRimWidthPx),
                            )
                        }
                        if (t > 0.01f) {
                            val inset1 = shelfRimWidthPx * 0.5f
                            val r1 = (curCornerPx - inset1).coerceAtLeast(0f)
                            sharedRimPath.reset()
                            sharedRimPath.addRoundRect(
                                RoundRect(
                                    left = curLeft + inset1,
                                    top = curTop + inset1,
                                    right = curLeft + curW - inset1,
                                    bottom = curTop + curH - inset1,
                                    cornerRadius = CornerRadius(r1, r1),
                                ),
                            )
                            drawPath(
                                path = sharedRimPath,
                                color = shelfRimBaseColor.copy(alpha = shelfRimMaxAlpha * t),
                                style = Stroke(width = shelfRimWidthPx),
                            )
                        }
                    }
                }
            }
        }

        // 2. TXT / 无封面书籍单层缓存平滑过渡（底板 100% 不透明防透字重影 + 首帧 GraphicsLayer 缓存 0 Offscreen FBO）
        placeholderFlights.forEach { (flight, _, _) ->
            key(flight.key) {
                val fromW = flight.fromBoundsInRoot.width.coerceAtLeast(1f)
                val fromH = flight.fromBoundsInRoot.height.coerceAtLeast(1f)
                val toW = flight.toBoundsInRoot.width.coerceAtLeast(1f)
                val toH = flight.toBoundsInRoot.height.coerceAtLeast(1f)
                val fromWDp = with(density) { fromW.toDp() }
                val fromHDp = with(density) { fromH.toDp() }
                val toWDp = with(density) { toW.toDp() }
                val toHDp = with(density) { toH.toDp() }
                val fromCornerPx = with(density) { flight.fromCornerDp.dp.toPx() }
                val toCornerPx = with(density) { flight.toCornerDp.dp.toPx() }
                val fromClipPath = remember { Path() }
                val toClipPath = remember { Path() }
                val placeholderBackingColor = if (palette.isLight) Color(0xFFEAE8E3) else Color(0xFF1F1F25)
                val fromCoverLayer = rememberGraphicsLayer()
                val fromCoverCache = remember { intArrayOf(0, 0, -1) }
                val toCoverLayer = rememberGraphicsLayer()
                val toCoverCache = remember { intArrayOf(0, 0, -1) }
                val lightFlag = if (palette.isLight) 1 else 0

                // 底层：在读页原版封面（t in 0..0.48 平滑隐入同色实体封面底板，杜绝与书架排版双字叠影）
                Box(
                    modifier = Modifier
                        .size(width = fromWDp, height = fromHDp)
                        .graphicsLayer {
                            val t = morphState.morphTState.value.coerceIn(0f, 1f)
                            val curLeft = lerp(flight.fromBoundsInRoot.left, flight.toBoundsInRoot.left, t) - overlayOriginInRoot.x
                            val curTop = lerp(flight.fromBoundsInRoot.top, flight.toBoundsInRoot.top, t) - overlayOriginInRoot.y
                            val curW = lerp(fromW, toW, t).coerceAtLeast(1f)
                            val curH = lerp(fromH, toH, t).coerceAtLeast(1f)
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = curLeft
                            translationY = curTop
                            scaleX = (curW / fromW).coerceAtLeast(0.05f)
                            scaleY = (curH / fromH).coerceAtLeast(0.05f)
                            clip = false
                        }
                        .drawWithContent {
                            val t = morphState.morphTState.value.coerceIn(0f, 1f)
                            val curW = lerp(fromW, toW, t).coerceAtLeast(1f)
                            val curH = lerp(fromH, toH, t).coerceAtLeast(1f)
                            val sx = (curW / fromW).coerceAtLeast(0.05f)
                            val sy = (curH / fromH).coerceAtLeast(0.05f)
                            val curCornerPx = lerp(fromCornerPx, toCornerPx, t)
                            val rx = (curCornerPx / sx).coerceAtMost(size.width * 0.5f)
                            val ry = (curCornerPx / sy).coerceAtMost(size.height * 0.5f)
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0 && (fromCoverCache[0] != wPx || fromCoverCache[1] != hPx || fromCoverCache[2] != lightFlag)) {
                                fromCoverLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                fromCoverCache[0] = wPx
                                fromCoverCache[1] = hPx
                                fromCoverCache[2] = lightFlag
                            }
                            fromClipPath.reset()
                            fromClipPath.addRoundRect(
                                RoundRect(
                                    left = 0f,
                                    top = 0f,
                                    right = size.width,
                                    bottom = size.height,
                                    cornerRadius = CornerRadius(rx, ry),
                                ),
                            )
                            clipPath(fromClipPath) {
                                drawRect(color = placeholderBackingColor, size = size)
                                val fromAlpha = (1f - t / 0.48f).coerceIn(0f, 1f)
                                if (fromAlpha > 0.004f && fromCoverCache[0] > 0) {
                                    fromCoverLayer.alpha = fromAlpha
                                    drawLayer(fromCoverLayer)
                                }
                            }
                        },
                ) {
                    BookCoverView(
                        book = flight.fromBook,
                        palette = palette,
                        width = fromWDp,
                        height = fromHDp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // 顶层：书架页原版封面（t in 0.44..1.0 从同色封面底板平滑浮现，t=1 时 1:1 严丝合缝，0 Offscreen FBO）
                Box(
                    modifier = Modifier
                        .size(width = toWDp, height = toHDp)
                        .graphicsLayer {
                            val t = morphState.morphTState.value.coerceIn(0f, 1f)
                            val curLeft = lerp(flight.fromBoundsInRoot.left, flight.toBoundsInRoot.left, t) - overlayOriginInRoot.x
                            val curTop = lerp(flight.fromBoundsInRoot.top, flight.toBoundsInRoot.top, t) - overlayOriginInRoot.y
                            val curW = lerp(fromW, toW, t).coerceAtLeast(1f)
                            val curH = lerp(fromH, toH, t).coerceAtLeast(1f)
                            alpha = ((t - 0.44f) / 0.56f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = curLeft
                            translationY = curTop
                            scaleX = (curW / toW).coerceAtLeast(0.05f)
                            scaleY = (curH / toH).coerceAtLeast(0.05f)
                            clip = false
                        }
                        .drawWithContent {
                            val t = morphState.morphTState.value.coerceIn(0f, 1f)
                            if (t <= 0.44f) return@drawWithContent
                            val curW = lerp(fromW, toW, t).coerceAtLeast(1f)
                            val curH = lerp(fromH, toH, t).coerceAtLeast(1f)
                            val sx = (curW / toW).coerceAtLeast(0.05f)
                            val sy = (curH / toH).coerceAtLeast(0.05f)
                            val curCornerPx = lerp(fromCornerPx, toCornerPx, t)
                            val rx = (curCornerPx / sx).coerceAtMost(size.width * 0.5f)
                            val ry = (curCornerPx / sy).coerceAtMost(size.height * 0.5f)
                            val wPx = size.width.roundToInt()
                            val hPx = size.height.roundToInt()
                            if (wPx > 0 && hPx > 0 && (toCoverCache[0] != wPx || toCoverCache[1] != hPx || toCoverCache[2] != lightFlag)) {
                                toCoverLayer.record(size = IntSize(wPx, hPx)) {
                                    this@drawWithContent.drawContent()
                                }
                                toCoverCache[0] = wPx
                                toCoverCache[1] = hPx
                                toCoverCache[2] = lightFlag
                            }
                            toClipPath.reset()
                            toClipPath.addRoundRect(
                                RoundRect(
                                    left = 0f,
                                    top = 0f,
                                    right = size.width,
                                    bottom = size.height,
                                    cornerRadius = CornerRadius(rx, ry),
                                ),
                            )
                            clipPath(toClipPath) {
                                if (toCoverCache[0] > 0) {
                                    drawLayer(toCoverLayer)
                                } else {
                                    this@drawWithContent.drawContent()
                                }
                                val strokePx = shelfRimWidthPx / ((sx + sy) * 0.5f)
                                val inset = strokePx * 0.5f
                                val rInsetX = (rx - inset).coerceAtLeast(0f)
                                val rInsetY = (ry - inset).coerceAtLeast(0f)
                                sharedRimPath.reset()
                                sharedRimPath.addRoundRect(
                                    RoundRect(
                                        left = inset,
                                        top = inset,
                                        right = (size.width - inset).coerceAtLeast(inset + 1f),
                                        bottom = (size.height - inset).coerceAtLeast(inset + 1f),
                                        cornerRadius = CornerRadius(rInsetX, rInsetY),
                                    ),
                                )
                                drawPath(
                                    path = sharedRimPath,
                                    color = shelfRimBaseColor.copy(alpha = shelfRimMaxAlpha),
                                    style = Stroke(width = strokePx),
                                )
                            }
                        },
                ) {
                    BookCover(
                        book = flight.toBook,
                        palette = palette,
                        width = toWDp,
                        height = toHDp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
