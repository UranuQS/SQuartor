package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.Immutable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.layout.PrefetchScheduler
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DEFAULT_SHELF_LABEL
import com.squartor.reader.model.DEFAULT_SHELF_NAME
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27EmbeddedIconButton
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LiquidGlassDialog
import com.squartor.reader.ui.glass.LocalBookLaunchTracker
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPagerTransitioningState
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.ios27FilterPillTints
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassEffectState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intellij.lang.annotations.Language
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tanh

@Language("AGSL")
private const val AGSL_SERIES_TOP_PROGRESSIVE_BLUR = """
uniform shader uContent;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uMaxBlurPx;

half4 sampleClamped(float2 pt) {
    return uContent.eval(float2(pt.x, max(pt.y, 0.0)));
}

half4 main(float2 fragCoord) {
    if (fragCoord.y >= uFadeEnd) {
        return uContent.eval(fragCoord);
    }
    if (fragCoord.y <= uFadeStart) {
        return half4(0.0);
    }
    float t = clamp((fragCoord.y - uFadeStart) / max(uFadeEnd - uFadeStart, 1.0), 0.0, 1.0);
    float blurFactor = (1.0 - t) * (1.0 - t);
    float r = blurFactor * uMaxBlurPx;

    half4 acc = sampleClamped(fragCoord) * half(0.20);
    float r1 = 0.5 * r;
    acc += (
        sampleClamped(fragCoord + float2(1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-0.5, 0.8660254) * r1) +
        sampleClamped(fragCoord + float2(-1.0, 0.0) * r1) +
        sampleClamped(fragCoord + float2(-0.5, -0.8660254) * r1) +
        sampleClamped(fragCoord + float2(0.5, -0.8660254) * r1)
    ) * half(0.08);
    acc += (
        sampleClamped(fragCoord + float2(0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, 1.0) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, 0.5) * r) +
        sampleClamped(fragCoord + float2(-0.8660254, -0.5) * r) +
        sampleClamped(fragCoord + float2(0.0, -1.0) * r) +
        sampleClamped(fragCoord + float2(0.8660254, -0.5) * r)
    ) * half(0.053333);

    float s = t * t * (3.0 - 2.0 * t);
    float fadeAlpha = s * mix(0.65, 1.0, s);
    return acc * half(fadeAlpha);
}
"""

internal fun frostedSurfaceColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.68f)
    else Color(0xFF202026).copy(alpha = 0.52f)

internal fun frostedPillColor(palette: AppPalette): Color =
    if (palette.isLight) Color.White.copy(alpha = 0.76f)
    else Color(0xFF26262E).copy(alpha = 0.62f)

internal fun frostedModalColor(palette: AppPalette): Color =
    if (palette.isLight) Color(0xFFF7F7FA).copy(alpha = 0.96f)
    else Color(0xFF1A1A20).copy(alpha = 0.95f)

private enum class ShelfViewMode(val label: String) {
    Grid3("三列宫格"),
    ListView("列表视图"),
}

private enum class ShelfSortMode(val label: String) {
    Recent("按最近阅读"),
    Title("按书名排序"),
    Imported("按导入时间"),
    Progress("按阅读进度"),
}

private object SpineCreaseBitmapCache {
    private var cachedLightBitmap: ImageBitmap? = null
    private var cachedDarkBitmap: ImageBitmap? = null

    fun get(isLight: Boolean): ImageBitmap {
        val existing = if (isLight) cachedLightBitmap else cachedDarkBitmap
        if (existing != null) return existing
        val width = 64
        val bmp = android.graphics.Bitmap.createBitmap(width, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val colors = if (isLight) {
            intArrayOf(
                android.graphics.Color.argb(31, 0, 0, 0),
                android.graphics.Color.argb(41, 255, 255, 255),
                android.graphics.Color.TRANSPARENT,
            )
        } else {
            intArrayOf(
                android.graphics.Color.argb(61, 0, 0, 0),
                android.graphics.Color.argb(18, 255, 255, 255),
                android.graphics.Color.TRANSPARENT,
            )
        }
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(
                0f,
                0f,
                width.toFloat(),
                0f,
                colors,
                floatArrayOf(0f, 0.5f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), 1f, paint)
        return bmp.asImageBitmap().also {
            if (isLight) cachedLightBitmap = it else cachedDarkBitmap = it
        }
    }
}

private object SeriesVolumeMoreBadgeCache {
    private var cachedPx = -1
    private var cachedBitmap: ImageBitmap? = null

    fun get(sizePx: Int, strokePx: Float): ImageBitmap {
        val clampedPx = sizePx.coerceAtLeast(16)
        cachedBitmap?.let { existing ->
            if (cachedPx == clampedPx) return existing
        }
        val bmp = android.graphics.Bitmap.createBitmap(
            clampedPx,
            clampedPx,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bmp)
        val half = clampedPx * 0.5f
        val radius = (half - strokePx * 0.5f).coerceAtLeast(1f)
        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.argb((0.62f * 255f).roundToInt(), 0x0E, 0x10, 0x16)
        }
        canvas.drawCircle(half, half, radius, fillPaint)
        val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = strokePx
            color = android.graphics.Color.argb((0.22f * 255f).roundToInt(), 0xFF, 0xFF, 0xFF)
        }
        canvas.drawCircle(half, half, radius, strokePaint)
        val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.WHITE
        }
        val dotRadius = clampedPx * (1.25f / 24f)
        val dotSpread = clampedPx * (4.1f / 24f)
        canvas.drawCircle(half - dotSpread, half, dotRadius, dotPaint)
        canvas.drawCircle(half, half, dotRadius, dotPaint)
        canvas.drawCircle(half + dotSpread, half, dotRadius, dotPaint)
        return bmp.asImageBitmap().also {
            cachedPx = clampedPx
            cachedBitmap = it
        }
    }
}

private val SHELF_GRID_MAIN_SHAPE = RoundedCornerShape(12.dp)
private val SHELF_CARD_SHAPE = RoundedCornerShape(20.dp)
private val SHELF_LIST_COVER_SHAPE = RoundedCornerShape(8.dp)
private val SERIES_TILE_COVER_SHAPE = RoundedCornerShape(12.dp)
private val SERIES_VOLUME_ROW_SHAPE = RoundedCornerShape(14.dp)

private object CoverBitmapCache {
    private val cache = object : LruCache<String, ImageBitmap>(192) {}

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }

    fun put(key: String, bitmap: ImageBitmap) {
        synchronized(cache) {
            val existing = cache.get(key)
            if (existing == null || bitmap.width >= existing.width) {
                cache.put(key, bitmap)
            }
        }
    }

    fun trimMemory(level: Int) {
        if (level < 15) return
        synchronized(cache) {
            when {
                level >= 40 -> cache.evictAll()
                level >= 20 -> cache.trimToSize(48)
                else -> cache.trimToSize(96)
            }
        }
    }
}

private class SeriesModalLiveHolder {
    @Volatile
    var boundsT: Float = 0f

    @Volatile
    var contentAlpha: Float = 0f

    @Volatile
    var collapsedToGrid: Boolean = false

    @Volatile
    var lastSeriesKey: String? = null

    @Volatile
    var lastStackRect: Rect? = null

    val activeOverlayKeyState = mutableStateOf<String?>(null)

    val openTileRects = mutableMapOf<String, Rect>()
}

@Composable
private fun IsolatedRecomposeScope(content: @Composable () -> Unit) {
    content()
}

private class ShelfNineGridPagerHandle {
    var settledPage by mutableIntStateOf(0)
    var totalPages by mutableIntStateOf(0)
    var transitioningFromPage by mutableStateOf<Int?>(null)
    var isDraggingOrRebounding by mutableStateOf(false)
    val dragOffsetState = mutableFloatStateOf(0f)
    var onChevronFlipRequested: (() -> Unit)? = null

    fun resetToFirstPage() {
        settledPage = 0
        transitioningFromPage = null
        isDraggingOrRebounding = false
        dragOffsetState.floatValue = 0f
    }
}

@Composable
private fun ShelfNineGridPager(
    blocks: List<ShelfBookBlock>,
    handle: ShelfNineGridPagerHandle,
    containerWidthDp: Dp,
    containerHeightDp: Dp,
    shelfBoxTopInRootPx: Float,
    topEdgeClearance: Dp,
    searchSlotHeightDp: Dp,
    searchExpandFractionProvider: () -> Float,
    dockPillTopFromBottom: Dp,
    topInset: Dp,
    bottomInset: Dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    isActiveRenderTarget: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
    onVisualStateChanged: () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop

    val pages = remember(blocks) { blocks.chunked(9) }
    val totalPages = pages.size
    LaunchedEffect(totalPages, isActiveRenderTarget) {
        if (isActiveRenderTarget) {
            handle.totalPages = totalPages
        }
        if (totalPages == 0) {
            handle.settledPage = 0
        } else if (handle.settledPage >= totalPages) {
            handle.settledPage = totalPages - 1
        }
    }

    val gridBaseTopDp = topEdgeClearance + 4.dp
    val chevronTopDp = (containerHeightDp - (dockPillTopFromBottom + 2.dp) - 28.dp).coerceAtLeast(gridBaseTopDp + 240.dp)
    val sharedRecentBoundsState = LocalReadingNowRecentCoverBoundsPxState.current
    val sharedBoundsVal = sharedRecentBoundsState?.value ?: Offset.Unspecified
    val (recentCoverTopDp, recentCoverBottomDp) = if (sharedBoundsVal.isSpecified) {
        with(density) {
            (sharedBoundsVal.x - shelfBoxTopInRootPx).toDp() to
                (sharedBoundsVal.y - shelfBoxTopInRootPx).toDp()
        }
    } else {
        computeReadingNowFallbackRecentCoverBoundsDp(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            topInsetDp = topInset,
            bottomInsetDp = bottomInset,
        )
    }

    val restingGeometry = remember(
        containerWidthDp,
        containerHeightDp,
        gridBaseTopDp,
        chevronTopDp,
        recentCoverTopDp,
        recentCoverBottomDp,
    ) {
        computeAlignedShelfGridGeometry(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            gridBaseTopDp = gridBaseTopDp,
            searchShiftDp = 0.dp,
            chevronTopDp = chevronTopDp,
            recentCoverTopDp = recentCoverTopDp,
            recentCoverBottomDp = recentCoverBottomDp,
        )
    }
    val searchFrac = searchExpandFractionProvider().coerceIn(0f, 1f)
    val activeGeometry = if (searchFrac <= 0.001f) {
        restingGeometry
    } else {
        computeAlignedShelfGridGeometry(
            containerWidthDp = containerWidthDp,
            containerHeightDp = containerHeightDp,
            gridBaseTopDp = gridBaseTopDp,
            searchShiftDp = searchSlotHeightDp * searchFrac,
            chevronTopDp = chevronTopDp,
            recentCoverTopDp = recentCoverTopDp,
            recentCoverBottomDp = recentCoverBottomDp,
        )
    }

    var transitionDirection by remember { mutableIntStateOf(0) }
    var transitionStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var transitionInStartOffsetPx by remember { mutableFloatStateOf(0f) }
    var reboundJob by remember { mutableStateOf<Job?>(null) }
    var activeFlipJob by remember { mutableStateOf<Job?>(null) }
    var activeFlipToken by remember { mutableIntStateOf(0) }
    var catchBaseOffsetPx by remember { mutableFloatStateOf(0f) }
    var catchGapCorrectionPx by remember { mutableFloatStateOf(0f) }
    val flipProgress = remember { Animatable(1f) }
    val latestOnVisualStateChanged by rememberUpdatedState(onVisualStateChanged)

    val row1TopBasePx = with(density) { gridBaseTopDp.toPx() }
    val row3BottomRestPx = with(density) {
        (restingGeometry.row1TopDp + restingGeometry.rowHeightDp * 3f + restingGeometry.rowGapDp * 2f).toPx()
    }
    val containerHPx = with(density) { containerHeightDp.toPx() }
    val gridPagePitchPx = (row3BottomRestPx - row1TopBasePx + with(density) { 28.dp.toPx() })
        .coerceAtLeast(with(density) { 360.dp.toPx() })
    val travelOutPx = (row3BottomRestPx + with(density) { 24.dp.toPx() })
        .coerceAtLeast(with(density) { 480.dp.toPx() })
    val travelInPx = (containerHPx - row1TopBasePx + with(density) { 24.dp.toPx() })
        .coerceAtLeast(with(density) { 480.dp.toPx() })
    val previewBridgeUpPx = with(density) { VERTICAL_PAGE_PREVIEW_BRIDGE_UP_DP.dp.toPx().coerceAtLeast(1f) }
    val previewBridgeDownPx = with(density) { VERTICAL_PAGE_PREVIEW_BRIDGE_DOWN_DP.dp.toPx().coerceAtLeast(1f) }
    val previewEdgeMarginPx = with(density) { 4.dp.toPx() }

    val metricsRef = remember {
        floatArrayOf(gridPagePitchPx, travelOutPx, travelInPx, row3BottomRestPx)
    }
    metricsRef[0] = gridPagePitchPx
    metricsRef[1] = travelOutPx
    metricsRef[2] = travelInPx
    metricsRef[3] = row3BottomRestPx

    fun computePreviewOffsetPx(pullPx: Float, dir: Int): Float =
        computeVerticalPagePreviewOffsetPx(
            pullPx = pullPx,
            dir = dir,
            pitchPx = metricsRef[0],
            travelInPx = metricsRef[2],
            itemHeightPx = metricsRef[3],
            topBoundaryLocalPx = 0f,
            previewEdgeMarginPx = previewEdgeMarginPx,
            previewBridgeUpPx = previewBridgeUpPx,
            previewBridgeDownPx = previewBridgeDownPx,
        )

    fun computeAdjustedPreviewOffsetPx(pullPx: Float, dir: Int): Float {
        val raw = computePreviewOffsetPx(pullPx, dir)
        val correction = catchGapCorrectionPx
        if (abs(correction) <= 0.5f) return raw
        val decay = (1f - (abs(pullPx - catchBaseOffsetPx) / previewBridgeUpPx).coerceIn(0f, 1f))
        return raw + correction * decay
    }

    fun evalOutOffsetPx(): Float =
        evalVerticalPageOutOffsetPx(
            progress = flipProgress.value,
            direction = transitionDirection,
            startOffsetPx = transitionStartOffsetPx,
            inStartOffsetPx = transitionInStartOffsetPx,
            travelOutPx = metricsRef[1],
            travelInPx = metricsRef[2],
        )

    fun evalActiveOffsetPx(): Float {
        val from = handle.transitioningFromPage
        val curDir = transitionDirection
        return if (from != null && curDir != 0) {
            val flipEase = UnifiedVerticalPageFlipEasing.transform(flipProgress.value.coerceIn(0f, 1f))
            transitionInStartOffsetPx * (1f - flipEase)
        } else {
            handle.dragOffsetState.floatValue
        }
    }

    fun triggerPageFlip(
        targetPage: Int,
        direction: Int,
        outStartOffsetPx: Float? = null,
        inStartOffsetPx: Float? = null,
    ) {
        if (totalPages <= 1) return
        val clampedTarget = targetPage.coerceIn(0, totalPages - 1)
        if (clampedTarget == handle.settledPage && handle.transitioningFromPage == null) return
        reboundJob?.cancel()
        reboundJob = null
        handle.isDraggingOrRebounding = false
        catchGapCorrectionPx = 0f

        val curFrom = handle.transitioningFromPage
        val curActive = handle.settledPage
        val wasFlipping = curFrom != null && transitionDirection != 0
        val snapActiveY = if (wasFlipping) evalActiveOffsetPx() else 0f
        val snapOutY = if (wasFlipping) evalOutOffsetPx() else 0f
        if (wasFlipping && clampedTarget == curActive && outStartOffsetPx == null) {
            return
        }

        val myToken = ++activeFlipToken
        activeFlipJob?.cancel()
        activeFlipJob = null

        val oldPage = curActive
        val unifiedSpanPx = maxOf(metricsRef[1], metricsRef[2]).coerceAtLeast(1f)
        val resolvedOutStart = outStartOffsetPx ?: if (wasFlipping) snapActiveY else 0f
        val resolvedInStart = inStartOffsetPx ?: if (wasFlipping && clampedTarget == curFrom) {
            snapOutY
        } else if (direction > 0) {
            unifiedSpanPx
        } else {
            -unifiedSpanPx
        }
        val remainingOut = if (direction > 0) {
            (metricsRef[1] + resolvedOutStart).coerceAtLeast(0f)
        } else {
            (metricsRef[2] - resolvedOutStart).coerceAtLeast(0f)
        }
        val maxDelta = maxOf(abs(resolvedInStart), remainingOut)
        val durationMs = (340f * (maxDelta / unifiedSpanPx).coerceIn(0.45f, 1f))
            .roundToInt()
            .coerceIn(160, 340)

        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        activeFlipJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                flipProgress.snapTo(0f)
                handle.transitioningFromPage = oldPage
                transitionDirection = direction
                transitionStartOffsetPx = resolvedOutStart
                transitionInStartOffsetPx = resolvedInStart
                handle.dragOffsetState.floatValue = 0f
                handle.settledPage = clampedTarget
                flipProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                )
            } finally {
                if (activeFlipToken == myToken) {
                    activeFlipJob = null
                    handle.transitioningFromPage = null
                    transitionDirection = 0
                    transitionStartOffsetPx = 0f
                    transitionInStartOffsetPx = 0f
                    latestOnVisualStateChanged()
                }
            }
        }
    }

    if (isActiveRenderTarget) {
        SideEffect {
            handle.totalPages = totalPages
            handle.onChevronFlipRequested = {
                val last = (totalPages - 1).coerceAtLeast(0)
                if (handle.settledPage >= last) {
                    triggerPageFlip(targetPage = 0, direction = -1)
                } else {
                    triggerPageFlip(targetPage = handle.settledPage + 1, direction = +1)
                }
            }
        }
    }

    val safePageIndex = handle.settledPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val dragPreviewDir by remember(totalPages, safePageIndex) {
        derivedStateOf {
            if (handle.transitioningFromPage != null || totalPages <= 1) {
                0
            } else {
                val d = handle.dragOffsetState.floatValue
                when {
                    d < -1.5f && safePageIndex < totalPages - 1 -> 1
                    d > 1.5f && safePageIndex > 0 -> -1
                    else -> 0
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(totalPages) {
                if (totalPages <= 1) return@pointerInput
                val triggerThresholdPx = with(density) { 28.dp.toPx() }
                val wallMaxPullPx = with(density) { 58.dp.toPx() }
                val velocityTracker = VelocityTracker()
                var baseOffsetPx = 0f
                var cumulativeDy = 0f

                fun startRebound(vy: Float) {
                    reboundJob?.cancel()
                    handle.isDraggingOrRebounding = true
                    reboundJob = scope.launch {
                        try {
                            animate(
                                initialValue = handle.dragOffsetState.floatValue,
                                targetValue = 0f,
                                initialVelocity = (vy * 0.45f).coerceIn(-2400f, 2400f),
                                animationSpec = spring(
                                    dampingRatio = 0.74f,
                                    stiffness = 420f,
                                ),
                            ) { value, _ ->
                                handle.dragOffsetState.floatValue = value
                            }
                            catchGapCorrectionPx = 0f
                        } finally {
                            handle.dragOffsetState.floatValue = 0f
                            handle.isDraggingOrRebounding = false
                        }
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = {
                        reboundJob?.cancel()
                        reboundJob = null
                        handle.isDraggingOrRebounding = true
                        val curFrom = handle.transitioningFromPage
                        if (curFrom != null && transitionDirection != 0) {
                            val curTo = handle.settledPage
                            val snapActiveY = evalActiveOffsetPx()
                            val snapOutY = evalOutOffsetPx()
                            activeFlipToken++
                            activeFlipJob?.cancel()
                            activeFlipJob = null
                            handle.transitioningFromPage = null
                            transitionDirection = 0
                            transitionStartOffsetPx = 0f
                            transitionInStartOffsetPx = 0f
                            if (curFrom in pages.indices && abs(snapOutY) <= abs(snapActiveY)) {
                                handle.settledPage = curFrom
                                val previewDir = if (curTo > curFrom) +1 else -1
                                baseOffsetPx = snapOutY
                                handle.dragOffsetState.floatValue = snapOutY
                                catchBaseOffsetPx = snapOutY
                                catchGapCorrectionPx = snapActiveY - computePreviewOffsetPx(snapOutY, previewDir)
                            } else {
                                val previewDir = if (curFrom > curTo) +1 else -1
                                baseOffsetPx = snapActiveY
                                handle.dragOffsetState.floatValue = snapActiveY
                                catchBaseOffsetPx = snapActiveY
                                catchGapCorrectionPx = if (curFrom in pages.indices) {
                                    snapOutY - computePreviewOffsetPx(snapActiveY, previewDir)
                                } else {
                                    0f
                                }
                            }
                        } else {
                            catchGapCorrectionPx = 0f
                            baseOffsetPx = handle.dragOffsetState.floatValue
                        }
                        cumulativeDy = 0f
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        cumulativeDy += dragAmount
                        if (abs(cumulativeDy) > touchSlop * 0.4f) {
                            change.consume()
                        }
                        val curPage = handle.settledPage
                        val rawOffset = baseOffsetPx + cumulativeDy
                        val atStart = curPage <= 0 && rawOffset > 0f
                        val atEnd = curPage >= totalPages - 1 && rawOffset < 0f
                        handle.dragOffsetState.floatValue = if (atStart || atEnd) {
                            val absRaw = abs(rawOffset)
                            val sign = if (rawOffset >= 0f) 1f else -1f
                            val rubber = (absRaw * 0.46f) / (1f + absRaw / (wallMaxPullPx * 1.55f))
                            sign * rubber.coerceAtMost(wallMaxPullPx)
                        } else {
                            val pullCap = maxOf(metricsRef[0] * 1.08f, wallMaxPullPx * 3.4f)
                            rawOffset.coerceIn(-pullCap, pullCap)
                        }
                    },
                    onDragEnd = {
                        val curPage = handle.settledPage
                        val vy = velocityTracker.calculateVelocity().y
                        val currentPull = handle.dragOffsetState.floatValue
                        val unifiedSpanPx = maxOf(metricsRef[1], metricsRef[2])
                        when {
                            (currentPull < -triggerThresholdPx || vy < -320f) && curPage < totalPages - 1 -> {
                                handle.isDraggingOrRebounding = false
                                val inStart = if (currentPull < -0.5f) {
                                    computeAdjustedPreviewOffsetPx(currentPull, +1)
                                } else {
                                    unifiedSpanPx
                                }
                                triggerPageFlip(
                                    targetPage = curPage + 1,
                                    direction = +1,
                                    outStartOffsetPx = currentPull,
                                    inStartOffsetPx = inStart,
                                )
                            }
                            (currentPull > triggerThresholdPx || vy > 320f) && curPage > 0 -> {
                                handle.isDraggingOrRebounding = false
                                val inStart = if (currentPull > 0.5f) {
                                    computeAdjustedPreviewOffsetPx(currentPull, -1)
                                } else {
                                    -unifiedSpanPx
                                }
                                triggerPageFlip(
                                    targetPage = curPage - 1,
                                    direction = -1,
                                    outStartOffsetPx = currentPull,
                                    inStartOffsetPx = inStart,
                                )
                            }
                            else -> startRebound(vy)
                        }
                    },
                    onDragCancel = {
                        startRebound(0f)
                    },
                )
            },
    ) {
        val previewPageIdx = safePageIndex + dragPreviewDir
        if (dragPreviewDir != 0 && previewPageIdx in pages.indices) {
            val previewDir = dragPreviewDir
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = computeAdjustedPreviewOffsetPx(handle.dragOffsetState.floatValue, previewDir)
                    },
            ) {
                ShelfNineBookPage(
                    pageBlocks = pages[previewPageIdx],
                    geometry = activeGeometry,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = false,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                )
            }
        }

        val fromIdx = handle.transitioningFromPage
        if (fromIdx != null && fromIdx in pages.indices && transitionDirection != 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = flipProgress.value.coerceIn(0f, 1f)
                        translationY = evalOutOffsetPx()
                        alpha = 1f - ((p - 0.86f) / 0.14f).coerceIn(0f, 1f)
                    },
            ) {
                ShelfNineBookPage(
                    pageBlocks = pages[fromIdx],
                    geometry = activeGeometry,
                    palette = palette,
                    isSelectionMode = isSelectionMode,
                    selectedBookIds = selectedBookIds,
                    trackCoords = false,
                    activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                    seriesSlotAlpha = seriesSlotAlpha,
                    onBlockPlaced = onBlockPlaced,
                    onBlockClick = onBlockClick,
                    onBlockLongClick = onBlockLongClick,
                )
            }
        }

        val activeBooks = pages.getOrNull(safePageIndex).orEmpty()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = evalActiveOffsetPx()
                },
        ) {
            ShelfNineBookPage(
                pageBlocks = activeBooks,
                geometry = activeGeometry,
                palette = palette,
                isSelectionMode = isSelectionMode,
                selectedBookIds = selectedBookIds,
                trackCoords = isActiveRenderTarget && handle.transitioningFromPage == null,
                activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                seriesSlotAlpha = seriesSlotAlpha,
                onBlockPlaced = onBlockPlaced,
                onBlockClick = onBlockClick,
                onBlockLongClick = onBlockLongClick,
            )
        }
    }
}

@Composable
private fun ShelfNineBookPage(
    pageBlocks: List<ShelfBookBlock>,
    geometry: AlignedShelfGridGeometry,
    palette: AppPalette,
    isSelectionMode: Boolean,
    selectedBookIds: Set<String>,
    trackCoords: Boolean,
    activeSeriesOverlayKeyState: State<String?>?,
    seriesSlotAlpha: () -> Float,
    onBlockPlaced: (ShelfBookBlock, LayoutCoordinates) -> Unit,
    onBlockClick: (ShelfBookBlock, Rect?) -> Unit,
    onBlockLongClick: (ShelfBookBlock) -> Unit,
) {
    val coverDims = geometry.coverWidthDp to geometry.coverHeightDp
    val isLight = palette.isLight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = geometry.row1TopDp),
        verticalArrangement = Arrangement.spacedBy(geometry.rowGapDp),
    ) {
        for (rowIdx in 0 until 3) {
            val start = rowIdx * 3
            val rowBlocks = if (start < pageBlocks.size) {
                pageBlocks.subList(start, minOf(start + 3, pageBlocks.size))
            } else {
                emptyList()
            }
            if (rowIdx > 0 && rowBlocks.isEmpty()) {
                Spacer(modifier = Modifier.height(geometry.rowHeightDp))
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(geometry.rowHeightDp)
                        .drawBehind {
                            val ledgeInsetPx = 14.dp.toPx()
                            val ledgeWidthPx = (size.width - ledgeInsetPx * 2f).coerceAtLeast(1f)
                            val coverBaselineY = geometry.coverHeightDp.toPx()
                            val shadowTopY = (coverBaselineY - 0.5.dp.toPx()).coerceAtLeast(0f)
                            val shadowHeightPx = 6.dp.toPx()
                            val shadowPeakAlpha = if (isLight) 0.085f else 0.34f
                            // Soft edge-tapered contact shadow beneath cover baseline (coverH - 0.5.dp to coverH + 5.5.dp)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = shadowPeakAlpha * 0.45f),
                                    0.22f to Color.Black.copy(alpha = shadowPeakAlpha),
                                    0.65f to Color.Black.copy(alpha = shadowPeakAlpha * 0.38f),
                                    1.0f to Color.Transparent,
                                    startY = shadowTopY,
                                    endY = shadowTopY + shadowHeightPx,
                                ),
                                topLeft = Offset(ledgeInsetPx + 4.dp.toPx(), shadowTopY),
                                size = Size((ledgeWidthPx - 8.dp.toPx()).coerceAtLeast(1f), shadowHeightPx),
                            )
                            // Whisper-thin 1.dp horizontal shelf lip (top specular hairline + under-hairline, horizontally edge-faded)
                            val topLipPeak = Color.White.copy(alpha = if (isLight) 0.72f else 0.11f)
                            val underLipPeak = Color.Black.copy(alpha = if (isLight) 0.055f else 0.42f)
                            val halfLipPx = 0.5.dp.toPx().coerceAtLeast(0.5f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.08f to topLipPeak,
                                    0.92f to topLipPeak,
                                    1.0f to Color.Transparent,
                                    startX = ledgeInsetPx,
                                    endX = size.width - ledgeInsetPx,
                                ),
                                topLeft = Offset(ledgeInsetPx, coverBaselineY),
                                size = Size(ledgeWidthPx, halfLipPx),
                            )
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.08f to underLipPeak,
                                    0.92f to underLipPeak,
                                    1.0f to Color.Transparent,
                                    startX = ledgeInsetPx,
                                    endX = size.width - ledgeInsetPx,
                                ),
                                topLeft = Offset(ledgeInsetPx, coverBaselineY + halfLipPx),
                                size = Size(ledgeWidthPx, halfLipPx),
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        for (col in 0 until 3) {
                            val block = rowBlocks.getOrNull(col)
                            if (block != null) {
                                key(block.key) {
                                    val blockSelected = block.books.all { it.id in selectedBookIds }
                                    val partiallySelected = !blockSelected && block.books.any { it.id in selectedBookIds }
                                    val onCoverPlacedItem = remember(block.key, trackCoords) {
                                        if (trackCoords) {
                                            { coords: LayoutCoordinates -> onBlockPlaced(block, coords) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onClickItem = remember(block) {
                                        { bounds: Rect? -> onBlockClick(block, bounds) }
                                    }
                                    val onLongClickItem = remember(block) {
                                        { onBlockLongClick(block) }
                                    }
                                    Box(modifier = Modifier.width(geometry.coverWidthDp)) {
                                        ShelfGrid3Item(
                                            block = block,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = blockSelected,
                                            isPartial = partiallySelected,
                                            activeSeriesOverlayKeyState = activeSeriesOverlayKeyState,
                                            seriesSlotAlpha = seriesSlotAlpha,
                                            overrideCoverDimensions = coverDims,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onClickItem,
                                            onLongClick = onLongClickItem,
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(geometry.coverWidthDp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LazyItemScope.ShelfPlacementListItemBox(
    suppressPlacementState: State<Boolean>,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.animateItem(
            placementSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 480f,
            ),
        ),
    ) {
        content()
    }
}

private fun smoothstepSeries(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun lerpRectBounds(a: Rect, b: Rect, t: Float): Rect {
    val f = t.coerceIn(0f, 1f)
    return Rect(
        left = lerpSeriesFloat(a.left, b.left, f),
        top = lerpSeriesFloat(a.top, b.top, f),
        right = lerpSeriesFloat(a.right, b.right, f),
        bottom = lerpSeriesFloat(a.bottom, b.bottom, f),
    )
}

internal fun trimShelfCoverCache(level: Int) {
    CoverBitmapCache.trimMemory(level)
}

@Composable
fun BookCover(
    book: BookEntry,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    width: Dp = 96.dp,
    height: Dp = 136.dp,
    cornerRadius: Dp = 12.dp,
) {
    val coverPath = book.coverPath?.takeIf { it.isNotBlank() }
    val fastCached = remember(book.id, coverPath) {
        CoverAssetCache.getThumb(book.id) ?: coverPath?.let { CoverBitmapCache.get(it) }
    }
    val upgradeTick = if (coverPath != null && (fastCached == null || fastCached.width < 360)) {
        CoverAssetCache.versionTick
    } else {
        0
    }
    val initialCached = remember(book.id, coverPath, upgradeTick) {
        CoverAssetCache.getThumb(book.id) ?: coverPath?.let { CoverBitmapCache.get(it) }
    }

    if (coverPath == null) {
        BookCoverFrame(
            palette = palette,
            modifier = modifier,
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            showPlaceholderBacking = true,
        ) {
            TypographicCoverPlaceholder(
                book = book,
                palette = palette,
                isCompact = width < 72.dp || height < 96.dp,
            )
        }
        return
    }

    if (initialCached != null) {
        BookCoverFrame(
            palette = palette,
            modifier = modifier,
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            showPlaceholderBacking = false,
        ) {
            Image(
                bitmap = initialCached,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    AsyncBookCoverContent(
        book = book,
        coverPath = coverPath,
        palette = palette,
        modifier = modifier,
        width = width,
        height = height,
        cornerRadius = cornerRadius,
    )
}

@Composable
private fun BookCoverFrame(
    palette: AppPalette,
    modifier: Modifier,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    showPlaceholderBacking: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val isLight = palette.isLight
    val clipModifier = if (cornerRadius > 0.dp) {
        val shape = when (cornerRadius) {
            12.dp -> SHELF_GRID_MAIN_SHAPE
            8.dp -> SHELF_LIST_COVER_SHAPE
            else -> remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
        }
        Modifier.clip(shape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .then(clipModifier)
            .then(
                if (showPlaceholderBacking) {
                    Modifier.background(
                        if (palette.isLight) Color(0xFFEAE8E3) else Color(0xFF1F1F25),
                    )
                } else {
                    Modifier
                },
            )
            .drawWithContent {
                drawContent()
                val w = size.width
                val creaseW = 6.dp.toPx().coerceAtMost(w)
                if (w > 0.5f && creaseW > 0.5f) {
                    drawImage(
                        image = SpineCreaseBitmapCache.get(isLight),
                        dstSize = androidx.compose.ui.unit.IntSize(
                            width = creaseW.roundToInt().coerceAtLeast(1),
                            height = size.height.roundToInt().coerceAtLeast(1),
                        ),
                    )
                }
            },
        content = content,
    )
}

@Composable
private fun AsyncBookCoverContent(
    book: BookEntry,
    coverPath: String,
    palette: AppPalette,
    modifier: Modifier,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
) {
    val density = LocalDensity.current
    val targetWidthPx = with(density) { width.roundToPx().coerceIn(360, 720) }
    val targetHeightPx = with(density) { height.roundToPx().coerceIn(520, 960) }
    var loadFailed by remember(book.id, coverPath) { mutableStateOf(false) }

    val syncCached = remember(book.id, coverPath) {
        CoverAssetCache.getThumb(book.id)
            ?: CoverBitmapCache.get(coverPath)?.also {
                CoverAssetCache.putThumbIfAbsent(book.id, coverPath, it)
            }
    }
    val loaded by produceState<ImageBitmap?>(initialValue = syncCached, book.id, coverPath) {
        val globalCached = CoverAssetCache.getThumb(book.id)
        if (globalCached != null && globalCached.width >= 360) {
            loadFailed = false
            value = globalCached
            return@produceState
        }
        val cached = CoverBitmapCache.get(coverPath)
        if (cached != null && cached.width >= 360) {
            CoverAssetCache.putThumbIfAbsent(book.id, coverPath, cached)
            loadFailed = false
            value = cached
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(coverPath)
                if (!file.exists() || !file.isFile) return@runCatching null
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null
                val minSampleWidthPx = targetWidthPx.coerceAtLeast(380)
                val minSampleHeightPx = targetHeightPx.coerceAtLeast(560)
                var sampleSize = 1
                while (
                    boundsOpts.outWidth / (sampleSize * 2) >= minSampleWidthPx &&
                    boundsOpts.outHeight / (sampleSize * 2) >= minSampleHeightPx
                ) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                }
                val rawDecoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                    ?: return@runCatching null
                val maxCapW = (targetWidthPx * 1.25f).roundToInt().coerceAtLeast(440)
                val maxCapH = (targetHeightPx * 1.25f).roundToInt().coerceAtLeast(640)
                val boundedBmp = if (rawDecoded.width > maxCapW || rawDecoded.height > maxCapH) {
                    val scale = minOf(
                        maxCapW.toFloat() / rawDecoded.width.coerceAtLeast(1),
                        maxCapH.toFloat() / rawDecoded.height.coerceAtLeast(1),
                    )
                    val dstW = (rawDecoded.width * scale).roundToInt().coerceAtLeast(1)
                    val dstH = (rawDecoded.height * scale).roundToInt().coerceAtLeast(1)
                    android.graphics.Bitmap.createScaledBitmap(rawDecoded, dstW, dstH, true).also {
                        if (it !== rawDecoded) rawDecoded.recycle()
                    }
                } else {
                    rawDecoded
                }
                boundedBmp.asImageBitmap().also {
                    CoverBitmapCache.put(coverPath, it)
                    CoverAssetCache.putThumbIfAbsent(book.id, coverPath, it)
                }
            }.getOrNull()
        }
        if (decoded != null) {
            loadFailed = false
            value = decoded
        } else {
            loadFailed = true
            value = null
        }
    }

    val isLoading = loaded == null && !loadFailed
    val coverAlpha = remember(book.id, coverPath) {
        Animatable(if (syncCached != null) 1f else 0f)
    }
    LaunchedEffect(book.id, coverPath, loaded != null) {
        if (loaded != null) {
            if (coverAlpha.value < 0.999f) {
                coverAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
        } else if (coverAlpha.value != 0f) {
            coverAlpha.snapTo(0f)
        }
    }
    val effectiveAlpha = coverAlpha.value
    val showPlaceholderBacking = loadFailed || loaded == null || effectiveAlpha < 0.999f

    BookCoverFrame(
        palette = palette,
        modifier = modifier,
        width = width,
        height = height,
        cornerRadius = cornerRadius,
        showPlaceholderBacking = showPlaceholderBacking,
    ) {
        if (loadFailed) {
            TypographicCoverPlaceholder(
                book = book,
                palette = palette,
                isCompact = width < 72.dp || height < 96.dp,
            )
        } else {
            if (isLoading || effectiveAlpha < 0.999f) {
                CoverSkeletonShimmer(palette = palette)
            }
            loaded?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (effectiveAlpha < 0.999f) {
                                Modifier.graphicsLayer { alpha = effectiveAlpha }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun CoverSkeletonShimmer(palette: AppPalette) {
    val baseColor = if (palette.isLight) Color(0xFFEBE9E4) else Color(0xFF22222A)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseColor),
    )
}

@Composable
private fun TypographicCoverPlaceholder(
    book: BookEntry,
    palette: AppPalette,
    isCompact: Boolean,
) {
    val displayTitle = remember(book.title) { cleanBookTitle(book.title) }
    val isSingleAsciiToken = remember(displayTitle) {
        displayTitle.isNotEmpty() && displayTitle.none { it.isWhitespace() || it.code > 127 }
    }
    val bgTop = if (palette.isLight) {
        Color(0xFFFAF8F5)
    } else {
        Color(0xFF25252C)
    }
    val bgBottom = if (palette.isLight) {
        Color(0xFFEDEAE4)
    } else {
        Color(0xFF1B1B21)
    }
    val spineColor = if (palette.isLight) {
        palette.primary.copy(alpha = 0.82f)
    } else {
        palette.accentText.copy(alpha = 0.76f)
    }
    val spineWidth = if (isCompact) 5.dp else 8.dp
    val coverBgBrush = remember(bgTop, bgBottom) {
        Brush.linearGradient(listOf(bgTop, bgBottom))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(coverBgBrush),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(spineWidth)
                .background(spineColor),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = spineWidth + (if (isCompact) 5.dp else 8.dp),
                    top = if (isCompact) 8.dp else 12.dp,
                    end = if (isCompact) 5.dp else 8.dp,
                    bottom = if (isCompact) 6.dp else 10.dp,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = displayTitle,
                color = palette.text.copy(alpha = 0.92f),
                fontSize = if (isCompact) 10.5.sp else 12.sp,
                lineHeight = if (isCompact) 13.5.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (isCompact) 2 else if (isSingleAsciiToken) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (!isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = book.author.ifBlank { "佚名" },
                        color = palette.muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = book.formatLabel,
                        color = palette.accentText.copy(alpha = 0.85f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private val SERIES_SUFFIX_PATTERNS = listOf(
    Regex("""[\s\-_:：·.]*[(（\[]?\s*(?:第|卷|vol(?:ume)?\.?\s*)\s*[\d一二三四五六七八九十百千万零〇两]+\s*(?:卷|册|集|话|章|部)?\s*[)）\]]?\s*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]*第?\s*[\d一二三四五六七八九十百千万零〇两]+\s*(?:卷|册|集)\s*(?:番外|外传|外傳|短篇|特典|if线|if線|bd|dvd).*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+(?:番外|外传|外傳|短篇|特典|if线|if線|后日谈|後日談).*$""", RegexOption.IGNORE_CASE),
    Regex("""[\s\-_:：·.]+[\d一二三四五六七八九十百千万零〇两]{1,4}\s*(?:[(（][^)）]*[)）])?\s*$""", RegexOption.IGNORE_CASE),
)

private val VOLUME_EXTRACT_PATTERNS = listOf(
    Regex("""(?:第|卷|vol(?:ume)?\.?\s*)\s*([0-9]+)""", RegexOption.IGNORE_CASE),
    Regex("""([0-9]+)\s*(?:卷|册|集)\s*$""", RegexOption.IGNORE_CASE),
    Regex("""(?:第|卷)\s*([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)?"""),
    Regex("""([一二三四五六七八九十百千万零〇两]+)\s*(?:卷|册|集)\s*$"""),
    Regex("""[\s\-_:：·.]([0-9]{1,3})\s*$"""),
)

private fun chineseDigitValue(ch: Char): Int = when (ch) {
    '零', '〇' -> 0
    '一', '壹' -> 1
    '二', '两', '兩', '贰', '貳' -> 2
    '三', '叁', '參' -> 3
    '四', '肆' -> 4
    '五', '伍' -> 5
    '六', '陆', '陸' -> 6
    '七', '柒' -> 7
    '八', '捌' -> 8
    '九', '玖' -> 9
    else -> -1
}

private fun chineseUnitValue(ch: Char): Int = when (ch) {
    '十', '拾' -> 10
    '百', '佰' -> 100
    '千', '仟' -> 1000
    '万', '萬' -> 10000
    else -> -1
}

internal fun parseChineseInt(raw: String): Int? {
    if (raw.isEmpty()) return null
    raw.toIntOrNull()?.let { return it }
    var total = 0
    var current = 0
    var hasMatched = false
    for (ch in raw) {
        if (ch == '廿') {
            hasMatched = true
            total += 20
            current = 0
            continue
        }
        val d = chineseDigitValue(ch)
        if (d >= 0) {
            current = d
            hasMatched = true
            continue
        }
        val u = chineseUnitValue(ch)
        if (u > 0) {
            hasMatched = true
            val mult = if (current == 0) 1 else current
            total += mult * u
            current = 0
        }
    }
    total += current
    return if (hasMatched && total > 0) total else null
}

private fun extractVolumeNumber(title: String): Int? {
    val cleaned = cleanBookTitle(title)
    for (pattern in VOLUME_EXTRACT_PATTERNS) {
        val match = pattern.find(cleaned) ?: continue
        val group = match.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: continue
        parseChineseInt(group)?.let { return it }
    }
    return null
}

private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val SERIES_KEY_STRIP_REGEX = Regex("""[\s\-_·・:：,，.。!！?？\[\]【】()（）]+""")

private fun normalizeSeriesBaseTitle(rawTitle: String): String {
    val cleaned = cleanBookTitle(rawTitle).trim()
    var s = cleaned
    for (regex in SERIES_SUFFIX_PATTERNS) {
        s = s.replace(regex, "").trim()
    }
    s = s.replace(MULTI_SPACE_REGEX, " ").trim()
    return s.ifEmpty { cleaned }
}

private fun normalizeSeriesKey(baseTitle: String): String =
    baseTitle.lowercase()
        .replace(SERIES_KEY_STRIP_REGEX, "")

fun buildShelfBookBlocks(books: List<BookEntry>): List<ShelfBookBlock> {
    if (books.isEmpty()) return emptyList()

    val groups = linkedMapOf<String, MutableList<BookEntry>>()
    val groupTitles = linkedMapOf<String, String>()
    val ungroupedBooks = mutableListOf<BookEntry>()
    val cleanTitleCache = HashMap<String, String>(books.size * 2)
    val volumeCache = HashMap<String, Int?>(books.size * 2)

    fun cachedCleanTitle(book: BookEntry): String =
        cleanTitleCache.getOrPut(book.id) { cleanBookTitle(book.title) }

    fun cachedVolume(book: BookEntry): Int? =
        if (volumeCache.containsKey(book.id)) volumeCache[book.id]
        else extractVolumeNumber(book.title).also { volumeCache[book.id] = it }

    for (book in books) {
        val rawOverride = book.seriesOverride?.trim()?.takeIf { it.isNotEmpty() }
        if (rawOverride == "__ungrouped__") {
            ungroupedBooks.add(book)
            continue
        }
        val baseTitle = if (rawOverride != null) {
            normalizeSeriesBaseTitle(rawOverride)
        } else {
            normalizeSeriesBaseTitle(book.title)
        }
        val normalizedKey = normalizeSeriesKey(baseTitle)
        val key = "series::$normalizedKey"
        groups.getOrPut(key) { mutableListOf() }.add(book)
        if (rawOverride != null && baseTitle == rawOverride) {
            groupTitles[key] = rawOverride
        } else {
            groupTitles.putIfAbsent(key, baseTitle)
        }
    }

    val comparator = Comparator<BookEntry> { a, b ->
        val ao = a.seriesOrder
        val bo = b.seriesOrder
        if (ao != null && bo != null && ao != bo) return@Comparator ao.compareTo(bo)
        if (ao != null || bo != null) return@Comparator if (ao != null) -1 else 1
        val av = cachedVolume(a)
        val bv = cachedVolume(b)
        if (av != null && bv != null && av != bv) return@Comparator av.compareTo(bv)
        if (av != null || bv != null) return@Comparator if (av != null) -1 else 1
        cachedCleanTitle(a).compareTo(cachedCleanTitle(b))
    }

    val blocks = mutableListOf<ShelfBookBlock>()

    for ((key, groupBooks) in groups) {
        if (groupBooks.size > 1 || groupBooks.first().seriesOverride != null) {
            val sorted = if (groupBooks.size > 1) groupBooks.sortedWith(comparator) else groupBooks
            val title = if (sorted.size > 1) {
                groupTitles[key] ?: normalizeSeriesBaseTitle(sorted.first().title)
            } else {
                cachedCleanTitle(sorted.first())
            }
            val author = sorted.firstOrNull { it.author.isNotBlank() }?.author ?: "未知作者"
            blocks.add(
                ShelfBookBlock(
                    key = key,
                    title = title,
                    author = author,
                    books = sorted,
                ),
            )
        } else {
            val single = groupBooks.first()
            blocks.add(
                ShelfBookBlock(
                    key = "single::${single.id}",
                    title = cachedCleanTitle(single),
                    author = single.author,
                    books = listOf(single),
                ),
            )
        }
    }

    for (single in ungroupedBooks) {
        blocks.add(
            ShelfBookBlock(
                key = "single::${single.id}",
                title = cachedCleanTitle(single),
                author = single.author,
                books = listOf(single),
            ),
        )
    }

    return blocks
}

internal fun refreshShelfBlocksIfStructureUnchanged(
    prevBooks: List<BookEntry>,
    newBooks: List<BookEntry>,
    prevBlocks: List<ShelfBookBlock>,
): List<ShelfBookBlock>? {
    if (prevBooks === newBooks) return prevBlocks
    if (prevBooks.size != newBooks.size) return null
    for (i in prevBooks.indices) {
        val a = prevBooks[i]
        val b = newBooks[i]
        if (a.id != b.id ||
            a.title != b.title ||
            a.author != b.author ||
            a.seriesOverride != b.seriesOverride ||
            a.seriesOrder != b.seriesOrder
        ) {
            return null
        }
    }
    if (newBooks.isEmpty()) return prevBlocks
    val byId = HashMap<String, BookEntry>(newBooks.size * 2)
    for (book in newBooks) {
        byId[book.id] = book
    }
    var anyBlockChanged = false
    val updated = ArrayList<ShelfBookBlock>(prevBlocks.size)
    for (block in prevBlocks) {
        var blockChanged = false
        for (oldBook in block.books) {
            if (byId[oldBook.id] != oldBook) {
                blockChanged = true
                break
            }
        }
        if (!blockChanged) {
            updated.add(block)
        } else {
            anyBlockChanged = true
            updated.add(
                block.copy(
                    books = block.books.map { oldBook -> byId[oldBook.id] ?: oldBook },
                ),
            )
        }
    }
    return if (anyBlockChanged) updated else prevBlocks
}

@Immutable
private data class ShelfTabSwitchKey(
    val tabIndex: Int,
    val selectedTab: String,
    val viewMode: ShelfViewMode,
)

@Immutable
data class ShelfBatchActions(
    val onSelectAll: () -> Unit,
    val onMoveToShelf: () -> Unit,
    val onMergeSeries: () -> Unit,
    val onDelete: () -> Unit,
    val onExit: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
private class TransitionGatedGridPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyGridPrefetchStrategy = LazyGridPrefetchStrategy(),
) : LazyGridPrefetchStrategy {
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

    override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyGridPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyGridLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private class TransitionGatedListPrefetchStrategy(
    private val isBusy: () -> Boolean,
    private val delegate: LazyListPrefetchStrategy = LazyListPrefetchStrategy(),
) : LazyListPrefetchStrategy {
    override val prefetchScheduler: PrefetchScheduler?
        get() = delegate.prefetchScheduler

    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onScroll(delta, layoutInfo) }
    }

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        if (!isBusy()) with(delegate) { onVisibleItemsUpdated(layoutInfo) }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        if (!isBusy()) with(delegate) { onNestedPrefetch(firstVisibleItemIndex) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    books: List<BookEntry>,
    shelves: List<String>,
    palette: AppPalette,
    onOpenBook: (BookEntry) -> Unit,
    onImportFilesClick: () -> Unit,
    onImportFolderClick: () -> Unit,
    onDeleteBooks: (Set<String>) -> Unit,
    onMoveBooksToShelf: (Set<String>, String?) -> Unit,
    onGroupSeries: (Set<String>, String) -> Unit,
    onReorderSeriesBooks: (List<String>) -> Unit = {},
    onRemoveFromSeries: (String) -> Unit,
    onUpdateBookMeta: (String, String, String) -> Unit,
    onAddShelf: (String) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onSelectionModeChanged: (Boolean) -> Unit = {},
    onBatchStateChanged: (active: Boolean, allSelected: Boolean, hasSelection: Boolean) -> Unit = { _, _, _ -> },
    onRegisterBatchActions: ((ShelfBatchActions?) -> Unit)? = null,
    onSeriesSheetOpenChanged: (Boolean) -> Unit = {},
    onSeriesSheetRenderedChanged: (Boolean) -> Unit = {},
    accelerateSeriesClose: Boolean = false,
    accelerateSeriesCloseState: State<Boolean>? = null,
    isReaderOverlayActive: Boolean = false,
    isReaderOverlayActiveState: State<Boolean>? = null,
    suspendChromeBlurState: State<Boolean>? = null,
    onRegisterSeriesDismiss: ((() -> Unit)?) -> Unit = {},
    externalSearchToken: Int = 0,
    externalCreateShelfToken: Int = 0,
    externalEnterBatchToken: Int = 0,
    isActive: Boolean = true,
    isActiveState: State<Boolean>? = null,
    isVisible: Boolean = true,
    isVisibleState: State<Boolean>? = null,
    sharedBackdrop: GlassBackdrop? = null,
    requireDockBackdrop: Boolean = false,
    requireDockBackdropState: State<Boolean>? = null,
    onRegisterBoundsResolver: (((String) -> Rect?) -> Unit)? = null,
    onRegisterClosingAlphaResolver: (((String) -> Float) -> Unit)? = null,
    onRegisterClipBoundsResolver: (((String) -> Rect?) -> Unit)? = null,
    isBooksLoading: Boolean = false,
    onVisualStateChanged: () -> Unit = {},
    onTransitionRunningChanged: (Boolean) -> Unit = {},
) {
    val latestAccelerateSeriesCloseParam = rememberUpdatedState(accelerateSeriesClose)
    val resolvedAccelerateSeriesCloseState = remember(accelerateSeriesCloseState) {
        accelerateSeriesCloseState ?: latestAccelerateSeriesCloseParam
    }
    val latestIsReaderOverlayActiveParam = rememberUpdatedState(isReaderOverlayActive)
    val resolvedIsReaderOverlayActiveState = remember(isReaderOverlayActiveState) {
        isReaderOverlayActiveState ?: latestIsReaderOverlayActiveParam
    }
    val latestSuspendChromeBlurParam = rememberUpdatedState(false)
    val resolvedSuspendChromeBlurState = remember(suspendChromeBlurState) {
        suspendChromeBlurState ?: latestSuspendChromeBlurParam
    }
    val latestIsActiveParam = rememberUpdatedState(isActive)
    val resolvedIsActiveState = remember(isActiveState) {
        isActiveState ?: latestIsActiveParam
    }
    val latestIsVisibleParam = rememberUpdatedState(isVisible)
    val resolvedIsVisibleState = remember(isVisibleState) {
        isVisibleState ?: latestIsVisibleParam
    }
    val latestRequireDockBackdropParam = rememberUpdatedState(requireDockBackdrop)
    val resolvedRequireDockBackdropState = remember(requireDockBackdropState) {
        requireDockBackdropState ?: latestRequireDockBackdropParam
    }
    val haptics = LocalHapticFeedback.current
    val readingStyle = LocalReadingStyle.current
    val launchTracker = LocalBookLaunchTracker.current
    val focusManager = LocalFocusManager.current
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val powerSave = LocalPowerSaveMode.current
    val rawScreenBackdrop = sharedBackdrop ?: rememberGlassBackdrop()
    val screenBackdrop = if (powerSave) null else rawScreenBackdrop

    var selectedTab by rememberSaveable { mutableStateOf(DEFAULT_SHELF_NAME) }
    var viewModeName by rememberSaveable { mutableStateOf(ShelfViewMode.Grid3.name) }
    val viewMode = remember(viewModeName) {
        ShelfViewMode.entries.firstOrNull { it.name == viewModeName } ?: ShelfViewMode.Grid3
    }
    var sortMode by rememberSaveable { mutableStateOf(ShelfSortMode.Recent) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedBookIds by remember { mutableStateOf(setOf<String>()) }
    var forceSelectionMode by remember { mutableStateOf(false) }
    val isSelectionMode = forceSelectionMode || selectedBookIds.isNotEmpty()
    val searchSlotHeightDp = 60.dp
    val targetSearchVisible = searchExpanded && !isSelectionMode
    val searchExpandAnim = remember { Animatable(if (targetSearchVisible) 1f else 0f) }
    LaunchedEffect(targetSearchVisible, resolvedIsActiveState) {
        snapshotFlow { resolvedIsActiveState.value }.collectLatest { activeNow ->
            val targetVal = if (targetSearchVisible) 1f else 0f
            if (!activeNow && !targetSearchVisible) {
                if (searchExpandAnim.value > 0.001f) {
                    searchExpandAnim.snapTo(0f)
                }
            } else if (kotlin.math.abs(searchExpandAnim.value - targetVal) > 0.001f || searchExpandAnim.targetValue != targetVal) {
                searchExpandAnim.animateTo(
                    targetValue = targetVal,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = if (targetSearchVisible) 440f else 480f,
                        visibilityThreshold = 0.001f,
                    ),
                )
            }
        }
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var sortPopoverPresenting by remember { mutableStateOf(false) }
    var morePopoverPresenting by remember { mutableStateOf(false) }
    // Continuous 0..1 presence of the header [≡]/[⋯] orbs driven by each popover's own handoff curve
    // (read only in the draw phase, never recomposes the header or regroups sibling glass nodes).
    var sortOrbVisibility by remember { mutableFloatStateOf(1f) }
    var moreOrbVisibility by remember { mutableFloatStateOf(1f) }
    var sortOrbBouncing by remember { mutableStateOf(false) }
    var moreOrbBouncing by remember { mutableStateOf(false) }
    var searchIconAnimating by remember { mutableStateOf(false) }
    var showCreateShelfDialog by remember { mutableStateOf(false) }
    val createShelfVisibleState = remember { MutableTransitionState(false) }
    createShelfVisibleState.targetState = showCreateShelfDialog
    val createShelfRendered = createShelfVisibleState.currentState || createShelfVisibleState.targetState
    var shelfPendingDelete by remember { mutableStateOf<String?>(null) }
    val sortAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val moreAnchorCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var sortAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var moreAnchorRect by remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBlockKeyState = remember { mutableStateOf<String?>(null) }
    val retainedSeriesBlockState = remember { mutableStateOf<ShelfBookBlock?>(null) }
    var seriesOriginRect by remember { mutableStateOf<Rect?>(null) }
    val activeSeriesBoundsT = remember { mutableFloatStateOf(0f) }
    val activeSeriesSlotAlpha = remember { mutableFloatStateOf(1f) }
    val seriesLiveState = remember { SeriesModalLiveHolder() }
    val seriesActionTargetBookState = remember { mutableStateOf<BookEntry?>(null) }
    val shelfCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val shelfBlockOriginCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesTileCoverCoords = remember { mutableMapOf<String, LayoutCoordinates>() }
    val seriesModalViewportCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val currentRetainedSeriesBlock by rememberUpdatedState(retainedSeriesBlockState.value)
    val currentActiveSeriesKey by rememberUpdatedState(activeSeriesBlockKeyState.value)
    val shelfOrderCooldownState = remember { mutableStateOf(false) }
    val shelfEffectiveSuspendBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
        }
    }
    val shelfPrefetchBusyProvider = remember {
        {
            resolvedIsReaderOverlayActiveState.value ||
                currentActiveSeriesKey != null ||
                currentRetainedSeriesBlock != null ||
                shelfOrderCooldownState.value
        }
    }
    DisposableEffect(onRegisterSeriesDismiss) {
        onRegisterSeriesDismiss { activeSeriesBlockKeyState.value = null }
        onDispose { onRegisterSeriesDismiss(null) }
    }

    DisposableEffect(onRegisterBoundsResolver, onRegisterClosingAlphaResolver, onRegisterClipBoundsResolver) {
        onRegisterBoundsResolver?.invoke { bookId ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null) {
                val liveTileRect = seriesTileCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                val frozenTileRect = seriesLiveState.openTileRects[bookId]
                val stackRect = shelfBlockOriginCoords[seriesBlock.key]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
                    ?: seriesLiveState.lastStackRect
                if (activeSeriesBlockKeyState.value != null) {
                    liveTileRect ?: frozenTileRect ?: stackRect
                } else {
                    val sourceTile = frozenTileRect ?: liveTileRect
                    val collapseWeight = smoothstepSeries(seriesLiveState.boundsT / 0.90f)
                    when {
                        sourceTile != null && stackRect != null -> lerpRectBounds(stackRect, sourceTile, collapseWeight)
                        stackRect != null -> stackRect
                        else -> sourceTile
                    }
                }
            } else if (seriesLiveState.collapsedToGrid) {
                val trackedStackRect = seriesLiveState.lastSeriesKey
                    ?.let { shelfBlockOriginCoords[it]?.takeIf { c -> c.isAttached }?.unclippedBoundsInRoot() }
                    ?: seriesLiveState.lastStackRect
                trackedStackRect ?: shelfCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            } else {
                shelfCoverCoords[bookId]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            }
        }
        onRegisterClosingAlphaResolver?.invoke { _ ->
            val seriesBlock = retainedSeriesBlockState.value
            when {
                activeSeriesBlockKeyState.value != null -> 1f
                seriesBlock != null -> ((seriesLiveState.boundsT - 0.14f) / 0.42f).coerceIn(0f, 1f)
                seriesLiveState.collapsedToGrid -> 0f
                else -> 1f
            }
        }
        onRegisterClipBoundsResolver?.invoke { _ ->
            val seriesBlock = retainedSeriesBlockState.value
            if (seriesBlock != null && activeSeriesBlockKeyState.value != null) {
                seriesModalViewportCoords[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()
            } else {
                null
            }
        }
        onDispose { }
    }

    LaunchedEffect(resolvedIsActiveState) {
        snapshotFlow { resolvedIsActiveState.value }.collect { activeNow ->
            if (!activeNow) {
                val hadSearchInput = searchExpanded || searchQuery.isNotEmpty() || searchExpandAnim.value > 0.001f
                val hadTransientUi = hadSearchInput ||
                    showSortMenu ||
                    showMoreMenu ||
                    sortPopoverPresenting ||
                    morePopoverPresenting ||
                    sortOrbVisibility < 0.995f ||
                    moreOrbVisibility < 0.995f ||
                    sortOrbBouncing ||
                    moreOrbBouncing ||
                    searchIconAnimating ||
                    activeSeriesBlockKeyState.value != null ||
                    retainedSeriesBlockState.value != null ||
                    seriesLiveState.activeOverlayKeyState.value != null ||
                    seriesActionTargetBookState.value != null ||
                    seriesOriginRect != null ||
                    activeSeriesBoundsT.floatValue > 0.001f ||
                    activeSeriesSlotAlpha.floatValue < 0.995f ||
                    seriesLiveState.collapsedToGrid ||
                    seriesLiveState.lastSeriesKey != null ||
                    seriesLiveState.lastStackRect != null ||
                    seriesTileCoverCoords.isNotEmpty() ||
                    seriesLiveState.openTileRects.isNotEmpty()
                if (hadTransientUi) {
                    searchExpanded = false
                    searchQuery = ""
                    searchExpandAnim.snapTo(0f)
                    showSortMenu = false
                    showMoreMenu = false
                    sortPopoverPresenting = false
                    morePopoverPresenting = false
                    sortOrbVisibility = 1f
                    moreOrbVisibility = 1f
                    sortOrbBouncing = false
                    moreOrbBouncing = false
                    searchIconAnimating = false
                    activeSeriesBlockKeyState.value = null
                    retainedSeriesBlockState.value = null
                    seriesLiveState.activeOverlayKeyState.value = null
                    seriesOriginRect = null
                    activeSeriesBoundsT.floatValue = 0f
                    activeSeriesSlotAlpha.floatValue = 1f
                    seriesActionTargetBookState.value = null
                    seriesTileCoverCoords.clear()
                    seriesLiveState.collapsedToGrid = false
                    seriesLiveState.lastSeriesKey = null
                    seriesLiveState.lastStackRect = null
                    seriesLiveState.openTileRects.clear()
                    shelfCoverCoords.entries.removeAll { !it.value.isAttached }
                    shelfBlockOriginCoords.entries.removeAll { !it.value.isAttached }
                    if (hadSearchInput) {
                        focusManager.clearFocus(force = true)
                        softwareKeyboardController?.hide()
                    }
                    onVisualStateChanged()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            shelfCoverCoords.clear()
            shelfBlockOriginCoords.clear()
            seriesTileCoverCoords.clear()
            searchExpanded = false
            searchQuery = ""
            showSortMenu = false
            showMoreMenu = false
            sortPopoverPresenting = false
            morePopoverPresenting = false
            sortOrbVisibility = 1f
            moreOrbVisibility = 1f
            focusManager.clearFocus(force = true)
        }
    }

    var handledExternalEnterBatchToken by remember { mutableIntStateOf(externalEnterBatchToken) }
    LaunchedEffect(externalEnterBatchToken) {
        if (externalEnterBatchToken != handledExternalEnterBatchToken) {
            handledExternalEnterBatchToken = externalEnterBatchToken
            showSortMenu = false
            showMoreMenu = false
            sortPopoverPresenting = false
            morePopoverPresenting = false
            sortOrbVisibility = 1f
            moreOrbVisibility = 1f
            searchExpanded = false
            focusManager.clearFocus(force = true)
            forceSelectionMode = true
        }
    }

    LaunchedEffect(externalSearchToken) {
        if (externalSearchToken > 0) {
            showSortMenu = false
            showMoreMenu = false
            forceSelectionMode = false
            selectedBookIds = emptySet()
            searchExpanded = true
        }
    }

    LaunchedEffect(externalCreateShelfToken) {
        if (externalCreateShelfToken > 0) {
            showSortMenu = false
            showMoreMenu = false
            showCreateShelfDialog = true
        }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = showSortMenu || showMoreMenu) {
        showSortMenu = false
        showMoreMenu = false
    }

    BackHandler(enabled = isSelectionMode) {
        forceSelectionMode = false
        selectedBookIds = emptySet()
    }

    BackHandler(enabled = searchExpanded && !isSelectionMode) {
        searchQuery = ""
        searchExpanded = false
        focusManager.clearFocus()
    }

    fun launchBook(book: BookEntry, coverBounds: Rect?) {
        if (activeSeriesBlockKeyState.value != null && coverBounds != null && coverBounds.width >= 8f && coverBounds.height >= 8f) {
            seriesLiveState.openTileRects[book.id] = coverBounds
            seriesLiveState.collapsedToGrid = false
        } else if (activeSeriesBlockKeyState.value == null) {
            seriesLiveState.collapsedToGrid = false
        }
        if (launchTracker != null) {
            launchTracker(book, coverBounds)
        } else {
            onOpenBook(book)
        }
    }

    var editingBook by remember { mutableStateOf<BookEntry?>(null) }
    var showMoveShelfSheet by remember { mutableStateOf(false) }
    var showGroupSeriesDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val customShelves = remember(shelves) {
        shelves.filter {
            it.isNotBlank() &&
                it != DEFAULT_SHELF_NAME &&
                it != DEFAULT_SHELF_LABEL &&
                it != "全部" &&
                it != "在读" &&
                it != "未读" &&
                it != "已读"
        }.distinct()
    }

    val tabs = remember(customShelves) {
        listOf(DEFAULT_SHELF_NAME, "在读", "未读") + customShelves
    }

    LaunchedEffect(tabs, selectedTab) {
        if (selectedTab !in tabs) {
            selectedTab = DEFAULT_SHELF_NAME
        }
    }

    val tabFilteredBooks = remember(books, selectedTab) {
        when (selectedTab) {
            DEFAULT_SHELF_NAME, DEFAULT_SHELF_LABEL -> books
            "在读" -> books.filter { it.progress > 0.0 && it.progress < 0.999 }
            "未读" -> books.filter { it.progress <= 0.0 }
            else -> books.filter { it.shelfName == selectedTab }
        }
    }

    val filteredBooks = remember(tabFilteredBooks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tabFilteredBooks
        else tabFilteredBooks.filter { book ->
            val effectiveSeries = book.seriesOverride
                ?.trim()
                ?.takeIf { it.isNotEmpty() && it != "__ungrouped__" }
            cleanBookTitle(book.title).contains(q, ignoreCase = true) ||
                book.title.contains(q, ignoreCase = true) ||
                book.author.contains(q, ignoreCase = true) ||
                (effectiveSeries?.contains(q, ignoreCase = true) == true) ||
                normalizeSeriesBaseTitle(book.title).contains(q, ignoreCase = true)
        }
    }

    val cachedAllBlocksRef = remember { arrayOfNulls<Pair<List<BookEntry>, List<ShelfBookBlock>>>(1) }
    val allBlocks = remember(books) {
        val cached = cachedAllBlocksRef[0]
        val blocks = if (cached != null) {
            refreshShelfBlocksIfStructureUnchanged(cached.first, books, cached.second)
                ?: buildShelfBookBlocks(books)
        } else {
            buildShelfBookBlocks(books)
        }
        cachedAllBlocksRef[0] = books to blocks
        blocks
    }
    val allBlocksByKey = remember(allBlocks) { allBlocks.associateBy { it.key } }

    val cachedFilteredBlocksRef = remember { arrayOfNulls<Pair<List<BookEntry>, List<ShelfBookBlock>>>(1) }
    val sortedBlocks = remember(allBlocks, filteredBooks, books, sortMode) {
        val rawBlocks = if (filteredBooks === books) {
            allBlocks
        } else {
            val cached = cachedFilteredBlocksRef[0]
            val blocks = if (cached != null) {
                refreshShelfBlocksIfStructureUnchanged(cached.first, filteredBooks, cached.second)
                    ?: buildShelfBookBlocks(filteredBooks)
            } else {
                buildShelfBookBlocks(filteredBooks)
            }
            cachedFilteredBlocksRef[0] = filteredBooks to blocks
            blocks
        }
        when (sortMode) {
            ShelfSortMode.Recent -> rawBlocks.sortedByDescending {
                it.lastReadAtMillis ?: it.importedAtMillis
            }
            ShelfSortMode.Title -> rawBlocks.sortedBy { it.title }
            ShelfSortMode.Imported -> rawBlocks.sortedByDescending { it.importedAtMillis }
            ShelfSortMode.Progress -> rawBlocks.sortedByDescending { it.progress }
        }
    }

    val preparedThumbCache = remember { LruCache<String, ImageBitmap>(128) }
    val prewarmSeriesBooks = remember(sortedBlocks) {
        buildList {
            for (block in sortedBlocks) {
                if (block.books.size > 1) {
                    for (book in block.books.take(24)) {
                        if (!book.coverPath.isNullOrBlank()) {
                            add(book)
                        }
                        if (size >= 96) return@buildList
                    }
                }
            }
        }
    }
    val prewarmIdentitySignature = remember(prewarmSeriesBooks) {
        prewarmSeriesBooks
            .map { "${it.id}|${it.coverPath}" }
            .sorted()
    }

    val sortedFlatBooks = remember(filteredBooks, sortMode, viewMode) {
        if (viewMode != ShelfViewMode.ListView) {
            emptyList()
        } else {
            when (sortMode) {
                ShelfSortMode.Recent -> filteredBooks.sortedByDescending {
                    it.lastReadAtMillis ?: it.importedAtMillis
                }
                ShelfSortMode.Title -> filteredBooks.sortedBy { cleanBookTitle(it.title) }
                ShelfSortMode.Imported -> filteredBooks.sortedByDescending { it.importedAtMillis }
                ShelfSortMode.Progress -> filteredBooks.sortedByDescending { it.progress }
            }
        }
    }

    val latestAllBlocksByKeyState = rememberUpdatedState(allBlocksByKey)
    val activeSeriesBlockState = remember {
        derivedStateOf {
            activeSeriesBlockKeyState.value?.let { key -> latestAllBlocksByKeyState.value[key] }
        }
    }
    val reportedSeriesOpen = remember { arrayOfNulls<Boolean>(1) }
    val reportedSeriesRendered = remember { arrayOfNulls<Boolean>(1) }
    IsolatedRecomposeScope {
        val activeSeriesBlock = activeSeriesBlockState.value
        if (activeSeriesBlock != null) {
            retainedSeriesBlockState.value = activeSeriesBlock
            seriesLiveState.collapsedToGrid = false
            seriesLiveState.lastSeriesKey = activeSeriesBlock.key
        }
        val currentRetainedKey = retainedSeriesBlockState.value?.key
        if (seriesLiveState.activeOverlayKeyState.value != currentRetainedKey) {
            seriesLiveState.activeOverlayKeyState.value = currentRetainedKey
        }
        val isSeriesSheetLogicallyOpen = activeSeriesBlock != null
        val seriesDrawerRendered = isSeriesSheetLogicallyOpen || retainedSeriesBlockState.value != null
        SideEffect {
            if (reportedSeriesOpen[0] != isSeriesSheetLogicallyOpen) {
                reportedSeriesOpen[0] = isSeriesSheetLogicallyOpen
                onSeriesSheetOpenChanged(isSeriesSheetLogicallyOpen)
            }
        }
        SideEffect {
            if (reportedSeriesRendered[0] != seriesDrawerRendered) {
                reportedSeriesRendered[0] = seriesDrawerRendered
                onSeriesSheetRenderedChanged(seriesDrawerRendered)
            }
        }
    }

    val batchAllVisibleIds = remember(filteredBooks) { filteredBooks.map { it.id }.toSet() }
    val batchAllSelected = batchAllVisibleIds.isNotEmpty() && batchAllVisibleIds.all { it in selectedBookIds }
    val batchHasSelection = selectedBookIds.isNotEmpty()
    val currentBatchAllSelected by rememberUpdatedState(batchAllSelected)
    val currentBatchAllVisibleIds by rememberUpdatedState(batchAllVisibleIds)
    val currentSelectedBookIds by rememberUpdatedState(selectedBookIds)
    val currentOnSelectionModeChanged by rememberUpdatedState(onSelectionModeChanged)
    val currentOnBatchStateChanged by rememberUpdatedState(onBatchStateChanged)
    LaunchedEffect(isSelectionMode, batchAllSelected, batchHasSelection) {
        currentOnSelectionModeChanged(isSelectionMode)
        currentOnBatchStateChanged(isSelectionMode, batchAllSelected, batchHasSelection)
    }
    DisposableEffect(onRegisterBatchActions) {
        onRegisterBatchActions?.invoke(
            ShelfBatchActions(
                onSelectAll = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedBookIds = if (currentBatchAllSelected) emptySet() else currentBatchAllVisibleIds
                },
                onMoveToShelf = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showMoveShelfSheet = true
                    }
                },
                onMergeSeries = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showGroupSeriesDialog = true
                    }
                },
                onDelete = {
                    if (currentSelectedBookIds.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showDeleteConfirmDialog = true
                    }
                },
                onExit = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    forceSelectionMode = false
                    selectedBookIds = emptySet()
                },
            ),
        )
        onDispose {
            onRegisterBatchActions?.invoke(null)
        }
    }

    val sortedOrderSignature = remember(sortedBlocks) {
        buildString {
            for (b in sortedBlocks) {
                append(b.key)
                append('|')
            }
        }
    }
    var lastSortedOrderSignature by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sortedOrderSignature) {
        val prev = lastSortedOrderSignature
        lastSortedOrderSignature = sortedOrderSignature
        if (prev != null && prev != sortedOrderSignature) {
            shelfOrderCooldownState.value = true
            delay(560L)
            shelfOrderCooldownState.value = false
        }
    }

    fun toggleBlockSelection(block: ShelfBookBlock) {
        val ids = block.books.map { it.id }.toSet()
        val allSelected = ids.all { it in selectedBookIds }
        selectedBookIds = if (allSelected) {
            selectedBookIds - ids
        } else {
            selectedBookIds + ids
        }
    }

    val shelfDensity = LocalDensity.current
    val tabGridPagers = remember { mutableMapOf<String, ShelfNineGridPagerHandle>() }
    val tabListStates = remember { mutableMapOf<String, LazyListState>() }
    val currentGridPager = tabGridPagers.getOrPut(selectedTab) { ShelfNineGridPagerHandle() }
    val currentListState = tabListStates.getOrPut(selectedTab) { LazyListState() }
    var gridFilterResetInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(sortMode, searchQuery) {
        if (!gridFilterResetInitialized) {
            gridFilterResetInitialized = true
            return@LaunchedEffect
        }
        tabGridPagers.values.forEach { it.resetToFirstPage() }
    }
    val isScrolled by remember(viewMode, currentGridPager, currentListState) {
        derivedStateOf {
            if (viewMode == ShelfViewMode.ListView) {
                currentListState.firstVisibleItemIndex > 0 || currentListState.firstVisibleItemScrollOffset > 28
            } else {
                currentGridPager.transitioningFromPage != null ||
                    currentGridPager.isDraggingOrRebounding ||
                    currentGridPager.settledPage > 0
            }
        }
    }
    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val topEdgeClearance = topInset + 10.dp + 44.dp + 8.dp + 44.dp + 10.dp
    val dockBottom = (bottomInset.value * 0.65f + 16f).coerceIn(24f, 32f).dp
    val dockPillTopFromBottom = dockBottom + 62.dp
    val bottomClearanceDp = (bottomInset.value * 0.65f + 104f).coerceIn(108f, 132f).dp
    val gridContentPadding = remember(topEdgeClearance, bottomClearanceDp) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 20.dp
            override fun calculateTopPadding() =
                topEdgeClearance + 4.dp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
            override fun calculateRightPadding(layoutDirection: LayoutDirection) = 20.dp
            override fun calculateBottomPadding() =
                bottomClearanceDp + searchSlotHeightDp * searchExpandAnim.value.coerceIn(0f, 1f)
        }
    }
    val accentOnGlass = if (palette.isLight) {
        lerpColor(palette.accentText, Color.Black, 0.18f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }

    val shelfSwitchKey = remember(tabs, selectedTab, viewMode) {
        ShelfTabSwitchKey(
            tabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
            selectedTab = selectedTab,
            viewMode = viewMode,
        )
    }
    val blocksByTabCache = remember { HashMap<String, List<ShelfBookBlock>>(4) }
    val flatBooksByTabCache = remember { HashMap<String, List<BookEntry>>(4) }
    if (filteredBooks.isNotEmpty()) {
        blocksByTabCache[selectedTab] = sortedBlocks
        flatBooksByTabCache[selectedTab] = sortedFlatBooks
    } else {
        blocksByTabCache.remove(selectedTab)
        flatBooksByTabCache.remove(selectedTab)
    }
    val latestSortedBlocksState = rememberUpdatedState(sortedBlocks)
    val latestSortedFlatBooksState = rememberUpdatedState(sortedFlatBooks)
    val latestShelfSwitchKeyState = rememberUpdatedState(shelfSwitchKey)
    val readSeriesBoundsT = remember { { activeSeriesBoundsT.floatValue } }
    val readSeriesSlotAlpha = remember { { activeSeriesSlotAlpha.floatValue } }

    val suspendShelfChromeBlurState = remember(resolvedSuspendChromeBlurState) {
        derivedStateOf {
            resolvedSuspendChromeBlurState.value
        }
    }
    val suppressGridPlacementState = remember(resolvedIsReaderOverlayActiveState) {
        derivedStateOf {
            resolvedIsReaderOverlayActiveState.value ||
                activeSeriesBlockState.value != null ||
                retainedSeriesBlockState.value != null
        }
    }
    // Keep screenBackdrop permanently attached when !powerSave so transitions between tabs never
    // tear down or rebuild the 1080x2400 BackdropNode GraphicsLayer (MainTabsPagerHost already
    // gates offscreen drawWithContent when idle).
    val activeScreenBackdrop = screenBackdrop
    val latestPrewarmSeriesBooks by rememberUpdatedState(prewarmSeriesBooks)
    val latestIsScrolled by rememberUpdatedState(isScrolled)
    var lastPrewarmedSignature by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(prewarmIdentitySignature) {
        if (prewarmIdentitySignature.isEmpty() || prewarmIdentitySignature == lastPrewarmedSignature) {
            return@LaunchedEffect
        }
        delay(120L)
        while (suspendShelfChromeBlurState.value || latestIsScrolled) {
            delay(120L)
        }
        lastPrewarmedSignature = prewarmIdentitySignature
        val candidates = latestPrewarmSeriesBooks
        val missingThumbs = candidates.filter { CoverAssetCache.getThumb(it.id) == null }
        if (missingThumbs.isNotEmpty()) {
            CoverAssetCache.preloadBooks(
                books = missingThumbs,
                includeExtendedAssets = false,
                coalesceBatchUpdates = true,
                isHomeRelevant = false,
            )
        }
        var preparedInBatch = 0
        for (book in candidates) {
            if (suspendShelfChromeBlurState.value) break
            val thumb = CoverAssetCache.getThumb(book.id) ?: continue
            if (preparedThumbCache.get(book.id) === thumb) continue
            runCatching { thumb.prepareToDraw() }
            preparedThumbCache.put(book.id, thumb)
            preparedInBatch++
            if (preparedInBatch >= 2) {
                preparedInBatch = 0
                withFrameNanos { }
            }
        }
    }
    val headerBackdrop = screenBackdrop
    val tabPillBackdrop = screenBackdrop

    CompositionLocalProvider(
        LocalVitroBackdrop provides activeScreenBackdrop,
        LocalGlassDarkTheme provides !palette.isLight,
    ) {
        val isAmbientAnimatingState = remember(
            resolvedIsActiveState,
            activeSeriesBlockKeyState,
            retainedSeriesBlockState,
            resolvedIsReaderOverlayActiveState,
        ) {
            derivedStateOf {
                resolvedIsActiveState.value &&
                    activeSeriesBlockKeyState.value == null &&
                    retainedSeriesBlockState.value == null &&
                    !resolvedIsReaderOverlayActiveState.value
            }
        }
        val windowContainerSize = LocalWindowInfo.current.containerSize
        var shelfRootWidthPx by remember { mutableIntStateOf(windowContainerSize.width.coerceAtLeast(1)) }
        var shelfRootHeightPx by remember { mutableIntStateOf(windowContainerSize.height.coerceAtLeast(1)) }
        var shelfRootTopInRootPx by remember { mutableFloatStateOf(0f) }
        val shelfRootWidthDp = with(shelfDensity) { shelfRootWidthPx.toDp() }
        val shelfRootHeightDp = with(shelfDensity) { shelfRootHeightPx.toDp() }
        val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
        val gridOnBlockPlaced = remember {
            { block: ShelfBookBlock, coords: LayoutCoordinates ->
                shelfBlockOriginCoords[block.key] = coords
                if (block.books.size == 1) {
                    shelfCoverCoords[block.books.first().id] = coords
                }
            }
        }
        val gridOnBlockClick = remember(haptics) {
            { block: ShelfBookBlock, bounds: Rect? ->
                if (latestIsSelectionMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    toggleBlockSelection(block)
                } else if (block.books.size > 1) {
                    seriesOriginRect = bounds
                    activeSeriesBlockKeyState.value = block.key
                } else {
                    launchBook(block.books.first(), bounds)
                }
            }
        }
        val gridOnBlockLongClick = remember(haptics) {
            { block: ShelfBookBlock ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                toggleBlockSelection(block)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sz ->
                    if (sz.width > 0 && shelfRootWidthPx != sz.width) shelfRootWidthPx = sz.width
                    if (sz.height > 0 && shelfRootHeightPx != sz.height) shelfRootHeightPx = sz.height
                }
                .onPlaced { coords ->
                    val topY = coords.positionInRoot().y
                    if (abs(shelfRootTopInRootPx - topY) > 0.5f) {
                        shelfRootTopInRootPx = topY
                    }
                },
        ) {
            // 1. 书架独立页面 Backdrop 隔离底层氛围光 + 透明滚动层，保持 Dock / Chrome 纯净磨砂质感
            IsolatedAmbientGlassContainer(
                backdrop = activeScreenBackdrop,
                paletteBackgroundColor = palette.background,
                ambientBackground = {
                    AmbientSubpageBackground(
                        palette = palette,
                        topOnlyWhenPagerTransitioning = true,
                        isAnimatingState = isAmbientAnimatingState,
                    )
                },
            ) {
            val shelfSwitchTransition = updateTransition(
                targetState = shelfSwitchKey,
                label = "shelfTabContentSwitch",
            )
            val shelfTransitionInFlight by remember {
                derivedStateOf {
                    shelfSwitchTransition.currentState != shelfSwitchTransition.targetState ||
                        shelfSwitchTransition.isRunning ||
                        searchExpandAnim.isRunning ||
                        showSortMenu ||
                        showMoreMenu ||
                        sortPopoverPresenting ||
                        morePopoverPresenting ||
                        sortOrbVisibility < 0.995f ||
                        moreOrbVisibility < 0.995f ||
                        sortOrbBouncing ||
                        moreOrbBouncing ||
                        searchIconAnimating ||
                        currentGridPager.transitioningFromPage != null ||
                        currentGridPager.isDraggingOrRebounding ||
                        activeSeriesBlockKeyState.value != null ||
                        retainedSeriesBlockState.value != null
                }
            }
            var prevShelfTransitionInFlight by remember { mutableStateOf(shelfTransitionInFlight) }
            LaunchedEffect(shelfTransitionInFlight) {
                onTransitionRunningChanged(shelfTransitionInFlight)
                val finishedNow = prevShelfTransitionInFlight && !shelfTransitionInFlight
                prevShelfTransitionInFlight = shelfTransitionInFlight
                if (finishedNow) {
                    onVisualStateChanged()
                }
            }
            var shelfVisualEffectInitialized by remember { mutableStateOf(false) }
            LaunchedEffect(
                viewModeName,
                selectedTab,
                sortMode,
                searchExpanded,
                searchQuery,
                isSelectionMode,
                selectedBookIds.size,
            ) {
                if (!shelfVisualEffectInitialized) {
                    shelfVisualEffectInitialized = true
                    return@LaunchedEffect
                }
                onVisualStateChanged()
            }
            shelfSwitchTransition.AnimatedContent(
                transitionSpec = {
                    if (!resolvedIsVisibleState.value) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val tabDir = targetState.tabIndex.compareTo(initialState.tabIndex)
                        if (tabDir != 0) {
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.88f,
                                stiffness = 420f,
                            )
                            if (tabDir > 0) {
                                (slideInHorizontally(slideSpec) { w -> (w * 0.22f).roundToInt() } +
                                    fadeIn(animationSpec = tween(220))) togetherWith
                                    (slideOutHorizontally(slideSpec) { w -> -(w * 0.16f).roundToInt() } +
                                        fadeOut(animationSpec = tween(150)))
                            } else {
                                (slideInHorizontally(slideSpec) { w -> -(w * 0.22f).roundToInt() } +
                                    fadeIn(animationSpec = tween(220))) togetherWith
                                    (slideOutHorizontally(slideSpec) { w -> (w * 0.16f).roundToInt() } +
                                        fadeOut(animationSpec = tween(150)))
                            }
                        } else {
                            (fadeIn(animationSpec = tween(210)) +
                                scaleIn(initialScale = 0.98f, animationSpec = tween(210))) togetherWith
                                fadeOut(animationSpec = tween(140))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize(),
            ) { renderTarget ->
                val targetGridPager = tabGridPagers.getOrPut(renderTarget.selectedTab) {
                    ShelfNineGridPagerHandle()
                }
                val targetListState = tabListStates.getOrPut(renderTarget.selectedTab) {
                    LazyListState(
                        prefetchStrategy = TransitionGatedListPrefetchStrategy(shelfPrefetchBusyProvider),
                    )
                }
                val isCurrentRenderTarget = renderTarget == latestShelfSwitchKeyState.value
                val renderBlocks = if (isCurrentRenderTarget) {
                    latestSortedBlocksState.value
                } else {
                    blocksByTabCache[renderTarget.selectedTab] ?: emptyList()
                }
                val renderFlatBooks = if (isCurrentRenderTarget) {
                    latestSortedFlatBooksState.value
                } else {
                    flatBooksByTabCache[renderTarget.selectedTab] ?: emptyList()
                }
                val renderIsEmpty = if (renderTarget.viewMode == ShelfViewMode.ListView) {
                    renderFlatBooks.isEmpty()
                } else {
                    renderBlocks.isEmpty()
                }
                if (renderIsEmpty) {
                    if (isBooksLoading && books.isEmpty()) {
                        Spacer(modifier = Modifier.fillMaxSize())
                    } else {
                        val emptyPlaceholderDensity = LocalDensity.current
                        EmptyShelfPlaceholder(
                            palette = palette,
                            backdrop = null,
                            isAllShelf = renderTarget.selectedTab == DEFAULT_SHELF_NAME,
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onClearSearch = { searchQuery = "" },
                            onImportFiles = onImportFilesClick,
                            onImportFolder = onImportFolderClick,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topEdgeClearance, bottom = bottomClearanceDp)
                                .offset {
                                    val shiftPx = with(emptyPlaceholderDensity) { searchSlotHeightDp.toPx() } *
                                        searchExpandAnim.value.coerceIn(0f, 1f)
                                    IntOffset(0, shiftPx.roundToInt())
                                },
                        )
                    }
                } else {
                    when (renderTarget.viewMode) {
                        ShelfViewMode.Grid3 -> {
                            ShelfNineGridPager(
                                blocks = renderBlocks,
                                handle = targetGridPager,
                                containerWidthDp = shelfRootWidthDp,
                                containerHeightDp = shelfRootHeightDp,
                                shelfBoxTopInRootPx = shelfRootTopInRootPx,
                                topEdgeClearance = topEdgeClearance,
                                searchSlotHeightDp = searchSlotHeightDp,
                                searchExpandFractionProvider = { searchExpandAnim.value },
                                dockPillTopFromBottom = dockPillTopFromBottom,
                                topInset = topInset,
                                bottomInset = bottomInset,
                                palette = palette,
                                isSelectionMode = isSelectionMode,
                                selectedBookIds = selectedBookIds,
                                isActiveRenderTarget = isCurrentRenderTarget,
                                activeSeriesOverlayKeyState = seriesLiveState.activeOverlayKeyState,
                                seriesSlotAlpha = readSeriesSlotAlpha,
                                onBlockPlaced = gridOnBlockPlaced,
                                onBlockClick = gridOnBlockClick,
                                onBlockLongClick = gridOnBlockLongClick,
                                onVisualStateChanged = onVisualStateChanged,
                            )
                        }

                        ShelfViewMode.ListView -> {
                            LazyColumn(
                                state = targetListState,
                                contentPadding = gridContentPadding,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(renderFlatBooks, key = { it.id }) { book ->
                                    val selected = book.id in selectedBookIds
                                    val onCoverPlacedItem = remember(book.id) {
                                        { coords: LayoutCoordinates ->
                                            shelfCoverCoords[book.id] = coords
                                        }
                                    }
                                    val onClickItem = remember(book, isSelectionMode, selected) {
                                        { bounds: Rect? ->
                                            if (isSelectionMode) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedBookIds = if (selected) {
                                                    selectedBookIds - book.id
                                                } else {
                                                    selectedBookIds + book.id
                                                }
                                            } else {
                                                launchBook(book, bounds)
                                            }
                                        }
                                    }
                                    val onLongClickItem = remember(book.id, selected) {
                                        {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            selectedBookIds = if (selected) {
                                                selectedBookIds - book.id
                                            } else {
                                                selectedBookIds + book.id
                                            }
                                        }
                                    }
                                    val onEditMetaItem = remember(book) {
                                        { editingBook = book }
                                    }
                                    ShelfPlacementListItemBox(
                                        suppressPlacementState = suppressGridPlacementState,
                                    ) {
                                        ShelfListRowItem(
                                            book = book,
                                            palette = palette,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = selected,
                                            onCoverPlaced = onCoverPlacedItem,
                                            onClick = onClickItem,
                                            onLongClick = onLongClickItem,
                                            onEditMeta = onEditMetaItem,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            // Isolated coaxial bottom flip chevron for paginated 9-book Grid3 view (sits outside backdrop
            // so bobbing never invalidates background blur, directly aligned with ReadingNowScreen's chevron).
            val activeGridTotalPages = (sortedBlocks.size + 8) / 9
            if (viewMode == ShelfViewMode.Grid3 && activeGridTotalPages > 1) {
                val cueFadeSpanPx = with(shelfDensity) { 24.dp.toPx().coerceAtLeast(1f) }
                val dockAnchorXPxState = LocalDockCenterIconCenterXPxState.current
                val chevronVisibleState = remember(resolvedIsVisibleState, activeSeriesBlockKeyState) {
                    derivedStateOf {
                        resolvedIsVisibleState.value && activeSeriesBlockKeyState.value == null
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1.15f),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = dockPillTopFromBottom + 2.dp),
                    ) {
                        PagerChevronCue(
                            accentColor = accentOnGlass,
                            isAtLastPage = currentGridPager.settledPage >= activeGridTotalPages - 1,
                            isFlipping = currentGridPager.transitioningFromPage != null,
                            isActiveState = resolvedIsActiveState,
                            isVisibleState = chevronVisibleState,
                            pagerTransitioningState = LocalPagerTransitioningState.current,
                            forwardContentDescription = "上翻查看更多书架书籍",
                            backwardContentDescription = "返回书架第一页",
                            anchorCenterXPxProvider = { dockAnchorXPxState?.value ?: -1f },
                            dragFadeProvider = {
                                (1f - abs(currentGridPager.dragOffsetState.floatValue) / cueFadeSpanPx).coerceIn(0f, 1f)
                            },
                            onClick = { currentGridPager.onChevronFlipRequested?.invoke() },
                        )
                    }
                }
            }

            // 2. 悬浮在 Backdrop 之上的 iOS 27 顶部玻璃控制栏 + 搜索滤书条 + 平滑胶囊标签栏
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = topInset + 10.dp),
            ) {
                // Left [书架] title capsule stays an independent Vitro glass node, while the right
                // action Row ([🔍], [≡], [⋯]) shares glassEffectContainer(spacing = 6.dp) so resting
                // buttons with 8.dp spacing stay separated and fuse smoothly on >= 3.dp elastic drag.
                run {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(44.dp)
                            .zIndex(2f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val topPillHeight = 44.dp
                        val titleFontSp = 20.5.sp
                        val titleHorizPad = 15.dp
                        val onExitSelectionClick = remember(haptics) {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                forceSelectionMode = false
                                selectedBookIds = emptySet()
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .heightIn(min = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isSelectionMode) {
                                FrostedCircleIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "退出多选",
                                    palette = palette,
                                    backdrop = headerBackdrop,
                                    size = topPillHeight,
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                    onClick = onExitSelectionClick,
                                )
                            }

                            Box(
                                modifier = Modifier.height(topPillHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                IsolatedRecomposeScope {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .ios27GlassSurface(
                                                shape = CircleShape,
                                                palette = palette,
                                                style = readingStyle,
                                                variant = Ios27GlassVariant.Chrome,
                                                backdrop = headerBackdrop,
                                                isInteractive = false,
                                                suspendVitroBlur = shelfEffectiveSuspendBlurState.value,
                                                showContrastBorder = false,
                                                showFingerHighlight = false,
                                            ),
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = titleHorizPad),
                                ) {
                                    Text(
                                        text = if (isSelectionMode) "已选 ${selectedBookIds.size} 本" else "书架",
                                        color = palette.text,
                                        fontSize = titleFontSp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!isSelectionMode) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(11.dp)
                                                .background(palette.text.copy(alpha = if (palette.isLight) 0.16f else 0.22f)),
                                        )
                                        Text(
                                            text = "${filteredBooks.size} 本",
                                            color = palette.text.copy(alpha = if (palette.isLight) 0.66f else 0.72f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .then(
                                    if (headerBackdrop != null && !powerSave) {
                                        Modifier.glassEffectContainer(spacing = 6.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!isSelectionMode) {
                                val onSearchButtonClick = remember<() -> Unit>(
                                    haptics,
                                    focusManager,
                                    softwareKeyboardController,
                                ) {
                                    {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (searchExpanded) {
                                            searchQuery = ""
                                            searchExpanded = false
                                            focusManager.clearFocus(force = true)
                                            softwareKeyboardController?.hide()
                                        } else {
                                            searchExpanded = true
                                        }
                                    }
                                }
                                val onSortAnchorPlaced = remember {
                                    { coords: LayoutCoordinates -> sortAnchorCoords[0] = coords }
                                }
                                val sortOrbVisibilityProvider = remember {
                                    { if (showSortMenu) 0f else sortOrbVisibility }
                                }
                                val onSortButtonClick = remember {
                                    {
                                        sortAnchorRect = sortAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                        showMoreMenu = false
                                        showSortMenu = true
                                    }
                                }
                                FrostedCircleIconButton(
                                    icon = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = if (searchExpanded) "收起搜索" else "搜索书架",
                                    palette = palette,
                                    backdrop = headerBackdrop,
                                    size = topPillHeight,
                                    tint = if (searchExpanded || searchQuery.isNotBlank()) accentOnGlass else palette.text,
                                    animateIconChange = true,
                                    animateTransitionsState = resolvedIsActiveState,
                                    onTransitionAnimatingChanged = { searchIconAnimating = it },
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                    onClick = onSearchButtonClick,
                                )

                                Box(
                                    modifier = Modifier.onPlaced(onSortAnchorPlaced),
                                ) {
                                    FrostedCircleIconButton(
                                        icon = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = "排序方式",
                                        palette = palette,
                                        backdrop = headerBackdrop,
                                        size = topPillHeight,
                                        hidden = sortPopoverPresenting || showSortMenu,
                                        orbVisibility = sortOrbVisibilityProvider,
                                        animateTransitionsState = resolvedIsActiveState,
                                        onTransitionAnimatingChanged = { sortOrbBouncing = it },
                                        suspendBlurState = shelfEffectiveSuspendBlurState,
                                        onClick = onSortButtonClick,
                                    )
                                }
                            }

                            val onMoreAnchorPlaced = remember {
                                { coords: LayoutCoordinates -> moreAnchorCoords[0] = coords }
                            }
                            val moreOrbVisibilityProvider = remember {
                                { if (showMoreMenu) 0f else moreOrbVisibility }
                            }
                            val onMoreButtonClick = remember {
                                {
                                    moreAnchorRect = moreAnchorCoords[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                    showSortMenu = false
                                    showMoreMenu = true
                                }
                            }
                            Box(
                                modifier = Modifier.onPlaced(onMoreAnchorPlaced),
                            ) {
                                FrostedCircleIconButton(
                                    icon = Icons.Rounded.MoreHoriz,
                                    contentDescription = "更多操作",
                                    palette = palette,
                                    backdrop = headerBackdrop,
                                    size = topPillHeight,
                                    hidden = morePopoverPresenting || showMoreMenu,
                                    orbVisibility = moreOrbVisibilityProvider,
                                    animateTransitionsState = resolvedIsActiveState,
                                    onTransitionAnimatingChanged = { moreOrbBouncing = it },
                                    suspendBlurState = shelfEffectiveSuspendBlurState,
                                    onClick = onMoreButtonClick,
                                )
                            }
                        }
                    }
                }

                // Expandable Apple Books Style Search Filter Pill strictly synced 1:1 with grid offset via searchExpandAnim
                val showSearchSlot = targetSearchVisible || searchExpandAnim.value > 0.001f
                if (showSearchSlot) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(1f)
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val frac = searchExpandAnim.value.coerceIn(0f, 1f)
                                val visibleHeight = (placeable.height * frac).roundToInt().coerceAtLeast(0)
                                layout(placeable.width, visibleHeight) {
                                    placeable.placeRelative(0, visibleHeight - placeable.height)
                                }
                            },
                    ) {
                        val searchInteraction = remember { MutableInteractionSource() }
                        val searchGlassState = rememberSafeGlassEffectState(
                            interactionSource = searchInteraction,
                            active = targetSearchVisible,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 6.dp, start = 20.dp, end = 20.dp)
                                .graphicsLayer {
                                    alpha = (searchExpandAnim.value / 0.85f).coerceIn(0f, 1f)
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.Chrome,
                                        backdrop = headerBackdrop,
                                        isInteractive = true,
                                        suspendVitroBlur = shelfEffectiveSuspendBlurState.value,
                                        showContrastBorder = false,
                                        state = searchGlassState,
                                        interactionSource = searchInteraction,
                                    )
                                    .clickable(
                                        interactionSource = searchInteraction,
                                        indication = null,
                                        onClick = { runCatching { focusRequester.requestFocus() } },
                                    )
                                    .padding(horizontal = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.text.copy(alpha = if (palette.isLight) 0.56f else 0.65f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "搜索书名、作者或系列…",
                                            color = palette.text.copy(alpha = if (palette.isLight) 0.45f else 0.52f),
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.text,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(accentOnGlass),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                focusManager.clearFocus(force = true)
                                                softwareKeyboardController?.hide()
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    )
                                }
                                AnimatedVisibility(
                                    visible = searchQuery.isNotEmpty(),
                                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.72f),
                                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.72f),
                                ) {
                                    val clearSearchInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = clearSearchInteraction,
                                                indication = null,
                                            ) { searchQuery = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "清除搜索词",
                                            tint = palette.text.copy(alpha = 0.68f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Unified iOS 27 Liquid Glass Capsule Track aligned with header left/right edges (20.dp)
                val (_, accentPillTint) = ios27FilterPillTints(palette, readingStyle)
                val isDarkGlass = !palette.isLight
                val glassBlur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
                val trackTintOverride = remember(palette, isDarkGlass, glassBlur) {
                    if (isDarkGlass) {
                        Color.White.copy(alpha = (0.06f + 0.06f * glassBlur).coerceIn(0.05f, 0.14f))
                    } else {
                        Color.White.copy(alpha = (0.28f + 0.16f * glassBlur).coerceIn(0.24f, 0.50f))
                    }
                }
                val activeInnerCapsuleColor = remember(palette, accentPillTint, isDarkGlass) {
                    if (isDarkGlass) {
                        lerpColor(Color(0xFF2D3440), accentPillTint.copy(alpha = 1f), 0.28f).copy(alpha = 0.80f)
                    } else {
                        lerpColor(Color.White, accentPillTint.copy(alpha = 1f), 0.20f).copy(alpha = 0.88f)
                    }
                }
                val activeInnerBorderColor = remember(isDarkGlass) {
                    if (isDarkGlass) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f)
                }
                val selectedPillTextColor = if (palette.isLight) {
                    accentOnGlass
                } else {
                    lerpColor(palette.primarySoft, Color.White, 0.68f)
                }
                val unselectedPillTextColor = palette.text.copy(alpha = if (palette.isLight) 0.72f else 0.84f)
                val filterScrollState = rememberScrollState()
                val tabBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
                val pillLeftAnim = remember { Animatable(0f) }
                val pillWidthAnim = remember { Animatable(0f) }
                var pillInitialized by remember { mutableStateOf(false) }

                LaunchedEffect(selectedTab, tabs) {
                    snapshotFlow { tabBounds[selectedTab] }.collectLatest { bounds ->
                        if (bounds == null) return@collectLatest
                        val (targetLeft, targetWidth) = bounds
                        if (targetWidth <= 0f) return@collectLatest
                        if (!pillInitialized) {
                            pillLeftAnim.snapTo(targetLeft)
                            pillWidthAnim.snapTo(targetWidth)
                            pillInitialized = true
                        } else {
                            coroutineScope {
                                launch {
                                    pillLeftAnim.animateTo(
                                        targetValue = targetLeft,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                                    )
                                }
                                launch {
                                    pillWidthAnim.animateTo(
                                        targetValue = targetWidth,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                                    )
                                }
                            }
                        }
                        val viewport = filterScrollState.viewportSize
                        if (viewport > 0 && filterScrollState.maxValue > 0) {
                            val edgePad = targetWidth * 0.25f
                            val desiredMinScroll = (targetLeft + targetWidth + edgePad - viewport).roundToInt()
                            val desiredMaxScroll = (targetLeft - edgePad).roundToInt()
                            val curScroll = filterScrollState.value
                            val scrollTarget = when {
                                curScroll < desiredMinScroll -> desiredMinScroll.coerceIn(0, filterScrollState.maxValue)
                                curScroll > desiredMaxScroll -> desiredMaxScroll.coerceIn(0, filterScrollState.maxValue)
                                else -> curScroll
                            }
                            if (scrollTarget != curScroll) {
                                filterScrollState.animateScrollTo(scrollTarget)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(44.dp),
                ) {
                    IsolatedRecomposeScope {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .ios27GlassSurface(
                                    shape = CircleShape,
                                    palette = palette,
                                    style = readingStyle,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = tabPillBackdrop,
                                    tintOverride = trackTintOverride,
                                    isInteractive = false,
                                    suspendVitroBlur = shelfEffectiveSuspendBlurState.value,
                                    showContrastBorder = false,
                                    showFingerHighlight = false,
                                ),
                        )
                    }
                    val capsuleDensity = LocalDensity.current
                    val capsuleWindowWidthPx = LocalWindowInfo.current.containerSize.width
                    val defaultTrackWidthPx = remember(capsuleWindowWidthPx, capsuleDensity) {
                        (capsuleWindowWidthPx - with(capsuleDensity) { 46.dp.roundToPx() }).coerceAtLeast(1)
                    }
                    var trackInnerWidthPx by remember { mutableIntStateOf(defaultTrackWidthPx) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 3.dp)
                            .clip(CircleShape)
                            .onSizeChanged { sz ->
                                if (sz.width > 0 && trackInnerWidthPx != sz.width) {
                                    trackInnerWidthPx = sz.width
                                }
                            },
                    ) {
                        val trackInnerWidth = with(capsuleDensity) { trackInnerWidthPx.toDp() }
                        val fairTabMinWidth = if (tabs.isNotEmpty()) {
                            (trackInnerWidth / tabs.size).coerceAtLeast(0.dp)
                        } else {
                            0.dp
                        }
                        CompositionLocalProvider(LocalOverscrollFactory provides null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .horizontalScroll(filterScrollState)
                                    .defaultMinSize(minWidth = trackInnerWidth)
                                    .drawBehind {
                                        val insetPx = 3.dp.toPx()
                                        val pillH = (size.height - insetPx * 2f).coerceAtLeast(1f)
                                        val currentBounds = tabBounds[selectedTab]
                                        val pillLeft = if (pillInitialized) pillLeftAnim.value else (currentBounds?.first ?: 0f)
                                        val pillWidth = if (pillInitialized) pillWidthAnim.value else (currentBounds?.second ?: 0f)
                                        if (pillWidth > 2f) {
                                            val r = pillH * 0.5f
                                            drawRoundRect(
                                                color = activeInnerCapsuleColor,
                                                topLeft = Offset(pillLeft, insetPx),
                                                size = Size(pillWidth, pillH),
                                                cornerRadius = CornerRadius(r, r),
                                            )
                                            val strokePx = 0.85.dp.toPx()
                                            drawRoundRect(
                                                color = activeInnerBorderColor,
                                                topLeft = Offset(pillLeft + strokePx * 0.5f, insetPx + strokePx * 0.5f),
                                                size = Size(
                                                    (pillWidth - strokePx).coerceAtLeast(1f),
                                                    (pillH - strokePx).coerceAtLeast(1f),
                                                ),
                                                cornerRadius = CornerRadius(r, r),
                                                style = Stroke(width = strokePx),
                                            )
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                tabs.forEach { tab ->
                                    key(tab) {
                                        val isSelected = selectedTab == tab
                                        val selectProgressState = animateFloatAsState(
                                            targetValue = if (isSelected) 1f else 0f,
                                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
                                            label = "shelfTabSelectProgress",
                                        )
                                        val count = when (tab) {
                                            DEFAULT_SHELF_NAME -> books.size
                                            "在读" -> books.count { it.progress > 0.0 && it.progress < 0.999 }
                                            "未读" -> books.count { it.progress <= 0.0 }
                                            else -> books.count { it.shelfName == tab }
                                        }
                                        val label = if (tab == DEFAULT_SHELF_NAME) "$DEFAULT_SHELF_LABEL $count" else "$tab $count"
                                        val isCustom = tab in customShelves
                                        val tabInteraction = remember(tab) { MutableInteractionSource() }
                                        val isTabPressed by tabInteraction.collectIsPressedAsState()
                                        val tabPressScale by animateFloatAsState(
                                            targetValue = if (isTabPressed) 0.95f else 1f,
                                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
                                            label = "shelfTabPressScale",
                                        )

                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .defaultMinSize(minWidth = fairTabMinWidth)
                                                .onPlaced { coords ->
                                                    tabBounds[tab] = coords.positionInParent().x to coords.size.width.toFloat()
                                                }
                                                .graphicsLayer {
                                                    scaleX = tabPressScale
                                                    scaleY = tabPressScale
                                                }
                                                .combinedClickable(
                                                    interactionSource = tabInteraction,
                                                    indication = null,
                                                    onClick = {
                                                        if (selectedTab != tab) {
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        selectedTab = tab
                                                        forceSelectionMode = false
                                                        selectedBookIds = emptySet()
                                                    },
                                                    onLongClick = {
                                                        if (isCustom) {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            shelfPendingDelete = tab
                                                        }
                                                    },
                                                )
                                                .padding(horizontal = 13.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier.graphicsLayer {
                                                    val s = 1f + 0.025f * selectProgressState.value
                                                    scaleX = s
                                                    scaleY = s
                                                },
                                            ) {
                                                ShelfTabPillText(
                                                    label = label,
                                                    isSelected = isSelected,
                                                    selectedColor = selectedPillTextColor,
                                                    unselectedColor = unselectedPillTextColor,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. 独立窗口内 VitroGlassPopoverMenu 悬浮层（处于滚动容器外部，保持非空 items 以支撑收起形变动画）
            val sortMenuItems = remember(sortMode, haptics) {
                ShelfSortMode.entries.map { mode ->
                    VitroGlassPopoverItem(
                        label = mode.label,
                        selected = sortMode == mode,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sortMode = mode
                        },
                    )
                }
            }
            val headerCornerDp = 22.dp
            VitroGlassPopoverMenu(
                visible = showSortMenu,
                anchorBoundsInRoot = sortAnchorRect,
                items = sortMenuItems,
                palette = palette,
                onDismiss = { showSortMenu = false },
                backdrop = activeScreenBackdrop,
                width = 188.dp,
                anchorCornerDp = headerCornerDp,
                anchorIcon = Icons.AutoMirrored.Rounded.Sort,
                anchorIconSize = 19.dp,
                onPresentingChanged = { sortPopoverPresenting = it },
                onOrbVisibilityChanged = { sortOrbVisibility = it },
            )

            val moreMenuItems = remember(viewMode, selectedTab, customShelves, haptics) {
                buildList {
                    ShelfViewMode.entries.forEach { mode ->
                        val modeIcon = when (mode) {
                            ShelfViewMode.Grid3 -> Icons.Rounded.GridView
                            ShelfViewMode.ListView -> Icons.AutoMirrored.Rounded.ViewList
                        }
                        add(
                            VitroGlassPopoverItem(
                                label = mode.label,
                                selected = viewMode == mode,
                                icon = modeIcon,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModeName = mode.name
                                },
                            )
                        )
                    }
                    if (selectedTab in customShelves) {
                        add(
                            VitroGlassPopoverItem(
                                label = "删除「$selectedTab」",
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Color(0xFFEF4444),
                                onClick = {
                                    shelfPendingDelete = selectedTab
                                },
                            )
                        )
                    }
                }
            }
            VitroGlassPopoverMenu(
                visible = showMoreMenu,
                anchorBoundsInRoot = moreAnchorRect,
                items = moreMenuItems,
                palette = palette,
                onDismiss = { showMoreMenu = false },
                backdrop = activeScreenBackdrop,
                width = 204.dp,
                anchorCornerDp = headerCornerDp,
                anchorIcon = Icons.Rounded.MoreHoriz,
                anchorIconSize = 19.dp,
                onPresentingChanged = { morePopoverPresenting = it },
                onOrbVisibilityChanged = { moreOrbVisibility = it },
            )
        }

        val seriesReorderModeState = remember { mutableStateOf(false) }
        IsolatedRecomposeScope {
            val activeSeriesBlock = activeSeriesBlockState.value
            val retainedSeriesBlock = retainedSeriesBlockState.value
            var renamingSeriesBlock by remember { mutableStateOf<ShelfBookBlock?>(null) }
            var seriesDrawerGridMode by rememberSaveable { mutableStateOf(true) }
            val isSeriesOpen = activeSeriesBlock != null
            LaunchedEffect(isSeriesOpen, activeSeriesBlockKeyState.value) {
                if (!isSeriesOpen) {
                    seriesReorderModeState.value = false
                    if (retainedSeriesBlockState.value == null) {
                        seriesTileCoverCoords.clear()
                    }
                }
            }
            BackHandler(enabled = isSeriesOpen) {
                activeSeriesBlockKeyState.value = null
            }
            BackHandler(enabled = !isSeriesOpen && retainedSeriesBlock != null) {
                // Absorb extra rapid back presses while SeriesModal collapse animation completes.
            }

            // Clean untinted Liquid Glass Series modal with GPU-only spring pop-out morph from tapped stack card
            if (retainedSeriesBlock != null) {
                val drawerBlock = retainedSeriesBlock
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current
            val readingStyle = LocalReadingStyle.current
            val maxCardHeight = (configuration.screenHeightDp * 0.62f).coerceIn(260f, 520f).dp
            var overlayOriginInRoot by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
            var capturedOriginRect by remember(drawerBlock.key) { mutableStateOf(seriesOriginRect) }
            val scrimInteraction = remember { MutableInteractionSource() }
            val sheetInteraction = remember { MutableInteractionSource() }
            val panelGeometry = remember(drawerBlock.key) { SeriesModalPanelGeometry() }
            val stableGlassShape = remember { RoundedCornerShape(28.dp) }

            LaunchedEffect(drawerBlock.key) {
                val missingThumbs = drawerBlock.books.filter { CoverAssetCache.getThumb(it.id) == null }
                if (missingThumbs.isNotEmpty()) {
                    CoverAssetCache.preloadBooks(
                        books = missingThumbs,
                        includeExtendedAssets = false,
                        coalesceBatchUpdates = true,
                        isHomeRelevant = false,
                    )
                }
                val thumbsToWarm = drawerBlock.books.take(15)
                var preparedInBatch = 0
                for (book in thumbsToWarm) {
                    val thumb = CoverAssetCache.getThumb(book.id) ?: continue
                    if (preparedThumbCache.get(book.id) === thumb) continue
                    runCatching { thumb.prepareToDraw() }
                    preparedThumbCache.put(book.id, thumb)
                    preparedInBatch++
                    if (preparedInBatch >= 2) {
                        preparedInBatch = 0
                        withFrameNanos { }
                    }
                }
            }

            LaunchedEffect(isSeriesOpen, drawerBlock.key, seriesOriginRect, sortedBlocks) {
                val liveOrigin = shelfBlockOriginCoords[drawerBlock.key]
                    ?.takeIf { it.isAttached }
                    ?.unclippedBoundsInRoot()
                    ?: seriesOriginRect
                if (liveOrigin != null && liveOrigin.width >= 8f && liveOrigin.height >= 8f) {
                    capturedOriginRect = liveOrigin
                    seriesLiveState.lastStackRect = liveOrigin
                }
            }

            val accelerateClose = resolvedAccelerateSeriesCloseState.value
            val transitionState = remember(drawerBlock.key) { MutableTransitionState(initialState = false) }
            transitionState.targetState = isSeriesOpen
            val transition = rememberTransition(transitionState, label = "seriesModalPopTransition")

            val centerTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.80f,
                            stiffness = 680f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 580f else 620f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalCenterT",
            ) { target -> if (target) 1f else 0f }

            val rawWidthTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.78f,
                            stiffness = 460f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 450f else 480f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalWidthT",
            ) { target -> if (target) 1f else 0f }

            val rawHeightTState = transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(
                            dampingRatio = 0.80f,
                            stiffness = 400f,
                            visibilityThreshold = 0.004f,
                        )
                    } else {
                        spring(
                            dampingRatio = 0.88f,
                            stiffness = if (accelerateClose) 400f else 430f,
                            visibilityThreshold = 0.002f,
                        )
                    }
                },
                label = "seriesModalHeightT",
            ) { target -> if (target) 1f else 0f }

            LaunchedEffect(drawerBlock.key, transition, isSeriesOpen) {
                snapshotFlow {
                    maxOf(
                        rawWidthTState.value.coerceIn(0f, 1f),
                        rawHeightTState.value.coerceIn(0f, 1f),
                    )
                }.collect { boundsT ->
                    val slotAlpha = if (isSeriesOpen) {
                        if (boundsT > 0.001f || drawerBlock.books.isNotEmpty()) 0f else 1f
                    } else {
                        if (boundsT <= 0.04f) 1f else 0f
                    }
                    activeSeriesBoundsT.floatValue = boundsT
                    activeSeriesSlotAlpha.floatValue = slotAlpha
                }
            }

            DisposableEffect(drawerBlock.key) {
                onDispose {
                    activeSeriesBoundsT.floatValue = 0f
                    activeSeriesSlotAlpha.floatValue = 1f
                    seriesLiveState.boundsT = 0f
                    seriesLiveState.contentAlpha = 0f
                }
            }

            LaunchedEffect(isSeriesOpen, drawerBlock.key, transition) {
                if (isSeriesOpen) return@LaunchedEffect
                snapshotFlow {
                    val activeMag = maxOf(
                        abs(rawWidthTState.value),
                        abs(rawHeightTState.value),
                        abs(centerTState.value),
                    )
                    activeMag <= 0.003f || (
                        !transition.targetState &&
                            !transition.currentState &&
                            transitionState.isIdle &&
                            !transition.isRunning
                        )
                }.collectLatest { done ->
                    if (done) {
                        activeSeriesBoundsT.floatValue = 0f
                        activeSeriesSlotAlpha.floatValue = 1f
                        seriesLiveState.collapsedToGrid = true
                        seriesTileCoverCoords.clear()
                        seriesOriginRect = null
                        retainedSeriesBlockState.value = null
                    }
                }
            }

            val scrimBaseAlpha = if (palette.isLight) 0.24f else 0.50f
            val originCornerDp = if ((capturedOriginRect?.width ?: 100f) < with(density) { 72.dp.toPx() }) 8f else 12f
            val originCornerPx = with(density) { originCornerDp.dp.toPx() }
            val targetCornerPx = with(density) { 28.dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced { coords ->
                        val pos = coords.positionInRoot()
                        if (pos != overlayOriginInRoot) {
                            overlayOriginInRoot = pos
                        }
                    },
            ) {
                // Scrim behind Liquid Glass card (draw-phase alpha read: zero recomposition per frame)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val widthProgress = rawWidthTState.value.coerceIn(0f, 1f)
                            val heightProgress = rawHeightTState.value.coerceIn(0f, 1f)
                            val boundsT = maxOf(widthProgress, heightProgress)
                            val scrimProgress = if (isSeriesOpen) {
                                (boundsT * 1.15f).coerceIn(0f, 1f)
                            } else {
                                ((boundsT - 0.58f) / 0.42f).coerceIn(0f, 1f)
                            }
                            val alpha = scrimBaseAlpha * scrimProgress
                            if (alpha > 0.001f) {
                                drawRect(Color.Black.copy(alpha = alpha))
                            }
                        }
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            onClick = { activeSeriesBlockKeyState.value = null },
                        ),
                )

                val hMarginPx = with(density) { 16.dp.toPx() }
                val safeTopPx = with(density) { (topInset + 14.dp).toPx() }
                val safeBottomInsetPx = with(density) { (bottomInset + 22.dp).toPx() }
                val maxWidthPx = with(density) { 412.dp.roundToPx() }
                val maxHeightPx = with(density) { maxCardHeight.roundToPx() }
                val minHeightPx = with(density) { 200.dp.roundToPx() }
                val fallbackCoverWPx = with(density) { 104.dp.toPx() }

                Layout(
                    modifier = Modifier.fillMaxSize(),
                    content = {
                        // Single fixed-size panel container measured ONCE at target (endW, endH);
                        // GPU graphicsLayer handles all spring morphing without relayout or GlassNode shader rebuilds.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp)
                                .graphicsLayer {
                                    val c = centerTState.value
                                    val rawW = rawWidthTState.value
                                    val rawH = rawHeightTState.value
                                    val widthMorphT = rawW
                                    val heightMorphT = rawH
                                    val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
                                    seriesLiveState.boundsT = boundsT

                                    val endW = panelGeometry.endW.coerceAtLeast(1f)
                                    val endH = panelGeometry.endH.coerceAtLeast(1f)
                                    val overlayW = panelGeometry.overlayW.coerceAtLeast(1f)
                                    val overlayH = panelGeometry.overlayH.coerceAtLeast(1f)

                                    val curW = lerpSeriesFloat(panelGeometry.startW, endW, widthMorphT)
                                        .coerceIn(16f, (overlayW - 8f).coerceAtLeast(16f))
                                    val curH = lerpSeriesFloat(panelGeometry.startH, endH, heightMorphT)
                                        .coerceIn(16f, (overlayH - 8f).coerceAtLeast(16f))
                                    val sx = (curW / endW).coerceAtLeast(0.01f)
                                    val sy = (curH / endH).coerceAtLeast(0.01f)

                                    val rawCurCx = lerpSeriesFloat(panelGeometry.startCx, panelGeometry.endCx, c)
                                    val rawCurCy = lerpSeriesFloat(panelGeometry.startCy, panelGeometry.endCy, c)
                                    val curCx = rawCurCx.coerceIn(
                                        4f + curW * 0.5f,
                                        (overlayW - 4f - curW * 0.5f).coerceAtLeast(4f + curW * 0.5f),
                                    )
                                    val curCy = rawCurCy.coerceIn(
                                        4f + curH * 0.5f,
                                        (overlayH - 4f - curH * 0.5f).coerceAtLeast(4f + curH * 0.5f),
                                    )

                                    transformOrigin = TransformOrigin.Center
                                    scaleX = sx
                                    scaleY = sy
                                    translationX = curCx - panelGeometry.endCx
                                    translationY = curCy - panelGeometry.endCy

                                    val isMorphing = abs(rawW - 1f) > 0.002f ||
                                        abs(rawH - 1f) > 0.002f ||
                                        abs(c - 1f) > 0.002f
                                    if (isMorphing) {
                                        val desiredCornerPx = lerpSeriesFloat(
                                            originCornerPx,
                                            targetCornerPx,
                                            boundsT,
                                        ).coerceAtLeast(1f)
                                        // Equal rx == ry lets HWUI use native Outline.setRoundRect instead of Outline.setPath offscreen masking.
                                        val safeMinScale = minOf(sx, sy).coerceAtLeast(0.08f)
                                        val uniformRadius = ((((desiredCornerPx / safeMinScale) * 0.5f).roundToInt()) * 2f).coerceAtLeast(1f)
                                        shape = SeriesModalMorphCornerShape(uniformRadius)
                                        clip = true
                                    } else {
                                        shape = stableGlassShape
                                        clip = false
                                    }
                                },
                        ) {
                            // [0] Clean untinted Liquid Glass surface at fixed target size & shape
                            val modalGridState = remember(drawerBlock.key) {
                                LazyGridState(
                                    prefetchStrategy = TransitionGatedGridPrefetchStrategy(
                                        isBusy = {
                                            !isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                                        },
                                    ),
                                )
                            }
                            val modalListState = remember(drawerBlock.key) {
                                LazyListState(
                                    prefetchStrategy = TransitionGatedListPrefetchStrategy(
                                        isBusy = {
                                            !isSeriesOpen || resolvedIsReaderOverlayActiveState.value
                                        },
                                    ),
                                )
                            }
                            val isSeriesSettled by remember(drawerBlock.key, isSeriesOpen) {
                                derivedStateOf {
                                    isSeriesOpen &&
                                        rawWidthTState.value >= 0.96f &&
                                        rawHeightTState.value >= 0.96f &&
                                        centerTState.value >= 0.96f
                                }
                            }
                            val modalGlassBackdrop: GlassBackdrop? = activeScreenBackdrop
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .drawWithContent {
                                        val boundsT = maxOf(
                                            rawWidthTState.value.coerceIn(0f, 1f),
                                            rawHeightTState.value.coerceIn(0f, 1f),
                                        )
                                        if (boundsT > 0.002f) {
                                            drawContent()
                                        }
                                    }
                                .graphicsLayer {
                                        val rawW = rawWidthTState.value
                                        val rawH = rawHeightTState.value
                                        val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))
                                        val cardAlpha = if (isSeriesOpen) {
                                            (boundsT / 0.14f).coerceIn(0f, 1f)
                                        } else {
                                            ((boundsT - 0.14f) / 0.18f).coerceIn(0f, 1f)
                                        }
                                        compositingStrategy = if (cardAlpha < 0.999f && cardAlpha > 0.001f) {
                                            CompositingStrategy.ModulateAlpha
                                        } else {
                                            CompositingStrategy.Auto
                                        }
                                        alpha = cardAlpha
                                    }
                                    .ios27GlassSurface(
                                        shape = stableGlassShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.ReaderSheet,
                                        backdrop = modalGlassBackdrop,
                                        isInteractive = false,
                                        state = null,
                                        showContrastBorder = true,
                                        shadowScale = 0f,
                                    )
                                    .clickable(
                                        interactionSource = sheetInteraction,
                                        indication = null,
                                        onClick = {},
                                    ),
                            )

                            // [1] Series header + volume grid/list clipped cleanly inside stableGlassShape
                            CompositionLocalProvider(
                                LocalVitroBackdrop provides null,
                                LocalGlassDarkTheme provides !palette.isLight,
                            ) {
                                val modalDensity = LocalDensity.current
                                val headerRowHeightPxState = remember(modalDensity) {
                                    mutableFloatStateOf(with(modalDensity) { 44.dp.toPx() })
                                }
                                val floatingTopClearanceDp = with(modalDensity) {
                                    // Top padding (14dp) + header Row + 18dp clears progressive blur + S-curve fade end cleanly below subtitle.
                                    (14.dp + headerRowHeightPxState.floatValue.toDp() + 18.dp).coerceAtLeast(74.dp)
                                }
                                val seriesTopBlurShader = remember(powerSave) {
                                    if (!powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        RuntimeShader(AGSL_SERIES_TOP_PROGRESSIVE_BLUR)
                                    } else {
                                        null
                                    }
                                }
                                val fadeCacheBounds = remember { floatArrayOf(-1f, -1f) }
                                val cachedDstInBrush = remember { arrayOfNulls<Brush>(1) }
                                    val isReorderMode = seriesReorderModeState.value
                                    var workingBooks by remember(drawerBlock.key) { mutableStateOf(drawerBlock.books) }
                                    var draggedBookId by remember(drawerBlock.key) { mutableStateOf<String?>(null) }
                                    var dragDelta by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
                                    var dragStartCenter by remember(drawerBlock.key) { mutableStateOf(Offset.Zero) }
                                    LaunchedEffect(drawerBlock.books, draggedBookId) {
                                        if (draggedBookId == null) {
                                            workingBooks = drawerBlock.books
                                        }
                                    }
                                    LaunchedEffect(isReorderMode) {
                                        if (!isReorderMode && draggedBookId != null) {
                                            draggedBookId = null
                                            dragDelta = Offset.Zero
                                        }
                                    }
                                    LaunchedEffect(draggedBookId, seriesDrawerGridMode) {
                                        val activeId = draggedBookId ?: return@LaunchedEffect
                                        while (draggedBookId == activeId) {
                                            val curCenter = dragStartCenter + dragDelta
                                            val scrollDelta = if (seriesDrawerGridMode) {
                                                val info = modalGridState.layoutInfo
                                                val topBound = info.viewportStartOffset + with(modalDensity) { 80.dp.toPx() }
                                                val bottomBound = info.viewportEndOffset - with(modalDensity) { 42.dp.toPx() }
                                                when {
                                                    curCenter.y < topBound -> -12f
                                                    curCenter.y > bottomBound -> 12f
                                                    else -> 0f
                                                }
                                            } else {
                                                val info = modalListState.layoutInfo
                                                val topBound = info.viewportStartOffset + with(modalDensity) { 80.dp.toPx() }
                                                val bottomBound = info.viewportEndOffset - with(modalDensity) { 42.dp.toPx() }
                                                when {
                                                    curCenter.y < topBound -> -12f
                                                    curCenter.y > bottomBound -> 12f
                                                    else -> 0f
                                                }
                                            }
                                            if (scrollDelta != 0f) {
                                                val scrolled = if (seriesDrawerGridMode) {
                                                    modalGridState.scrollBy(scrollDelta)
                                                } else {
                                                    modalListState.scrollBy(scrollDelta)
                                                }
                                                if (scrolled != 0f) {
                                                    dragStartCenter = Offset(dragStartCenter.x, dragStartCenter.y - scrolled)
                                                    dragDelta = Offset(dragDelta.x, dragDelta.y + scrolled)
                                                }
                                            }
                                            withFrameNanos { }
                                        }
                                    }
                                    Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 200.dp)
                                        .onPlaced { seriesModalViewportCoords[0] = it }
                                        .drawWithContent {
                                            val minMorphProgress = minOf(
                                                rawWidthTState.value.coerceIn(0f, 1f),
                                                rawHeightTState.value.coerceIn(0f, 1f),
                                            )
                                            val visAlpha = if (isSeriesOpen) {
                                                ((minMorphProgress - 0.46f) / 0.24f).coerceIn(0f, 1f)
                                            } else {
                                                ((minMorphProgress - 0.76f) / 0.22f).coerceIn(0f, 1f)
                                            }
                                            if (visAlpha > 0.004f) {
                                                drawContent()
                                            }
                                        }
                                        .graphicsLayer {
                                            val rawW = rawWidthTState.value
                                            val rawH = rawHeightTState.value
                                            val c = centerTState.value
                                            val isMorphing = abs(rawW - 1f) > 0.002f ||
                                                abs(rawH - 1f) > 0.002f ||
                                                abs(c - 1f) > 0.002f
                                            shape = stableGlassShape
                                            clip = !isMorphing
                                            val widthProgress = rawW.coerceIn(0f, 1f)
                                            val heightProgress = rawH.coerceIn(0f, 1f)
                                            val minMorphProgress = minOf(widthProgress, heightProgress)
                                            val computedAlpha = if (isSeriesOpen) {
                                                ((minMorphProgress - 0.46f) / 0.24f).coerceIn(0f, 1f)
                                            } else {
                                                ((minMorphProgress - 0.76f) / 0.22f).coerceIn(0f, 1f)
                                            }
                                            seriesLiveState.contentAlpha = computedAlpha
                                            compositingStrategy = if (computedAlpha < 0.999f && computedAlpha > 0.001f) {
                                                CompositingStrategy.ModulateAlpha
                                            } else {
                                                CompositingStrategy.Auto
                                            }
                                            alpha = computedAlpha
                                        },
                                ) {
                                    AnimatedContent(
                                        targetState = seriesDrawerGridMode,
                                        transitionSpec = {
                                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.98f, animationSpec = tween(180))) togetherWith
                                                fadeOut(tween(120))
                                        },
                                        label = "seriesDrawerViewSwitch",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                val fadeStartPx = 12.dp.toPx()
                                                val fadeEndPx = (14.dp.toPx() + headerRowHeightPxState.floatValue + 18.dp.toPx())
                                                    .coerceAtLeast(74.dp.toPx())
                                                    .coerceAtMost(size.height * 0.45f)
                                                if (
                                                    isSeriesSettled &&
                                                    seriesTopBlurShader != null &&
                                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                    size.height > 1f
                                                ) {
                                                    seriesTopBlurShader.setFloatUniform("uFadeStart", fadeStartPx)
                                                    seriesTopBlurShader.setFloatUniform("uFadeEnd", fadeEndPx)
                                                    seriesTopBlurShader.setFloatUniform("uMaxBlurPx", 9.dp.toPx())
                                                    renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                                                        seriesTopBlurShader,
                                                        "uContent",
                                                    ).asComposeRenderEffect()
                                                    compositingStrategy = CompositingStrategy.Auto
                                                } else if (isSeriesSettled) {
                                                    renderEffect = null
                                                    compositingStrategy = CompositingStrategy.Offscreen
                                                } else {
                                                    renderEffect = null
                                                    compositingStrategy = CompositingStrategy.Auto
                                                }
                                            }
                                            .drawWithContent {
                                                drawContent()
                                                if (isSeriesSettled && seriesTopBlurShader == null && size.height > 1f) {
                                                    val fadeStartPx = 12.dp.toPx()
                                                    val fadeEndPx = (14.dp.toPx() + headerRowHeightPxState.floatValue + 18.dp.toPx())
                                                        .coerceAtLeast(74.dp.toPx())
                                                        .coerceAtMost(size.height * 0.45f)
                                                    if (fadeEndPx > fadeStartPx + 1f) {
                                                        val brush = if (
                                                            cachedDstInBrush[0] != null &&
                                                            abs(fadeStartPx - fadeCacheBounds[0]) <= 0.5f &&
                                                            abs(fadeEndPx - fadeCacheBounds[1]) <= 0.5f
                                                        ) {
                                                            cachedDstInBrush[0]!!
                                                        } else {
                                                            Brush.verticalGradient(
                                                                0.0f to Color.Transparent,
                                                                0.18f to Color.Black.copy(alpha = 0.05f),
                                                                0.35f to Color.Black.copy(alpha = 0.19f),
                                                                0.52f to Color.Black.copy(alpha = 0.44f),
                                                                0.70f to Color.Black.copy(alpha = 0.73f),
                                                                0.86f to Color.Black.copy(alpha = 0.92f),
                                                                1.0f to Color.Black,
                                                                startY = fadeStartPx,
                                                                endY = fadeEndPx,
                                                            ).also {
                                                                fadeCacheBounds[0] = fadeStartPx
                                                                fadeCacheBounds[1] = fadeEndPx
                                                                cachedDstInBrush[0] = it
                                                            }
                                                        }
                                                        drawRect(
                                                            brush = brush,
                                                            blendMode = BlendMode.DstIn,
                                                        )
                                                    }
                                                }
                                            },
                                    ) { useGrid ->
                                        if (useGrid) {
                                            LazyVerticalGrid(
                                                state = modalGridState,
                                                userScrollEnabled = draggedBookId == null,
                                                columns = GridCells.Fixed(3),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                contentPadding = PaddingValues(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = floatingTopClearanceDp,
                                                    bottom = 16.dp,
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                items(workingBooks, key = { it.id }) { volume ->
                                                    val isDragged = draggedBookId == volume.id
                                                    val onCoverPlacedVolume = remember(volume.id) {
                                                        { coords: LayoutCoordinates ->
                                                            seriesTileCoverCoords[volume.id] = coords
                                                            if (activeSeriesBlockKeyState.value != null && seriesLiveState.boundsT >= 0.96f) {
                                                                val rect = coords.unclippedBoundsInRoot()
                                                                if (rect.width >= 8f && rect.height >= 8f) {
                                                                    seriesLiveState.openTileRects[volume.id] = rect
                                                                }
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolume = remember(volume, isReorderMode) {
                                                        { bounds: Rect? ->
                                                            if (!isReorderMode) {
                                                                // Keep series card open so closing volume zooms back accurately into this slot
                                                                launchBook(volume, bounds)
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolumeActions = remember(volume, isReorderMode) {
                                                        {
                                                            if (!isReorderMode) {
                                                                seriesActionTargetBookState.value = volume
                                                            }
                                                        }
                                                    }
                                                    val gridHandleMod = if (isReorderMode) {
                                                        Modifier.pointerInput(volume.id, true) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    val info = modalGridState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { it.key == volume.id }
                                                                        ?: return@detectDragGestures
                                                                    dragStartCenter = Offset(
                                                                        info.offset.x + info.size.width * 0.5f,
                                                                        info.offset.y + info.size.height * 0.5f,
                                                                    )
                                                                    dragDelta = Offset.Zero
                                                                    draggedBookId = volume.id
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    if (draggedBookId != volume.id) return@detectDragGestures
                                                                    change.consume()
                                                                    dragDelta += dragAmount
                                                                    val curCenter = dragStartCenter + dragDelta
                                                                    val target = modalGridState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { info ->
                                                                            info.key != volume.id &&
                                                                                curCenter.x >= info.offset.x &&
                                                                                curCenter.x <= info.offset.x + info.size.width &&
                                                                                curCenter.y >= info.offset.y &&
                                                                                curCenter.y <= info.offset.y + info.size.height
                                                                        }
                                                                    if (target != null) {
                                                                        val fromIdx = workingBooks.indexOfFirst { it.id == volume.id }
                                                                        val toIdx = workingBooks.indexOfFirst { it.id == target.key }
                                                                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                            val anchorIdx = modalGridState.firstVisibleItemIndex
                                                                            val anchorOff = modalGridState.firstVisibleItemScrollOffset
                                                                            val nextList = workingBooks.toMutableList()
                                                                            val moved = nextList.removeAt(fromIdx)
                                                                            nextList.add(toIdx, moved)
                                                                            workingBooks = nextList
                                                                            if (fromIdx == anchorIdx || toIdx == anchorIdx) {
                                                                                modalGridState.requestScrollToItem(anchorIdx, anchorOff)
                                                                            }
                                                                            val newCenter = Offset(
                                                                                target.offset.x + target.size.width * 0.5f,
                                                                                target.offset.y + target.size.height * 0.5f,
                                                                            )
                                                                            dragDelta -= (newCenter - dragStartCenter)
                                                                            dragStartCenter = newCenter
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .then(
                                                                if (isDragged) {
                                                                    Modifier
                                                                        .zIndex(12f)
                                                                        .graphicsLayer {
                                                                            translationX = dragDelta.x
                                                                            translationY = dragDelta.y
                                                                            scaleX = 1.05f
                                                                            scaleY = 1.05f
                                                                        }
                                                                } else {
                                                                    Modifier.animateItem(
                                                                        placementSpec = spring(
                                                                            dampingRatio = 0.84f,
                                                                            stiffness = 460f,
                                                                        ),
                                                                    )
                                                                },
                                                            ),
                                                    ) {
                                                        SeriesVolumeGridTile(
                                                            book = volume,
                                                            palette = palette,
                                                            accentOnGlass = accentOnGlass,
                                                            coverAlpha = 1f,
                                                            isReorderMode = isReorderMode,
                                                            isDragged = isDragged,
                                                            dragHandleModifier = gridHandleMod,
                                                            onCoverPlaced = onCoverPlacedVolume,
                                                            onOpen = onOpenVolume,
                                                            onOpenActions = onOpenVolumeActions,
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            LazyColumn(
                                                state = modalListState,
                                                userScrollEnabled = draggedBookId == null,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                contentPadding = PaddingValues(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = floatingTopClearanceDp,
                                                    bottom = 16.dp,
                                                ),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                itemsIndexed(workingBooks, key = { _, volume -> volume.id }) { _, volume ->
                                                    val isDragged = draggedBookId == volume.id
                                                    val dismissIfSmall = workingBooks.size <= 2
                                                    val onCoverPlacedVolume = remember(volume.id) {
                                                        { coords: LayoutCoordinates ->
                                                            seriesTileCoverCoords[volume.id] = coords
                                                            if (activeSeriesBlockKeyState.value != null && seriesLiveState.boundsT >= 0.96f) {
                                                                val rect = coords.unclippedBoundsInRoot()
                                                                if (rect.width >= 8f && rect.height >= 8f) {
                                                                    seriesLiveState.openTileRects[volume.id] = rect
                                                                }
                                                            }
                                                        }
                                                    }
                                                    val onOpenVolume = remember(volume, isReorderMode) {
                                                        { bounds: Rect? ->
                                                            if (!isReorderMode) {
                                                                // Keep series card open so closing volume zooms back accurately into this row
                                                                launchBook(volume, bounds)
                                                            }
                                                        }
                                                    }
                                                    val onEditMetaVolume = remember(volume) {
                                                        { editingBook = volume }
                                                    }
                                                    val onRemoveVolume = remember(volume.id, dismissIfSmall) {
                                                        {
                                                            onRemoveFromSeries(volume.id)
                                                            if (dismissIfSmall) {
                                                                activeSeriesBlockKeyState.value = null
                                                            }
                                                        }
                                                    }
                                                    val listHandleMod = if (isReorderMode) {
                                                        Modifier.pointerInput(volume.id, true) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    val info = modalListState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { it.key == volume.id }
                                                                        ?: return@detectDragGestures
                                                                    dragStartCenter = Offset(
                                                                        0f,
                                                                        info.offset + info.size * 0.5f,
                                                                    )
                                                                    dragDelta = Offset.Zero
                                                                    draggedBookId = volume.id
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    if (draggedBookId != volume.id) return@detectDragGestures
                                                                    change.consume()
                                                                    dragDelta += dragAmount
                                                                    val curY = dragStartCenter.y + dragDelta.y
                                                                    val target = modalListState.layoutInfo.visibleItemsInfo
                                                                        .firstOrNull { info ->
                                                                            info.key != volume.id &&
                                                                                curY >= info.offset &&
                                                                                curY <= info.offset + info.size
                                                                        }
                                                                    if (target != null) {
                                                                        val fromIdx = workingBooks.indexOfFirst { it.id == volume.id }
                                                                        val toIdx = workingBooks.indexOfFirst { it.id == target.key }
                                                                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                            val anchorIdx = modalListState.firstVisibleItemIndex
                                                                            val anchorOff = modalListState.firstVisibleItemScrollOffset
                                                                            val nextList = workingBooks.toMutableList()
                                                                            val moved = nextList.removeAt(fromIdx)
                                                                            nextList.add(toIdx, moved)
                                                                            workingBooks = nextList
                                                                            if (fromIdx == anchorIdx || toIdx == anchorIdx) {
                                                                                modalListState.requestScrollToItem(anchorIdx, anchorOff)
                                                                            }
                                                                            val newCenterY = target.offset + target.size * 0.5f
                                                                            dragDelta = Offset(0f, dragDelta.y - (newCenterY - dragStartCenter.y))
                                                                            dragStartCenter = Offset(0f, newCenterY)
                                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    if (draggedBookId == volume.id) {
                                                                        val ordered = workingBooks.map { it.id }
                                                                        draggedBookId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderSeriesBooks(ordered)
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .then(
                                                                if (isDragged) {
                                                                    Modifier
                                                                        .zIndex(12f)
                                                                        .graphicsLayer {
                                                                            translationY = dragDelta.y
                                                                            scaleX = 1.02f
                                                                            scaleY = 1.02f
                                                                        }
                                                                } else {
                                                                    Modifier.animateItem(
                                                                        placementSpec = spring(
                                                                            dampingRatio = 0.84f,
                                                                            stiffness = 460f,
                                                                        ),
                                                                    )
                                                                },
                                                            ),
                                                    ) {
                                                        SeriesVolumeRow(
                                                            book = volume,
                                                            palette = palette,
                                                            accentOnGlass = accentOnGlass,
                                                            coverAlpha = 1f,
                                                            isReorderMode = isReorderMode,
                                                            isDragged = isDragged,
                                                            dragHandleModifier = listHandleMod,
                                                            onCoverPlaced = onCoverPlacedVolume,
                                                            onOpen = onOpenVolume,
                                                            onEditMeta = onEditMetaVolume,
                                                            onRemoveFromSeries = onRemoveVolume,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Floating Header without any dark scrim shadow box; scrolled items softly dissolve via DstIn above.
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onSizeChanged { sz ->
                                                    if (sz.height > 0 && abs(headerRowHeightPxState.floatValue - sz.height.toFloat()) > 0.5f) {
                                                        headerRowHeightPxState.floatValue = sz.height.toFloat()
                                                    }
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = drawerBlock.title,
                                                    color = palette.text,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = if (isReorderMode) {
                                                        "${workingBooks.size} 卷 · 拖拽排序，点 ✓ 保存"
                                                    } else {
                                                        "${drawerBlock.author} · ${workingBooks.size} 卷 · 平均 ${(drawerBlock.progress * 100).roundToInt()}%"
                                                    },
                                                    color = if (isReorderMode) {
                                                        accentOnGlass
                                                    } else {
                                                        palette.text.copy(alpha = if (palette.isLight) 0.76f else 0.84f)
                                                    },
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Ios27EmbeddedIconButton(
                                                    icon = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                                    contentDescription = if (isReorderMode) "完成排序" else "调整分卷排序",
                                                    palette = palette,
                                                    size = 34.dp,
                                                    tint = if (isReorderMode) accentOnGlass else palette.text,
                                                    active = isReorderMode,
                                                    activeAccentColor = accentOnGlass,
                                                    animateIconChange = true,
                                                    onClick = {
                                                        seriesReorderModeState.value = !isReorderMode
                                                    },
                                                )
                                                Ios27EmbeddedIconButton(
                                                    icon = if (seriesDrawerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                                    contentDescription = if (seriesDrawerGridMode) "切换列表视图" else "切换网格视图",
                                                    palette = palette,
                                                    size = 34.dp,
                                                    animateIconChange = true,
                                                    onClick = {
                                                        seriesDrawerGridMode = !seriesDrawerGridMode
                                                    },
                                                )
                                                Ios27EmbeddedIconButton(
                                                    icon = Icons.Rounded.Edit,
                                                    contentDescription = "重命名系列",
                                                    palette = palette,
                                                    size = 34.dp,
                                                    tint = palette.text,
                                                    onClick = { renamingSeriesBlock = drawerBlock },
                                                )
                                                Ios27EmbeddedIconButton(
                                                    icon = Icons.Rounded.Close,
                                                    contentDescription = "关闭",
                                                    palette = palette,
                                                    size = 34.dp,
                                                    onClick = { activeSeriesBlockKeyState.value = null },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // [2] Lead series cover cross-fade preserving exact 0.71 shelf cover crop & fading smoothly onto tile
                            if (drawerBlock.books.isNotEmpty()) {
                                val leadBook = drawerBlock.books.first()
                                val leadTargetW = capturedOriginRect?.width?.takeIf { it >= 8f }
                                    ?: with(density) { 104.dp.toPx() }
                                val leadTargetH = capturedOriginRect?.height?.takeIf { it >= 8f }
                                    ?: (leadTargetW / 0.71f)
                                val leadWidthDp = with(density) { leadTargetW.toDp() }
                                val leadHeightDp = with(density) { leadTargetH.toDp() }
                                Box(
                                    modifier = Modifier.matchParentSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BookCover(
                                        book = leadBook,
                                        palette = palette,
                                        width = leadWidthDp,
                                        height = leadHeightDp,
                                        cornerRadius = 0.dp,
                                        modifier = Modifier
                                            .requiredSize(width = leadWidthDp, height = leadHeightDp)
                                            .graphicsLayer {
                                                val rawW = rawWidthTState.value
                                                val rawH = rawHeightTState.value
                                                val widthMorphT = rawW.coerceAtLeast(0f)
                                                val heightMorphT = rawH.coerceAtLeast(0f)
                                                val boundsT = maxOf(rawW.coerceIn(0f, 1f), rawH.coerceIn(0f, 1f))

                                                val endW = panelGeometry.endW.coerceAtLeast(1f)
                                                val endH = panelGeometry.endH.coerceAtLeast(1f)
                                                val overlayW = panelGeometry.overlayW.coerceAtLeast(1f)
                                                val overlayH = panelGeometry.overlayH.coerceAtLeast(1f)
                                                val startW = panelGeometry.startW.coerceAtLeast(1f)
                                                val startH = panelGeometry.startH.coerceAtLeast(1f)

                                                val curW = lerpSeriesFloat(startW, endW, widthMorphT)
                                                    .coerceIn(16f, (overlayW - 8f).coerceAtLeast(16f))
                                                val curH = lerpSeriesFloat(startH, endH, heightMorphT)
                                                    .coerceIn(16f, (overlayH - 8f).coerceAtLeast(16f))
                                                val sx = (curW / endW).coerceAtLeast(0.01f)
                                                val sy = (curH / endH).coerceAtLeast(0.01f)
                                                val uniformScreenScale = maxOf(
                                                    curW / leadTargetW.coerceAtLeast(1f),
                                                    curH / leadTargetH.coerceAtLeast(1f),
                                                )

                                                val leadAlpha = if (isSeriesOpen) {
                                                    (1f - ((boundsT - 0.28f) / 0.26f)).coerceIn(0f, 1f)
                                                } else {
                                                    ((0.88f - boundsT) / 0.18f).coerceIn(0f, 1f)
                                                }
                                                compositingStrategy = if (leadAlpha < 0.999f && leadAlpha > 0.001f) {
                                                    CompositingStrategy.ModulateAlpha
                                                } else {
                                                    CompositingStrategy.Auto
                                                }
                                                scaleX = (uniformScreenScale / sx).coerceAtLeast(0.01f)
                                                scaleY = (uniformScreenScale / sy).coerceAtLeast(0.01f)
                                                alpha = leadAlpha
                                            },
                                    )
                                }
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val overlayW = constraints.maxWidth.coerceAtLeast(1)
                    val overlayH = constraints.maxHeight.coerceAtLeast(1)
                    val overlayWf = overlayW.toFloat()
                    val overlayHf = overlayH.toFloat()

                    val targetW = min(
                        (overlayWf * 0.92f).roundToInt(),
                        min(maxWidthPx, (overlayW - (hMarginPx * 2f).roundToInt()).coerceAtLeast(180)),
                    ).coerceAtLeast(180)
                    val availH = (overlayH - (safeTopPx + safeBottomInsetPx).roundToInt()).coerceAtLeast(180)
                    val cappedMaxH = min(maxHeightPx, availH).coerceAtLeast(min(minHeightPx, availH))

                    val panelPlaceable = measurables[0].measure(
                        Constraints(
                            minWidth = targetW,
                            maxWidth = targetW,
                            minHeight = 0,
                            maxHeight = cappedMaxH,
                        ),
                    )
                    val endW = panelPlaceable.width.toFloat().coerceAtLeast(1f)
                    val endH = panelPlaceable.height.toFloat().coerceAtLeast(1f)

                    val rawOrigin = capturedOriginRect?.takeIf { it.width >= 8f && it.height >= 8f }
                    val fallbackH = fallbackCoverWPx / 0.71f
                    val startRect = if (rawOrigin != null) {
                        rawOrigin.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
                    } else {
                        Rect(
                            left = (overlayWf - fallbackCoverWPx) * 0.5f,
                            top = (overlayHf - fallbackH) * 0.5f,
                            right = (overlayWf + fallbackCoverWPx) * 0.5f,
                            bottom = (overlayHf + fallbackH) * 0.5f,
                        )
                    }
                    val startW = startRect.width.coerceAtLeast(16f)
                    val startH = startRect.height.coerceAtLeast(16f)

                    val safeBottom = (overlayHf - safeBottomInsetPx).coerceAtLeast(safeTopPx + 1f)
                    val usableCenterY = (safeTopPx + safeBottom) * 0.5f
                    val endLeft = ((overlayWf - endW) * 0.5f).coerceIn(8f, (overlayWf - endW - 8f).coerceAtLeast(8f))
                    val endTop = (usableCenterY - endH * 0.5f).coerceIn(
                        safeTopPx.coerceAtMost((overlayHf - endH - 8f).coerceAtLeast(8f)),
                        (safeBottom - endH).coerceAtLeast(safeTopPx),
                    )
                    val placedEndLeft = endLeft.roundToInt()
                    val placedEndTop = endTop.roundToInt()

                    panelGeometry.overlayW = overlayWf
                    panelGeometry.overlayH = overlayHf
                    panelGeometry.startCx = startRect.center.x
                    panelGeometry.startCy = startRect.center.y
                    panelGeometry.startW = startW
                    panelGeometry.startH = startH
                    panelGeometry.endCx = placedEndLeft + endW * 0.5f
                    panelGeometry.endCy = placedEndTop + endH * 0.5f
                    panelGeometry.endW = endW
                    panelGeometry.endH = endH

                    layout(overlayW, overlayH) {
                        panelPlaceable.placeRelative(placedEndLeft, placedEndTop)
                    }
                }
            }
        }

        // Single Volume Action Dialog from Series Grid Tile
        seriesActionTargetBookState.value?.let { actionVolume ->
            val parentBlock = retainedSeriesBlock ?: activeSeriesBlock
            LiquidGlassDialog(
                onDismissRequest = { seriesActionTargetBookState.value = null },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = cleanBookTitle(actionVolume.title),
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${actionVolume.safeCurrentChapter.title} · ${(actionVolume.progress * 100).roundToInt()}%",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.62f else 0.70f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ShelfDialogPillButton(
                        label = if (actionVolume.progress > 0.0) "继续阅读" else "开始阅读",
                        palette = palette,
                        isPrimary = true,
                        onClick = {
                            val volumeBounds = seriesTileCoverCoords[actionVolume.id]
                                ?.takeIf { it.isAttached }
                                ?.unclippedBoundsInRoot()
                            seriesActionTargetBookState.value = null
                            launchBook(actionVolume, volumeBounds)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "编辑书籍信息",
                        palette = palette,
                        isPrimary = false,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            editingBook = actionVolume
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "调整分卷排序",
                        palette = palette,
                        isPrimary = false,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            seriesReorderModeState.value = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ShelfDialogPillButton(
                        label = "移出当前系列",
                        palette = palette,
                        isPrimary = false,
                        isDanger = true,
                        onClick = {
                            seriesActionTargetBookState.value = null
                            onRemoveFromSeries(actionVolume.id)
                            if ((parentBlock?.books?.size ?: 0) <= 2) {
                                activeSeriesBlockKeyState.value = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Rename Series Dialog (Vitro iOS 27 Glass)
        renamingSeriesBlock?.let { seriesBlock ->
            var newSeriesName by remember(seriesBlock.key) { mutableStateOf(seriesBlock.title) }
            LiquidGlassDialog(
                onDismissRequest = { renamingSeriesBlock = null },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "重命名系列分组",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    ShelfGlassTextField(
                        value = newSeriesName,
                        onValueChange = { newSeriesName = it },
                        label = "系列名称",
                        palette = palette,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { renamingSeriesBlock = null },
                        )
                        ShelfDialogPillButton(
                            label = "保存",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                val trimmed = newSeriesName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onGroupSeries(
                                        seriesBlock.books.map { it.id }.toSet(),
                                        trimmed,
                                    )
                                }
                                renamingSeriesBlock = null
                                activeSeriesBlockKeyState.value = null
                            },
                        )
                    }
                }
            }
        }
        }

        // Edit Book Metadata Dialog (Vitro iOS 27 Glass)
        editingBook?.let { target ->
            var titleInput by remember(target.id) { mutableStateOf(target.title) }
            var authorInput by remember(target.id) { mutableStateOf(target.author) }

            LiquidGlassDialog(
                onDismissRequest = { editingBook = null },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "编辑书籍信息",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    ShelfGlassTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = "书名",
                        palette = palette,
                    )
                    ShelfGlassTextField(
                        value = authorInput,
                        onValueChange = { authorInput = it },
                        label = "作者",
                        palette = palette,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { editingBook = null },
                        )
                        ShelfDialogPillButton(
                            label = "保存",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                onUpdateBookMeta(
                                    target.id,
                                    titleInput.trim().ifEmpty { target.title },
                                    authorInput.trim().ifEmpty { target.author },
                                )
                                editingBook = null
                            },
                        )
                    }
                }
            }
        }

        // Create Shelf In-Window Liquid Glass Modal (spring pop-out, live backdrop refraction)
        if (createShelfRendered) {
            var shelfNameInput by remember { mutableStateOf("") }
            LaunchedEffect(showCreateShelfDialog) {
                if (showCreateShelfDialog) {
                    shelfNameInput = ""
                }
            }
            BackHandler(enabled = showCreateShelfDialog) {
                showCreateShelfDialog = false
            }
            val createShelfTransition = updateTransition(
                transitionState = createShelfVisibleState,
                label = "shelfCreateDialogTransition",
            )
            val modalScaleProgress by createShelfTransition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        spring(dampingRatio = 0.78f, stiffness = 440f)
                    } else {
                        spring(dampingRatio = 0.96f, stiffness = 560f)
                    }
                },
                label = "shelfCreateModalScale",
            ) { shown -> if (shown) 1f else 0f }
            val modalAlpha by createShelfTransition.animateFloat(
                transitionSpec = {
                    tween(durationMillis = if (targetState) 180 else 140)
                },
                label = "shelfCreateModalAlpha",
            ) { shown -> if (shown) 1f else 0f }
            val scrimInteraction = remember { MutableInteractionSource() }
            val cardInteraction = remember { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(40f)
                    .background(
                        Color.Black.copy(alpha = (if (palette.isLight) 0.24f else 0.44f) * modalAlpha.coerceIn(0f, 1f)),
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                    ) {
                        showCreateShelfDialog = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .imePadding()
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val s = 0.86f + (1f - 0.86f) * modalScaleProgress
                            scaleX = s
                            scaleY = s
                            alpha = modalAlpha.coerceIn(0f, 1f)
                        }
                        .clickable(
                            interactionSource = cardInteraction,
                            indication = null,
                        ) {}
                        .ios27GlassSurface(
                            shape = RoundedCornerShape(28.dp),
                            palette = palette,
                            style = readingStyle,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = activeScreenBackdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                        )
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                ) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalGlassDarkTheme provides !palette.isLight,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "新建书架分类",
                                color = palette.text,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            ShelfGlassTextField(
                                value = shelfNameInput,
                                onValueChange = { shelfNameInput = it },
                                label = "书架名称",
                                placeholder = "例如：轻小说、推理、待看",
                                palette = palette,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            ) {
                                ShelfDialogPillButton(
                                    label = "取消",
                                    palette = palette,
                                    isPrimary = false,
                                    onClick = { showCreateShelfDialog = false },
                                )
                                ShelfDialogPillButton(
                                    label = "创建",
                                    palette = palette,
                                    isPrimary = true,
                                    onClick = {
                                        val trimmed = shelfNameInput.trim()
                                        if (trimmed.isNotEmpty()) {
                                            onAddShelf(trimmed)
                                            selectedTab = trimmed
                                        }
                                        showCreateShelfDialog = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Delete Custom Shelf Confirmation Dialog (Vitro iOS 27 Glass)
        shelfPendingDelete?.let { targetShelf ->
            LiquidGlassDialog(
                onDismissRequest = { shelfPendingDelete = null },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "删除书架分类",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "确定删除书架「$targetShelf」吗？书架内的书籍不会被删除，将回到全部书籍中。",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { shelfPendingDelete = null },
                        )
                        ShelfDialogPillButton(
                            label = "删除",
                            palette = palette,
                            isPrimary = true,
                            isDanger = true,
                            onClick = {
                                onDeleteShelf(targetShelf)
                                if (selectedTab == targetShelf) {
                                    selectedTab = DEFAULT_SHELF_NAME
                                }
                                shelfPendingDelete = null
                            },
                        )
                    }
                }
            }
        }

        // Move Selected Books to Shelf Sheet (Vitro iOS 27 Glass)
        if (showMoveShelfSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val sheetBg = if (palette.isLight) {
                Color(0xFFF6F7FB).copy(alpha = 0.92f)
            } else {
                Color(0xFF171822).copy(alpha = 0.92f)
            }
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

            ModalBottomSheet(
                onDismissRequest = { showMoveShelfSheet = false },
                sheetState = sheetState,
                shape = sheetShape,
                containerColor = Color.Transparent,
                dragHandle = null,
            ) {
                CompositionLocalProvider(
                    LocalVitroBackdrop provides null,
                    LocalGlassDarkTheme provides !palette.isLight,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(sheetShape)
                            .background(sheetBg)
                            .border(
                                width = 0.5.dp,
                                color = if (palette.isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
                                shape = sheetShape,
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(palette.text.copy(alpha = if (palette.isLight) 0.18f else 0.24f)),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "移动 ${selectedBookIds.size} 本书至书架",
                                color = palette.text,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(2.dp))

                            ShelfMoveOptionCard(
                                label = "默认书架（移出自定义分类）",
                                palette = palette,
                                backdrop = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMoveBooksToShelf(selectedBookIds, null)
                                    forceSelectionMode = false
                                    selectedBookIds = emptySet()
                                    showMoveShelfSheet = false
                                },
                            )

                            customShelves.forEach { shelf ->
                                ShelfMoveOptionCard(
                                    label = shelf,
                                    palette = palette,
                                    backdrop = null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveBooksToShelf(selectedBookIds, shelf)
                                        forceSelectionMode = false
                                        selectedBookIds = emptySet()
                                        showMoveShelfSheet = false
                                    },
                                )
                            }

                            val newShelfInteraction = remember { MutableInteractionSource() }
                            val newShelfGlassState = rememberSafeGlassEffectState(
                                interactionSource = newShelfInteraction,
                                active = showMoveShelfSheet,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .ios27GlassSurface(
                                        shape = CircleShape,
                                        palette = palette,
                                        style = readingStyle,
                                        variant = Ios27GlassVariant.AccentPill,
                                        backdrop = null,
                                        isInteractive = true,
                                        showContrastBorder = false,
                                        state = newShelfGlassState,
                                        interactionSource = newShelfInteraction,
                                    )
                                    .clickable(
                                        interactionSource = newShelfInteraction,
                                        indication = null,
                                        onClick = {
                                            showMoveShelfSheet = false
                                            showCreateShelfDialog = true
                                        },
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = accentOnGlass, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "新建书架",
                                    color = accentOnGlass,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        // Group Selected Books as Series Dialog (Vitro iOS 27 Glass)
        if (showGroupSeriesDialog) {
            val defaultSeriesName = remember(selectedBookIds, books) {
                val firstSelected = books.firstOrNull { it.id in selectedBookIds }
                if (firstSelected != null) normalizeSeriesBaseTitle(firstSelected.title) else ""
            }
            var seriesNameInput by remember(defaultSeriesName) { mutableStateOf(defaultSeriesName) }

            LiquidGlassDialog(
                onDismissRequest = { showGroupSeriesDialog = false },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "合并为系列丛书",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "将已选的 ${selectedBookIds.size} 本书归入同一个系列封面堆叠：",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                        fontSize = 13.sp,
                    )
                    ShelfGlassTextField(
                        value = seriesNameInput,
                        onValueChange = { seriesNameInput = it },
                        label = "系列名称",
                        palette = palette,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { showGroupSeriesDialog = false },
                        )
                        ShelfDialogPillButton(
                            label = "合并",
                            palette = palette,
                            isPrimary = true,
                            onClick = {
                                val trimmed = seriesNameInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onGroupSeries(selectedBookIds, trimmed)
                                    forceSelectionMode = false
                                    selectedBookIds = emptySet()
                                }
                                showGroupSeriesDialog = false
                            },
                        )
                    }
                }
            }
        }

        // Delete Selected Books Confirmation Dialog (Vitro iOS 27 Glass)
        if (showDeleteConfirmDialog) {
            LiquidGlassDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                palette = palette,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "删除所选书籍",
                        color = palette.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "确定从书架中移除已选择的 ${selectedBookIds.size} 本书籍吗？",
                        color = palette.text.copy(alpha = if (palette.isLight) 0.68f else 0.74f),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        ShelfDialogPillButton(
                            label = "取消",
                            palette = palette,
                            isPrimary = false,
                            onClick = { showDeleteConfirmDialog = false },
                        )
                        ShelfDialogPillButton(
                            label = "确认删除",
                            palette = palette,
                            isPrimary = true,
                            isDanger = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDeleteBooks(selectedBookIds)
                                forceSelectionMode = false
                                selectedBookIds = emptySet()
                                showDeleteConfirmDialog = false
                            },
                        )
                    }
                }
            }
        }
    }
}

private val AlwaysZeroFloatProvider: () -> Float = { 0f }
private val AlwaysOneFloatProvider: () -> Float = { 1f }

@Composable
private fun FrostedCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    size: Dp = 38.dp,
    tint: Color = palette.text,
    hidden: Boolean = false,
    orbVisibility: () -> Float = AlwaysOneFloatProvider,
    suspendBlurState: State<Boolean>? = null,
    showContrastBorder: Boolean = false,
    animateIconChange: Boolean = false,
    animateTransitions: Boolean = true,
    animateTransitionsState: State<Boolean>? = null,
    onTransitionAnimatingChanged: (Boolean) -> Unit = {},
    onClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val usesLiveVitro = backdrop != null && !LocalPowerSaveMode.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentHidden by rememberUpdatedState(hidden)
    val currentOrbVisibility by rememberUpdatedState(orbVisibility)
    val latestAnimateTransitionsParam = rememberUpdatedState(animateTransitions)
    val resolvedAnimateTransitionsState = remember(animateTransitionsState) {
        animateTransitionsState ?: latestAnimateTransitionsParam
    }
    val hideOrbGlass by remember {
        derivedStateOf { currentOrbVisibility() <= 0.01f }
    }
    val orbLandScale = remember { Animatable(1f) }
    val orbLanded by remember {
        derivedStateOf { currentOrbVisibility() >= 0.15f }
    }
    var orbLandArmed by remember { mutableStateOf(false) }
    LaunchedEffect(resolvedAnimateTransitionsState) {
        snapshotFlow { orbLanded to resolvedAnimateTransitionsState.value }.collect { (landedNow, allowAnimate) ->
            if (!allowAnimate) {
                orbLandArmed = false
                orbLandScale.snapTo(1f)
            } else if (landedNow) {
                if (orbLandArmed) {
                    orbLandScale.snapTo(0.86f)
                    orbLandScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.36f, stiffness = 460f),
                        initialVelocity = 1.6f,
                    )
                }
                orbLandArmed = false
            } else {
                orbLandArmed = true
            }
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val glassState = rememberSafeGlassEffectState(
        interactionSource = interaction,
        active = true,
    )
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    val maxPullPx = with(LocalDensity.current) { 12.dp.toPx() }
    // Keep outer Box stationary so pointer coordinates and parent onPlaced popover anchor rects never drift during drag,
    // while moving the inner .ios27GlassSurface Box via offset + layout sizing so Vitro glassEffectContainer fuses smoothly.
    val outerModifier = Modifier
        .size(size)
        // Track pointer release directly until physical finger-up (never cancel on edge exit while stretching)
        // so Vitro executes its bouncy ReleaseSpring smoothly when stretched orbs are released.
        .pointerInput(interaction) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (currentHidden) return@awaitEachGesture
                val startPos = down.position
                var pointerId = down.id
                var maxDistPx = 0f
                var committed = false
                val press = PressInteraction.Press(startPos)
                interaction.tryEmit(press)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            committed = change != null
                            break
                        }
                        pointerId = change.id
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (dist > maxDistPx) maxDistPx = dist
                        if (maxDistPx > viewConfiguration.touchSlop * 0.45f) {
                            change.consume()
                        }
                        val pullX = maxPullPx * tanh(dx * 0.34f / maxPullPx.coerceAtLeast(1f))
                        val pullY = maxPullPx * tanh(dy * 0.34f / maxPullPx.coerceAtLeast(1f))
                        dragScope.launch {
                            dragX.snapTo(pullX)
                            dragY.snapTo(pullY)
                        }
                    }
                } finally {
                    interaction.tryEmit(
                        if (committed) PressInteraction.Release(press)
                        else PressInteraction.Cancel(press),
                    )
                    dragScope.launch {
                        dragX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                    }
                    dragScope.launch {
                        dragY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 460f))
                    }
                }
                if (committed && !currentHidden && maxDistPx <= viewConfiguration.touchSlop) {
                    currentOnClick()
                }
            }
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            onClick(label = contentDescription) {
                if (!currentHidden) {
                    currentOnClick()
                    true
                } else {
                    false
                }
            }
        }
    val glassModifier = Modifier
        .fillMaxSize()
        .offset {
            IntOffset(dragX.value.roundToInt(), dragY.value.roundToInt())
        }
        .layout { measurable, constraints ->
            val baseW = constraints.maxWidth.coerceAtLeast(0)
            val baseH = constraints.maxHeight.coerceAtLeast(0)
            val landScale = orbLandScale.value.coerceIn(0.6f, 1.35f)
            val scaledW = (baseW * landScale).roundToInt().coerceAtLeast(if (baseW > 0) 1 else 0)
            val scaledH = (baseH * landScale).roundToInt().coerceAtLeast(if (baseH > 0) 1 else 0)
            val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
            layout(baseW, baseH) {
                placeable.placeRelative(
                    ((baseW - scaledW) * 0.5f).roundToInt(),
                    ((baseH - scaledH) * 0.5f).roundToInt(),
                )
            }
        }
        .graphicsLayer {
            alpha = if (hideOrbGlass && usesLiveVitro) {
                1f
            } else {
                currentOrbVisibility().coerceIn(0f, 1f)
            }
        }
        .ios27GlassSurface(
            shape = CircleShape,
            palette = palette,
            style = readingStyle,
            variant = Ios27GlassVariant.Chrome,
            backdrop = backdrop,
            isInteractive = true,
            isHidden = hideOrbGlass,
            suspendVitroBlur = suspendBlurState?.value == true,
            showContrastBorder = showContrastBorder,
            state = glassState,
            interactionSource = interaction,
        )
    val isScaleAnimating by remember {
        derivedStateOf {
            orbLandScale.isRunning || kotlin.math.abs(orbLandScale.value - 1f) > 0.002f
        }
    }
    if (!animateIconChange) {
        LaunchedEffect(isScaleAnimating) {
            onTransitionAnimatingChanged(isScaleAnimating)
        }
    }
    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = glassModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (!animateIconChange) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = if (hideOrbGlass) 0f else 1f
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else {
                val targetTwist = if (icon == Icons.Rounded.Close) 90f else 0f
                val iconTwistAnim = remember { Animatable(targetTwist) }
                LaunchedEffect(targetTwist) {
                    if (iconTwistAnim.value == targetTwist) return@LaunchedEffect
                    if (resolvedAnimateTransitionsState.value) {
                        iconTwistAnim.animateTo(
                            targetValue = targetTwist,
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = 480f,
                            ),
                        )
                    } else {
                        iconTwistAnim.snapTo(targetTwist)
                    }
                }
                val iconTransition = updateTransition(
                    targetState = icon,
                    label = "frostedCircleOrbIcon",
                )
                val isOrbAnimating by remember {
                    derivedStateOf {
                        isScaleAnimating ||
                            iconTransition.currentState != iconTransition.targetState ||
                            iconTransition.isRunning
                    }
                }
                LaunchedEffect(isOrbAnimating) {
                    onTransitionAnimatingChanged(isOrbAnimating)
                }
                iconTransition.AnimatedContent(
                    transitionSpec = {
                        if (!resolvedAnimateTransitionsState.value) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(animationSpec = tween(durationMillis = 190)) +
                                scaleIn(
                                    initialScale = 0.56f,
                                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 540f),
                                )) togetherWith
                                (fadeOut(animationSpec = tween(durationMillis = 130)) +
                                    scaleOut(
                                        targetScale = 0.56f,
                                        animationSpec = tween(durationMillis = 130),
                                    ))
                        }
                    },
                    modifier = Modifier.graphicsLayer {
                        alpha = if (hideOrbGlass) 0f else 1f
                        rotationZ = iconTwistAnim.value
                    },
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfGrid3Item(
    block: ShelfBookBlock,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean,
    activeSeriesOverlayKeyState: State<String?>? = null,
    seriesSlotAlpha: () -> Float = AlwaysOneFloatProvider,
    overrideCoverDimensions: Pair<Dp, Dp>? = null,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
) {
    val density = LocalDensity.current
    val isLight = palette.isLight
    val leadBook = block.books.first()
    val volumeCount = block.books.size
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val cardLayer: GraphicsLayer = rememberGraphicsLayer()
    val targetSelectScale = if (isSelectionMode && (isSelected || isPartial)) 0.94f else 1f
    val selectionScaleAnim = remember { Animatable(targetSelectScale) }
    LaunchedEffect(targetSelectScale) {
        if (kotlin.math.abs(selectionScaleAnim.value - targetSelectScale) > 0.001f) {
            selectionScaleAnim.animateTo(
                targetValue = targetSelectScale,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
            )
        }
    }
    val coverCoordsHolder = remember(leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val itemInteraction = remember { MutableInteractionSource() }
    val hairline = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selectionScaleAnim.value < 0.999f) {
                    Modifier.graphicsLayer {
                        val s = selectionScaleAnim.value
                        scaleX = s
                        scaleY = s
                    }
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = itemInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            ),
    ) {
        val backCornerPx = with(density) { 11.dp.toPx() }
        val mainCardShape = SHELF_GRID_MAIN_SHAPE
        Box(
            modifier = Modifier
                .then(
                    if (overrideCoverDimensions != null) {
                        Modifier.size(width = overrideCoverDimensions.first, height = overrideCoverDimensions.second)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.71f)
                    },
                )
                .drawWithContent {
                    val slotAlpha = if (volumeCount > 1) {
                        if (activeSeriesOverlayKeyState?.value == block.key) {
                            seriesSlotAlpha().coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    } else {
                        heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                    }
                    if (slotAlpha <= 0.002f) return@drawWithContent
                    // Draw directly whenever full-alpha so child BookCover RenderNodes never get stuck
                    // inside a stale per-card offscreen GraphicsLayer across Reader/recomposition updates.
                    if (slotAlpha >= 0.999f) {
                        this@drawWithContent.drawContent()
                        return@drawWithContent
                    }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx <= 0 || hPx <= 0) return@drawWithContent
                    val padPx = if (volumeCount > 1) 12.dp.roundToPx() else 0
                    val targetSize = IntSize(wPx + padPx * 2, hPx + padPx * 2)
                    cardLayer.record(size = targetSize) {
                        if (padPx > 0) {
                            translate(left = padPx.toFloat(), top = padPx.toFloat()) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    }
                    cardLayer.alpha = slotAlpha
                    if (padPx > 0) {
                        translate(left = -padPx.toFloat(), top = -padPx.toFloat()) {
                            drawLayer(cardLayer)
                        }
                    } else {
                        drawLayer(cardLayer)
                    }
                }
                .then(
                    if (volumeCount > 1) {
                        Modifier.drawBehind {
                            fun drawBackCard(
                                padStartDp: Dp,
                                padBottomDp: Dp,
                                offsetXDp: Dp,
                                offsetYDp: Dp,
                                cardScale: Float,
                                angleDeg: Float,
                                fillColor: Color,
                            ) {
                                val padStart = padStartDp.toPx()
                                val padBottom = padBottomDp.toPx()
                                val w = (size.width - padStart).coerceAtLeast(1f)
                                val h = (size.height - padBottom).coerceAtLeast(1f)
                                val cx = padStart + w * 0.5f + offsetXDp.toPx()
                                val cy = h * 0.5f + offsetYDp.toPx()
                                translate(left = cx - w * 0.5f, top = cy - h * 0.5f) {
                                    rotate(degrees = angleDeg, pivot = Offset(w * 0.5f, h * 0.5f)) {
                                        scale(
                                            scaleX = cardScale,
                                            scaleY = cardScale,
                                            pivot = Offset(w * 0.5f, h * 0.5f),
                                        ) {
                                            val cornerRadius = CornerRadius(backCornerPx, backCornerPx)
                                            drawRoundRect(
                                                color = fillColor,
                                                topLeft = Offset.Zero,
                                                size = Size(w, h),
                                                cornerRadius = cornerRadius,
                                            )
                                        }
                                    }
                                }
                            }
                            if (volumeCount > 2) {
                                drawBackCard(
                                    padStartDp = 10.dp,
                                    padBottomDp = 10.dp,
                                    offsetXDp = 6.dp,
                                    offsetYDp = (-6).dp,
                                    cardScale = 0.90f,
                                    angleDeg = 3.2f,
                                    fillColor = if (isLight) {
                                        Color(0xFFDCDDE6).copy(alpha = 0.72f)
                                    } else {
                                        Color(0xFF2E303D).copy(alpha = 0.72f)
                                    },
                                )
                            }
                            drawBackCard(
                                padStartDp = 6.dp,
                                padBottomDp = 6.dp,
                                offsetXDp = 3.dp,
                                offsetYDp = (-3).dp,
                                cardScale = 0.95f,
                                angleDeg = 1.6f,
                                fillColor = if (isLight) {
                                    Color(0xFFE7E8F0).copy(alpha = 0.85f)
                                } else {
                                    Color(0xFF3A3C4C).copy(alpha = 0.82f)
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(0.5.dp, hairline, mainCardShape),
            ) {
                BookCover(
                    book = leadBook,
                    palette = palette,
                    width = 112.dp,
                    height = 158.dp,
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .onPlaced { coords ->
                            coverCoordsHolder[0] = coords
                            onCoverPlaced?.invoke(coords)
                        },
                )
            }

            // Selection indicator overlay
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.26f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isSelected || isPartial) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        tint = if (isSelected) palette.accentText else Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        val isBookshelfSlot = overrideCoverDimensions != null
        Spacer(modifier = Modifier.height(if (isBookshelfSlot) 8.dp else 7.dp))

        Text(
            text = block.title,
            color = palette.text,
            fontSize = if (isBookshelfSlot) 12.5.sp else 13.sp,
            lineHeight = if (isBookshelfSlot) 15.sp else 17.sp,
            fontWeight = FontWeight.SemiBold,
            style = if (isBookshelfSlot) {
                TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
            } else {
                TextStyle.Default
            },
            maxLines = if (isBookshelfSlot) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(if (isBookshelfSlot) 3.dp else 2.dp))

        val progressPct = (block.progress * 100).roundToInt()
        val metaText = if (volumeCount > 1) {
            "共 $volumeCount 卷 · $progressPct%"
        } else if (progressPct > 0) {
            "已读 $progressPct%"
        } else {
            "未读"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = metaText,
                color = palette.text.copy(alpha = if (isLight) 0.58f else 0.64f),
                fontSize = if (isBookshelfSlot) 10.5.sp else 11.sp,
                lineHeight = 13.sp,
                style = if (isBookshelfSlot) {
                    TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                } else {
                    TextStyle.Default
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isBookshelfSlot && progressPct > 0) {
                val progressFraction = (progressPct / 100f).coerceIn(0.08f, 1f)
                val trackColor = palette.text.copy(alpha = if (isLight) 0.11f else 0.18f)
                val barFillColor = palette.accentText.copy(alpha = if (isLight) 0.82f else 0.90f)
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(trackColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .clip(CircleShape)
                            .background(barFillColor),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfListRowItem(
    book: BookEntry,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    onEditMeta: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val targetSelectScale = if (isSelectionMode && isSelected) 0.975f else 1f
    val selectionScaleAnim = remember { Animatable(targetSelectScale) }
    LaunchedEffect(targetSelectScale) {
        if (kotlin.math.abs(selectionScaleAnim.value - targetSelectScale) > 0.001f) {
            selectionScaleAnim.animateTo(
                targetValue = targetSelectScale,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
            )
        }
    }
    val rowInteraction = remember { MutableInteractionSource() }
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val accentOnGlass = if (isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }
    val cardSurface = frostedSurfaceColor(palette)
    val cardHairline = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.12f)
    val rowBorder = if (isSelectionMode && isSelected) {
        accentOnGlass.copy(alpha = 0.55f)
    } else {
        cardHairline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selectionScaleAnim.value < 0.999f) {
                    Modifier.graphicsLayer {
                        val s = selectionScaleAnim.value
                        scaleX = s
                        scaleY = s
                    }
                } else {
                    Modifier
                },
            )
            .clip(SHELF_CARD_SHAPE)
            .background(cardSurface)
            .border(0.5.dp, rowBorder, SHELF_CARD_SHAPE)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val listCoverShape = SHELF_LIST_COVER_SHAPE
        val heroSlotAlpha = LocalHeroBookSlotAlpha.current
        Box(
            modifier = Modifier
                .size(width = 54.dp, height = 76.dp)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                .border(0.5.dp, cardHairline, listCoverShape)
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            BookCover(
                book = book,
                palette = palette,
                width = 54.dp,
                height = 76.dp,
                cornerRadius = 8.dp,
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
            Text(
                text = cleanTitle,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${book.author.ifBlank { "未知作者" }} · ${book.formatLabel} · ${book.chapters.size} 章",
                color = palette.text.copy(alpha = if (isLight) 0.62f else 0.68f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val trackColor = palette.text.copy(alpha = if (isLight) 0.12f else 0.16f)
                val progressFraction = book.progress.toFloat().coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .drawBehind {
                            val r = size.height * 0.5f
                            val radius = CornerRadius(r, r)
                            drawRoundRect(color = trackColor, cornerRadius = radius)
                            if (progressFraction > 0.005f) {
                                drawRoundRect(
                                    color = accentOnGlass,
                                    size = Size(size.width * progressFraction, size.height),
                                    cornerRadius = radius,
                                )
                            }
                        },
                )
                Text(
                    text = "$progressPct%",
                    color = palette.text.copy(alpha = if (isLight) 0.68f else 0.76f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .align(Alignment.CenterVertically),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "已选中" else "未选中",
                    tint = if (isSelected) accentOnGlass else palette.muted,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                IconButton(
                    onClick = onEditMeta,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "编辑书籍",
                        tint = palette.text.copy(alpha = 0.64f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Suppress("unused")
private fun extractSeriesVolumeBadge(book: BookEntry, fallbackIndex: Int): String {
    book.seriesOrder?.takeIf { it > 0 }?.let { return "#$it" }
    val clean = cleanBookTitle(book.title)
    val normalized = buildString(clean.length) {
        for (ch in clean) {
            when (ch) {
                in '０'..'９' -> append(('0' + (ch - '０')))
                else -> append(ch)
            }
        }
    }
        .replace(Regex("""[（(\[【][^）)\]】]*[）)\]】]\s*$"""), "")
        .trim()
    val explicitMatch = Regex("""第\s*(\d{1,4})\s*([卷册集话回章节])""").find(normalized)
    if (explicitMatch != null) {
        return "第${explicitMatch.groupValues[1]}${explicitMatch.groupValues[2]}"
    }
    val tailMatch = Regex("""(\d{1,4})\s*([卷册集话回])?$""").find(normalized)
    if (tailMatch != null) {
        val unit = tailMatch.groupValues[2].ifEmpty { "卷" }
        return "第${tailMatch.groupValues[1]}$unit"
    }
    val chineseMatch = Regex(
        """(?:第\s*([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)\s*[卷册集话回章节部]|卷\s*([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)|([一二三四五六七八九十百千万零〇两兩壹贰貳叁參肆伍陆陸柒捌玖拾佰仟萬廿]+)\s*[卷册集]$)""",
    ).find(normalized)
    if (chineseMatch != null) {
        val rawNum = chineseMatch.groupValues[1]
            .ifEmpty { chineseMatch.groupValues[2] }
            .ifEmpty { chineseMatch.groupValues[3] }
        parseChineseInt(rawNum)?.let { return "#$it" }
    }
    val volMatch = Regex("""\bvol(?:ume)?\.?\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE).find(normalized)
    if (volMatch != null) {
        val num = volMatch.groupValues[1].toIntOrNull()
        return if (num != null && num > 0) "#$num" else "#${volMatch.groupValues[1]}"
    }
    val lower = normalized.lowercase()
    return when {
        "番外" in normalized || "extra" in lower -> "番外"
        "外传" in normalized || "外傳" in normalized -> "外传"
        "特典" in normalized -> "特典"
        "短篇" in normalized -> "短篇"
        "后日谈" in normalized || "後日談" in normalized -> "后日谈"
        normalized.endsWith("序") || "序章" in normalized -> "序章"
        "终章" in normalized || "終章" in normalized -> "终章"
        else -> "#${fallbackIndex + 1}"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesVolumeGridTile(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    dragHandleModifier: Modifier = Modifier,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onOpenActions: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    // Matches Hero layer [2]'s landing corner (~106.dp * 0.112f clamped to 7..13dp ≈ 12.dp) so the exit lands seamlessly.
    val coverShape = SERIES_TILE_COVER_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val hairline = if (isReorderMode) {
        accentOnGlass.copy(alpha = if (isDragged) 0.85f else 0.36f)
    } else if (isLight) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val tileInteraction = remember { MutableInteractionSource() }
    val actionInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isReorderMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = tileInteraction,
                        indication = null,
                        onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                        onLongClick = onOpenActions,
                    )
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.71f)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                // Hairline fades in lockstep with the cover (coverAlpha) so no unblended dark outline pops in/out
                // when the Hero cover finishes landing on this tile.
                .border(
                    width = if (isDragged) 1.5.dp else if (isReorderMode) 1.dp else 0.5.dp,
                    color = hairline.copy(alpha = hairline.alpha * coverAlpha.coerceIn(0f, 1f)),
                    shape = coverShape,
                )
                .clip(coverShape)
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            BookCover(
                book = book,
                palette = palette,
                width = 104.dp,
                height = 146.dp,
                cornerRadius = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (coverAlpha < 0.999f) {
                            Modifier.graphicsLayer { alpha = coverAlpha }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (isReorderMode) {
                // Attach drag gesture strictly to the top-right handle zone so swiping the card body still scrolls the grid.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(38.dp)
                        .then(dragHandleModifier)
                        .padding(4.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                color = (if (isDragged) accentOnGlass else Color.Black.copy(alpha = 0.56f)),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "拖动调整顺序",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            } else {
                val badgeDensity = LocalDensity.current
                val badgeBitmap = remember(badgeDensity) {
                    val px = with(badgeDensity) { 24.dp.roundToPx() }
                    val stroke = with(badgeDensity) { 0.5.dp.toPx() }
                    SeriesVolumeMoreBadgeCache.get(px, stroke)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .drawBehind {
                            val a = coverAlpha.coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawImage(
                                    image = badgeBitmap,
                                    dstSize = androidx.compose.ui.unit.IntSize(
                                        size.width.roundToInt().coerceAtLeast(1),
                                        size.height.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = a,
                                )
                            }
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "分卷操作"
                        }
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = null,
                            onClick = onOpenActions,
                        ),
                )
            }
            if (book.progress > 0.0) {
                val progressFraction = book.progress.toFloat().coerceIn(0.06f, 1f)
                val primaryColor = palette.primary
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val a = coverAlpha.coerceIn(0f, 1f)
                            if (a > 0.002f) {
                                drawRect(color = Color.Black.copy(alpha = 0.34f * a))
                                drawRect(
                                    color = primaryColor.copy(alpha = a),
                                    size = Size(size.width * progressFraction, size.height),
                                )
                            }
                        },
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = cleanTitle,
            color = palette.text,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when {
                progressPct >= 100 -> "已读完"
                progressPct > 0 -> "已读 $progressPct%"
                else -> "未读"
            },
            color = if (progressPct in 1..99) {
                accentOnGlass
            } else {
                palette.text.copy(alpha = if (isLight) 0.56f else 0.64f)
            },
            fontSize = 10.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SeriesVolumeRow(
    book: BookEntry,
    palette: AppPalette,
    accentOnGlass: Color,
    coverAlpha: Float = 1f,
    isReorderMode: Boolean = false,
    isDragged: Boolean = false,
    dragHandleModifier: Modifier = Modifier,
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onOpen: (Rect?) -> Unit,
    onEditMeta: () -> Unit,
    onRemoveFromSeries: () -> Unit,
) {
    val isLight = palette.isLight
    val progressPct = (book.progress * 100).roundToInt()
    val coverCoordsHolder = remember(book.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val heroSlotAlpha = LocalHeroBookSlotAlpha.current
    val rowInteraction = remember { MutableInteractionSource() }
    val rowShape = SERIES_VOLUME_ROW_SHAPE
    val cleanTitle = remember(book.title) { cleanBookTitle(book.title) }
    val rowSurface = if (isDragged) {
        if (isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF282B36).copy(alpha = 0.90f)
    } else if (isLight) {
        Color.White.copy(alpha = 0.56f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val rowBorder = if (isReorderMode) {
        accentOnGlass.copy(alpha = if (isDragged) 0.72f else 0.24f)
    } else if (isLight) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowSurface, rowShape)
            .border(width = if (isDragged) 1.dp else 0.5.dp, color = rowBorder, shape = rowShape)
            .then(
                if (isReorderMode) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = rowInteraction,
                        indication = null,
                        onClick = { onOpen(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                    )
                },
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 50.dp)
                .graphicsLayer { alpha = heroSlotAlpha(book.id) }
                .onPlaced { coords ->
                    coverCoordsHolder[0] = coords
                    onCoverPlaced?.invoke(coords)
                },
        ) {
            BookCover(
                book = book,
                palette = palette,
                width = 36.dp,
                height = 50.dp,
                cornerRadius = 7.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (coverAlpha < 0.999f) {
                            Modifier.graphicsLayer { alpha = coverAlpha }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = cleanTitle,
                color = palette.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (progressPct > 0) "已读 $progressPct%" else "未读",
                    color = if (progressPct in 1..99) {
                        accentOnGlass
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.58f else 0.66f)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (progressPct in 1..99) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    text = "· ${book.safeCurrentChapter.title}",
                    color = palette.text.copy(alpha = if (isLight) 0.54f else 0.62f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isReorderMode) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "拖动调整顺序",
                    tint = if (isDragged) accentOnGlass else palette.text.copy(alpha = 0.64f),
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            IconButton(
                onClick = onEditMeta,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "编辑信息",
                    tint = palette.text.copy(alpha = 0.68f),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onRemoveFromSeries,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RemoveCircleOutline,
                    contentDescription = "移出系列",
                    tint = palette.text.copy(alpha = 0.68f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MultiSelectActionButton(
    icon: ImageVector,
    label: String,
    palette: AppPalette,
    tint: Color = palette.text,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "multiSelectBtnScale",
    )
    Column(
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (pressed) palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.14f) else Color.Transparent,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ShelfMoveOptionCard(
    label: String,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onClick: () -> Unit,
) {
    val readingStyle = LocalReadingStyle.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .ios27GlassSurface(
                shape = RoundedCornerShape(16.dp),
                palette = palette,
                style = readingStyle,
                variant = Ios27GlassVariant.Card,
                backdrop = backdrop,
                isInteractive = false,
                showContrastBorder = false,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ShelfGlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    palette: AppPalette,
    placeholder: String? = null,
) {
    val isLight = palette.isLight
    val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.16f) else palette.accentText
    var isFocused by remember { mutableStateOf(false) }
    val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.085f)
    val trayRim = if (isFocused) {
        accent.copy(alpha = if (isLight) 0.55f else 0.65f)
    } else {
        if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            color = if (isFocused) accent else palette.text.copy(alpha = if (isLight) 0.64f else 0.70f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trayBg)
                .border(
                    width = if (isFocused) 1.dp else 0.5.dp,
                    color = trayRim,
                    shape = RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        color = palette.muted.copy(alpha = 0.7f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
            if (value.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                val clearInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = null,
                        ) { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.text.copy(alpha = 0.50f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfDialogPillButton(
    label: String,
    palette: AppPalette,
    isPrimary: Boolean,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "shelfDialogPillPress",
    )

    val variant = if (isPrimary) Ios27GlassVariant.AccentPill else Ios27GlassVariant.SubtlePill
    val dangerTint = Color(0xFFEF4444)
    val tintOverride = if (isPrimary && isDanger) {
        dangerTint.copy(alpha = if (isLight) 0.18f else 0.26f)
    } else {
        Color.Unspecified
    }
    val textColor = when {
        isPrimary && isDanger -> if (isLight) lerpColor(dangerTint, Color.Black, 0.15f) else Color(0xFFFF6B6B)
        isPrimary -> if (isLight) lerpColor(palette.accentText, Color.Black, 0.18f) else palette.accentText
        else -> palette.text.copy(alpha = if (isLight) 0.72f else 0.78f)
    }

    // Never inherit LocalVitroBackdrop inside dialog/card buttons (prevents RenderThread nested glass SIGSEGV).
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = readingStyle,
                variant = variant,
                backdrop = null,
                tintOverride = tintOverride,
                isInteractive = false,
                showContrastBorder = false,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.5.sp,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun EmptyShelfPlaceholder(
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    isAllShelf: Boolean,
    hasSearchQuery: Boolean,
    onClearSearch: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val readingStyle = LocalReadingStyle.current
    val accentOnGlass = if (isLight) lerpColor(palette.accentText, Color.Black, 0.18f) else palette.accentText

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ios27GlassSurface(
                    shape = RoundedCornerShape(26.dp),
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Card,
                    backdrop = backdrop,
                    isInteractive = false,
                    showContrastBorder = false,
                )
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .ios27GlassSurface(
                        shape = CircleShape,
                        palette = palette,
                        style = readingStyle,
                        variant = Ios27GlassVariant.AccentPill,
                        backdrop = null,
                        isInteractive = false,
                        showContrastBorder = false,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasSearchQuery) Icons.Rounded.Search else Icons.Rounded.LibraryAdd,
                    contentDescription = null,
                    tint = accentOnGlass,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = when {
                    hasSearchQuery -> "未找到匹配的书籍"
                    isAllShelf -> "导入你的第一本书"
                    else -> "当前书架分类暂无书籍"
                },
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = when {
                    hasSearchQuery -> "试试切换其他书架标签，或调整书名与作者关键词。"
                    isAllShelf -> "支持 EPUB 与 TXT 本地直读，自动识别系列分卷并保留插画与原书排版。"
                    else -> "长按任意书籍即可将它移动到当前自定义书架分类。"
                },
                color = palette.text.copy(alpha = if (isLight) 0.64f else 0.70f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (hasSearchQuery) {
                ShelfDialogPillButton(
                    label = "清除搜索条件",
                    palette = palette,
                    isPrimary = true,
                    onClick = onClearSearch,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val primaryInteraction = remember { MutableInteractionSource() }
                    val primaryPressed by primaryInteraction.collectIsPressedAsState()
                    val primaryScale by animateFloatAsState(
                        targetValue = if (primaryPressed) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
                        label = "emptyImportFilesPress",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .graphicsLayer {
                                scaleX = primaryScale
                                scaleY = primaryScale
                            }
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.AccentPill,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                            )
                            .clickable(
                                interactionSource = primaryInteraction,
                                indication = null,
                                onClick = onImportFiles,
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = accentOnGlass, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入文件", color = accentOnGlass, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    val secondaryInteraction = remember { MutableInteractionSource() }
                    val secondaryPressed by secondaryInteraction.collectIsPressedAsState()
                    val secondaryScale by animateFloatAsState(
                        targetValue = if (secondaryPressed) 0.97f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f),
                        label = "emptyImportFolderPress",
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .graphicsLayer {
                                scaleX = secondaryScale
                                scaleY = secondaryScale
                            }
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = readingStyle,
                                variant = Ios27GlassVariant.SubtlePill,
                                backdrop = null,
                                isInteractive = false,
                                showContrastBorder = false,
                            )
                            .clickable(
                                interactionSource = secondaryInteraction,
                                indication = null,
                                onClick = onImportFolder,
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("扫描文件夹", color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfTabPillText(
    label: String,
    isSelected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
) {
    val animatedColor by animateColorAsState(
        targetValue = if (isSelected) selectedColor else unselectedColor,
        animationSpec = tween(durationMillis = 200),
        label = "shelfTabTextColor",
    )
    Text(
        text = label,
        color = animatedColor,
        fontSize = 13.5.sp,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
    )
}

private class SeriesModalPanelGeometry {
    var overlayW by mutableFloatStateOf(1f)
    var overlayH by mutableFloatStateOf(1f)
    var startCx by mutableFloatStateOf(0.5f)
    var startCy by mutableFloatStateOf(0.5f)
    var startW by mutableFloatStateOf(1f)
    var startH by mutableFloatStateOf(1f)
    var endCx by mutableFloatStateOf(0.5f)
    var endCy by mutableFloatStateOf(0.5f)
    var endW by mutableFloatStateOf(1f)
    var endH by mutableFloatStateOf(1f)
}

private class SeriesModalMorphCornerShape(
    private val radius: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clamped = radius.coerceAtMost(minOf(size.width, size.height) * 0.5f)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                cornerRadius = CornerRadius(clamped, clamped),
            ),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is SeriesModalMorphCornerShape && other.radius == radius

    override fun hashCode(): Int = radius.hashCode()
}

private fun lerpSeriesFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
