package com.squartor.reader.ui.reader

import com.squartor.reader.ui.icons.SquartorIcons
import android.graphics.BitmapFactory
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.isRobolectricRuntime
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LocalGlassSurfaceDark
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class GalleryFilterTab(val label: String) {
    All("全部"),
    ColorPages("彩页"),
    Illustrations("插图"),
}

internal object ReaderGalleryThumbCache {
    // Byte-budgeted 32 MB LRU (replaces unbounded 96-entry count cap that could pin full-res
    // bitmaps inherited from ReaderImageCache).
    private const val MAX_CACHE_KB = 32 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }
    private val aspectCache = object : LruCache<String, Float>(256) {}

    fun get(src: String): ImageBitmap? = cache.get(src)
    fun getAspect(src: String): Float? = aspectCache.get(src)
    fun cachedKb(): Int = cache.size()

    internal fun put(src: String, bmp: ImageBitmap) {
        cache.put(src, bmp)
    }

    fun trimMemory(level: Int) {
        if (level < 10) return
        when {
            level >= 40 -> cache.evictAll()
            level >= 20 -> cache.trimToSize(8 * 1024)
            level >= 15 -> cache.trimToSize(8 * 1024)
            else -> cache.trimToSize(16 * 1024)
        }
    }

    suspend fun load(src: String): ImageBitmap? {
        cache.get(src)?.let { return it }
        ReaderImageCache.getBitmap(src)?.let { existing ->
            if (existing.width > 0 && existing.height > 0) {
                aspectCache.put(src, (existing.width.toFloat() / existing.height.toFloat()).coerceIn(0.45f, 1.85f))
            }
            cache.put(src, existing)
            return existing
        }
        return withContext(Dispatchers.IO) {
            if (src.startsWith("sq-pdf-thumb://", ignoreCase = true) ||
                src.startsWith("sq-pdf://", ignoreCase = true)
            ) {
                val pdfBmp = com.squartor.reader.data.PdfStreamEngine.renderThumbForUri(src, targetWidthPx = 360)
                if (pdfBmp != null) {
                    if (pdfBmp.width > 0 && pdfBmp.height > 0) {
                        aspectCache.put(src, (pdfBmp.width.toFloat() / pdfBmp.height.toFloat()).coerceIn(0.45f, 1.85f))
                    }
                    cache.put(src, pdfBmp)
                }
                return@withContext pdfBmp
            }
            val bytes = ReaderImageCache.getBytes(src) ?: when {
                src.startsWith("sq-epub://", ignoreCase = true) -> EpubStreamEngine.readEpubImageBytes(src)
                src.startsWith("sq-cbz://", ignoreCase = true) -> com.squartor.reader.data.CbzStreamEngine.readCbzImageBytes(src)
                src.startsWith("sq-webcomic://", ignoreCase = true) -> com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBytes(src)
                src.startsWith("sq-webnovel-img://", ignoreCase = true) -> com.squartor.reader.novel.WebNovelStreamEngine.resolveCachedIllustrationFile(src)?.readBytes()
                src.startsWith("sq-mobi://", ignoreCase = true) -> com.squartor.reader.data.MobiStreamEngine.readMobiImageBytes(src)
                src.startsWith("data:image", ignoreCase = true) -> {
                    val comma = src.indexOf(',')
                    if (comma > 0) runCatching { Base64.decode(src.substring(comma + 1), Base64.DEFAULT) }.getOrNull() else null
                }
                src.startsWith("file://", ignoreCase = true) -> {
                    File(src.removePrefix("file://")).takeIf { it.exists() }?.readBytes()
                }
                else -> {
                    File(src).takeIf { it.exists() }?.readBytes() ?: EpubStreamEngine.readEpubImageBytes(src)
                }
            }
            if (bytes == null || bytes.isEmpty()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val aspect = (bounds.outWidth.toFloat() / bounds.outHeight.toFloat()).coerceIn(0.45f, 1.85f)
                aspectCache.put(src, aspect)
                NativeStaticLayoutPager.recordImageDimensions(src, bounds.outWidth, bounds.outHeight)
                val targetMax = 640
                while (bounds.outWidth / sampleSize > targetMax || bounds.outHeight / sampleSize > targetMax) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?.toHardwareBitmapOrSelf(recycleOriginal = true)
                ?.asImageBitmap()
            if (bmp != null) {
                cache.put(src, bmp)
            }
            bmp
        }
    }
}

@Composable
internal fun ReaderImagesGallerySheet(
    images: List<BookImageItem>,
    isLoading: Boolean,
    palette: AppPalette,
    readerPalette: ReaderPalette,
    style: ReadingStyle,
    backdrop: GlassSceneBackdrop?,
    isInteractive: Boolean = true,
    hiddenImageSrc: String? = null,
    onOpenImage: (BookImageItem, Int, Rect?) -> Unit,
    onJumpToImageLocation: (BookImageItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette, style.readerOverlayOpacity) {
        ReaderGlassColors.from(palette, readerPalette, style.readerOverlayOpacity)
    }
    val selectedAccent = remember(glass.dark, palette.primary) {
        resolveReaderCrispAccent(palette, glass.dark)
    }
    var activeFilter by remember { mutableStateOf(GalleryFilterTab.All) }
    val gridState = rememberLazyStaggeredGridState()
    val sheetShape = RoundedCornerShape(28.dp)

    val hasColorPages = remember(images) { images.any { it.isColorPage } }
    val filteredEntries = remember(images, activeFilter) {
        images.mapIndexedNotNull { origIdx, item ->
            val match = when (activeFilter) {
                GalleryFilterTab.All -> true
                GalleryFilterTab.ColorPages -> item.isColorPage
                GalleryFilterTab.Illustrations -> !item.isColorPage
            }
            if (match) origIdx to item else null
        }
    }

    Box(
        modifier = modifier
            .then(
                if (backdrop != null) {
                    Modifier.ios27GlassSurface(
                        shape = sheetShape,
                        palette = palette,
                        style = style,
                        variant = Ios27GlassVariant.ReaderSheet,
                        backdrop = backdrop,
                        tintOverride = glass.panelSurface,
                        isInteractive = false,
                        state = null,
                        showContrastBorder = false,
                        darkPaperOverride = glass.dark,
                        showFingerHighlight = false,
                    )
                } else {
                    Modifier
                },
            )
            .clip(sheetShape),
    ) {
        CompositionLocalProvider(
            LocalVitroBackdrop provides null,
            LocalKyantBackdrop provides null,
            LocalGlassSurfaceDark provides glass.dark,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Content: Full-bleed under floating header + filter row so ScrollEdgeTokens fades cards
                // cleanly BEHIND the floating header instead of leaving a faded void below the filter chips.
                val topClearanceDp = if (images.isNotEmpty()) 106.dp else 64.dp
                when {
                    isLoading && images.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                LiquidGlassActivityIndicator(
                                    color = selectedAccent,
                                    modifier = Modifier.size(26.dp),
                                )
                                Text(
                                    text = "正在整理书内插图",
                                    color = glass.muted,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    filteredEntries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 24.dp, end = 24.dp, top = topClearanceDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = SquartorIcons.Collections,
                                    contentDescription = null,
                                    tint = glass.muted.copy(alpha = 0.6f),
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = if (images.isEmpty()) "本书暂未收录插图" else "当前分类暂无插图",
                                    color = glass.muted,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    else -> {
                        val isSheetRobolectric = remember { isRobolectricRuntime() }
                        val pendingThumbLoadCount = remember { mutableIntStateOf(0) }
                        val sharedShimmerPhaseState = if (isInteractive && !isSheetRobolectric && pendingThumbLoadCount.intValue > 0) {
                            val inf = rememberInfiniteTransition(label = "gallerySharedThumbShimmer")
                            inf.animateFloat(
                                initialValue = -0.5f,
                                targetValue = 1.5f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 1280, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart,
                                ),
                                label = "gallerySharedThumbShimmerPhase",
                            )
                        } else {
                            null
                        }
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            state = gridState,
                            flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topClearanceDp, bottom = 22.dp),
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                            verticalItemSpacing = 11.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdgeVeil(
                                    spec = if (images.isNotEmpty()) ScrollEdgeTokens.SettingsSheet else ScrollEdgeTokens.TocSheet,
                                    enableTop = gridState.canScrollBackward,
                                    enableBottom = gridState.canScrollForward,
                                    enabled = true,
                                ),
                        ) {
                            items(
                                items = filteredEntries,
                                key = { (_, item) -> "${item.chapterIndex}_${item.index}_${item.imageSrc}" },
                            ) { (origIndex, item) ->
                                GalleryWaterfallCard(
                                    item = item,
                                    glass = glass,
                                    isHidden = hiddenImageSrc != null && hiddenImageSrc == item.imageSrc,
                                    sharedShimmerPhaseState = sharedShimmerPhaseState,
                                    onPendingShimmerChanged = { loadingNow ->
                                        pendingThumbLoadCount.intValue =
                                            (pendingThumbLoadCount.intValue + if (loadingNow) 1 else -1).coerceAtLeast(0)
                                    },
                                    onOpen = { rect -> onOpenImage(item, origIndex, rect) },
                                    onJump = { onJumpToImageLocation(item) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                        placementSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                    ),
                                )
                            }
                        }
                    }
                }

                // Floating header + filter chips overlay at top (aligned with ReaderTocPanel / BookInfoPanel)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "书内插图",
                                    color = glass.text,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (images.isNotEmpty()) {
                                    Text(
                                        text = "${filteredEntries.size}",
                                        color = selectedAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, fontFeatureSettings = "tnum"),
                                    )
                                    if (isLoading) {
                                        LiquidGlassActivityIndicator(
                                            color = selectedAccent,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "扫描中",
                                            color = glass.muted,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .glassPressable(
                                    onClick = onClose,
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = "关闭插图画廊",
                                )
                                .clip(CircleShape)
                                .background(glass.solidOrb),
                        ) {
                            Icon(
                                imageVector = SquartorIcons.Close,
                                contentDescription = null,
                                tint = glass.text,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Segmented filter: 全部 | 彩页 | 插图
                    if (images.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                        ) {
                            val tabs = if (hasColorPages) {
                                listOf(GalleryFilterTab.All, GalleryFilterTab.ColorPages, GalleryFilterTab.Illustrations)
                            } else {
                                listOf(GalleryFilterTab.All, GalleryFilterTab.Illustrations)
                            }
                            tabs.forEach { tab ->
                                val selected = activeFilter == tab
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(32.dp)
                                        .glassPressable(
                                            onClick = { activeFilter = tab },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            haptic = HapticFeedbackType.TextHandleMove,
                                            isDarkSurface = glass.dark,
                                        )
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) glass.solidSelectedFill else glass.solidCard,
                                        )
                                        .padding(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = if (selected) glass.solidSelectedInk else glass.muted,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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

@Composable
private fun GalleryWaterfallCard(
    item: BookImageItem,
    glass: ReaderGlassColors,
    isHidden: Boolean = false,
    sharedShimmerPhaseState: State<Float>?,
    onPendingShimmerChanged: (Boolean) -> Unit,
    onOpen: (Rect?) -> Unit,
    onJump: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialCached = remember(item.imageSrc) { ReaderGalleryThumbCache.get(item.imageSrc) }
    var bitmap by remember(item.imageSrc) { mutableStateOf(initialCached) }
    var loadCompleted by remember(item.imageSrc) { mutableStateOf(initialCached != null) }
    val needsShimmer = bitmap == null && !loadCompleted
    DisposableEffect(needsShimmer) {
        if (needsShimmer) {
            onPendingShimmerChanged(true)
        }
        onDispose {
            if (needsShimmer) {
                onPendingShimmerChanged(false)
            }
        }
    }
    var aspect by remember(item.imageSrc) {
        mutableStateOf(ReaderGalleryThumbCache.getAspect(item.imageSrc) ?: 0.72f)
    }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val revealProgress = remember(item.imageSrc) { Animatable(if (initialCached != null) 1f else 0f) }

    LaunchedEffect(item.imageSrc) {
        if (bitmap == null) {
            try {
                val loaded = ReaderGalleryThumbCache.load(item.imageSrc)
                if (loaded != null) {
                    bitmap = loaded
                    if (loaded.width > 0 && loaded.height > 0) {
                        aspect = (loaded.width.toFloat() / loaded.height.toFloat()).coerceIn(0.45f, 1.85f)
                    }
                }
            } finally {
                loadCompleted = true
            }
        }
    }
    LaunchedEffect(item.imageSrc, bitmap != null) {
        if (bitmap != null && revealProgress.value < 0.999f) {
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
        }
    }
    val smoothAspect by animateFloatAsState(
        targetValue = aspect,
        animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f),
        label = "galleryCardAspect",
    )

    val cardShape = RoundedCornerShape(18.dp)
    val placeholderBg = if (glass.dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val shimmerHi = if (glass.dark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.68f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(placeholderBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(smoothAspect)
                .onGloballyPositioned { coords = it }
                .glassPressable(
                    onClick = {
                        val rect = coords?.takeIf { it.isAttached }?.boundsInRoot()
                        onOpen(rect)
                    },
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    tier = GlassPressTier.Row,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = glass.dark,
                    contentDescription = item.altText.ifBlank { item.chapterTitle },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val img = bitmap
            if (!isHidden && (img == null || revealProgress.value < 0.999f)) {
                val shimmerPhaseState = if (needsShimmer) sharedShimmerPhaseState else null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val shimmerPhase = shimmerPhaseState?.value ?: Float.NaN
                            if (!shimmerPhase.isNaN()) {
                                val w = size.width.coerceAtLeast(1f)
                                val sx = w * shimmerPhase - w * 0.5f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        listOf(Color.Transparent, shimmerHi, Color.Transparent),
                                        start = Offset(sx, 0f),
                                        end = Offset(sx + w, size.height),
                                    ),
                                )
                            }
                        },
                ) {
                    Icon(
                        imageVector = SquartorIcons.Collections,
                        contentDescription = null,
                        tint = glass.subtle.copy(alpha = 0.45f * (1f - revealProgress.value).coerceIn(0f, 1f)),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = item.altText.ifBlank { item.chapterTitle },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = revealProgress.value.coerceIn(0f, 1f)
                            alpha = if (isHidden) 0f else t
                            val s = 0.97f + 0.03f * t
                            scaleX = s
                            scaleY = s
                        },
                )
            }

            if (item.isColorPage && !isHidden) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.46f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "彩页",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Bottom subtle legibility gradient
            if (!isHidden) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(32.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f)),
                            ),
                        ),
                )
            }
        }

        // Bottom caption + Jump-to-text quick pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        ) {
            Text(
                text = item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" },
                color = glass.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .weight(1f)
                    .horizontalRightEdgeFadeMask(),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .glassPressable(
                        onClick = onJump,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                        contentDescription = "跳至原文",
                    )
                    .clip(CircleShape)
                    .background(
                        if (glass.dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                    )
                    .padding(start = 7.dp, top = 3.dp, end = 4.dp, bottom = 3.dp),
            ) {
                Text(
                    text = "原文",
                    color = glass.text,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = SquartorIcons.ChevronRight,
                    contentDescription = null,
                    tint = glass.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

private data class ReaderWebComicChapterItem(
    val index: Int,
    val title: String,
)

private data class ReaderWebComicChapterGroup(
    val id: String,
    val label: String,
    val chapters: List<ReaderWebComicChapterItem>,
)

private val READER_VOLUME_CHAPTER_REGEX = Regex(
    """(第?\s*\d+\s*卷|卷\s*\d+|vol\.?\s*\d+|volume\s*\d+|单行本|單行本|全一册|全一冊|番外卷)""",
    RegexOption.IGNORE_CASE,
)

private fun partitionReaderWebComicChapters(
    chapters: List<com.squartor.reader.model.ReaderChapter>,
): List<ReaderWebComicChapterGroup> {
    if (chapters.isEmpty()) return emptyList()
    val all = chapters.mapIndexed { idx, ch ->
        ReaderWebComicChapterItem(index = idx, title = ch.title.ifBlank { "第 ${idx + 1} 话" })
    }
    val volumes = all.filter { READER_VOLUME_CHAPTER_REGEX.containsMatchIn(it.title.trim()) }
    val episodes = all.filterNot { READER_VOLUME_CHAPTER_REGEX.containsMatchIn(it.title.trim()) }
    if (volumes.isNotEmpty() && episodes.isNotEmpty()) {
        return listOf(
            ReaderWebComicChapterGroup(id = "volumes", label = "单行本 · ${volumes.size}", chapters = volumes),
            ReaderWebComicChapterGroup(id = "episodes", label = "连载话 · ${episodes.size}", chapters = episodes),
        )
    }
    return listOf(ReaderWebComicChapterGroup(id = "all", label = "全部", chapters = all))
}

private fun compactReaderChapterEndpoint(title: String, fallbackIndex: Int): String {
    val clean = title.trim()
        .replace(Regex("""^(第\s*)"""), "")
        .replace(Regex("""\s*(话|話|章|回)$"""), "")
        .trim()
    if (clean.isEmpty()) return "${fallbackIndex + 1}"
    val firstToken = clean.split(Regex("""[\s:：\-—/]+""")).firstOrNull { it.isNotBlank() } ?: clean
    return if (firstToken.length <= 6) firstToken else firstToken.take(5) + "…"
}

/**
 * Online Comic Chapter Directory body embedded inside the bottom-left TOC sheet (`ReaderTocFloatingPanel`)
 * so manga mode matches novel mode 1:1 (bottom-left = Chapters/TOC + Annotations, top-right middle = Page Gallery).
 * Features Scheme 2A smart `单行本` / `连载话` auto-grouping, real-title 50-item range tabs, and active-chapter focus.
 */
@Composable
internal fun ReaderWebComicChaptersDirectoryBody(
    bookTitle: String,
    chapters: List<com.squartor.reader.model.ReaderChapter>,
    currentChapterIndex: Int,
    reverseOrder: Boolean,
    isInteractive: Boolean,
    glass: ReaderGlassColors,
    accent: Color,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipBg = glass.solidCard

    val groups = remember(chapters) { partitionReaderWebComicChapters(chapters) }
    val initialGroupIndex = remember(groups, currentChapterIndex) {
        groups.indexOfFirst { g -> g.chapters.any { it.index == currentChapterIndex } }.coerceAtLeast(0)
    }
    var selectedGroupIdx by remember(bookTitle, groups.size) { mutableIntStateOf(initialGroupIndex) }

    val safeGroupIdx = selectedGroupIdx.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val activeGroupChapters = remember(groups, safeGroupIdx, reverseOrder) {
        val base = groups.getOrNull(safeGroupIdx)?.chapters.orEmpty()
        if (reverseOrder) base.asReversed() else base
    }
    val chunkSize = 50
    val chunks = remember(activeGroupChapters) {
        if (activeGroupChapters.isEmpty()) emptyList() else activeGroupChapters.chunked(chunkSize)
    }
    val initialChunkIdx = remember(chunks, currentChapterIndex) {
        chunks.indexOfFirst { chunk -> chunk.any { it.index == currentChapterIndex } }.coerceAtLeast(0)
    }
    var selectedChunkIdx by remember(safeGroupIdx, reverseOrder, chunks.size) {
        mutableIntStateOf(initialChunkIdx)
    }
    val safeChunkIdx = selectedChunkIdx.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
    val visibleChapters = chunks.getOrNull(safeChunkIdx).orEmpty()
    val gridState = rememberLazyGridState()

    LaunchedEffect(isInteractive, safeGroupIdx, safeChunkIdx, currentChapterIndex) {
        val pos = visibleChapters.indexOfFirst { it.index == currentChapterIndex }
        if (pos >= 0) {
            // Keep rows 1–2 pinned cleanly at index 0 (zero mid-row scroll or top blur on opening);
            // for deeper chapters, align to the start of the preceding 3-column row.
            val targetIdx = if (pos < 6) 0 else ((pos / 3 - 1) * 3).coerceAtLeast(0)
            gridState.scrollToItem(targetIdx)
        }
    }

    val hasSubHeaders = groups.size > 1 || chunks.size > 1
    // Full-bleed Box + floating subheaders (matching `书内插图` & DESIGN.md §4.2/§5):
    // ScrollEdgeTokens.TocSheet fades scrolling chapter pills cleanly BEHIND the floating top bar
    // and group/range headers instead of leaving a dark mid-air blur band below the filter strip.
    val topClearanceDp = if (!hasSubHeaders) {
        62.dp
    } else {
        59.dp +
            (if (groups.size > 1) 42.dp else 0.dp) +
            (if (chunks.size > 1) 36.dp else 0.dp) +
            6.dp
    }
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        // 3-column chapter pill grid (full-bleed under floating top bar + subheaders)
        AnimatedContent(
            targetState = Triple(safeGroupIdx, safeChunkIdx, reverseOrder),
            transitionSpec = {
                val forward = if (targetState.first != initialState.first) {
                    targetState.first >= initialState.first
                } else {
                    targetState.second >= initialState.second
                }
                val dir = if (forward) 1 else -1
                (slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                    initialOffsetX = { fullWidth -> dir * (fullWidth / 7) },
                ) + fadeIn(tween(180, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(140, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -dir * (fullWidth / 7) },
                        ) + fadeOut(tween(120)),
                    )
            },
            label = "readerTocChunkContent",
            modifier = Modifier.fillMaxSize(),
        ) { (tGroup, tChunk, tRev) ->
            val targetBase = groups.getOrNull(tGroup)?.chapters.orEmpty()
            val targetOrdered = if (tRev) targetBase.asReversed() else targetBase
            val targetChunks = if (targetOrdered.isEmpty()) emptyList() else targetOrdered.chunked(chunkSize)
            val targetChapters = targetChunks.getOrNull(tChunk.coerceIn(0, (targetChunks.size - 1).coerceAtLeast(0))).orEmpty()
            val chunkGridState = if (tGroup == safeGroupIdx && tChunk == safeChunkIdx && tRev == reverseOrder) {
                gridState
            } else {
                rememberLazyGridState()
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = chunkGridState,
                userScrollEnabled = isInteractive,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = topClearanceDp,
                    bottom = 16.dp,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.TocSheet,
                        topFadeEndOverride = if (hasSubHeaders) topClearanceDp else 64.dp,
                        enableTop = chunkGridState.canScrollBackward,
                        enableBottom = chunkGridState.canScrollForward,
                        enabled = true,
                    ),
            ) {
                items(items = targetChapters, key = { it.index }) { ch ->
                    val isCurrent = ch.index == currentChapterIndex
                    val pillShape = RoundedCornerShape(12.dp)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .glassPressable(
                                onClick = { onSelectChapter(ch.index) },
                                shape = pillShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .clip(pillShape)
                            .background(
                                if (isCurrent) {
                                    glass.solidSelectedFill
                                } else {
                                    chipBg
                                },
                            )
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = ch.title,
                            color = if (isCurrent) glass.solidSelectedInk else glass.text,
                            fontSize = 12.5.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (hasSubHeaders) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(top = 59.dp),
            ) {
                // Scheme 2A Smart Group Pills (`单行本 · N` / `连载话 · M`) when mixed
                if (groups.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        groups.forEachIndexed { gIdx, group ->
                            androidx.compose.runtime.key(group.id) {
                                val selected = gIdx == safeGroupIdx
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) glass.solidSelectedFill else chipBg,
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    label = "readerTocGroupBg",
                                )
                                val pillText by animateColorAsState(
                                    targetValue = if (selected) glass.solidSelectedInk else glass.text.copy(alpha = 0.84f),
                                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    label = "readerTocGroupText",
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(34.dp)
                                        .glassPressable(
                                            onClick = {
                                                if (selectedGroupIdx != gIdx) {
                                                    selectedGroupIdx = gIdx
                                                    selectedChunkIdx = 0
                                                }
                                            },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            enabled = isInteractive,
                                            haptic = HapticFeedbackType.TextHandleMove,
                                            isDarkSurface = glass.dark,
                                        )
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .padding(horizontal = 15.dp),
                                ) {
                                    Text(
                                        text = group.label,
                                        color = pillText,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Real-title 50-item range strip (`01–49`, `50–98`, ...) with spring-gliding shared underline indicator!
                val haptics = LocalHapticFeedback.current
                if (chunks.size > 1) {
                    val rangeScrollState = rememberScrollState()
                    val rangeTabBounds = remember(safeGroupIdx, chunks.size, reverseOrder) {
                        mutableStateMapOf<Int, Pair<Float, Float>>()
                    }
                    val indLeftAnim = remember(bookTitle, safeGroupIdx, reverseOrder) { Animatable(0f) }
                    val indWidthAnim = remember(bookTitle, safeGroupIdx, reverseOrder) { Animatable(0f) }
                    var indInitialized by remember(bookTitle, safeGroupIdx, reverseOrder) { mutableStateOf(false) }

                    LaunchedEffect(safeChunkIdx, safeGroupIdx, chunks.size, reverseOrder) {
                        snapshotFlow { rangeTabBounds[safeChunkIdx] }.collectLatest { bounds ->
                            if (bounds == null || bounds.second <= 0f) return@collectLatest
                            val (targetLeft, targetW) = bounds
                            val barW = (targetW * 0.56f).coerceIn(18f, targetW)
                            val barLeft = targetLeft + (targetW - barW) * 0.5f
                            if (!indInitialized) {
                                indLeftAnim.snapTo(barLeft)
                                indWidthAnim.snapTo(barW)
                                indInitialized = true
                            } else {
                                coroutineScope {
                                    launch {
                                        indLeftAnim.animateTo(
                                            targetValue = barLeft,
                                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                        )
                                    }
                                    launch {
                                        indWidthAnim.animateTo(
                                            targetValue = barW,
                                            animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
                                        )
                                    }
                                }
                            }
                            val viewport = rangeScrollState.viewportSize
                            if (viewport > 0) {
                                val centerTarget = (targetLeft + targetW * 0.5f - viewport * 0.5f)
                                    .roundToInt()
                                    .coerceIn(0, rangeScrollState.maxValue)
                                rangeScrollState.animateScrollTo(centerTarget)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rangeScrollState)
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .drawBehind {
                                if (indInitialized && indWidthAnim.value > 1f) {
                                    val hPx = 2.4.dp.toPx()
                                    val yPx = size.height - hPx
                                    drawRoundRect(
                                        color = accent,
                                        topLeft = Offset(indLeftAnim.value, yPx),
                                        size = Size(indWidthAnim.value, hPx),
                                        cornerRadius = CornerRadius(hPx * 0.5f, hPx * 0.5f),
                                    )
                                }
                            },
                    ) {
                        chunks.forEachIndexed { cIdx, chunk ->
                            val first = chunk.first()
                            val last = chunk.last()
                            val rangeLabel = "${compactReaderChapterEndpoint(first.title, first.index)}–${compactReaderChapterEndpoint(last.title, last.index)}"
                            val selected = cIdx == safeChunkIdx
                            val tabTextColor by animateColorAsState(
                                targetValue = if (selected) accent else glass.muted,
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                label = "readerTocRangeTextColor",
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .onPlaced { coords ->
                                        rangeTabBounds[cIdx] = coords.positionInParent().x to coords.size.width.toFloat()
                                    }
                                    .clickable(
                                        enabled = isInteractive,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        if (selectedChunkIdx != cIdx) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedChunkIdx = cIdx
                                        }
                                    }
                                    .padding(top = 2.dp, bottom = 7.dp),
                            ) {
                                Text(
                                    text = rangeLabel,
                                    color = tabTextColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Online Comic Current-Chapter Page Gallery mounted in the top-right fused capsule middle slot
 * (`ReaderOverlayState.ImagesGallery`), unified with Novel mode's `书内插图` gallery slot.
 */
@Composable
internal fun ReaderWebComicPageGridSheet(
    bookTitle: String,
    chapterTitle: String,
    pageImageSrcs: List<String>,
    currentPageIndex: Int,
    isInteractive: Boolean,
    palette: AppPalette,
    readerPalette: ReaderPalette,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette) {
        ReaderGlassColors.from(palette, readerPalette, 1f)
    }
    val selectedAccent = remember(palette.primary, glass.dark) {
        resolveReaderCrispAccent(palette, glass.dark)
    }
    val gridState = rememberLazyGridState()
    val tileShape = RoundedCornerShape(10.dp)

    LaunchedEffect(isInteractive, pageImageSrcs.size, currentPageIndex) {
        if (currentPageIndex in pageImageSrcs.indices) {
            gridState.scrollToItem((currentPageIndex - 2).coerceAtLeast(0))
        }
    }

    val topClearanceDp = 74.dp

    Box(modifier = modifier.fillMaxSize()) {
        // Content: Full-bleed under floating header so ScrollEdgeTokens.TocSheet (topFadeEnd = 74.dp)
        // fades scrolled cards cleanly BEHIND the floating header (1:1 unified with ReaderImagesGallerySheet).
        if (pageImageSrcs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topClearanceDp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiquidGlassActivityIndicator(
                        color = selectedAccent,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = "正在加载本话页面",
                        color = glass.muted,
                        fontSize = 13.sp,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                userScrollEnabled = isInteractive,
                flingBehavior = com.squartor.reader.ui.glass.rememberGlasmioFlingBehavior(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = topClearanceDp, bottom = 20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.TocSheet,
                        enableTop = gridState.canScrollBackward,
                        enableBottom = gridState.canScrollForward,
                        enabled = true,
                    ),
            ) {
                items(count = pageImageSrcs.size, key = { it }) { idx ->
                    val selected = idx == currentPageIndex
                    val src = pageImageSrcs[idx]
                    val thumbBmp by produceState<ImageBitmap?>(
                        initialValue = ReaderGalleryThumbCache.get(src),
                        src,
                    ) {
                        value = ReaderGalleryThumbCache.get(src) ?: ReaderGalleryThumbCache.load(src)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.69f)
                            .clip(tileShape)
                            .background(glass.solidCard)
                            .border(
                                width = if (selected) 2.dp else 0.6.dp,
                                color = if (selected) {
                                    selectedAccent
                                } else if (glass.dark) {
                                    Color.White.copy(alpha = 0.12f)
                                } else {
                                    Color.Black.copy(alpha = 0.08f)
                                },
                                shape = tileShape,
                            )
                            .glassPressable(
                                onClick = { onSelectPage(idx) },
                                shape = tileShape,
                                tier = GlassPressTier.Row,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                                contentDescription = "第 ${idx + 1} 页",
                            ),
                    ) {
                        val bmp = thumbBmp
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "第 ${idx + 1} 页",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "${idx + 1}",
                                color = glass.subtle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (selected) {
                                        selectedAccent.copy(alpha = 0.92f)
                                    } else {
                                        Color.Black.copy(alpha = 0.56f)
                                    },
                                )
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                style = TextStyle(
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
            }
            ReaderPanelGridFastScrollbar(
                gridState = gridState,
                totalCount = pageImageSrcs.size,
                columns = 2,
                palette = palette,
                glass = glass,
                enabled = isInteractive,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = topClearanceDp, bottom = 18.dp, end = 3.dp),
            )
        }

        // Floating header overlay (1:1 geometry with ReaderImagesGallerySheet)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "本话图览",
                    color = glass.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                val subtitlePrefix = chapterTitle.ifBlank { bookTitle.ifBlank { "在线漫画" } }
                Text(
                    text = if (pageImageSrcs.isNotEmpty()) "$subtitlePrefix · 共 ${pageImageSrcs.size} 页" else subtitlePrefix,
                    color = glass.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .glassPressable(
                        onClick = onClose,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        enabled = isInteractive,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                        contentDescription = "关闭本话图览",
                    )
                    .clip(CircleShape)
                    .background(glass.solidOrb),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "关闭",
                    tint = glass.text,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
