package com.squartor.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.screens.StageContourShadowCache
import com.squartor.reader.ui.screens.StageContourStrokeBrushCache
import com.squartor.reader.ui.screens.UpperArchGeometryCache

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
