package com.squartor.reader.ui.reader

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.ios27LiftedInnerPillSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class GalleryFilterTab(val label: String) {
    All("全部"),
    ColorPages("彩页"),
    Illustrations("插图"),
}

internal object ReaderGalleryThumbCache {
    private val cache = object : LruCache<String, ImageBitmap>(96) {}
    private val aspectCache = object : LruCache<String, Float>(256) {}

    fun get(src: String): ImageBitmap? = cache.get(src)
    fun getAspect(src: String): Float? = aspectCache.get(src)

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
    backdrop: GlassBackdrop?,
    onOpenImage: (BookImageItem, Int, Rect?) -> Unit,
    onJumpToImageLocation: (BookImageItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette, style.readerOverlayOpacity) {
        ReaderGlassColors.from(palette, readerPalette, style.readerOverlayOpacity)
    }
    val selectedAccent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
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
            LocalGlassDarkTheme provides glass.dark,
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
                                CircularProgressIndicator(
                                    color = selectedAccent,
                                    strokeWidth = 2.4.dp,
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
                                    imageVector = Icons.Rounded.Collections,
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
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(2),
                            state = gridState,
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
                                    accent = selectedAccent,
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
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            color = selectedAccent,
                                            strokeWidth = 1.8.dp,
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
                                .clip(CircleShape)
                                .background(glass.pill)
                                .glassPressable(
                                    onClick = onClose,
                                    shape = CircleShape,
                                    tier = GlassPressTier.Orb,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                    contentDescription = "关闭插图画廊",
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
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
                                        .then(
                                            if (selected) {
                                                Modifier.ios27LiftedInnerPillSurface(
                                                    shape = CircleShape,
                                                    palette = palette,
                                                    style = style,
                                                    lifted = true,
                                                    shadowScale = 0.65f,
                                                )
                                            } else {
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(glass.pill)
                                            },
                                        )
                                        .glassPressable(
                                            onClick = { activeFilter = tab },
                                            shape = CircleShape,
                                            tier = GlassPressTier.CapsuleItem,
                                            haptic = HapticFeedbackType.TextHandleMove,
                                            isDarkSurface = glass.dark,
                                        )
                                        .padding(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = if (selected) selectedAccent else glass.muted,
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
    accent: Color,
    onOpen: (Rect?) -> Unit,
    onJump: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val powerSave = LocalPowerSaveMode.current
    val initialCached = remember(item.imageSrc) { ReaderGalleryThumbCache.get(item.imageSrc) }
    var bitmap by remember(item.imageSrc) { mutableStateOf(initialCached) }
    var aspect by remember(item.imageSrc) {
        mutableStateOf(ReaderGalleryThumbCache.getAspect(item.imageSrc) ?: 0.72f)
    }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val revealProgress = remember(item.imageSrc) { Animatable(if (initialCached != null) 1f else 0f) }

    LaunchedEffect(item.imageSrc) {
        if (bitmap == null) {
            val loaded = ReaderGalleryThumbCache.load(item.imageSrc)
            if (loaded != null) {
                bitmap = loaded
                if (loaded.width > 0 && loaded.height > 0) {
                    aspect = (loaded.width.toFloat() / loaded.height.toFloat()).coerceIn(0.45f, 1.85f)
                }
            }
        }
    }
    LaunchedEffect(item.imageSrc, bitmap != null, powerSave) {
        if (bitmap != null && revealProgress.value < 0.999f) {
            if (powerSave) {
                revealProgress.snapTo(1f)
            } else {
                revealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    val smoothAspect by animateFloatAsState(
        targetValue = aspect,
        animationSpec = if (powerSave) tween(0) else spring(dampingRatio = 0.90f, stiffness = 420f),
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
            if (img == null || revealProgress.value < 0.999f) {
                val shimmerPhase = if (!powerSave && img == null) {
                    val inf = rememberInfiniteTransition(label = "galleryThumbShimmer")
                    inf.animateFloat(
                        initialValue = -0.5f,
                        targetValue = 1.5f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1280, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "galleryThumbShimmerPhase",
                    ).value
                } else {
                    Float.NaN
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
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
                        imageVector = Icons.Rounded.Collections,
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
                            alpha = t
                            val s = 0.97f + 0.03f * t
                            scaleX = s
                            scaleY = s
                        },
                )
            }

            if (item.isColorPage) {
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
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (glass.dark) 0.18f else 0.11f))
                    .glassPressable(
                        onClick = onJump,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                        contentDescription = "跳至原文",
                    )
                    .padding(start = 7.dp, top = 3.dp, end = 4.dp, bottom = 3.dp),
            ) {
                Text(
                    text = "原文",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = accent,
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
 * Online Comic Chapter Directory sheet mounted in the top-right fused capsule slot (`ReaderOverlayState.ImagesGallery`),
 * featuring Scheme 2A smart `单行本` / `连载话` auto-grouping, real-title 50-item range tabs, `正序/倒序`,
 * and instant active-chapter focus so the bottom-left TOC stays dedicated to manga page thumbnails!
 */
@Composable
internal fun ReaderWebComicChaptersSheet(
    bookTitle: String,
    chapters: List<com.squartor.reader.model.ReaderChapter>,
    currentChapterIndex: Int,
    palette: AppPalette,
    readerPalette: ReaderPalette,
    onSelectChapter: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = remember(palette, readerPalette) {
        ReaderGlassColors.from(palette, readerPalette, 1f)
    }
    val accent = if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    val chipBg = if (glass.dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val rimColor = if (glass.dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    val groups = remember(chapters) { partitionReaderWebComicChapters(chapters) }
    val initialGroupIndex = remember(groups, currentChapterIndex) {
        groups.indexOfFirst { g -> g.chapters.any { it.index == currentChapterIndex } }.coerceAtLeast(0)
    }
    var selectedGroupIdx by remember(bookTitle, groups.size) { mutableIntStateOf(initialGroupIndex) }
    var reverseOrder by remember(bookTitle) { mutableStateOf(false) }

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

    LaunchedEffect(safeGroupIdx, safeChunkIdx, currentChapterIndex) {
        val pos = visibleChapters.indexOfFirst { it.index == currentChapterIndex }
        if (pos >= 0) {
            gridState.scrollToItem((pos - 3).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header row: Title + Count + Reverse pill + Close orb
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "章节目录",
                    color = glass.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = "${bookTitle.ifBlank { "在线漫画" }} · 共 ${chapters.size} 话",
                    color = glass.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(chipBg)
                    .glassPressable(
                        onClick = { reverseOrder = !reverseOrder },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 11.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    tint = glass.text,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (reverseOrder) "倒序" else "正序",
                    color = glass.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(chipBg)
                    .glassPressable(
                        onClick = onClose,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                        contentDescription = "关闭章节目录",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = glass.text,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        // Scheme 2A Smart Group Pills (`单行本 · N` / `连载话 · M`) when mixed
        val groupHaptics = LocalHapticFeedback.current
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
                            targetValue = if (selected) accent.copy(alpha = if (glass.dark) 0.22f else 0.14f) else chipBg,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "readerTocGroupBg",
                        )
                        val pillBorder by animateColorAsState(
                            targetValue = if (selected) accent.copy(alpha = 0.65f) else rimColor,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "readerTocGroupBorder",
                        )
                        val pillText by animateColorAsState(
                            targetValue = if (selected) accent else glass.text.copy(alpha = 0.84f),
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "readerTocGroupText",
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(
                                    width = 0.8.dp,
                                    color = pillBorder,
                                    shape = CircleShape,
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (selectedGroupIdx != gIdx) {
                                        groupHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedGroupIdx = gIdx
                                        selectedChunkIdx = 0
                                    }
                                }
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
        val powerSave = com.squartor.reader.ui.glass.LocalPowerSaveMode.current
        val haptics = LocalHapticFeedback.current
        if (chunks.size > 1) {
            val rangeScrollState = rememberScrollState()
            val rangeTabBounds = remember(safeGroupIdx, chunks.size, reverseOrder) {
                mutableStateMapOf<Int, Pair<Float, Float>>()
            }
            val indLeftAnim = remember(bookTitle, safeGroupIdx, reverseOrder) { Animatable(0f) }
            val indWidthAnim = remember(bookTitle, safeGroupIdx, reverseOrder) { Animatable(0f) }
            var indInitialized by remember(bookTitle, safeGroupIdx, reverseOrder) { mutableStateOf(false) }

            LaunchedEffect(safeChunkIdx, safeGroupIdx, chunks.size, reverseOrder, powerSave) {
                snapshotFlow { rangeTabBounds[safeChunkIdx] }.collectLatest { bounds ->
                    if (bounds == null || bounds.second <= 0f) return@collectLatest
                    val (targetLeft, targetW) = bounds
                    val barW = (targetW * 0.56f).coerceIn(18f, targetW)
                    val barLeft = targetLeft + (targetW - barW) * 0.5f
                    if (!indInitialized || powerSave) {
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

        // 3-column chapter pill grid with directional slide + crossfade on range/group switch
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
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdgeVeil(
                        spec = ScrollEdgeTokens.TocSheet,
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
                            .clip(pillShape)
                            .background(
                                if (isCurrent) {
                                    accent.copy(alpha = if (glass.dark) 0.24f else 0.14f)
                                } else {
                                    chipBg
                                },
                            )
                            .border(
                                width = if (isCurrent) 1.1.dp else 0.6.dp,
                                color = if (isCurrent) accent.copy(alpha = 0.72f) else rimColor,
                                shape = pillShape,
                            )
                            .glassPressable(
                                onClick = { onSelectChapter(ch.index) },
                                shape = pillShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = ch.title,
                            color = if (isCurrent) accent else glass.text,
                            fontSize = 12.5.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
