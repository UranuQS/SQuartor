package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27JellyDragRebound
import com.squartor.reader.ui.glass.kyantLiquidGlassSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.squartor.reader.ui.glass.displayAppZh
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
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import com.squartor.reader.ui.glass.DARK_FALLBACK_COVER_BRUSH
import com.squartor.reader.ui.glass.LIGHT_FALLBACK_COVER_BRUSH
import com.squartor.reader.ui.glass.OklabSpace
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.LocalHeroBookSlotAlpha
import com.squartor.reader.PrebakedOuterShadow
import com.squartor.reader.resolveHeroSlotShadowConfig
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

internal object ShelfBookGlowBitmapCache {
    private var cachedBitmap: ImageBitmap? = null

    fun get(): ImageBitmap {
        cachedBitmap?.let { return it }
        val size = 64
        val half = size * 0.5f
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                half,
                half,
                half,
                intArrayOf(
                    android.graphics.Color.argb(255, 255, 255, 255),
                    android.graphics.Color.argb(84, 255, 255, 255),
                    android.graphics.Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(half, half, half, paint)
        return bmp.asImageBitmap().also { cachedBitmap = it }
    }
}

internal object ShelfSpineEdgeFadeBitmapCache {
    private var cachedBitmap: ImageBitmap? = null

    fun get(): ImageBitmap {
        cachedBitmap?.let { return it }
        val width = 32
        val bmp = android.graphics.Bitmap.createBitmap(width, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(
                0f,
                0f,
                width.toFloat(),
                0f,
                intArrayOf(
                    android.graphics.Color.argb(255, 0, 0, 0),
                    android.graphics.Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), 1f, paint)
        return bmp.asImageBitmap().also { cachedBitmap = it }
    }
}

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

    fun remove(key: String) {
        synchronized(cache) {
            cache.remove(key)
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
        CoverAssetCache.observeBookVersion(book.id)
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
                if (!showPlaceholderBacking) {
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
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    rawDecoded.gainmap = null
                }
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
                val finalThumb = boundedBmp.toHardwareBitmapOrSelf(recycleOriginal = true)
                finalThumb.asImageBitmap().also {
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

/**
 * Unified editorial typographic hardcover placeholder cover shared across the ENTIRE app:
 * Local TXT, coverless EPUB/MOBI, Shelf, ReadingNow, Hero Flight, Online Browse, and Online Detail.
 * Deterministic 6-hue muted editorial gradient + subtle left book-spine crease + centered title
 * + optional subtle bottom author caption (100% pixel-identical across Hero handoff & local/online).
 */
@Composable
internal fun UnifiedTypographicBookCover(
    title: String,
    author: String = "",
    palette: AppPalette,
    isCompact: Boolean = false,
    fontSize: androidx.compose.ui.unit.TextUnit? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit? = null,
    maxLines: Int = if (isCompact) 2 else 3,
    contentPadding: Dp? = null,
    isDarkOverride: Boolean? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = isDarkOverride ?: !palette.isLight
    val displayTitle = remember(title) { cleanBookTitle(title).ifBlank { "未命名作品" } }.displayAppZh()
    val displayAuthor = remember(author) {
        val clean = author.trim()
        if (clean.isEmpty() || clean == "未知" || clean == "未知作者") "" else clean
    }.displayAppZh()
    val topColor = remember(palette.primary, isDark) {
        if (isDark) {
            lerpColor(Color(0xFF20232C), palette.primary, 0.24f)
        } else {
            lerpColor(Color(0xFFF6F7FA), palette.primary, 0.14f)
        }
    }
    val bottomColor = remember(palette.primary, isDark) {
        if (isDark) {
            lerpColor(Color(0xFF13151C), palette.primary, 0.15f)
        } else {
            lerpColor(Color(0xFFECEFF4), palette.primary, 0.23f)
        }
    }
    val spineLineColor = if (isDark) {
        Color.White.copy(alpha = 0.095f)
    } else {
        palette.primary.copy(alpha = 0.16f)
    }
    val inkColor = if (isDark) {
        Color(0xFFEDF0F6).copy(alpha = 0.90f)
    } else {
        lerpColor(Color(0xFF1D222B), palette.primary, 0.18f).copy(alpha = 0.88f)
    }
    val authorInkColor = if (isDark) {
        Color(0xFFEDF0F6).copy(alpha = 0.54f)
    } else {
        lerpColor(Color(0xFF1D222B), palette.primary, 0.14f).copy(alpha = 0.52f)
    }
    val resolvedFontSize = fontSize ?: if (isCompact) 10.sp else 11.5.sp
    val resolvedLineHeight = lineHeight ?: if (isCompact) 13.5.sp else 16.sp
    val resolvedPad = contentPadding ?: if (isCompact) 6.dp else 9.dp
    val showAuthor = !isCompact && displayAuthor.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors = listOf(topColor, bottomColor)))
            .drawBehind {
                val creaseX = (size.width * 0.085f).coerceIn(4.dp.toPx(), 12.dp.toPx())
                drawLine(
                    color = spineLineColor,
                    start = Offset(creaseX, 0f),
                    end = Offset(creaseX, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(
                start = resolvedPad + (if (isCompact) 2.5.dp else 4.dp),
                end = resolvedPad,
                top = resolvedPad,
                bottom = resolvedPad,
            ),
    ) {
        Text(
            text = displayTitle,
            color = inkColor,
            fontSize = resolvedFontSize,
            lineHeight = resolvedLineHeight,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = if (showAuthor) 12.dp else 0.dp),
        )
        if (showAuthor) {
            Text(
                text = displayAuthor,
                color = authorInkColor,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 1.dp),
            )
        }
    }
}

@Composable
internal fun UnifiedTypographicBookThumb(
    palette: AppPalette,
    isDarkOverride: Boolean? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = isDarkOverride ?: !palette.isLight
    val topColor = remember(palette.primary, isDark) {
        if (isDark) {
            lerpColor(Color(0xFF20232C), palette.primary, 0.24f)
        } else {
            lerpColor(Color(0xFFF6F7FA), palette.primary, 0.14f)
        }
    }
    val bottomColor = remember(palette.primary, isDark) {
        if (isDark) {
            lerpColor(Color(0xFF13151C), palette.primary, 0.15f)
        } else {
            lerpColor(Color(0xFFECEFF4), palette.primary, 0.23f)
        }
    }
    val spineLineColor = if (isDark) {
        Color.White.copy(alpha = 0.095f)
    } else {
        palette.primary.copy(alpha = 0.16f)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors = listOf(topColor, bottomColor)))
            .drawBehind {
                val creaseX = (size.width * 0.12f).coerceIn(2.5.dp.toPx(), 5.dp.toPx())
                drawLine(
                    color = spineLineColor,
                    start = Offset(creaseX, 0f),
                    end = Offset(creaseX, size.height),
                    strokeWidth = 0.85.dp.toPx(),
                )
            },
    )
}

@Composable
internal fun TypographicCoverPlaceholder(
    book: BookEntry,
    palette: AppPalette,
    isCompact: Boolean,
    isLarge: Boolean = false,
) {
    UnifiedTypographicBookCover(
        title = book.title,
        author = book.author,
        palette = palette,
        isCompact = isCompact,
        fontSize = when {
            isCompact -> 10.sp
            isLarge -> 13.5.sp
            else -> 12.sp
        },
        lineHeight = when {
            isCompact -> 13.5.sp
            isLarge -> 18.5.sp
            else -> 16.5.sp
        },
        maxLines = if (isCompact) 2 else 4,
        contentPadding = when {
            isCompact -> 6.dp
            isLarge -> 12.dp
            else -> 9.dp
        },
    )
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
                PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = 0f,
                    width = size.width,
                    height = size.height,
                    spreadPx = 12.dp.toPx(),
                    tint = Color.Black,
                    alpha = if (isLight) 0.24f else 0.72f,
                    cornerRadiusPx = r,
                )
            }
        }
        .border(width = if (isLight) 0.8.dp else 0.75.dp, brush = rimBrush, shape = CircleShape)
}

internal data class ShelfActionPillItem(
    val key: String,
    val icon: ImageVector,
    val contentDescription: String,
    val tint: Color,
    val hidden: Boolean = false,
    val orbVisibility: () -> Float = AlwaysOneFloatProvider,
    val animateIconChange: Boolean = false,
    val onPlaced: ((LayoutCoordinates) -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * 基于 Kyant0/AndroidLiquidGlass 的 iOS 27 Beta 1 合并式顶部功能胶囊（[ 🔍  ≡  ⋯ ]）：
 * - 外壳采用真实 AGSL 光学折射 + `Highlight` 高光边 + 极细冷灰轮廓线（无发灰厚重外阴影）；
 * - 支持直接点击，也支持**按住后在三个图标间横向滑选（Scrub）**：滑动时生成 Kyant0 实时折射水滴透镜跟随手指在图标间跳跃放大，松手触发对应功能。
 */
@Composable
internal fun ShelfUnifiedActionPillBar(
    items: List<ShelfActionPillItem>,
    palette: AppPalette,
    height: Dp,
    vitroBackdrop: GlassBackdrop? = LocalVitroBackdrop.current,
    suspended: Boolean = false,
    wholePillVisibility: () -> Float = AlwaysOneFloatProvider,
    wholePillHidden: Boolean = false,
    onWholePillPlaced: ((LayoutCoordinates) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val horizPadDp = if (items.size <= 1) 2.dp else 4.dp
    val landBounceScale = remember { Animatable(1f) }
    val popoverOrbHidden by remember(wholePillHidden, wholePillVisibility) {
        derivedStateOf {
            wholePillVisibility() < 0.15f
        }
    }
    var popoverOrbArmed by remember { mutableStateOf(false) }
    LaunchedEffect(popoverOrbHidden) {
        if (!popoverOrbHidden) {
            if (popoverOrbArmed && landBounceScale.value != 1f) {
                landBounceScale.snapTo(1f)
            }
            popoverOrbArmed = false
        } else {
            popoverOrbArmed = true
        }
    }

    val currentVis = wholePillVisibility().coerceIn(0f, 1f)
    val disableVitro = vitroBackdrop == null || suspended || (wholePillHidden && currentVis <= 0.01f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height)
            .onPlaced { coords -> onWholePillPlaced?.invoke(coords) }
            .graphicsLayer {
                val vis = wholePillVisibility().coerceIn(0f, 1f)
                alpha = if (wholePillHidden && vis <= 0.01f) 0f else vis
                val bs = landBounceScale.value
                scaleX = bs
                scaleY = bs
            }
            .vitroInteractiveCard(
                shape = CircleShape,
                variant = Ios27GlassVariant.Chrome,
                palette = palette,
                backdrop = vitroBackdrop,
                disableVitroBackdrop = disableVitro,
                verticalOnly = false,
                maxPullDp = 24.dp,
                useLayoutOffset = true,
                pressScaleTarget = 1.06f,
                showFingerHighlight = true,
                onClick = null,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = horizPadDp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { item ->
                key(item.key) {
                    Box(
                        modifier = Modifier.onPlaced { coords ->
                            item.onPlaced?.invoke(coords)
                        },
                    ) {
                        ShelfUnifiedActionPillButton(
                            icon = item.icon,
                            contentDescription = item.contentDescription,
                            tint = item.tint,
                            isLight = isLight,
                            hidden = item.hidden,
                            orbVisibility = item.orbVisibility,
                            animateIconChange = item.animateIconChange,
                            onClick = item.onClick,
                        )
                    }
                }
            }
        }
    }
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
    isScrubHighlighted: Boolean = false,
    clickableEnabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = pressed || isScrubHighlighted
    val pressScale by animateFloatAsState(
        targetValue = when {
            isScrubHighlighted -> 1.08f
            pressed -> 0.86f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "unifiedPillBtnScale",
    )
    val pressHaloAlpha by animateFloatAsState(
        targetValue = if (active && !isScrubHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "unifiedPillBtnHalo",
    )
    val haloColor = if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 40.dp, height = 40.dp)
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
            .then(
                if (clickableEnabled) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = contentDescription,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (animateIconChange) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.62f,
                            animationSpec = spring(dampingRatio = 0.64f, stiffness = 520f),
                        )) togetherWith
                        (fadeOut(tween(105, easing = FastOutSlowInEasing)) +
                            scaleOut(targetScale = 0.68f, animationSpec = tween(105)))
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
                if (orbLandArmed && orbLandScale.value != 1f) {
                    orbLandScale.snapTo(1f)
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
    overrideTotalCardHeightDp: Dp? = null,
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
    val isHighlighted = isSelectionMode && (isSelected || isPartial)
    val selectProgress by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfGridSelectProgress",
    )
    val coverCoordsHolder = remember(leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val itemInteraction = remember { MutableInteractionSource() }
    val outerCardShape = RoundedCornerShape(31.dp)
    val cardBgBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.94f),
                1.0f to Color.White.copy(alpha = 0.86f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color(0xFF1F222E).copy(alpha = 0.80f),
                1.0f to Color(0xFF161822).copy(alpha = 0.72f),
            )
        }
    }
    val baseCardBorderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color(0xFF3C3C43).copy(alpha = 0.08f),
                1.0f to Color(0xFF3C3C43).copy(alpha = 0.12f),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.16f),
                0.5f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.White.copy(alpha = 0.05f),
            )
        }
    }
    val selectedCardBorderBrush = remember(palette.accentText) {
        Brush.verticalGradient(
            0.0f to palette.accentText.copy(alpha = 0.86f),
            1.0f to palette.accentText.copy(alpha = 0.50f),
        )
    }
    val powerSave = LocalPowerSaveMode.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (overrideTotalCardHeightDp != null) {
                    Modifier.height(overrideTotalCardHeightDp)
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (isLight && !powerSave && size.width > 1f && size.height > 1f && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    PrebakedOuterShadow.draw(
                        scope = this,
                        left = 0f,
                        top = 0f,
                        width = size.width,
                        height = size.height,
                        spreadPx = 7.dp.toPx(),
                        tint = Color.Black,
                        alpha = 0.10f,
                        cornerRadiusPx = 31.dp.toPx(),
                    )
                }
            }
            .clip(outerCardShape)
            .background(cardBgBrush)
            .border(
                width = 0.65.dp,
                brush = baseCardBorderBrush,
                shape = outerCardShape,
            )
            .then(
                if (selectProgress > 0.005f) {
                    Modifier.border(
                        width = (0.65f + 0.60f * selectProgress).dp,
                        brush = selectedCardBorderBrush,
                        shape = outerCardShape,
                    )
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
        // 封面全出血嵌合在半玻璃卡片上半区（无悬空阴影、无割裂白边，与卡片外圆角无缝融合）
        Box(
            modifier = Modifier
                .then(
                    when {
                        overrideCoverDimensions != null -> {
                            Modifier.size(width = overrideCoverDimensions.first, height = overrideCoverDimensions.second)
                        }
                        overrideTotalCardHeightDp != null -> {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        }
                        else -> {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.79f)
                        }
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
                    if (slotAlpha >= 0.999f) {
                        this@drawWithContent.drawContent()
                        return@drawWithContent
                    }
                    val wPx = size.width.roundToInt()
                    val hPx = size.height.roundToInt()
                    if (wPx <= 0 || hPx <= 0) return@drawWithContent
                    cardLayer.record(size = IntSize(wPx, hPx)) {
                        this@drawWithContent.drawContent()
                    }
                    cardLayer.alpha = slotAlpha
                    drawLayer(cardLayer)
                },
        ) {
            BookCover(
                book = leadBook,
                palette = palette,
                width = 112.dp,
                height = 158.dp,
                cornerRadius = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    },
            )

            // Crisp iOS circular selection indicator on Grid cover (smooth fade + scale in/out)
            val selectionBadgeVis by animateFloatAsState(
                targetValue = if (isSelectionMode) 1f else 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "shelfGridSelectionBadgeVis",
            )
            if (selectionBadgeVis > 0.005f) {
                val badgeFill = if (isLight) palette.primary else palette.accentText
                val badgeScale = 0.72f + 0.28f * selectionBadgeVis
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(23.dp)
                        .graphicsLayer {
                            alpha = selectionBadgeVis
                            scaleX = badgeScale
                            scaleY = badgeScale
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.38f * (1f - selectProgress).coerceIn(0f, 1f)))
                            .border(
                                width = 1.4.dp,
                                color = Color.White.copy(alpha = 0.85f * (1f - selectProgress).coerceIn(0f, 1f)),
                                shape = CircleShape,
                            ),
                    )
                    if (selectProgress > 0.005f) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = selectProgress.coerceIn(0f, 1f)
                                    val s = 0.65f + 0.35f * selectProgress
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(badgeFill)
                                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        // 封面与半玻璃信息底座间的极细光学分隔线
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(
                    if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = block.title,
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(4.dp))

            val allBooksFinished = block.books.isNotEmpty() && block.books.all { it.isFinished }
            val progressPct = com.squartor.reader.model.formatReadingProgressPercent(block.progress, allBooksFinished)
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

/**
 * 方案 2 精装画廊克制点色：在 OKLCH 色彩空间从书籍封面提取高雅的点缀色，
 * 仅用于「局部封面微光、多卷叠册高光边、正在阅读进度条与卷数/格式微标」，
 * 书名本身严格保持纯净的 `palette.text`，无封面或黑白低饱和封面返回 null。
 */
internal fun resolveCoverShelfAccent(
    rawCoverColor: Color?,
    isLight: Boolean,
): Color? {
    if (rawCoverColor == null) return null
    val (_, origC, hueDeg) = OklabSpace.colorToOklch(rawCoverColor)
    if (origC < 0.025) return null
    return if (isLight) {
        val targetL = if (hueDeg in 65.0..120.0) 0.46 else 0.50
        val targetC = (origC * 1.15).coerceIn(0.11, 0.19)
        OklabSpace.oklchToColor(l = targetL, c = targetC, hueDeg = hueDeg)
    } else {
        val targetL = 0.64
        val targetC = (origC * 0.72).coerceIn(0.055, 0.105)
        OklabSpace.oklchToColor(l = targetL, c = targetC, hueDeg = hueDeg)
    }
}

internal data class ShelfSeriesStackPalette(
    val backFill: Color,
    val midFill: Color,
    val rimColor: Color,
)

internal fun resolveShelfSeriesStackPalette(
    chromaticCoverAccent: Color?,
    isLight: Boolean,
    isCompactList: Boolean,
): ShelfSeriesStackPalette {
    val base = chromaticCoverAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
    val backFill = if (isLight) {
        lerpColor(Color(0xFFE9EDF5), base, 0.24f)
    } else {
        lerpColor(Color(0xFF262B38), base, 0.34f)
    }
    val midFill = if (isLight) {
        lerpColor(Color(0xFFF3F6FC), base, 0.14f)
    } else {
        lerpColor(Color(0xFF343B4D), base, 0.40f)
    }
    val rimColor = if (isLight) {
        lerpColor(Color(0xFF334155), chromaticCoverAccent ?: Color(0xFF334155), 0.35f).copy(alpha = 0.38f)
    } else {
        lerpColor(Color.White, chromaticCoverAccent ?: Color.White, 0.32f)
            .copy(alpha = if (isCompactList) 0.54f else 0.56f)
    }
    return ShelfSeriesStackPalette(
        backFill = backFill,
        midFill = midFill,
        rimColor = rimColor,
    )
}

/**
 * Single-source resting 2-card pastel stack renderer shared pixel-for-pixel by
 * `ShelfListRowItem` and `ShelfSeriesModalOverlay` (both List & Grid modes) so
 * series open Frame 0 and close Frame N->0 have zero stack mutation or pop.
 */
internal fun DrawScope.drawShelfSeriesRestingBackCards(
    leadLeft: Float,
    leadTop: Float,
    leadWidth: Float,
    leadHeight: Float,
    isCompactList: Boolean,
    stackPalette: ShelfSeriesStackPalette,
    alpha: Float,
    retractFraction: Float = 0f,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.003f || leadWidth <= 2f || leadHeight <= 2f) return
    val offsetScale = 1f - retractFraction.coerceIn(0f, 1f) * 0.38f
    if (isCompactList) {
        val strokePx = 1.05.dp.toPx()
        val rBack = 10.dp.toPx()
        val rMid = 11.dp.toPx()
        val dxBack = 9.5.dp.toPx() * offsetScale
        val dyBack = (-6.5).dp.toPx() * offsetScale
        val hBack = (leadHeight - 9.dp.toPx()).coerceAtLeast(1f)
        val wBack = (leadWidth - 3.dp.toPx()).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.backFill.copy(alpha = 0.86f * a),
            topLeft = Offset(leadLeft + dxBack, leadTop + dyBack),
            size = Size(wBack, hBack),
            cornerRadius = CornerRadius(rBack, rBack),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * 0.78f * a),
            topLeft = Offset(leadLeft + dxBack, leadTop + dyBack),
            size = Size(wBack, hBack),
            cornerRadius = CornerRadius(rBack, rBack),
            style = Stroke(width = strokePx),
        )
        val dxMid = 4.8.dp.toPx() * offsetScale
        val dyMid = (-3.2).dp.toPx() * offsetScale
        val hMid = (leadHeight - 4.5.dp.toPx()).coerceAtLeast(1f)
        val wMid = (leadWidth - 1.5.dp.toPx()).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.midFill.copy(alpha = 0.96f * a),
            topLeft = Offset(leadLeft + dxMid, leadTop + dyMid),
            size = Size(wMid, hMid),
            cornerRadius = CornerRadius(rMid, rMid),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * a),
            topLeft = Offset(leadLeft + dxMid, leadTop + dyMid),
            size = Size(wMid, hMid),
            cornerRadius = CornerRadius(rMid, rMid),
            style = Stroke(width = strokePx),
        )
    } else {
        val strokePx = 0.95.dp.toPx()
        val rBack = 4.5.dp.toPx()
        val rMid = 5.dp.toPx()
        val hStrip = 13.dp.toPx()
        val insetBack = 8.dp.toPx()
        val dyBack = (-6.2).dp.toPx() * offsetScale
        val wBack = (leadWidth - insetBack * 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.backFill.copy(alpha = 0.84f * a),
            topLeft = Offset(leadLeft + insetBack, leadTop + dyBack),
            size = Size(wBack, hStrip),
            cornerRadius = CornerRadius(rBack, rBack),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * 0.78f * a),
            topLeft = Offset(leadLeft + insetBack, leadTop + dyBack),
            size = Size(wBack, hStrip),
            cornerRadius = CornerRadius(rBack, rBack),
            style = Stroke(width = strokePx),
        )
        val insetMid = 4.dp.toPx()
        val dyMid = (-3.2).dp.toPx() * offsetScale
        val wMid = (leadWidth - insetMid * 2f).coerceAtLeast(1f)
        drawRoundRect(
            color = stackPalette.midFill.copy(alpha = 0.96f * a),
            topLeft = Offset(leadLeft + insetMid, leadTop + dyMid),
            size = Size(wMid, hStrip),
            cornerRadius = CornerRadius(rMid, rMid),
        )
        drawRoundRect(
            color = stackPalette.rimColor.copy(alpha = stackPalette.rimColor.alpha * a),
            topLeft = Offset(leadLeft + insetMid, leadTop + dyMid),
            size = Size(wMid, hStrip),
            cornerRadius = CornerRadius(rMid, rMid),
            style = Stroke(width = strokePx),
        )
    }
}

/**
 * Calibrated hollow outer shadow for Shelf lead covers shared 1:1 between
 * resting `ShelfListRowItem` and `ShelfSeriesModalOverlay` / Hero handoff.
 */
internal fun DrawScope.drawShelfLeadCoverRestingShadow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    isCompactList: Boolean,
    isLight: Boolean,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.003f || width <= 2f || height <= 2f) return
    val elevationDp: Float
    val tint: Color
    if (isCompactList) {
        val cfg = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfList, isLight, Color.Transparent)
        elevationDp = cfg.elevationDp
        tint = cfg.tint
    } else {
        elevationDp = if (isLight) 6f else 9f
        tint = if (isLight) Color.Black.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.50f)
    }
    PrebakedOuterShadow.draw(
        scope = this,
        left = left,
        top = top,
        width = width,
        height = height,
        spreadPx = elevationDp.dp.toPx() * 1.65f,
        tint = tint,
        alpha = a,
        cornerRadiusPx = cornerRadiusPx,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfListRowItem(
    block: ShelfBookBlock,
    cardHeight: Dp,
    rowVerticalPad: Dp = 18.dp,
    palette: AppPalette,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPartial: Boolean = false,
    activeSeriesOverlayKeyState: State<String?>? = null,
    seriesSlotAlpha: () -> Float = { 1f },
    onCoverPlaced: ((LayoutCoordinates) -> Unit)? = null,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    onEditMeta: ((BookEntry) -> Unit)? = null,
) {
    val isLight = palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val leadBook = block.books.first()
    val hasIllustratedCover = !leadBook.coverPath.isNullOrBlank()
    val coverColorBook = remember(block.books) {
        block.books.firstOrNull { !it.coverPath.isNullOrBlank() } ?: leadBook
    }
    val coverColorTick = CoverAssetCache.observeBookVersion(coverColorBook.id)
    val rawCoverColor = remember(coverColorBook.id, coverColorBook.coverPath, coverColorTick) {
        CoverAssetCache.getExtractedCoverColor(coverColorBook)
    }
    LaunchedEffect(coverColorBook.id, coverColorBook.coverPath, rawCoverColor == null) {
        if (rawCoverColor == null && !coverColorBook.coverPath.isNullOrBlank()) {
            CoverAssetCache.ensureColorLoaded(coverColorBook)
        }
    }
    val chromaticCoverAccent = remember(rawCoverColor, isLight) {
        resolveCoverShelfAccent(rawCoverColor = rawCoverColor, isLight = isLight)
    }
    val volumeCount = block.books.size
    val startedVolumeCount = remember(block.books, volumeCount) {
        if (volumeCount <= 1) 0 else block.books.count { it.progress > 0.0 }
    }
    val allBooksFinished = block.books.isNotEmpty() && block.books.all { it.isFinished }
    val progressPct = com.squartor.reader.model.formatReadingProgressPercent(block.progress, allBooksFinished)
    val displayProgressPct = if (progressPct > 0) progressPct else if (startedVolumeCount > 0) 1 else 0
    val progressFraction = block.progress.toFloat().coerceIn(0f, 1f)
    val hasReadingProgress = displayProgressPct > 0

    val rowInteraction = remember { MutableInteractionSource() }
    val coverCoordsHolder = remember(block.key, leadBook.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val cardLayer: GraphicsLayer = rememberGraphicsLayer()

    val accentOnGlass = if (isLight) {
        lerpColor(palette.accentText, Color.Black, 0.20f)
    } else {
        lerpColor(palette.accentText, Color.White, 0.10f)
    }
    val rowAccent = chromaticCoverAccent ?: accentOnGlass
    val secondaryText = palette.text.copy(alpha = if (isLight) 0.56f else 0.60f)
    val mutedText = palette.text.copy(alpha = if (isLight) 0.44f else 0.46f)
    val subtitleText = palette.text.copy(alpha = if (isLight) 0.64f else 0.68f)

    val coverCorner = 12.dp
    val coverShape = remember { RoundedCornerShape(coverCorner) }
    val isHighlighted = isSelectionMode && (isSelected || isPartial)
    val selectProgress by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "shelfListSelectProgress",
    )
    val baseCoverRimColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.18f)
    val coverRimColor = lerpColor(baseCoverRimColor, accentOnGlass.copy(alpha = 0.92f), selectProgress.coerceIn(0f, 1f))

    val coverHeight = (cardHeight - rowVerticalPad * 2).coerceAtLeast(112.dp)
    val coverWidth = (coverHeight.value * 0.67f).dp

    val authorClean = remember(block.author, leadBook.author) {
        val raw = if (volumeCount > 1) block.author else leadBook.author
        raw.trim().takeIf { it.isNotEmpty() && it != "未知" && it != "未知作者" }
    }
    val activeSeriesVolume = remember(block.books, volumeCount) {
        if (volumeCount <= 1) {
            null
        } else {
            block.books
                .filter { it.lastReadAtMillis != null || it.progress > 0.0 }
                .maxByOrNull { it.lastReadAtMillis ?: 0L }
        }
    }
    val subtitleLabel = remember(volumeCount, leadBook.safeCurrentChapter.title, leadBook.chapters.size, leadBook.formatLabel, activeSeriesVolume) {
        if (volumeCount > 1) {
            if (activeSeriesVolume != null) {
                "最近阅读 · ${cleanBookTitle(activeSeriesVolume.title)}"
            } else {
                "${leadBook.formatLabel} · 点击查看全部 $volumeCount 卷"
            }
        } else {
            leadBook.safeCurrentChapter.title.trim().takeIf { it.isNotEmpty() }
                ?: "共 ${leadBook.chapters.size} 章"
        }
    }
    val statusLabel = remember(volumeCount, startedVolumeCount, progressPct, leadBook.isFinished, block.lastReadAtMillis, leadBook.lastReadAtMillis) {
        if (volumeCount > 1) {
            if (startedVolumeCount > 0) {
                "已读 $startedVolumeCount/$volumeCount 卷 · ${relativeTimeAgoLabel(block.lastReadAtMillis)}"
            } else {
                "尚未翻阅"
            }
        } else {
            when {
                leadBook.isFinished || progressPct >= 100 -> "已读完"
                progressPct > 0 -> relativeTimeAgoLabel(leadBook.lastReadAtMillis)
                leadBook.lastReadAtMillis != null -> "${relativeTimeAgoLabel(leadBook.lastReadAtMillis)} · 未开始"
                else -> "尚未翻阅"
            }
        }
    }

    val glowCenterColor = chromaticCoverAccent ?: (if (isLight) Color(0xFF64748B) else Color(0xFF94A3B8))
    val glowPeakAlpha = when {
        chromaticCoverAccent != null && isLight -> 0.19f
        chromaticCoverAccent != null -> 0.27f
        isLight -> 0.11f
        else -> 0.14f
    }
    val stackPalette = remember(chromaticCoverAccent, isLight) {
        resolveShelfSeriesStackPalette(
            chromaticCoverAccent = chromaticCoverAccent,
            isLight = isLight,
            isCompactList = true,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = { onClick(coverCoordsHolder[0]?.takeIf { it.isAttached }?.unclippedBoundsInRoot()) },
                onLongClick = onLongClick,
            )
            .padding(
                horizontal = 0.dp,
                vertical = rowVerticalPad,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val heroSlotAlpha = LocalHeroBookSlotAlpha.current
        val glowBitmap = remember { ShelfBookGlowBitmapCache.get() }
        val glowColorFilter = remember(glowCenterColor) { ColorFilter.tint(glowCenterColor) }
        // 封面展台：外层不裁切绘制「局部封面微光底座 + 多卷物理叠册轮廓 + 预烘焙外缘柔影」，内层锁齐精确 Hero 坐标并绘制精装书脊压痕
        Box(
            modifier = Modifier
                .size(width = coverWidth, height = coverHeight)
                .drawBehind {
                    val slotAlpha = if (volumeCount > 1) {
                        if (activeSeriesOverlayKeyState?.value == block.key) {
                            seriesSlotAlpha().coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    } else {
                        heroSlotAlpha(leadBook.id).coerceIn(0f, 1f)
                    }
                    if (slotAlpha <= 0.002f) return@drawBehind
                    // 1. 局部封面主色漫反射微光（预烘焙单张 64px 纹理 + ColorFilter，零逐帧 Brush/Shader 分配）
                    if (!powerSave) {
                        val glowRadius = size.height * 0.72f
                        val glowCenter = Offset(size.width * 0.50f, size.height * 0.52f)
                        val peak = (glowPeakAlpha * slotAlpha).coerceIn(0f, 1f)
                        val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                        drawImage(
                            image = glowBitmap,
                            dstOffset = IntOffset(
                                (glowCenter.x - glowRadius).roundToInt(),
                                (glowCenter.y - glowRadius).roundToInt(),
                            ),
                            dstSize = IntSize(diameterPx, diameterPx),
                            alpha = peak,
                            colorFilter = glowColorFilter,
                        )
                    }
                    // 2. 多卷系列「物理叠册」清晰阶梯书堆（与 ShelfSeriesModal 共用同一绘制函数，落位零突变）
                    if (volumeCount > 1) {
                        drawShelfSeriesRestingBackCards(
                            leadLeft = 0f,
                            leadTop = 0f,
                            leadWidth = size.width,
                            leadHeight = size.height,
                            isCompactList = true,
                            stackPalette = stackPalette,
                            alpha = slotAlpha,
                        )
                    }
                    // 3. 主封面预烘焙纯外缘柔影（与 ShelfSeriesModal / Hero [0.8] 100% 同源，彻底消除开合阴影跳变）
                    if (!powerSave) {
                        drawShelfLeadCoverRestingShadow(
                            left = 0f,
                            top = 0f,
                            width = size.width,
                            height = size.height,
                            cornerRadiusPx = coverCorner.toPx(),
                            isCompactList = true,
                            isLight = isLight,
                            alpha = slotAlpha,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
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
                        if (slotAlpha >= 0.999f) {
                            this@drawWithContent.drawContent()
                            return@drawWithContent
                        }
                        val wPx = size.width.roundToInt()
                        val hPx = size.height.roundToInt()
                        if (wPx <= 0 || hPx <= 0) return@drawWithContent
                        cardLayer.record(size = IntSize(wPx, hPx)) {
                            this@drawWithContent.drawContent()
                        }
                        cardLayer.alpha = slotAlpha
                        drawLayer(cardLayer)
                    }
                    .clip(coverShape)
                    .border((0.7f + 1.1f * selectProgress).dp, coverRimColor, coverShape)
                    .onPlaced { coords ->
                        coverCoordsHolder[0] = coords
                        onCoverPlaced?.invoke(coords)
                    },
            ) {
                BookCover(
                    book = leadBook,
                    palette = palette,
                    width = coverWidth,
                    height = coverHeight,
                    cornerRadius = coverCorner,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.width(20.dp))

        // 右侧文字信息列高度严格锁齐 coverHeight：顶部眉标与封面顶边 0dp 齐平，底部状态/进度与封面底边 0dp 齐平
        Column(
            modifier = Modifier
                .weight(1f)
                .height(coverHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (volumeCount > 1) {
                            val seriesEyebrow = authorClean ?: "${leadBook.formatLabel} · 系列合集"
                            Text(
                                text = seriesEyebrow,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            val eyebrow = when {
                                authorClean != null && !authorClean.equals("本地 ${leadBook.formatLabel}", ignoreCase = true) ->
                                    if (hasReadingProgress) "$authorClean · ${leadBook.formatLabel}" else authorClean
                                authorClean != null ->
                                    "$authorClean · ${leadBook.chapters.size} 章"
                                else ->
                                    "${leadBook.formatLabel} · ${leadBook.chapters.size} 章"
                            }
                            Text(
                                text = eyebrow,
                                color = secondaryText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    AnimatedContent(
                        targetState = when {
                            isSelectionMode -> 0
                            volumeCount == 1 && onEditMeta != null -> 1
                            else -> 2
                        },
                        transitionSpec = {
                            (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.78f, animationSpec = tween(180, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.78f, animationSpec = tween(140, easing = FastOutSlowInEasing)),
                                )
                        },
                        label = "shelfListTrailingMode",
                    ) { trailingMode ->
                        when (trailingMode) {
                            0 -> {
                                val badgeFill = if (isLight) palette.primary else accentOnGlass
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(22.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.4.dp,
                                                color = palette.text.copy(alpha = 0.28f * (1f - selectProgress).coerceIn(0f, 1f)),
                                                shape = CircleShape,
                                            ),
                                    )
                                    if (selectProgress > 0.005f) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    alpha = selectProgress.coerceIn(0f, 1f)
                                                    val s = 0.65f + 0.35f * selectProgress
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                                .clip(CircleShape)
                                                .background(badgeFill),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "已选中",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            1 -> {
                                Box(
                                    modifier = Modifier
                                        .size(width = 26.dp, height = 18.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = "编辑书籍" }
                                        .clickable { onEditMeta?.invoke(leadBook) },
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = null,
                                        tint = palette.text.copy(alpha = if (isLight) 0.48f else 0.54f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "查看系列",
                                    tint = palette.text.copy(alpha = if (isLight) 0.40f else 0.48f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                Text(
                    text = com.squartor.reader.ui.glass.displayAppZh(
                        block.title,
                        com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                    ),
                    color = palette.text,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = com.squartor.reader.ui.glass.displayAppZh(
                        subtitleLabel,
                        com.squartor.reader.ui.glass.LocalReadingStyle.current.convertAppTraditionalToSimplified,
                    ),
                    color = subtitleText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (hasReadingProgress) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = statusLabel,
                            color = secondaryText,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$displayProgressPct%",
                            color = rowAccent,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val animatedListProgressFraction by animateFloatAsState(
                        targetValue = progressFraction.coerceIn(0f, 1f),
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f),
                        label = "shelfListRowProgressFraction",
                    )
                    val trackColor = palette.text.copy(alpha = if (isLight) 0.10f else 0.13f)
                    val progressStartColor = remember(rowAccent, isLight) {
                        if (isLight) lerpColor(rowAccent, Color.White, 0.14f) else lerpColor(rowAccent, Color.White, 0.22f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .drawBehind {
                                val r = size.height * 0.5f
                                val radius = CornerRadius(r, r)
                                drawRoundRect(color = trackColor, cornerRadius = radius)
                                val fillW = (size.width * animatedListProgressFraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        0.0f to progressStartColor,
                                        1.0f to rowAccent,
                                        startX = 0f,
                                        endX = fillW,
                                    ),
                                    size = Size(fillW.coerceAtMost(size.width), size.height),
                                    cornerRadius = radius,
                                )
                            },
                    )
                }
            } else {
                // 未开始（0%）书籍：隐去空灰下载条，仅保留轻盈阅读状态 + 极简格式微标，让书单呼吸通透
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusLabel,
                        color = mutedText,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val pillTint = chromaticCoverAccent
                    val pillBg = pillTint?.copy(alpha = if (isLight) 0.10f else 0.14f)
                        ?: palette.text.copy(alpha = if (isLight) 0.06f else 0.08f)
                    val pillFg = pillTint ?: mutedText
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(horizontal = 8.dp, vertical = 2.5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (volumeCount > 1) "共 $volumeCount 卷" else leadBook.formatLabel,
                            color = pillFg,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            maxLines = 1,
                        )
                    }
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
    val spaceIdx = label.lastIndexOf(' ')
    val hasNumericSuffix = spaceIdx in 1 until label.lastIndex &&
        label.substring(spaceIdx + 1).all { it.isDigit() }
    if (hasNumericSuffix) {
        val titlePart = label.substring(0, spaceIdx)
        val countPart = label.substring(spaceIdx + 1)
        val countColor = animatedColor.copy(alpha = animatedColor.alpha * if (isSelected) 0.84f else 0.80f)
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = animatedColor,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                ) {
                    append(titlePart)
                }
                append(" ")
                withStyle(
                    SpanStyle(
                        color = countColor,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                ) {
                    append(countPart)
                }
            },
            fontSize = 13.5.sp,
            maxLines = 1,
            softWrap = false,
        )
    } else {
        Text(
            text = label,
            color = animatedColor,
            fontSize = 13.5.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
