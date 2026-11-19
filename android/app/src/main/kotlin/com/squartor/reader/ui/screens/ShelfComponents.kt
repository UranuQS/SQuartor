package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.unclippedBoundsInRoot
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object SpineCreaseBitmapCache {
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

internal object SeriesVolumeMoreBadgeCache {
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

internal val SHELF_GRID_MAIN_SHAPE = RoundedCornerShape(12.dp)
internal val SHELF_CARD_SHAPE = RoundedCornerShape(20.dp)
internal val SHELF_LIST_COVER_SHAPE = RoundedCornerShape(8.dp)
internal val SERIES_TILE_COVER_SHAPE = RoundedCornerShape(12.dp)
internal val SERIES_VOLUME_ROW_SHAPE = RoundedCornerShape(14.dp)

internal object CoverBitmapCache {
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
internal fun BookCoverFrame(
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
internal fun AsyncBookCoverContent(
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
internal fun CoverSkeletonShimmer(palette: AppPalette) {
    val baseColor = if (palette.isLight) Color(0xFFEBE9E4) else Color(0xFF22222A)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseColor),
    )
}

@Composable
internal fun TypographicCoverPlaceholder(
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

internal val AlwaysZeroFloatProvider: () -> Float = { 0f }
internal val AlwaysOneFloatProvider: () -> Float = { 1f }

/**
 * iOS 27 Beta 1 悬浮液态玻璃胶囊阴影与高对比镜面描边：
 * 浅色模式下为纯白玻璃胶囊补足柔光外投影（ClipOp.Difference 绝不污染内部透光度）+ 清晰冷灰细轮廓，
 * 使其在白底页面上呈现与 iOS 27 顶部融合胶囊一致的锐利悬浮立体对比。
 */
@Composable
internal fun Modifier.ios27FloatingChromeElevation(
    isLight: Boolean,
    powerSave: Boolean = false,
): Modifier {
    val density = LocalDensity.current
    val ambientBlurPx = with(density) { 10.dp.toPx() }
    val contactBlurPx = with(density) { 3.dp.toPx() }
    val ambientPaint = remember(ambientBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(ambientBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val contactPaint = remember(contactBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(contactBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val clipPath = remember { Path() }
    val rimBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.08f),
                0.5f to Color.Black.copy(alpha = 0.095f),
                1.0f to Color.Black.copy(alpha = 0.135f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.22f),
                0.5f to Color.White.copy(alpha = 0.10f),
                1.0f to Color.White.copy(alpha = 0.06f),
            )
        }
    }
    return this
        .drawBehind {
            if (!powerSave && size.width > 1f && size.height > 1f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                val r = size.height * 0.5f
                clipPath.reset()
                clipPath.addRoundRect(RoundRect(0f, 0f, size.width, size.height, r, r))
                clipPath(clipPath, clipOp = ClipOp.Difference) {
                    drawIntoCanvas { canvas ->
                        val ambA = if (isLight) 0.095f else 0.30f
                        ambientPaint.color = android.graphics.Color.argb((ambA * 255).roundToInt(), 0, 0, 0)
                        val ambDy = 3.5.dp.toPx()
                        canvas.nativeCanvas.drawRoundRect(
                            -0.5.dp.toPx(),
                            ambDy,
                            size.width + 0.5.dp.toPx(),
                            size.height + ambDy,
                            r,
                            r,
                            ambientPaint,
                        )
                        val conA = if (isLight) 0.06f else 0.20f
                        contactPaint.color = android.graphics.Color.argb((conA * 255).roundToInt(), 0, 0, 0)
                        val conDy = 1.dp.toPx()
                        canvas.nativeCanvas.drawRoundRect(
                            0f,
                            conDy,
                            size.width,
                            size.height + conDy,
                            r,
                            r,
                            contactPaint,
                        )
                    }
                }
            }
        }
        .border(width = if (isLight) 0.8.dp else 0.75.dp, brush = rimBrush, shape = CircleShape)
}

/**
 * 合并式 iOS 27 顶部玻璃胶囊内的单个图标按钮（如 [ 🔍  ≡  ⋯ ]）：
 * 共享外层单一液态玻璃胶囊，按下呈现柔和圆光晕与弹性缩放，支持图标平滑切换与弹窗弹出时的平滑隐去。
 */
@Composable
internal fun ShelfUnifiedActionPillButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    isLight: Boolean,
    hidden: Boolean = false,
    orbVisibility: () -> Float = AlwaysOneFloatProvider,
    animateIconChange: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "unifiedPillBtnScale",
    )
    val pressHaloAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "unifiedPillBtnHalo",
    )
    val haloColor = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 42.dp, height = 40.dp)
            .clip(CircleShape)
            .drawBehind {
                if (pressHaloAlpha > 0.01f) {
                    drawCircle(color = haloColor.copy(alpha = haloColor.alpha * pressHaloAlpha))
                }
            }
            .graphicsLayer {
                val vis = orbVisibility().coerceIn(0f, 1f)
                alpha = if (hidden && vis <= 0.01f) 0f else vis
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
    ) {
        if (animateIconChange) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.72f, animationSpec = tween(170))) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.72f, animationSpec = tween(110)))
                },
                label = "unifiedPillIconAnim",
            ) { targetIcon ->
                Icon(
                    imageVector = targetIcon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

internal class FrostedOrbMotionState {
    val dragX = Animatable(0f)
    val dragY = Animatable(0f)
    val orbLandScale = Animatable(1f)
    val pressScale = Animatable(1f)
}

/**
 * Pure Vitro glass orb pane for use inside `Modifier.glassEffectContainer(...)` so multiple sibling
 * orbs fuse smoothly without `GlassContainerNode`'s last-child draw pass ever covering earlier icons.
 */
@Composable
internal fun FrostedCircleGlassLayer(
    size: Dp,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    motionState: FrostedOrbMotionState,
    orbVisibility: () -> Float = AlwaysOneFloatProvider,
    suspendBlurState: State<Boolean>? = null,
    showContrastBorder: Boolean = false,
) {
    val readingStyle = LocalReadingStyle.current
    val usesLiveVitro = backdrop != null && !LocalPowerSaveMode.current
    val currentOrbVisibility by rememberUpdatedState(orbVisibility)
    val hideOrbGlass by remember {
        derivedStateOf { currentOrbVisibility() <= 0.01f }
    }
    Box(
        modifier = Modifier
            .size(size)
            .offset {
                IntOffset(
                    motionState.dragX.value.roundToInt(),
                    motionState.dragY.value.roundToInt(),
                )
            }
            .layout { measurable, constraints ->
                val baseW = constraints.maxWidth.coerceAtLeast(0)
                val baseH = constraints.maxHeight.coerceAtLeast(0)
                val totalScale = (motionState.orbLandScale.value * motionState.pressScale.value).coerceIn(0.6f, 1.35f)
                val scaledW = (baseW * totalScale).roundToInt().coerceAtLeast(if (baseW > 0) 1 else 0)
                val scaledH = (baseH * totalScale).roundToInt().coerceAtLeast(if (baseH > 0) 1 else 0)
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
                isInteractive = false,
                isHidden = hideOrbGlass,
                suspendVitroBlur = suspendBlurState?.value == true,
                showContrastBorder = showContrastBorder,
                state = null,
                showFingerHighlight = false,
            ),
    )
}

@Composable
internal fun FrostedCircleIconButton(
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
    motionState: FrostedOrbMotionState = remember { FrostedOrbMotionState() },
    renderGlassBackground: Boolean = true,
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
    val orbLandScale = motionState.orbLandScale
    val pressScale = motionState.pressScale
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
    val glassState = if (renderGlassBackground) {
        rememberSafeGlassEffectState(
            interactionSource = interaction,
            active = true,
        )
    } else {
        null
    }
    val dragX = motionState.dragX
    val dragY = motionState.dragY
    val dragScope = rememberCoroutineScope()
    val maxPullPx = with(LocalDensity.current) { 12.dp.toPx() }
    // Keep outer Box stationary so pointer coordinates and parent onPlaced popover anchor rects never drift during drag.
    val outerModifier = Modifier
        .size(size)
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
                dragScope.launch {
                    pressScale.animateTo(1.06f, spring(dampingRatio = 0.65f, stiffness = 520f))
                }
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
                        pressScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 480f))
                    }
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
            val landScale = (orbLandScale.value * pressScale.value).coerceIn(0.6f, 1.35f)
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
            alpha = if (hideOrbGlass && usesLiveVitro && renderGlassBackground) {
                1f
            } else {
                currentOrbVisibility().coerceIn(0f, 1f)
            }
        }
        .then(
            if (renderGlassBackground) {
                Modifier.ios27GlassSurface(
                    shape = CircleShape,
                    palette = palette,
                    style = readingStyle,
                    variant = Ios27GlassVariant.Chrome,
                    backdrop = backdrop,
                    isInteractive = false,
                    isHidden = hideOrbGlass,
                    suspendVitroBlur = suspendBlurState?.value == true,
                    showContrastBorder = showContrastBorder,
                    state = glassState,
                    interactionSource = interaction,
                )
            } else {
                Modifier
            },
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
internal fun ShelfGrid3Item(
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
    val outerCardShape = RoundedCornerShape(20.dp)
    val cardBgBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.80f),
                1.0f to Color.White.copy(alpha = 0.62f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color(0xFF232532).copy(alpha = 0.66f),
                1.0f to Color(0xFF181A24).copy(alpha = 0.54f),
            )
        }
    }
    val cardBorderBrush = remember(isLight, isSelected, isPartial, palette.accentText) {
        when {
            isSelectionMode && (isSelected || isPartial) -> Brush.verticalGradient(
                0.0f to palette.accentText.copy(alpha = 0.82f),
                1.0f to palette.accentText.copy(alpha = 0.45f),
            )
            isLight -> Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.94f),
                0.45f to Color.Black.copy(alpha = 0.055f),
                1.0f to Color.Black.copy(alpha = 0.095f),
            )
            else -> Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.17f),
                0.5f to Color.White.copy(alpha = 0.07f),
                1.0f to Color.White.copy(alpha = 0.045f),
            )
        }
    }
    val cardShadowBlurPx = with(density) { 10.dp.toPx() }
    val cardShadowPaint = remember(cardShadowBlurPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(cardShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val cardShadowClipPath = remember { Path() }
    val powerSave = LocalPowerSaveMode.current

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
            .drawBehind {
                if (isLight && !powerSave && size.width > 1f && size.height > 1f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    val r = 20.dp.toPx()
                    cardShadowClipPath.reset()
                    cardShadowClipPath.addRoundRect(RoundRect(0f, 0f, size.width, size.height, r, r))
                    clipPath(cardShadowClipPath, clipOp = ClipOp.Difference) {
                        drawIntoCanvas { canvas ->
                            cardShadowPaint.color = android.graphics.Color.argb((0.065f * 255).roundToInt(), 0, 0, 0)
                            val dy = 3.dp.toPx()
                            canvas.nativeCanvas.drawRoundRect(
                                0f,
                                dy,
                                size.width,
                                size.height + dy,
                                r,
                                r,
                                cardShadowPaint,
                            )
                        }
                    }
                }
            }
            .clip(outerCardShape)
            .background(cardBgBrush)
            .border(
                width = if (isSelectionMode && (isSelected || isPartial)) 1.25.dp else 0.75.dp,
                brush = cardBorderBrush,
                shape = outerCardShape,
            )
            .combinedClickable(
                interactionSource = itemInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            )
            .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 10.dp),
    ) {
        val backCornerPx = with(density) { 11.dp.toPx() }
        val mainCardShape = SHELF_GRID_MAIN_SHAPE
        val coverAmbientBlurPx = with(density) { 13.dp.toPx() }
        val coverContactBlurPx = with(density) { 4.dp.toPx() }
        val cachedCoverAmbientPaint = remember(coverAmbientBlurPx) {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                maskFilter = BlurMaskFilter(coverAmbientBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
        val cachedCoverContactPaint = remember(coverContactBlurPx) {
            AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                maskFilter = BlurMaskFilter(coverContactBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
        val coverSpecularBorderBrush = remember(isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = if (isLight) 0.58f else 0.24f),
                0.28f to Color.White.copy(alpha = if (isLight) 0.14f else 0.08f),
                1.0f to Color.Black.copy(alpha = if (isLight) 0.12f else 0.30f),
            )
        }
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
                .drawBehind {
                    val radiusPx = 12.dp.toPx()
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        drawIntoCanvas { canvas ->
                            val ambientAlpha = if (isLight) 0.17f else 0.42f
                            val ambientInset = 3.dp.toPx()
                            val ambientDy = 7.dp.toPx()
                            cachedCoverAmbientPaint.color = android.graphics.Color.argb(
                                (ambientAlpha * 255).toInt().coerceIn(0, 255),
                                0,
                                0,
                                0,
                            )
                            canvas.nativeCanvas.drawRoundRect(
                                ambientInset,
                                ambientDy,
                                size.width - ambientInset,
                                size.height + ambientDy * 0.85f,
                                radiusPx,
                                radiusPx,
                                cachedCoverAmbientPaint,
                            )

                            val contactAlpha = if (isLight) 0.14f else 0.36f
                            val contactInset = 1.dp.toPx()
                            val contactDy = 2.5.dp.toPx()
                            cachedCoverContactPaint.color = android.graphics.Color.argb(
                                (contactAlpha * 255).toInt().coerceIn(0, 255),
                                0,
                                0,
                                0,
                            )
                            canvas.nativeCanvas.drawRoundRect(
                                contactInset,
                                size.height * 0.55f + contactDy,
                                size.width - contactInset,
                                size.height + contactDy,
                                radiusPx,
                                radiusPx,
                                cachedCoverContactPaint,
                            )
                        }
                    } else {
                        val peakAlpha = if (isLight) 0.14f else 0.34f
                        drawRoundRect(
                            color = Color.Black.copy(alpha = peakAlpha),
                            topLeft = Offset(2.dp.toPx(), 4.dp.toPx()),
                            size = Size((size.width - 4.dp.toPx()).coerceAtLeast(1f), size.height),
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                        )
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
                    .border(0.75.dp, coverSpecularBorderBrush, mainCardShape),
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

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp),
        ) {
            Text(
                text = block.title,
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 17.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(5.dp))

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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = metaText,
                    color = palette.text.copy(alpha = if (isLight) 0.58f else 0.64f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (progressPct > 0) {
                    val progressFraction = (progressPct / 100f).coerceIn(0.08f, 1f)
                    val trackColor = palette.text.copy(alpha = if (isLight) 0.11f else 0.18f)
                    val barFillColor = palette.accentText.copy(alpha = if (isLight) 0.82f else 0.90f)
                    Box(
                        modifier = Modifier
                            .width(32.dp)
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfListRowItem(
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


@Composable
internal fun ShelfTabPillText(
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
