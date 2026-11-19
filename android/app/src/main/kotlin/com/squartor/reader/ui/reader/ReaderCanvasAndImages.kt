package com.squartor.reader.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.TextPaint
import android.util.Base64
import android.util.LruCache
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffectContainer
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object ReaderImageCache {
    private val bitmapCache = LruCache<String, ImageBitmap>(10)
    private val bytesCache = LruCache<String, ByteArray>(8)
    private val inFlightDecodes = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    fun getBitmap(src: String): ImageBitmap? = bitmapCache.get(src)
    fun putBitmap(src: String, bmp: ImageBitmap) {
        bitmapCache.put(src, bmp)
    }

    fun getBytes(src: String): ByteArray? = bytesCache.get(src)
    fun putBytes(src: String, bytes: ByteArray) {
        bytesCache.put(src, bytes)
    }

    fun getOrRegisterInFlight(
        src: String,
        candidate: CompletableDeferred<ImageBitmap?>,
    ): CompletableDeferred<ImageBitmap?>? = inFlightDecodes.putIfAbsent(src, candidate)

    fun finishInFlight(
        src: String,
        candidate: CompletableDeferred<ImageBitmap?>,
        result: ImageBitmap?,
    ) {
        inFlightDecodes.remove(src, candidate)
        if (!candidate.isCompleted) {
            candidate.complete(result)
        }
    }
}

@Composable
internal fun ReaderPageViewport(
    book: BookEntry,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    currentChapterIndex: Int,
    chapterCount: Int,
    composedPages: List<ComposedPage>,
    immersiveReady: Boolean,
    overlayState: ReaderOverlayState,
    pagerState: PagerState,
    pagerWindowState: PagerWindowState,
    scrollListState: LazyListState,
    scrollStreamItems: List<ScrollStreamItem>,
    density: Float,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    effectiveTopPadding: Dp,
    safeBottom: Dp,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit,
    hiddenImageSrc: String?,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
) {
            val pagesReady = composedPages.isNotEmpty()
            var showLoadingSpinner by remember(book.id, currentChapterIndex) { mutableStateOf(false) }
            LaunchedEffect(pagesReady, book.id, currentChapterIndex) {
                if (pagesReady) {
                    showLoadingSpinner = false
                } else {
                    delay(360L)
                    showLoadingSpinner = true
                }
            }
            val initiallyReady = remember(book.id) { pagesReady }
            val contentRevealAlphaState = remember(book.id) {
                Animatable(if (initiallyReady) 1f else 0f)
            }
            LaunchedEffect(pagesReady) {
                if (pagesReady && contentRevealAlphaState.value < 0.999f) {
                    contentRevealAlphaState.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
                    )
                } else if (!pagesReady && contentRevealAlphaState.value != 0f) {
                    contentRevealAlphaState.snapTo(0f)
                }
            }
            val contentRevealAlpha = contentRevealAlphaState.value

            if (!pagesReady) {
                if (showLoadingSpinner) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = readerPaper.text.copy(alpha = 0.7f), strokeWidth = 2.4.dp)
                    }
                }
            } else {
                var neighborPrewarmReady by remember(book.id) { mutableStateOf(false) }
                LaunchedEffect(book.id, immersiveReady) {
                    if (!neighborPrewarmReady) {
                        delay(if (immersiveReady) 120L else 280L)
                        neighborPrewarmReady = true
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (contentRevealAlpha < 0.999f) {
                                Modifier.graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    alpha = contentRevealAlpha
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                if (style.readingFlow.isPaged) {
                val isDarkPaper = readerPaper.background.luminance() < 0.5f
                val coverShadowBrush = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.26f),
                            Color.Black.copy(alpha = 0.09f),
                            Color.Transparent,
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                val slideSeamBrush = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.10f),
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                val curlUnderShadowBrush = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.34f),
                            Color.Black.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                val curlFrontShadowBrush = remember {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.16f),
                        ),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                val curlBackfaceBrush = remember(isDarkPaper) {
                    val highlightColor = if (isDarkPaper) {
                        Color.White.copy(alpha = 0.10f)
                    } else {
                        Color.White.copy(alpha = 0.52f)
                    }
                    Brush.horizontalGradient(
                        0.0f to Color.Black.copy(alpha = 0.18f),
                        0.28f to highlightColor,
                        0.72f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.22f),
                        startX = 0f,
                        endX = 1f,
                    )
                }
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = if (neighborPrewarmReady) 1 else 0,
                    userScrollEnabled = overlayState == ReaderOverlayState.None,
                    modifier = Modifier.fillMaxSize(),
                ) { windowIdx ->
                    val slot = pagerWindowState.slots.getOrNull(windowIdx)
                    val page = slot?.page
                    // 将翻页偏移读取完全推迟至 graphicsLayer / drawWithContent 阶段，翻页全程零重组、零画刷分配
                    val staticPageZ = (10000 - windowIdx).toFloat()

                    val pageTurnModifier = when (style.readingFlow) {
                        ReadingFlowMode.cover -> {
                            Modifier
                                .zIndex(staticPageZ)
                                .graphicsLayer {
                                    val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                        .coerceIn(-1f, 1f)
                                    // Pure translation avoids fractional scale changes on vector text layers,
                                    // eliminating per-frame glyph atlas re-rasterization while preserving cover depth shadow.
                                    translationX = if (pageOffset < 0f) pageOffset * size.width else 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                }
                                .background(readerPaper.background)
                        }

                        ReadingFlowMode.slide -> Modifier.background(readerPaper.background)

                        ReadingFlowMode.curl -> {
                            Modifier
                                .zIndex(staticPageZ)
                                .graphicsLayer {
                                    val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                        .coerceIn(-1f, 1f)
                                    translationX = pageOffset * size.width
                                }
                                .drawWithContent {
                                    val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                        .coerceIn(-1f, 1f)
                                    if (pageOffset <= 0.002f) {
                                        drawRect(color = readerPaper.background)
                                        drawContent()
                                    } else if (pageOffset < 0.998f) {
                                        val p = pageOffset.coerceIn(0f, 1f)
                                        val sinP = sin(p * PI).toFloat()
                                        val foldX = (size.width * (1f - p)).coerceIn(0f, size.width)
                                        val curlWidth = (size.width * 0.25f * sinP)
                                            .coerceAtLeast(18f * density)
                                            .coerceAtMost(foldX)
                                        val backLeft = (foldX - curlWidth).coerceAtLeast(0f)

                                        if (foldX > 0.5f) {
                                            clipRect(left = 0f, top = 0f, right = foldX, bottom = size.height) {
                                                drawRect(color = readerPaper.background)
                                                this@drawWithContent.drawContent()
                                            }
                                        }

                                        val underShadowW = (46f * density * sinP).coerceAtLeast(14f * density)
                                        val shadowRight = (foldX + underShadowW).coerceAtMost(size.width)
                                        if (shadowRight > foldX) {
                                            val underRatio = ((shadowRight - foldX) / underShadowW).coerceIn(0f, 1f)
                                            withTransform({
                                                translate(left = foldX, top = 0f)
                                                scale(scaleX = underShadowW, scaleY = 1f, pivot = Offset.Zero)
                                            }) {
                                                drawRect(
                                                    brush = curlUnderShadowBrush,
                                                    topLeft = Offset.Zero,
                                                    size = Size(underRatio, size.height),
                                                    alpha = (1f - p * 0.35f).coerceIn(0f, 1f),
                                                )
                                            }
                                        }

                                        val frontShadowW = (24f * density * sinP).coerceAtLeast(8f * density)
                                        val frontShadowLeft = (backLeft - frontShadowW).coerceAtLeast(0f)
                                        if (backLeft > frontShadowLeft) {
                                            val frontRatio = ((backLeft - frontShadowLeft) / frontShadowW).coerceIn(0f, 1f)
                                            withTransform({
                                                translate(left = frontShadowLeft, top = 0f)
                                                scale(scaleX = frontShadowW, scaleY = 1f, pivot = Offset.Zero)
                                            }) {
                                                drawRect(
                                                    brush = curlFrontShadowBrush,
                                                    topLeft = Offset.Zero,
                                                    size = Size(frontRatio, size.height),
                                                    alpha = sinP.coerceIn(0f, 1f),
                                                )
                                            }
                                        }

                                        if (foldX > backLeft + 1f) {
                                            clipRect(left = backLeft, top = 0f, right = foldX, bottom = size.height) {
                                                drawRect(color = readerPaper.background)
                                                scale(
                                                    scaleX = -1f,
                                                    scaleY = 1f,
                                                    pivot = Offset((backLeft + foldX) * 0.5f, size.height * 0.5f),
                                                ) {
                                                    this@drawWithContent.drawContent()
                                                }
                                                drawRect(
                                                    color = readerPaper.background.copy(alpha = 0.86f),
                                                )
                                                val span = (foldX - backLeft).coerceAtLeast(1f)
                                                withTransform({
                                                    translate(left = backLeft, top = 0f)
                                                    scale(scaleX = span, scaleY = 1f, pivot = Offset.Zero)
                                                }) {
                                                    drawRect(
                                                        brush = curlBackfaceBrush,
                                                        topLeft = Offset.Zero,
                                                        size = Size(1f, size.height),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                        }

                        ReadingFlowMode.scroll -> Modifier.background(readerPaper.background)
                    }

                    val pageOverlayModifier = when (style.readingFlow) {
                        ReadingFlowMode.cover -> Modifier.drawBehind {
                            val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            if (pageOffset < -0.002f && pageOffset > -0.998f) {
                                val turnProgress = (1f + pageOffset).coerceIn(0f, 1f)
                                val upperRightX = (size.width * (-pageOffset)).coerceIn(0f, size.width)
                                drawRect(
                                    color = Color.Black.copy(alpha = 0.13f * (-pageOffset)),
                                )
                                val shadowW = (34f * density).coerceAtLeast(16f)
                                val shadowEnd = (upperRightX + shadowW).coerceAtMost(size.width)
                                if (shadowEnd > upperRightX) {
                                    val fadeFactor = (1f - turnProgress * 0.25f).coerceIn(0.2f, 1f)
                                    val visibleRatio = ((shadowEnd - upperRightX) / shadowW).coerceIn(0f, 1f)
                                    withTransform({
                                        translate(left = upperRightX, top = 0f)
                                        scale(scaleX = shadowW, scaleY = 1f, pivot = Offset.Zero)
                                    }) {
                                        drawRect(
                                            brush = coverShadowBrush,
                                            topLeft = Offset.Zero,
                                            size = Size(visibleRatio, size.height),
                                            alpha = fadeFactor,
                                        )
                                    }
                                }
                            } else if (pageOffset > 0.002f && pageOffset < 0.998f) {
                                val edgeW = (1.2f * density).coerceAtLeast(1f)
                                drawRect(
                                    color = readerPaper.text.copy(alpha = 0.12f),
                                    topLeft = Offset((size.width - edgeW).coerceAtLeast(0f), 0f),
                                    size = Size(edgeW, size.height),
                                )
                            }
                        }

                        ReadingFlowMode.slide -> Modifier.drawBehind {
                            val pageOffset = ((pagerState.currentPage - windowIdx) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1f, 1f)
                            if (pageOffset > 0.002f && pageOffset < 0.998f) {
                                val seamW = (10f * density).coerceAtLeast(4f)
                                val seamLeft = (size.width - seamW).coerceAtLeast(0f)
                                withTransform({
                                    translate(left = seamLeft, top = 0f)
                                    scale(scaleX = seamW, scaleY = 1f, pivot = Offset.Zero)
                                }) {
                                    drawRect(
                                        brush = slideSeamBrush,
                                        topLeft = Offset.Zero,
                                        size = Size(1f, size.height),
                                    )
                                }
                            }
                        }

                        ReadingFlowMode.curl, ReadingFlowMode.scroll -> null
                    }

                    Box(modifier = pageTurnModifier.fillMaxSize()) {
                        if (page != null) {
                            StaticLayoutPageCanvas(
                                page = page,
                                style = style,
                                bodyPaint = bodyPaint,
                                titlePaint = titlePaint,
                                mutedColor = readerPaper.muted,
                                horizontalMarginPx = horizontalMarginPx,
                                topMarginPx = topMarginPx,
                                contentWidthPx = contentWidthPx,
                                loadImageBytes = loadImageBytes,
                                onImageDecoded = onImageDecoded,
                                hiddenImageSrc = hiddenImageSrc,
                                onImageTapRootX = onImageTapRootX,
                                onImageLongPress = onImageLongPress,
                                cacheTextLayer = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                CircularProgressIndicator(
                                    color = readerPaper.muted.copy(alpha = 0.45f),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        if (pageOverlayModifier != null) {
                            Box(modifier = Modifier.fillMaxSize().then(pageOverlayModifier))
                        }
                    }
                }
            } else {
                // 滚动模式 (Seamless 3-chapter continuous Vertical Scroll stream like iOS Books)
                LazyColumn(
                    state = scrollListState,
                    userScrollEnabled = overlayState == ReaderOverlayState.None,
                    contentPadding = PaddingValues(
                        start = style.pageMargin.dp,
                        top = effectiveTopPadding,
                        end = style.pageMargin.dp,
                        bottom = safeBottom + 76.dp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = scrollStreamItems,
                        key = { it.key },
                        contentType = { item ->
                            when (item) {
                                is ScrollStreamItem.ChapterDivider -> "divider"
                                is ScrollStreamItem.PageBlock -> "page"
                            }
                        },
                    ) { item ->
                        when (item) {
                            is ScrollStreamItem.ChapterDivider -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 28.dp, bottom = 20.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(0.6.dp)
                                            .background(readerPaper.text.copy(alpha = 0.12f)),
                                    )
                                    Text(
                                        text = "第 ${item.chapterIndex + 1} 章",
                                        color = readerPaper.muted.copy(alpha = 0.68f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(0.6.dp)
                                            .background(readerPaper.text.copy(alpha = 0.12f)),
                                    )
                                }
                            }

                            is ScrollStreamItem.PageBlock -> {
                                StaticLayoutPageCanvas(
                                    page = item.page,
                                    style = style,
                                    bodyPaint = bodyPaint,
                                    titlePaint = titlePaint,
                                    mutedColor = readerPaper.muted,
                                    horizontalMarginPx = 0,
                                    topMarginPx = 0,
                                    contentWidthPx = contentWidthPx,
                                    loadImageBytes = loadImageBytes,
                                    onImageDecoded = onImageDecoded,
                                    hiddenImageSrc = hiddenImageSrc,
                                    onImageTapRootX = onImageTapRootX,
                                    onImageLongPress = onImageLongPress,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(with(LocalDensity.current) { item.naturalHeightPx.toDp() }),
                                )
                            }
                        }
                    }

                    val lastStreamChapter = scrollStreamItems.lastOrNull()?.chapterIndex ?: currentChapterIndex
                    if (lastStreamChapter >= chapterCount - 1) {
                        item(key = "book-scroll-end-marker") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                            ) {
                                Text(
                                    text = "— 全书完 —",
                                    color = readerPaper.muted.copy(alpha = 0.65f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
            }
            }
}

private class StaticTextLayerCacheKey {
    var page: ComposedPage? = null
    var style: ReadingStyle? = null
    var bodyTypeface: Any? = null
    var titleTypeface: Any? = null
    var bodyColor: Int = 0
    var titleColor: Int = 0
    var bodySize: Float = 0f
    var titleSize: Float = 0f
    var horizontalMarginPx: Int = -1
    var topMarginPx: Int = -1
    var contentWidthPx: Int = -1
    var widthPx: Int = -1
    var heightPx: Int = -1

    fun matchesAndUpdate(
        page: ComposedPage,
        style: ReadingStyle,
        bodyPaint: TextPaint,
        titlePaint: TextPaint,
        horizontalMarginPx: Int,
        topMarginPx: Int,
        contentWidthPx: Int,
        widthPx: Int,
        heightPx: Int,
    ): Boolean {
        val bTf = bodyPaint.typeface
        val tTf = titlePaint.typeface
        val bCol = bodyPaint.color
        val tCol = titlePaint.color
        val bSz = bodyPaint.textSize
        val tSz = titlePaint.textSize
        if (this.page === page &&
            this.style == style &&
            this.bodyTypeface === bTf &&
            this.titleTypeface === tTf &&
            this.bodyColor == bCol &&
            this.titleColor == tCol &&
            this.bodySize == bSz &&
            this.titleSize == tSz &&
            this.horizontalMarginPx == horizontalMarginPx &&
            this.topMarginPx == topMarginPx &&
            this.contentWidthPx == contentWidthPx &&
            this.widthPx == widthPx &&
            this.heightPx == heightPx
        ) {
            return true
        }
        this.page = page
        this.style = style
        this.bodyTypeface = bTf
        this.titleTypeface = tTf
        this.bodyColor = bCol
        this.titleColor = tCol
        this.bodySize = bSz
        this.titleSize = tSz
        this.horizontalMarginPx = horizontalMarginPx
        this.topMarginPx = topMarginPx
        this.contentWidthPx = contentWidthPx
        this.widthPx = widthPx
        this.heightPx = heightPx
        return false
    }
}

@Composable
private fun StaticLayoutPageCanvas(
    page: ComposedPage,
    style: ReadingStyle,
    bodyPaint: TextPaint,
    titlePaint: TextPaint,
    mutedColor: Color,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    loadImageBytes: suspend (String) -> ByteArray?,
    onImageDecoded: (String) -> Unit = {},
    hiddenImageSrc: String? = null,
    onImageTapRootX: (Float) -> Unit,
    onImageLongPress: (String, Rect?) -> Unit,
    cacheTextLayer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnTapRootX by rememberUpdatedState(onImageTapRootX)
    val latestOnLongPress by rememberUpdatedState(onImageLongPress)
    val textLayer = if (cacheTextLayer) {
        rememberGraphicsLayer()
    } else {
        null
    }
    val layerCacheKey = remember(cacheTextLayer) {
        if (cacheTextLayer) StaticTextLayerCacheKey() else null
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val wPx = size.width.roundToInt()
            val hPx = size.height.roundToInt()
            if (wPx <= 0 || hPx <= 0) return@Canvas

            if (textLayer != null && layerCacheKey != null) {
                val targetSize = IntSize(wPx, hPx)
                val upToDate = layerCacheKey.matchesAndUpdate(
                    page = page,
                    style = style,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = contentWidthPx,
                    widthPx = wPx,
                    heightPx = hPx,
                ) && textLayer.size == targetSize
                if (!upToDate) {
                    textLayer.record(size = targetSize) {
                        drawIntoCanvas { canvas ->
                            val nativeCanvas = canvas.nativeCanvas
                            for (el in page.elements) {
                                if (el is PageElement.TextSlice) {
                                    NativeStaticLayoutPager.drawTextSlice(
                                        canvas = nativeCanvas,
                                        slice = el,
                                        contentWidthPx = contentWidthPx,
                                        xOffset = horizontalMarginPx.toFloat(),
                                        bodyPaint = bodyPaint,
                                        titlePaint = titlePaint,
                                        style = style,
                                        yShift = topMarginPx.toFloat(),
                                    )
                                }
                            }
                        }
                    }
                }
                drawLayer(textLayer)
            } else {
                drawIntoCanvas { canvas ->
                    val nativeCanvas = canvas.nativeCanvas
                    for (el in page.elements) {
                        if (el is PageElement.TextSlice) {
                            NativeStaticLayoutPager.drawTextSlice(
                                canvas = nativeCanvas,
                                slice = el,
                                contentWidthPx = contentWidthPx,
                                xOffset = horizontalMarginPx.toFloat(),
                                bodyPaint = bodyPaint,
                                titlePaint = titlePaint,
                                style = style,
                                yShift = topMarginPx.toFloat(),
                            )
                        }
                    }
                }
            }
        }

        // Inline EPUB / local images laid out proportionally on the page
        for (el in page.elements) {
            if (el is PageElement.ImageSlice) {
                key(el.imageSrc, el.yOffset) {
                    val topDp = with(density) { (el.yOffset + topMarginPx).toDp() }
                    val heightDp = with(density) { el.height.toDp() }
                    val marginDp = with(density) { horizontalMarginPx.toDp() }
                    val coordsHolder = remember(el.imageSrc, el.yOffset) { arrayOfNulls<LayoutCoordinates>(1) }

                    var decodeDone by remember(el.imageSrc) {
                        mutableStateOf(ReaderImageCache.getBitmap(el.imageSrc) != null)
                    }
                    val bmp by produceState<ImageBitmap?>(
                        initialValue = ReaderImageCache.getBitmap(el.imageSrc),
                        el.imageSrc,
                    ) {
                        val cached = ReaderImageCache.getBitmap(el.imageSrc)
                        if (cached != null) {
                            value = cached
                            decodeDone = true
                            return@produceState
                        }
                        val decoded = withContext(Dispatchers.IO) {
                            decodeReaderImageBitmap(el.imageSrc, loadImageBytes)
                        }
                        value = decoded
                        decodeDone = true
                        if (decoded != null) {
                            onImageDecoded(el.imageSrc)
                        }
                    }

                    val isHidden = hiddenImageSrc == el.imageSrc
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(start = marginDp, end = marginDp, top = topDp)
                            .fillMaxWidth()
                            .height(heightDp)
                            .onGloballyPositioned { coordsHolder[0] = it }
                            .graphicsLayer { alpha = if (isHidden) 0f else 1f }
                            .clip(RoundedCornerShape(10.dp))
                            .pointerInput(el.imageSrc) {
                                detectTapGestures(
                                    onTap = { localOffset ->
                                        val coords = coordsHolder[0]?.takeIf { it.isAttached }
                                        val rootX = coords?.localToRoot(localOffset)?.x ?: localOffset.x
                                        latestOnTapRootX(rootX)
                                    },
                                    onLongPress = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        val rect = coordsHolder[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                        latestOnLongPress(el.imageSrc, rect)
                                    },
                                )
                            },
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp!!,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (!decodeDone) {
                            Text("加载插图中…", color = mutedColor, fontSize = 12.sp)
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(0.6.dp, mutedColor.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                            ) {
                                Text("图片暂不可用", color = mutedColor.copy(alpha = 0.72f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}


internal suspend fun decodeReaderImageBitmap(
    source: String,
    loadImageBytes: suspend (String) -> ByteArray?,
): ImageBitmap? {
    ReaderImageCache.getBitmap(source)?.let { return it }
    val ownedDeferred = CompletableDeferred<ImageBitmap?>()
    val existingDeferred = ReaderImageCache.getOrRegisterInFlight(source, ownedDeferred)
    if (existingDeferred != null) {
        val awaited = existingDeferred.await()
        if (awaited != null) return awaited
        ReaderImageCache.getBitmap(source)?.let { return it }
    }
    var decodedResult: ImageBitmap? = null
    return try {
        decodedResult = withContext(Dispatchers.IO) {
            val bytes = ReaderImageCache.getBytes(source) ?: when {
                source.startsWith("sq-epub://") -> loadImageBytes(source)
                source.startsWith("data:image", ignoreCase = true) -> {
                    val comma = source.indexOf(',')
                    if (comma > 0) Base64.decode(source.substring(comma + 1), Base64.DEFAULT) else null
                }
                source.startsWith("file://") -> File(source.removePrefix("file://")).takeIf { it.exists() }?.readBytes()
                else -> File(source).takeIf { it.exists() }?.readBytes() ?: loadImageBytes(source)
            }
            if (bytes != null && bytes.isNotEmpty()) {
                ReaderImageCache.putBytes(source, bytes)
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                var sampleSize = 1
                if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                    NativeStaticLayoutPager.recordImageDimensions(
                        source,
                        boundsOpts.outWidth,
                        boundsOpts.outHeight,
                    )
                    val maxDim = 1080
                    while (boundsOpts.outWidth / sampleSize > maxDim ||
                        boundsOpts.outHeight / sampleSize > maxDim
                    ) {
                        sampleSize *= 2
                    }
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    if (boundsOpts.outMimeType.equals("image/jpeg", ignoreCase = true)) {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                if (bmp != null) {
                    if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                        NativeStaticLayoutPager.recordImageDimensions(source, bmp.width, bmp.height)
                    }
                    bmp.asImageBitmap().also { ReaderImageCache.putBitmap(source, it) }
                } else null
            } else null
        }
        decodedResult
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    } finally {
        ReaderImageCache.finishInFlight(source, ownedDeferred, decodedResult)
    }
}

private fun computeFitRect(bounds: Rect, imageWidth: Float, imageHeight: Float): Rect {
    if (bounds.width <= 0f || bounds.height <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return bounds
    }
    val containerAspect = bounds.width / bounds.height
    val imageAspect = imageWidth / imageHeight
    val fitWidth: Float
    val fitHeight: Float
    if (imageAspect > containerAspect) {
        fitWidth = bounds.width
        fitHeight = bounds.width / imageAspect
    } else {
        fitHeight = bounds.height
        fitWidth = bounds.height * imageAspect
    }
    val left = bounds.left + (bounds.width - fitWidth) * 0.5f
    val top = bounds.top + (bounds.height - fitHeight) * 0.5f
    return Rect(left = left, top = top, right = left + fitWidth, bottom = top + fitHeight)
}

@Composable
internal fun FullscreenReaderImageViewer(
    viewerState: ReaderImageViewerState,
    isClosing: Boolean,
    containerRootCoordsHolder: Array<LayoutCoordinates?>,
    safeTop: Dp,
    safeBottom: Dp,
    style: ReadingStyle,
    palette: AppPalette,
    loadImageBytes: suspend (String) -> ByteArray?,
    onSaveToGallery: (ByteArray, String) -> Unit,
    onRequestClose: () -> Unit,
    onDismissed: () -> Unit,
) {
    val imageSrc = viewerState.src
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnRequestClose by rememberUpdatedState(onRequestClose)
    val latestOnDismissed by rememberUpdatedState(onDismissed)

    val expandProgress = remember(imageSrc) { Animatable(0f) }
    var scale by remember(imageSrc) { mutableFloatStateOf(1f) }
    var offset by remember(imageSrc) { mutableStateOf(Offset.Zero) }
    var dragDismissY by remember(imageSrc) { mutableFloatStateOf(0f) }
    var closeStartProgress by remember(imageSrc) { mutableFloatStateOf(1f) }
    var closeStartScale by remember(imageSrc) { mutableFloatStateOf(1f) }
    var closeStartOffset by remember(imageSrc) { mutableStateOf(Offset.Zero) }
    var closeStartDismissY by remember(imageSrc) { mutableFloatStateOf(0f) }
    var zoomAnimJob by remember(imageSrc) { mutableStateOf<Job?>(null) }
    var dismissSnapJob by remember(imageSrc) { mutableStateOf<Job?>(null) }

    var loadDone by remember(imageSrc) {
        mutableStateOf(ReaderImageCache.getBitmap(imageSrc) != null)
    }

    val bmp by produceState<ImageBitmap?>(
        initialValue = ReaderImageCache.getBitmap(imageSrc),
        imageSrc,
    ) {
        val cached = ReaderImageCache.getBitmap(imageSrc)
        if (cached != null) {
            value = cached
            loadDone = true
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) { decodeReaderImageBitmap(imageSrc, loadImageBytes) }
        value = decoded
        loadDone = true
    }

    LaunchedEffect(imageSrc, isClosing) {
        if (!isClosing) {
            expandProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 360f,
                ),
            )
        } else {
            zoomAnimJob?.cancel()
            dismissSnapJob?.cancel()
            closeStartProgress = expandProgress.value.coerceAtLeast(0.01f)
            closeStartScale = scale
            closeStartOffset = offset
            closeStartDismissY = dragDismissY
            expandProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = 420f,
                ),
            )
            latestOnDismissed()
        }
    }

    val powerSaveViewer = LocalPowerSaveMode.current
    val rawViewerBackdrop = rememberGlassBackdrop()
    val viewerBackdrop = if (powerSaveViewer) null else rawViewerBackdrop

    CompositionLocalProvider(
        LocalGlassDarkTheme provides true,
        LocalVitroBackdrop provides viewerBackdrop,
        LocalReadingStyle provides style,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val fullBounds = Rect(0f, 0f, containerWidthPx, containerHeightPx)
            val rootOrigin = containerRootCoordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
            val localSourceBox = viewerState.sourceBounds?.let {
                Rect(
                    left = it.left - rootOrigin.x,
                    top = it.top - rootOrigin.y,
                    right = it.right - rootOrigin.x,
                    bottom = it.bottom - rootOrigin.y,
                )
            }

            val loadedBmp = bmp
            val targetRect = if (loadedBmp != null) {
                computeFitRect(fullBounds, loadedBmp.width.toFloat(), loadedBmp.height.toFloat())
            } else {
                val w = containerWidthPx * 0.72f
                val h = containerHeightPx * 0.45f
                Rect(
                    left = (containerWidthPx - w) * 0.5f,
                    top = (containerHeightPx - h) * 0.5f,
                    right = (containerWidthPx + w) * 0.5f,
                    bottom = (containerHeightPx + h) * 0.5f,
                )
            }
            val sourceRect = when {
                localSourceBox != null && loadedBmp != null ->
                    computeFitRect(localSourceBox, loadedBmp.width.toFloat(), loadedBmp.height.toFloat())
                localSourceBox != null -> localSourceBox
                else -> Rect(
                    left = targetRect.left + targetRect.width * 0.175f,
                    top = targetRect.top + targetRect.height * 0.175f,
                    right = targetRect.right - targetRect.width * 0.175f,
                    bottom = targetRect.bottom - targetRect.height * 0.175f,
                )
            }

            val dismissRangePx = with(density) { 260.dp.toPx() }.coerceAtLeast(1f)
            val cornerBasePx = with(density) { 10.dp.toPx() }
            val computeControlsAlpha = {
                val rawP = expandProgress.value
                val clampedP = rawP.coerceIn(0f, 1f)
                val tClose = if (isClosing) {
                    (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                ((clampedP - 0.45f) / 0.55f).coerceIn(0f, 1f) *
                    (1f - pullRatio * 1.4f).coerceIn(0f, 1f)
            }
            val controlsVisible by remember(isClosing, dismissRangePx) {
                derivedStateOf { computeControlsAlpha() > 0.01f }
            }
            val controlsInteractive by remember(isClosing, dismissRangePx) {
                derivedStateOf { !isClosing && computeControlsAlpha() > 0.1f }
            }
            val dynamicViewerShape = remember(imageSrc, sourceRect, targetRect, isClosing) {
                object : Shape {
                    override fun createOutline(
                        size: Size,
                        layoutDirection: LayoutDirection,
                        density: Density,
                    ): Outline {
                        val rawP = expandProgress.value
                        val clampedP = rawP.coerceIn(0f, 1f)
                        val curW = (sourceRect.width + (targetRect.width - sourceRect.width) * rawP).coerceAtLeast(1f)
                        val morphScale = (curW / targetRect.width.coerceAtLeast(1f)).coerceAtLeast(0.15f)
                        val rPx = (cornerBasePx * (1f - clampedP)) / morphScale
                        return if (rPx <= 0.5f) {
                            Outline.Rectangle(size.toRect())
                        } else {
                            Outline.Rounded(RoundRect(size.toRect(), CornerRadius(rPx, rPx)))
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (viewerBackdrop != null) {
                            Modifier.glassBackdrop(viewerBackdrop)
                        } else {
                            Modifier
                        },
                    )
                    .drawBehind {
                        val rawP = expandProgress.value
                        val clampedP = rawP.coerceIn(0f, 1f)
                        val tClose = if (isClosing) {
                            (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                        val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                        val scrimAlpha = (0.94f * clampedP * (1f - 0.52f * pullRatio)).coerceIn(0f, 0.94f)
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                    .pointerInput(imageSrc, isClosing) {
                        if (isClosing) return@pointerInput
                        val dismissThresholdPx = 120.dp.toPx()
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            zoomAnimJob?.cancel()
                            dismissSnapJob?.cancel()
                            var pastSlop = false
                            var modePullDismiss = false
                            var accumPan = Offset.Zero
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.isConsumed }) break
                                val pressedCount = event.changes.count { it.pressed }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pastSlop) {
                                    accumPan += panChange
                                    val pinchTriggered = pressedCount >= 2 &&
                                        (abs(1f - zoomChange) > 0.015f || accumPan.getDistance() > touchSlop)
                                    if (pinchTriggered || accumPan.getDistance() > touchSlop) {
                                        pastSlop = true
                                        modePullDismiss = pressedCount == 1 &&
                                            scale <= 1.02f &&
                                            abs(accumPan.y) > abs(accumPan.x) * 1.1f &&
                                            accumPan.y > 0f
                                    }
                                }
                                if (pastSlop) {
                                    if (pressedCount >= 2) {
                                        modePullDismiss = false
                                        dragDismissY = 0f
                                    }
                                    if (modePullDismiss && scale <= 1.02f) {
                                        dragDismissY = (dragDismissY + panChange.y).coerceAtLeast(-24f)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (pressedCount >= 2 || scale > 1.02f) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        scale = nextScale
                                        if (nextScale > 1.02f) {
                                            val maxPanX = (size.width * (nextScale - 1f) * 0.55f).coerceAtLeast(0f)
                                            val maxPanY = (size.height * (nextScale - 1f) * 0.55f).coerceAtLeast(0f)
                                            val nextOffset = offset + panChange
                                            offset = Offset(
                                                x = nextOffset.x.coerceIn(-maxPanX, maxPanX),
                                                y = nextOffset.y.coerceIn(-maxPanY, maxPanY),
                                            )
                                        } else {
                                            offset = Offset.Zero
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (modePullDismiss) {
                                if (dragDismissY >= dismissThresholdPx) {
                                    latestOnRequestClose()
                                } else if (dragDismissY != 0f) {
                                    val startY = dragDismissY
                                    dismissSnapJob?.cancel()
                                    dismissSnapJob = scope.launch {
                                        animate(
                                            initialValue = startY,
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 450f),
                                        ) { value, _ ->
                                            dragDismissY = value
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(imageSrc, isClosing) {
                        if (isClosing) return@pointerInput
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                val startScale = scale
                                val startOffset = offset
                                val endScale = if (startScale > 1.05f) 1f else 2.2f
                                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                val endOffset = if (endScale <= 1.05f) {
                                    Offset.Zero
                                } else {
                                    val raw = (center - tapOffset) * 0.7f
                                    val maxPanX = (size.width * (endScale - 1f) * 0.55f).coerceAtLeast(0f)
                                    val maxPanY = (size.height * (endScale - 1f) * 0.55f).coerceAtLeast(0f)
                                    Offset(
                                        x = raw.x.coerceIn(-maxPanX, maxPanX),
                                        y = raw.y.coerceIn(-maxPanY, maxPanY),
                                    )
                                }
                                zoomAnimJob?.cancel()
                                zoomAnimJob = scope.launch {
                                    animate(
                                        initialValue = 0f,
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                    ) { p, _ ->
                                        scale = startScale + (endScale - startScale) * p
                                        offset = startOffset + (endOffset - startOffset) * p
                                    }
                                }
                            },
                            onTap = { latestOnRequestClose() },
                        )
                    },
            ) {
                when {
                    loadedBmp != null -> {
                        val targetW = targetRect.width.coerceAtLeast(1f)
                        val targetH = targetRect.height.coerceAtLeast(1f)
                        val targetCenterX = targetRect.left + targetW * 0.5f
                        val targetCenterY = targetRect.top + targetH * 0.5f
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = targetRect.left.roundToInt(),
                                        y = targetRect.top.roundToInt(),
                                    )
                                }
                                .size(
                                    width = with(density) { targetW.toDp() },
                                    height = with(density) { targetH.toDp() },
                                )
                                .graphicsLayer {
                                    val rawP = expandProgress.value
                                    val clampedP = rawP.coerceIn(0f, 1f)
                                    val tClose = if (isClosing) {
                                        (clampedP / closeStartProgress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                                    } else {
                                        1f
                                    }
                                    val activeScale = if (isClosing) 1f + (closeStartScale - 1f) * tClose else scale
                                    val activeOffset = if (isClosing) closeStartOffset * tClose else offset
                                    val activeDismissY = if (isClosing) closeStartDismissY * tClose else dragDismissY
                                    val pullRatio = (abs(activeDismissY) / dismissRangePx).coerceIn(0f, 1f)
                                    val pullScale = if (activeDismissY != 0f) 1f - 0.14f * pullRatio else 1f
                                    val totalScale = activeScale * pullScale

                                    val curLeft = sourceRect.left + (targetRect.left - sourceRect.left) * rawP
                                    val curTop = sourceRect.top + (targetRect.top - sourceRect.top) * rawP
                                    val curRight = sourceRect.right + (targetRect.right - sourceRect.right) * rawP
                                    val curBottom = sourceRect.bottom + (targetRect.bottom - sourceRect.bottom) * rawP
                                    val curWidthPx = (curRight - curLeft).coerceAtLeast(1f)
                                    val curHeightPx = (curBottom - curTop).coerceAtLeast(1f)
                                    val curCenterX = (curLeft + curRight) * 0.5f
                                    val curCenterY = (curTop + curBottom) * 0.5f

                                    scaleX = (curWidthPx / targetW) * totalScale
                                    scaleY = (curHeightPx / targetH) * totalScale
                                    translationX = (curCenterX - targetCenterX) + activeOffset.x
                                    translationY = (curCenterY - targetCenterY) + activeOffset.y + activeDismissY
                                    if (clampedP < 0.995f) {
                                        clip = true
                                        shape = dynamicViewerShape
                                    } else {
                                        clip = false
                                    }
                                },
                        ) {
                            Image(
                                bitmap = loadedBmp,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    !loadDone -> {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { alpha = expandProgress.value.coerceIn(0f, 1f) },
                        )
                    }
                    else -> {
                        Text(
                            text = "无法加载原图",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 14.sp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { alpha = expandProgress.value.coerceIn(0f, 1f) },
                        )
                    }
                }
            }

            if (controlsVisible) {
                val closeInteraction = remember { MutableInteractionSource() }
                val closeGlassState = rememberSafeGlassEffectState(
                    interactionSource = closeInteraction,
                    active = controlsInteractive,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = (safeTop - 6.dp).coerceAtLeast(0.dp))
                        .graphicsLayer { alpha = computeControlsAlpha() }
                        .then(
                            if (!LocalPowerSaveMode.current) {
                                Modifier.glassEffectContainer(spacing = 0.dp)
                            } else {
                                Modifier
                            },
                        )
                        .padding(16.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .ios27GlassSurface(
                                shape = CircleShape,
                                palette = palette,
                                style = style,
                                variant = Ios27GlassVariant.ReaderControl,
                                backdrop = viewerBackdrop,
                                isInteractive = controlsInteractive,
                                state = closeGlassState,
                                interactionSource = closeInteraction,
                                showContrastBorder = false,
                                darkPaperOverride = true,
                                showFingerHighlight = false,
                            )
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                enabled = controlsInteractive,
                                onClick = { latestOnRequestClose() },
                            ),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                    }
                }

                if (loadedBmp != null) {
                    val saveInteraction = remember { MutableInteractionSource() }
                    val saveGlassState = rememberSafeGlassEffectState(
                        interactionSource = saveInteraction,
                        active = controlsInteractive,
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = (safeBottom - 6.dp).coerceAtLeast(0.dp))
                            .graphicsLayer { alpha = computeControlsAlpha() }
                            .then(
                                if (!LocalPowerSaveMode.current) {
                                    Modifier.glassEffectContainer(spacing = 0.dp)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .ios27GlassSurface(
                                    shape = RoundedCornerShape(24.dp),
                                    palette = palette,
                                    style = style,
                                    variant = Ios27GlassVariant.ReaderControl,
                                    backdrop = viewerBackdrop,
                                    isInteractive = controlsInteractive,
                                    state = saveGlassState,
                                    interactionSource = saveInteraction,
                                    showContrastBorder = false,
                                    darkPaperOverride = true,
                                    showFingerHighlight = false,
                                )
                                .clickable(
                                    interactionSource = saveInteraction,
                                    indication = null,
                                    enabled = controlsInteractive,
                                ) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    scopeSaveImage(scope, imageSrc, loadImageBytes, onSaveToGallery)
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "保存原图到相册",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun scopeSaveImage(
    scope: CoroutineScope,
    imageSrc: String,
    loadImageBytes: suspend (String) -> ByteArray?,
    onSaveToGallery: (ByteArray, String) -> Unit,
) {
    val cleanSrc = imageSrc.substringBefore('?').substringBefore('#')
    val ext = cleanSrc.substringAfterLast('.', "jpg").lowercase().take(4).ifBlank { "jpg" }
    val cached = ReaderImageCache.getBytes(imageSrc)
    if (cached != null) {
        onSaveToGallery(cached, ext)
        return
    }
    scope.launch(Dispatchers.IO) {
        val loaded = loadImageBytes(imageSrc)
        if (loaded != null && loaded.isNotEmpty()) {
            ReaderImageCache.putBytes(imageSrc, loaded)
            withContext(Dispatchers.Main) {
                onSaveToGallery(loaded, ext)
            }
        }
    }
}
