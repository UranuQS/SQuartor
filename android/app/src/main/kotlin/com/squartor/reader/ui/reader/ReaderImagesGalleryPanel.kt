package com.squartor.reader.ui.reader

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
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
) {
    var bitmap by remember(item.imageSrc) { mutableStateOf(ReaderGalleryThumbCache.get(item.imageSrc)) }
    var aspect by remember(item.imageSrc) {
        mutableStateOf(ReaderGalleryThumbCache.getAspect(item.imageSrc) ?: 0.72f)
    }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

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

    val cardShape = RoundedCornerShape(18.dp)
    val placeholderBg = if (glass.dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(placeholderBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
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
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = item.altText.ifBlank { item.chapterTitle },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Collections,
                    contentDescription = null,
                    tint = glass.subtle.copy(alpha = 0.5f),
                    modifier = Modifier.size(24.dp),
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
