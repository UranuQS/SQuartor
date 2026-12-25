package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.vitroInteractiveCard
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import com.squartor.reader.model.BookFormat
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.squartor.reader.ui.glass.displayAppZh
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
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

internal val SHELF_GRID_MAIN_SHAPE = RoundedCornerShape(12.dp)

internal val SHELF_GRID3_COVER_SHAPE = RoundedCornerShape(10.dp)

internal val SHELF_LIST_COVER_SHAPE = RoundedCornerShape(8.dp)

internal val SERIES_TILE_COVER_SHAPE = RoundedCornerShape(12.dp)

internal val SERIES_VOLUME_ROW_SHAPE = RoundedCornerShape(14.dp)

internal object CoverBitmapCache {
    // Byte-budgeted 24 MB fallback LRU for path-keyed transient/online covers (local library
    // covers are owned solely by canonical `CoverAssetCache.thumbCache` to prevent double-pinning).
    private const val MAX_CACHE_KB = 24 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache.get(key) }

    fun cachedKb(): Int = synchronized(cache) { cache.size() }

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
        if (level < 10) return
        synchronized(cache) {
            when {
                level >= 40 -> cache.evictAll()
                level >= 20 -> cache.trimToSize(8 * 1024)
                else -> cache.trimToSize(12 * 1024)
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
    clipToShape: Boolean = true,
    showCloudBadge: Boolean = true,
) {
    val coverPath = book.coverPath?.takeIf { it.isNotBlank() }
    val allowCloudBadge = showCloudBadge && width >= 52.dp && height >= 70.dp && book.isLocalFileFormat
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
            clipToShape = clipToShape,
            showPlaceholderBacking = true,
        ) {
            TypographicCoverPlaceholder(
                book = book,
                palette = palette,
                isCompact = width < 72.dp || height < 96.dp,
            )
            if (allowCloudBadge) {
                CloudBookCoverBadge(
                    bookId = book.id,
                    isCloudOnly = book.isCloudOnly,
                    palette = palette,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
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
            clipToShape = clipToShape,
            showPlaceholderBacking = false,
        ) {
            Image(
                bitmap = initialCached,
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
            if (allowCloudBadge) {
                CloudBookCoverBadge(
                    bookId = book.id,
                    isCloudOnly = book.isCloudOnly,
                    palette = palette,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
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
        clipToShape = clipToShape,
        allowCloudBadge = allowCloudBadge,
    )
}

@Composable
private fun CloudBookCoverBadge(
    bookId: String,
    isCloudOnly: Boolean,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    val transferStateMap = com.squartor.reader.ui.glass.LocalCloudBookTransferProgressState.current?.value
    val activeTransfer = transferStateMap?.get(bookId)
    val shouldShow = isCloudOnly || activeTransfer != null
    // Zero allocation / animation overhead for ordinary local books that have never entered a cloud state.
    // Track whether the badge initially composed hidden so dynamic `false -> true` transitions (sync,
    // upload start, local eviction) animate smoothly from 0f -> 1f instead of snapping to 1f on mount,
    // while already-cloud-only covers scrolling into view start immediately settled at 1f.
    var wasComposedHidden by remember(bookId) { mutableStateOf(!shouldShow) }
    var everShown by remember(bookId) { mutableStateOf(shouldShow) }
    if (shouldShow && !everShown) {
        everShown = true
    }
    if (!shouldShow && !everShown) return

    var retainedKind by remember(bookId) {
        mutableStateOf(activeTransfer?.kind ?: com.squartor.reader.data.CloudBookTransferKind.DOWNLOADING)
    }
    var retainedWasTransferring by remember(bookId) { mutableStateOf(activeTransfer != null) }
    var retainedProgress by remember(bookId) { mutableStateOf(activeTransfer?.progress ?: 0f) }
    if (activeTransfer != null) {
        retainedKind = activeTransfer.kind
        retainedWasTransferring = true
        retainedProgress = activeTransfer.progress
    } else if (isCloudOnly) {
        retainedKind = com.squartor.reader.data.CloudBookTransferKind.DOWNLOADING
        retainedWasTransferring = false
        retainedProgress = 0f
    } else if (retainedWasTransferring) {
        // Complete the ring cleanly to 100% while dissolving out after an upload/download finishes.
        retainedProgress = 1f
    }

    val visibilityAnim = remember(bookId) { Animatable(if (wasComposedHidden) 0f else 1f) }
    LaunchedEffect(bookId, shouldShow) {
        if (shouldShow) {
            visibilityAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
            )
            wasComposedHidden = false
        } else {
            visibilityAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
            wasComposedHidden = true
        }
    }
    val visibilityProgress = visibilityAnim.value
    if (!shouldShow && visibilityProgress <= 0.005f) return

    val showRing = if (shouldShow) activeTransfer != null else retainedWasTransferring
    val ringAlpha by animateFloatAsState(
        targetValue = if (showRing) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "cloudBadgeRingAlpha",
    )
    val animatedBadgeSize by animateDpAsState(
        targetValue = if (showRing) 25.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "cloudBadgeSize",
    )
    val animatedIconSize by animateDpAsState(
        targetValue = if (showRing) 11.5.dp else 12.5.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "cloudBadgeIconSize",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = retainedProgress.coerceIn(0.06f, 1f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "cloudBadgeProgress",
    )
    val iconKind = if (shouldShow) {
        activeTransfer?.kind ?: com.squartor.reader.data.CloudBookTransferKind.DOWNLOADING
    } else {
        retainedKind
    }
    val visualAlpha = visibilityProgress.coerceIn(0f, 1f)
    val visualScale = 0.64f + 0.36f * visualAlpha
    val isLight = palette.isLight
    // Strict DESIGN.md §1.5 Zero-Borders compliance: opaque solid L1-Inset pill + soft diffused
    // PrebakedOuterShadow (1:1 parity with Shelf reorder drag handle, zero outer stroke/border).
    val solidBadgeBg = if (isLight) {
        com.squartor.reader.ui.theme.SquartorSurfaces.InsetCardLight
    } else {
        com.squartor.reader.ui.theme.SquartorSurfaces.InsetOrbDark
    }
    val solidIconTint = if (isLight) Color(0xFF1C1C1E) else Color.White
    val ringTrackColor = if (isLight) Color(0xFF1C1C1E).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.18f)
    val ringAccentColor = if (isLight) palette.primary else palette.primarySoft

    Box(
        modifier = modifier
            .padding(5.dp)
            .size(animatedBadgeSize)
            .graphicsLayer {
                alpha = visualAlpha
                scaleX = visualScale
                scaleY = visualScale
                transformOrigin = TransformOrigin.Center
            }
            .drawBehind {
                com.squartor.reader.PrebakedOuterShadow.draw(
                    scope = this,
                    left = 0f,
                    top = 0f,
                    width = size.width,
                    height = size.height,
                    spreadPx = 3.5.dp.toPx(),
                    tint = Color(0xFF0A0D18),
                    alpha = if (isLight) 0.16f else 0.34f,
                    cornerRadiusPx = size.minDimension * 0.5f,
                )
            }
            .background(
                color = solidBadgeBg,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (ringAlpha > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = ringTrackColor.copy(alpha = ringTrackColor.alpha * ringAlpha),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                drawArc(
                    color = ringAccentColor.copy(alpha = ringAlpha),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = stroke,
                )
            }
        }
        AnimatedContent(
            targetState = iconKind,
            transitionSpec = {
                (fadeIn(tween(160, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.80f, animationSpec = tween(160, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        fadeOut(tween(120, easing = FastOutSlowInEasing)) +
                            scaleOut(targetScale = 0.80f, animationSpec = tween(120, easing = FastOutSlowInEasing)),
                    )
            },
            label = "cloudBadgeIconCrossfade",
        ) { kind ->
            val icon = when (kind) {
                com.squartor.reader.data.CloudBookTransferKind.UPLOADING -> com.squartor.reader.ui.icons.SquartorIcons.CloudUpload
                com.squartor.reader.data.CloudBookTransferKind.DOWNLOADING -> com.squartor.reader.ui.icons.SquartorIcons.CloudDownload
            }
            Icon(
                imageVector = icon,
                contentDescription = if (showRing) "云端传输中" else "仅保存在云端",
                tint = solidIconTint,
                modifier = Modifier.size(animatedIconSize),
            )
        }
    }
}

/**
 * Pixel-identical Canvas counterpart to [CloudBookCoverBadge] for one-shot Hero / Series flight
 * overlays (`ShelfSeriesModal` `[child 3]`), ensuring cloud-only covers carry their solid borderless
 * bottom-right badge continuously across open & close flights with zero vanish or pop-in on settle.
 */
internal fun DrawScope.drawCloudBookCoverBadgeCanvas(
    coverLeft: Float,
    coverTop: Float,
    coverWidth: Float,
    coverHeight: Float,
    isLight: Boolean,
    palette: AppPalette,
    activeTransfer: com.squartor.reader.data.CloudBookTransferState?,
    downloadPainter: VectorPainter,
    uploadPainter: VectorPainter,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.004f) return
    val showRing = activeTransfer != null
    val padPx = 5.dp.toPx()
    val badgeSizePx = (if (showRing) 25.dp else 22.dp).toPx()
    val iconSizePx = (if (showRing) 11.5.dp else 12.5.dp).toPx()
    val left = coverLeft + coverWidth - padPx - badgeSizePx
    val top = coverTop + coverHeight - padPx - badgeSizePx
    val radius = badgeSizePx * 0.5f
    val center = Offset(left + radius, top + radius)
    val solidBadgeBg = if (isLight) {
        com.squartor.reader.ui.theme.SquartorSurfaces.InsetCardLight
    } else {
        com.squartor.reader.ui.theme.SquartorSurfaces.InsetOrbDark
    }
    val solidIconTint = if (isLight) Color(0xFF1C1C1E) else Color.White
    com.squartor.reader.PrebakedOuterShadow.draw(
        scope = this,
        left = left,
        top = top,
        width = badgeSizePx,
        height = badgeSizePx,
        spreadPx = 3.5.dp.toPx(),
        tint = Color(0xFF0A0D18),
        alpha = (if (isLight) 0.16f else 0.34f) * a,
        cornerRadiusPx = radius,
    )
    drawCircle(
        color = solidBadgeBg.copy(alpha = solidBadgeBg.alpha * a),
        radius = radius,
        center = center,
    )
    if (activeTransfer != null) {
        val inset = 2.dp.toPx()
        val arcSize = (badgeSizePx - inset * 2f).coerceAtLeast(2f)
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        val ringTrackColor = if (isLight) Color(0xFF1C1C1E).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.18f)
        val ringAccentColor = if (isLight) palette.primary else palette.primarySoft
        drawArc(
            color = ringTrackColor.copy(alpha = ringTrackColor.alpha * a),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(left + inset, top + inset),
            size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
            style = stroke,
        )
        drawArc(
            color = ringAccentColor.copy(alpha = a),
            startAngle = -90f,
            sweepAngle = 360f * activeTransfer.progress.coerceIn(0.06f, 1f),
            useCenter = false,
            topLeft = Offset(left + inset, top + inset),
            size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
            style = stroke,
        )
    }
    val painter = if (activeTransfer?.kind == com.squartor.reader.data.CloudBookTransferKind.UPLOADING) {
        uploadPainter
    } else {
        downloadPainter
    }
    val iconLeft = center.x - iconSizePx * 0.5f
    val iconTop = center.y - iconSizePx * 0.5f
    translate(left = iconLeft, top = iconTop) {
        with(painter) {
            draw(
                size = androidx.compose.ui.geometry.Size(iconSizePx, iconSizePx),
                alpha = a,
                colorFilter = ColorFilter.tint(solidIconTint),
            )
        }
    }
}

@Composable
internal fun BookCoverFrame(
    palette: AppPalette,
    modifier: Modifier,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    showPlaceholderBacking: Boolean,
    clipToShape: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val isLight = palette.isLight
    val clipModifier = if (clipToShape && cornerRadius > 0.dp) {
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
    clipToShape: Boolean = true,
    allowCloudBadge: Boolean = false,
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
        clipToShape = clipToShape,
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
                    filterQuality = FilterQuality.Medium,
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
        if (allowCloudBadge) {
            CloudBookCoverBadge(
                bookId = book.id,
                isCloudOnly = book.isCloudOnly,
                palette = palette,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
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
internal fun resolveOnlineTypographicFormatEyebrow(
    isLightNovel: Boolean,
    sourceName: String,
): String = if (isLightNovel) {
    "LIGHT NOVEL"
} else {
    val src = sourceName.trim()
    if (src.isNotBlank()) "ONLINE · ${src.uppercase().take(10)}" else "ONLINE COMIC"
}

private fun resolveTypographicFormatEyebrow(book: BookEntry): String = when {
    book.format == BookFormat.txt -> "TXT"
    book.format == BookFormat.pdf -> "PDF"
    book.format == BookFormat.epub -> "EPUB"
    book.format == BookFormat.mobi -> "MOBI"
    book.format == BookFormat.cbz -> "CBZ"
    book.format == BookFormat.webNovel -> "LIGHT NOVEL"
    book.format == BookFormat.webComic -> resolveOnlineTypographicFormatEyebrow(
        isLightNovel = false,
        sourceName = book.remoteComicMeta?.sourceName.orEmpty(),
    )
    else -> book.format.name.uppercase()
}

/**
 * Extracts the first meaningful letter/ideograph/digit from a book title for the typographic cover
 * corner watermark, skipping leading brackets, quotes, punctuation, and symbols (e.g. `【完结】...` -> `完`).
 */
internal fun resolveTypographicWatermarkGlyph(title: String): String {
    var i = 0
    val len = title.length
    while (i < len) {
        val cp = Character.codePointAt(title, i)
        if (Character.isLetterOrDigit(cp)) {
            return String(Character.toChars(cp))
        }
        i += Character.charCount(cp)
    }
    return ""
}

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
    formatLabel: String = "",
    bookId: String = "",
    contentAlphaProvider: (() -> Float)? = null,
    innerContentScaleProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = isDarkOverride ?: !palette.isLight
    val displayTitle = remember(title) { cleanBookTitle(title).ifBlank { "未命名作品" } }.displayAppZh()
    val displayAuthor = remember(author) {
        val clean = author.trim()
        if (clean.isEmpty() || clean == "未知" || clean == "未知作者") "" else clean
    }.displayAppZh()
    val seed = remember(bookId, displayTitle) {
        (if (bookId.isNotBlank()) bookId else displayTitle).hashCode() and 0x7fffffff
    }
    val toneVariant = (seed % 4) / 3f
    val primaryMix = 0.06f + toneVariant * 0.07f
    val topColor = remember(palette.primary, isDark, toneVariant) {
        if (isDark) {
            val topNeutral = lerpColor(Color(0xFF1E212B), Color(0xFF262A36), toneVariant)
            lerpColor(topNeutral, palette.primary, primaryMix)
        } else {
            val topNeutral = lerpColor(Color(0xFFF6F7FB), Color(0xFFEEF1F7), toneVariant)
            lerpColor(topNeutral, palette.primary, primaryMix * 0.85f)
        }
    }
    val bottomColor = remember(palette.primary, isDark, toneVariant) {
        if (isDark) {
            val botNeutral = lerpColor(Color(0xFF11131A), Color(0xFF161922), toneVariant)
            lerpColor(botNeutral, palette.primary, primaryMix * 0.65f)
        } else {
            val botNeutral = lerpColor(Color(0xFFEAEFF6), Color(0xFFE3E8F1), toneVariant)
            lerpColor(botNeutral, palette.primary, primaryMix * 0.95f)
        }
    }
    val accentCol = remember(palette.primary, isDark) {
        if (isDark) {
            lerpColor(palette.primary, Color.White, 0.42f)
        } else {
            lerpColor(palette.primary, Color(0xFF1D222B), 0.16f)
        }
    }
    val accentGlow = remember(palette.primary, isDark) {
        palette.primary.copy(alpha = if (isDark) 0.18f else 0.11f)
    }
    val watermarkChar = remember(displayTitle) {
        resolveTypographicWatermarkGlyph(displayTitle)
    }
    val watermarkColor = if (isDark) {
        Color.White.copy(alpha = 0.07f)
    } else {
        palette.primary.copy(alpha = 0.085f)
    }
    val inkColor = if (isDark) {
        Color(0xFFF3F5FA)
    } else {
        lerpColor(Color(0xFF1A1E28), palette.primary, 0.12f)
    }
    val authorInkColor = if (isDark) {
        Color(0xB8C2CADB)
    } else {
        lerpColor(Color(0xFF3E4656), palette.primary, 0.10f).copy(alpha = 0.72f)
    }
    val resolvedFontSize = fontSize ?: if (isCompact) 10.sp else 12.sp
    val resolvedLineHeight = lineHeight ?: if (isCompact) 13.5.sp else 16.sp
    val resolvedPad = contentPadding ?: if (isCompact) 6.dp else 10.dp
    val showEyebrow = !isCompact && formatLabel.isNotBlank()
    val showAuthor = !isCompact && displayAuthor.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors = listOf(topColor, bottomColor)))
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accentGlow, Color.Transparent),
                        center = Offset(size.width * 0.84f, size.height * 0.16f),
                        radius = size.width * 0.90f,
                    ),
                )
            }
            .clipToBounds(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (contentAlphaProvider != null || innerContentScaleProvider != null) {
                        Modifier.graphicsLayer {
                            contentAlphaProvider?.let { alpha = it().coerceIn(0f, 1f) }
                            innerContentScaleProvider?.let {
                                val s = it().coerceAtLeast(0.05f)
                                scaleX = s
                                scaleY = s
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
        // Style B watermark: giant subtle serif first character anchored bottom-right
        if (watermarkChar.isNotEmpty()) {
            Text(
                text = watermarkChar,
                color = watermarkColor,
                fontSize = if (isCompact) 44.sp else 74.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = if (isCompact) 4.dp else 8.dp, y = if (isCompact) 6.dp else 10.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(resolvedPad),
        ) {
            if (showEyebrow) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(15.dp)
                            .clip(CircleShape)
                            .background(accentCol),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = formatLabel,
                        color = accentCol,
                        fontSize = 7.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.weight(0.55f))
            } else {
                Spacer(modifier = Modifier.weight(0.35f))
            }

            Text(
                text = displayTitle,
                color = inkColor,
                fontSize = resolvedFontSize,
                lineHeight = resolvedLineHeight,
                fontWeight = FontWeight.SemiBold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
            )

            if (showAuthor) {
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = displayAuthor,
                    color = authorInkColor,
                    fontSize = 9.sp,
                    lineHeight = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                )
            }
            Spacer(modifier = Modifier.weight(0.65f))
        }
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
    contentAlphaProvider: (() -> Float)? = null,
    innerContentScaleProvider: (() -> Float)? = null,
) {
    UnifiedTypographicBookCover(
        title = book.title,
        author = book.author,
        palette = palette,
        isCompact = isCompact,
        fontSize = when {
            isCompact -> 10.sp
            isLarge -> 13.sp
            else -> 12.sp
        },
        lineHeight = when {
            isCompact -> 13.5.sp
            isLarge -> 18.sp
            else -> 16.sp
        },
        maxLines = when {
            isCompact -> 2
            isLarge -> 4
            else -> 3
        },
        contentPadding = when {
            isCompact -> 6.dp
            isLarge -> 10.dp
            else -> 9.dp
        },
        formatLabel = resolveTypographicFormatEyebrow(book),
        bookId = book.id,
        contentAlphaProvider = contentAlphaProvider,
        innerContentScaleProvider = innerContentScaleProvider,
    )
}

internal val AlwaysOneFloatProvider: () -> Float = { 1f }

internal data class ShelfActionPillItem(
    val key: String,
    val icon: ImageVector,
    val contentDescription: String,
    val tint: Color,
    val liveTintProvider: (() -> Color)? = null,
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
    vitroBackdrop: GlassSceneBackdrop? = LocalVitroBackdrop.current,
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
                maxPullDp = 16.dp,
                useLayoutOffset = true,
                pressScaleTarget = null,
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
                            liveTintProvider = item.liveTintProvider,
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
    liveTintProvider: (() -> Color)? = null,
    isLight: Boolean,
    hidden: Boolean = false,
    orbVisibility: () -> Float = AlwaysOneFloatProvider,
    animateIconChange: Boolean = false,
    isScrubHighlighted: Boolean = false,
    clickableEnabled: Boolean = true,
    scaleOnPress: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animatedTintState = animateColorAsState(
        targetValue = tint,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "unifiedPillBtnTint",
    )
    val useStaticTintFracState = animateFloatAsState(
        targetValue = if (liveTintProvider == null) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "unifiedPillBtnStaticTintFrac",
    )
    val lastLiveTintProviderRef = remember { arrayOfNulls<(() -> Color)?>(1) }
    if (liveTintProvider != null) {
        lastLiveTintProviderRef[0] = liveTintProvider
    }
    val pressScale by animateFloatAsState(
        targetValue = when {
            isScrubHighlighted -> 1.08f
            pressed && scaleOnPress -> 0.86f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "unifiedPillBtnScale",
    )

    @Composable
    fun DrawTintedPillIcon(targetIcon: ImageVector) {
        val activeLiveProvider = liveTintProvider ?: lastLiveTintProviderRef[0]
        if (activeLiveProvider == null) {
            Icon(
                imageVector = targetIcon,
                contentDescription = contentDescription,
                tint = animatedTintState.value,
                modifier = Modifier.size(20.dp),
            )
        } else {
            val painter = rememberVectorPainter(image = targetIcon)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .semantics {
                        this.contentDescription = contentDescription
                        this.role = Role.Image
                    }
                    .drawBehind {
                        val staticFrac = useStaticTintFracState.value.coerceIn(0f, 1f)
                        val resolvedTint = when {
                            staticFrac >= 0.999f -> animatedTintState.value
                            staticFrac <= 0.001f -> activeLiveProvider()
                            else -> lerpColor(activeLiveProvider(), animatedTintState.value, staticFrac)
                        }
                        with(painter) {
                            draw(size = size, colorFilter = ColorFilter.tint(resolvedTint))
                        }
                    },
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(CircleShape)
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
                DrawTintedPillIcon(targetIcon)
            }
        } else {
            DrawTintedPillIcon(icon)
        }
    }
}
